import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, Subject, Subscription, finalize, tap } from 'rxjs';
import { API_BASE_URL } from '../api.config';
import {
  AppNotification,
  LiveNotification,
  FRIEND_REQUEST_CANCELLED,
  UnreadCount,
  isFriendRequestAnswer,
} from '../models/notification.model';

const MAX_TOASTS = 3;
const NOTIFICATIONS_URL = `${API_BASE_URL}/notifications`;

@Injectable({ providedIn: 'root' })
export class NotificationService {
  private readonly http = inject(HttpClient);
  // Ids already shown as toasts, so none pops up twice.
  private readonly shown = new Set<number>();
  private startRequest: Subscription | undefined;
  private countRequest: Subscription | undefined;
  // While toast "read" calls are pending, the server count is out of date.
  private pendingReads = 0;
  private countOutdated = false;
  // Changes on reset, so answers for the previous user are ignored.
  private session = 0;
  private readonly received = new Subject<LiveNotification>();

  readonly received$ = this.received.asObservable();

  readonly toasts = signal<AppNotification[]>([]);
  readonly unreadCount = signal(0);
  /** Unread notifications that are not currently on screen as toasts. */
  readonly badgeCount = computed(() => Math.max(0, this.unreadCount() - this.toasts().length));

  loadOnStart(): void {
    this.startRequest?.unsubscribe();
    const params = new HttpParams().set('unreadOnly', true);
    this.startRequest = this.http.get<AppNotification[]>(NOTIFICATIONS_URL, { params }).subscribe({
      next: (unread) => {
        const free = MAX_TOASTS - this.toasts().length;
        const fresh = unread.filter((item) => !this.shown.has(item.id)).slice(0, Math.max(0, free));
        fresh.forEach((item) => this.shown.add(item.id));
        this.toasts.update((toasts) => [...toasts, ...fresh]);
        this.unreadCount.set(unread.length);
      },
      error: () => undefined,
    });
  }

  receive(notification: LiveNotification): void {
    this.received.next(notification);
    if (notification.type === FRIEND_REQUEST_CANCELLED) {
      this.dropFriendRequestToast(notification.payload['requestId']);
    } else if (!isFriendRequestAnswer(notification.type)) {
      this.loadOnStart();
    }
  }

  refreshUnreadCount(): void {
    if (this.pendingReads > 0) {
      // Would still count notifications that were just read; ask again once the calls finish.
      this.countOutdated = true;
      return;
    }
    this.countRequest?.unsubscribe();
    this.countRequest = this.http.get<UnreadCount>(`${NOTIFICATIONS_URL}/unread-count`).subscribe({
      next: ({ count }) => this.unreadCount.set(count),
      error: () => undefined,
    });
  }

  list(): Observable<AppNotification[]> {
    return this.http.get<AppNotification[]>(NOTIFICATIONS_URL);
  }

  dismiss(id: number): void {
    if (!this.toasts().some((toast) => toast.id === id)) return;
    this.toasts.update((toasts) => toasts.filter((toast) => toast.id !== id));
    this.unreadCount.update((count) => Math.max(0, count - 1));
    this.pendingReads++;
    if (this.countRequest && !this.countRequest.closed) {
      // Sent before this notification was read, so its answer would be too high.
      this.countRequest.unsubscribe();
      this.countOutdated = true;
    }
    const session = this.session;
    this.http
      .post<void>(`${NOTIFICATIONS_URL}/${id}/read`, null)
      .pipe(finalize(() => this.finishRead(session)))
      .subscribe({ error: () => (this.countOutdated = true) });
  }

  markRead(id: number): Observable<void> {
    return this.http.post<void>(`${NOTIFICATIONS_URL}/${id}/read`, null).pipe(
      tap(() => {
        // Closing the toast later would count it as read a second time.
        this.toasts.update((toasts) => toasts.filter((toast) => toast.id !== id));
        this.refreshUnreadCount();
      }),
    );
  }

  markAllRead(): Observable<void> {
    return this.http.post<void>(`${NOTIFICATIONS_URL}/read-all`, null).pipe(
      tap(() => {
        this.toasts.set([]);
        this.unreadCount.set(0);
      }),
    );
  }

  reset(): void {
    this.startRequest?.unsubscribe();
    this.countRequest?.unsubscribe();
    this.session++;
    this.pendingReads = 0;
    this.countOutdated = false;
    this.shown.clear();
    this.toasts.set([]);
    this.unreadCount.set(0);
  }

  private dropFriendRequestToast(requestId: unknown): void {
    this.toasts.update((toasts) =>
      toasts.filter(
        (toast) => toast.type !== 'FRIEND_REQUEST' || toast.payload['requestId'] !== requestId,
      ),
    );
    this.refreshUnreadCount();
  }

  private finishRead(session: number): void {
    if (session !== this.session) return;
    this.pendingReads--;
    if (this.pendingReads === 0 && this.countOutdated) {
      this.countOutdated = false;
      this.refreshUnreadCount();
    }
  }
}
