import { HttpErrorResponse } from '@angular/common/http';
import {
  Component,
  DOCUMENT,
  DestroyRef,
  TemplateRef,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute, Router } from '@angular/router';
import { EMPTY, Subject, catchError, finalize, switchMap, tap } from 'rxjs';
import { CalendarConnectionStatus, CalendarService } from '../../../core/services/calendar.service';
import { currentCalendarWeek } from './calendar-week';

type OAuthReturn = 'connected' | 'error' | 'missing_permissions';
type CalendarAction = 'connecting' | 'disconnecting';
type PreviewState = { state: 'idle' | 'loading' | 'error' } | { state: 'loaded'; count: number };
const SNACK_BAR_DURATION_MS = 3000;
const PERMISSION_FEEDBACK_DURATION_MS = 10000;

@Component({
  selector: 'app-calendar-card',
  imports: [MatDialogModule],
  templateUrl: './calendar-card.component.html',
  styleUrl: './calendar-card.component.scss',
})
export class CalendarCardComponent {
  private readonly calendar = inject(CalendarService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly document = inject(DOCUMENT);
  private readonly dialog = inject(MatDialog);
  private readonly snackBar = inject(MatSnackBar);
  private readonly destroyRef = inject(DestroyRef);
  private readonly disconnectConfirmation =
    viewChild.required<TemplateRef<unknown>>('disconnectConfirmation');
  private readonly reloadStatus = new Subject<void>();
  private readonly loadPreview = new Subject<boolean>();
  private oauthReturn: OAuthReturn | null = null;
  private disconnectDialog: MatDialogRef<unknown, boolean> | null = null;

  protected readonly connection = signal<CalendarConnectionStatus | null>(null);
  protected readonly loading = signal(false);
  protected readonly loadFailed = signal(false);
  protected readonly action = signal<CalendarAction | null>(null);
  protected readonly actionError = signal('');
  protected readonly preview = signal<PreviewState>({ state: 'idle' });

  constructor() {
    this.loadPreview
      .pipe(
        switchMap((connected) => {
          if (!connected) {
            this.preview.set({ state: 'idle' });
            return EMPTY;
          }
          this.preview.set({ state: 'loading' });
          const { from, to } = currentCalendarWeek(new Date());
          return this.calendar.getBusySlots(from, to).pipe(
            tap((slots) => this.preview.set({ state: 'loaded', count: slots.length })),
            catchError(() => {
              this.preview.set({ state: 'error' });
              return EMPTY;
            }),
          );
        }),
        takeUntilDestroyed(),
      )
      .subscribe();

    this.reloadStatus
      .pipe(
        switchMap(() => {
          this.loading.set(true);
          this.loadFailed.set(false);
          this.loadPreview.next(false);
          return this.calendar.getStatus().pipe(
            tap((status) => {
              this.connection.set(status);
              this.showOAuthFeedback(status);
              this.loadPreview.next(status.connected);
            }),
            catchError(() => {
              this.loadFailed.set(true);
              return EMPTY;
            }),
            finalize(() => this.loading.set(false)),
          );
        }),
        takeUntilDestroyed(),
      )
      .subscribe();

    this.route.queryParamMap.pipe(takeUntilDestroyed()).subscribe((params) => {
      const result = params.get('calendar');
      if (result !== 'connected' && result !== 'error' && result !== 'missing_permissions') {
        return;
      }

      this.oauthReturn = result;
      this.reloadStatus.next();
      void this.router.navigate([], {
        relativeTo: this.route,
        queryParams: { calendar: null },
        queryParamsHandling: 'merge',
        preserveFragment: true,
        replaceUrl: true,
      });
    });
    if (!this.oauthReturn) {
      this.reloadStatus.next();
    }

    this.destroyRef.onDestroy(() => this.disconnectDialog?.close());
  }

  protected retryStatus(): void {
    if (!this.loading()) {
      this.reloadStatus.next();
    }
  }

  protected retryPreview(): void {
    if (this.connection()?.connected && this.preview().state === 'error') {
      this.loadPreview.next(true);
    }
  }

  protected connect(): void {
    if (
      this.loading() ||
      this.loadFailed() ||
      this.connection()?.connected !== false ||
      this.action()
    ) {
      return;
    }
    this.startAction('connecting');
    this.calendar
      .getConnectUrl()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (response) => {
          try {
            const target = new URL(response.url);
            const browser = this.document.defaultView;
            if (
              browser &&
              target.origin === 'https://accounts.google.com' &&
              target.pathname === '/o/oauth2/v2/auth'
            ) {
              browser.location.assign(target.href);
              return;
            }
          } catch {
            // Use the same retryable feedback if the authorization URL cannot be opened.
          }
          this.failAction('Could not open Google Calendar. Please try again.');
        },
        error: (error: unknown) =>
          this.failAction(
            error instanceof HttpErrorResponse && error.status === 503
              ? 'Google Calendar is unavailable right now. Please try again later.'
              : 'Could not start the Google Calendar connection. Please try again.',
          ),
      });
  }

  protected confirmDisconnect(): void {
    if (
      this.loading() ||
      this.loadFailed() ||
      !this.connection()?.connected ||
      this.action() ||
      this.disconnectDialog
    ) {
      return;
    }
    this.disconnectDialog = this.dialog.open<unknown, unknown, boolean>(
      this.disconnectConfirmation(),
      {
        width: '400px',
        maxWidth: 'calc(100vw - 32px)',
        ariaLabelledBy: 'disconnect-calendar-title',
        ariaDescribedBy: 'disconnect-calendar-message',
        autoFocus: '.cancel-disconnect',
      },
    );
    this.disconnectDialog
      .afterClosed()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((confirmed) => {
        this.disconnectDialog = null;
        if (confirmed === true) {
          this.disconnect();
        }
      });
  }

  private disconnect(): void {
    this.startAction('disconnecting');
    this.calendar
      .disconnect()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.connection.set({ connected: false, email: null });
          this.loadPreview.next(false);
          this.action.set(null);
        },
        error: () => this.failAction('Could not disconnect Google Calendar. Please try again.'),
      });
  }

  private startAction(action: CalendarAction): void {
    this.oauthReturn = null;
    this.actionError.set('');
    this.action.set(action);
  }

  private failAction(message: string): void {
    this.actionError.set(message);
    this.action.set(null);
  }

  private showOAuthFeedback(status: CalendarConnectionStatus): void {
    const outcome = this.oauthReturn;
    if (!outcome) {
      return;
    }
    this.oauthReturn = null;

    let message = 'Could not confirm a Google Calendar connection. Try connecting again.';
    if (outcome === 'missing_permissions') {
      message = status.connected
        ? 'Required permissions were missing. Your existing calendar is still connected.'
        : 'Google Calendar access was not granted. Reconnect and select the calendar availability permission.';
    } else if (outcome === 'connected' && status.connected) {
      message = 'Google Calendar connected.';
    } else if (status.connected) {
      message = 'The connection attempt did not finish. Your calendar is still connected.';
    }
    this.snackBar.open(message, undefined, {
      duration:
        outcome === 'missing_permissions' ? PERMISSION_FEEDBACK_DURATION_MS : SNACK_BAR_DURATION_MS,
      panelClass: 'app-snack-bar',
    });
  }
}
