import { Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatIconModule } from '@angular/material/icon';
import { Router } from '@angular/router';
import { EMPTY, catchError, filter, switchMap } from 'rxjs';
import { AppNotification, isFriendRequestAnswer } from '../../core/models/notification.model';
import {
  notificationAction,
  notificationIcon,
  notificationText,
} from '../../core/notifications/notification-view';
import { NotificationService } from '../../core/services/notification.service';
import { EmptyStateComponent } from '../../shared/components/empty-state/empty-state.component';
import { ErrorStateComponent } from '../../shared/components/error-state/error-state.component';
import { TimeAgoPipe } from '../../shared/pipes/time-ago.pipe';

type State =
  | { status: 'loading' }
  | { status: 'error' }
  | { status: 'loaded'; notifications: AppNotification[] };

@Component({
  selector: 'app-notifications-page',
  imports: [EmptyStateComponent, ErrorStateComponent, MatIconModule, TimeAgoPipe],
  templateUrl: './notifications-page.component.html',
  styleUrl: './notifications-page.component.scss',
})
export class NotificationsPageComponent {
  private readonly notifications = inject(NotificationService);
  private readonly router = inject(Router);

  protected readonly state = signal<State>({ status: 'loading' });
  protected readonly items = computed(() => {
    const state = this.state();
    return state.status === 'loaded' ? state.notifications : [];
  });
  protected readonly hasUnread = computed(() => this.items().some((item) => !item.readAt));
  protected readonly text = notificationText;
  protected readonly icon = notificationIcon;
  protected readonly action = notificationAction;

  constructor() {
    this.load();
    this.notifications.received$
      .pipe(
        filter((notification) => !isFriendRequestAnswer(notification.type)),
        switchMap(() => this.notifications.list().pipe(catchError(() => EMPTY))),
        takeUntilDestroyed(),
      )
      .subscribe((notifications) => this.state.set({ status: 'loaded', notifications }));
  }

  protected load(): void {
    this.state.set({ status: 'loading' });
    this.notifications.list().subscribe({
      next: (notifications) => this.state.set({ status: 'loaded', notifications }),
      error: () => this.state.set({ status: 'error' }),
    });
  }

  protected open(notification: AppNotification): void {
    if (!notification.readAt) {
      this.notifications.markRead(notification.id).subscribe({
        next: () => this.update((item) => (item.id === notification.id ? this.asRead(item) : item)),
        error: () => undefined,
      });
    }
    const { commands, queryParams } = notificationAction(notification);
    void this.router.navigate(commands, { queryParams });
  }

  protected markAllRead(): void {
    this.notifications.markAllRead().subscribe({
      next: () => this.update((item) => (item.readAt ? item : this.asRead(item))),
      error: () => undefined,
    });
  }

  private update(change: (item: AppNotification) => AppNotification): void {
    this.state.update((state) =>
      state.status === 'loaded' ? { ...state, notifications: state.notifications.map(change) } : state,
    );
  }

  private asRead(item: AppNotification): AppNotification {
    return { ...item, readAt: new Date().toISOString() };
  }
}
