import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, Subscription, finalize, tap } from 'rxjs';
import { API_BASE_URL } from '../api.config';
import { AppNotification, UnreadCount } from '../models/notification.model';

const MAX_TOASTS = 3;
const NOTIFICATIONS_URL = `${API_BASE_URL}/notifications`;

@Injectable({ providedIn: 'root' })
export class NotificationService {
  private readonly http = inject(HttpClient);
  // Every id that was ever shown as a toast in this session, so the same notification never pops up twice.
  private readonly shown = new Set<number>();
  private startRequest: Subscription | undefined;
  private countRequest: Subscription | undefined;
  // Toast "read" calls still on their way. While any is pending the server count is out of date.
  private pendingReads = 0;
  private countOutdated = false;
  // Changes on reset, so answers meant for the previous user are ignored.
  private session = 0;

  readonly toasts = signal<AppNotification[]>([]);
  readonly unreadCount = signal(0);
  /** Unread notifications that are not currently on screen as toasts. */
  readonly badgeCount = computed(() => Math.max(0, this.unreadCount() - this.toasts().length));

  /** Shows the first unread notifications as toasts; call it after login and when the app opens. */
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

  refreshUnreadCount(): void {
    if (this.pendingReads > 0) {
      // The answer would still count notifications that were just read; ask again once the calls finish.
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

  /** Closes a toast and marks its notification as read. */
  dismiss(id: number): void {
    if (!this.toasts().some((toast) => toast.id === id)) return;
    this.toasts.update((toasts) => toasts.filter((toast) => toast.id !== id));
    this.unreadCount.update((count) => Math.max(0, count - 1));
    this.pendingReads++;
    if (this.countRequest && !this.countRequest.closed) {
      // It was sent before this notification was read, so its answer would be too high.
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
        // Already read, so it must not stay on screen (closing it would count it as read a second time).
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

  /** Forgets everything about the previous user. */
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

  private finishRead(session: number): void {
    if (session !== this.session) return;
    this.pendingReads--;
    if (this.pendingReads === 0 && this.countOutdated) {
      this.countOutdated = false;
      this.refreshUnreadCount();
    }
  }
}
