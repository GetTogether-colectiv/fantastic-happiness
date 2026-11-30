import { Component, DestroyRef, effect, inject, untracked } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { Router } from '@angular/router';
import { AppNotification } from '../../../core/models/notification.model';
import {
  notificationAction,
  notificationIcon,
  notificationText,
} from '../../../core/notifications/notification-view';
import { NotificationService } from '../../../core/services/notification.service';

export const TOAST_DURATION_MS = 6_000;

type HoldReason = 'hover' | 'focus';

@Component({
  selector: 'app-toast-host',
  imports: [MatIconModule],
  templateUrl: './toast-host.component.html',
  styleUrl: './toast-host.component.scss',
})
export class ToastHostComponent {
  private readonly notifications = inject(NotificationService);
  private readonly router = inject(Router);
  private readonly timers = new Map<number, ReturnType<typeof setTimeout>>();
  // A toast under the pointer or with keyboard focus stays until the user moves away.
  private readonly holds = new Map<number, Set<HoldReason>>();

  protected readonly toasts = this.notifications.toasts;
  protected readonly text = notificationText;
  protected readonly icon = notificationIcon;
  protected readonly action = notificationAction;

  constructor() {
    effect(() => {
      const visible = new Set(this.toasts().map((toast) => toast.id));
      untracked(() => {
        for (const id of [...this.timers.keys(), ...this.holds.keys()]) {
          if (!visible.has(id)) {
            this.stopTimer(id);
            this.holds.delete(id);
          }
        }
        visible.forEach((id) => this.startTimer(id));
      });
    });
    inject(DestroyRef).onDestroy(() => [...this.timers.keys()].forEach((id) => this.stopTimer(id)));
  }

  protected hold(id: number, reason: HoldReason): void {
    this.holds.set(id, (this.holds.get(id) ?? new Set()).add(reason));
    this.stopTimer(id);
  }

  protected release(id: number, reason: HoldReason): void {
    this.holds.get(id)?.delete(reason);
    this.startTimer(id);
  }

  protected close(id: number): void {
    this.notifications.dismiss(id);
  }

  protected open(toast: AppNotification): void {
    const { commands, queryParams } = notificationAction(toast);
    void this.router.navigate(commands, { queryParams });
    this.close(toast.id);
  }

  private startTimer(id: number): void {
    if (this.timers.has(id) || (this.holds.get(id)?.size ?? 0) > 0) return;
    this.timers.set(id, setTimeout(() => this.close(id), TOAST_DURATION_MS));
  }

  private stopTimer(id: number): void {
    clearTimeout(this.timers.get(id));
    this.timers.delete(id);
  }
}
