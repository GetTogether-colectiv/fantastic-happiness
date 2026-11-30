import { Component, computed, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatIconModule } from '@angular/material/icon';
import { NavigationEnd, Router, RouterLink } from '@angular/router';
import { filter, interval, merge } from 'rxjs';
import { NotificationService } from '../../../core/services/notification.service';

export const BELL_REFRESH_MS = 60_000;
const MAX_BADGE = 99;

@Component({
  selector: 'app-notification-bell',
  imports: [MatIconModule, RouterLink],
  templateUrl: './notification-bell.component.html',
  styleUrl: './notification-bell.component.scss',
})
export class NotificationBellComponent {
  private readonly notifications = inject(NotificationService);

  protected readonly count = this.notifications.badgeCount;
  protected readonly badge = computed(() =>
    this.count() > MAX_BADGE ? `${MAX_BADGE}+` : String(this.count()),
  );
  protected readonly label = computed(() =>
    this.count() > 0 ? `Notifications, ${this.count()} unread` : 'Notifications',
  );

  constructor() {
    merge(
      interval(BELL_REFRESH_MS),
      inject(Router).events.pipe(filter((event) => event instanceof NavigationEnd)),
    )
      .pipe(takeUntilDestroyed())
      .subscribe(() => this.notifications.refreshUnreadCount());
  }
}
