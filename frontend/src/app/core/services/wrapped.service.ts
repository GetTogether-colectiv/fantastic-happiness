import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { Injectable, effect, inject, signal, untracked } from '@angular/core';
import { Observable, Subscription, first, of, retry, switchMap, timer } from 'rxjs';
import { API_BASE_URL } from '../api.config';
import { Wrapped, WrappedStatus } from '../models/wrapped.model';
import { AuthService } from './auth.service';

export type WrappedState =
  | { status: 'idle' }
  | { status: 'generating' }
  | { status: 'ready'; wrapped: Wrapped }
  | { status: 'error'; message: string };

export const WRAPPED_POLL_MS = 2000;
const POLL_RETRIES = 3;
const GENERIC_ERROR = 'The AI could not write your wrapped. Please try again.';

/**
 * Keeps the wrapped in the background: the server writes it as a job and this service polls it, so leaving the
 * page neither stops nor restarts the work and the result is waiting when the user comes back.
 */
@Injectable({ providedIn: 'root' })
export class WrappedService {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);
  private polling: Subscription | null = null;
  private session = this.auth.session();

  readonly state = signal<WrappedState>({ status: 'idle' });

  constructor() {
    effect(() => {
      const session = this.auth.session();
      untracked(() => {
        if (session === this.session) return;
        this.session = session;
        this.reset();
      });
    });
  }

  /** Shows what is already there, and starts the job only when nothing is running or ready. */
  ensure(): void {
    const { status } = this.state();
    if (status === 'idle' || status === 'error') this.start(false);
  }

  start(fresh: boolean): void {
    if (this.state().status === 'generating') return;
    this.polling?.unsubscribe();
    this.state.set({ status: 'generating' });
    const params = fresh ? new HttpParams().set('fresh', true) : undefined;
    this.polling = this.http
      .post<WrappedStatus>(this.url, null, { params })
      .pipe(switchMap((status) => (status.status === 'GENERATING' ? this.untilDone() : of(status))))
      .subscribe({
        next: (status) => this.state.set(this.toState(status)),
        error: (error: HttpErrorResponse) =>
          this.state.set({ status: 'error', message: error.error?.message ?? GENERIC_ERROR }),
      });
  }

  private reset(): void {
    this.polling?.unsubscribe();
    this.polling = null;
    this.state.set({ status: 'idle' });
  }

  private untilDone(): Observable<WrappedStatus> {
    return timer(WRAPPED_POLL_MS, WRAPPED_POLL_MS).pipe(
      switchMap(() =>
        this.http.get<WrappedStatus>(this.url).pipe(retry({ count: POLL_RETRIES, delay: WRAPPED_POLL_MS })),
      ),
      first((status) => status.status !== 'GENERATING'),
    );
  }

  private toState(status: WrappedStatus): WrappedState {
    if (status.status === 'READY' && status.wrapped) {
      return { status: 'ready', wrapped: status.wrapped };
    }
    return { status: 'error', message: status.message ?? GENERIC_ERROR };
  }

  private readonly url = `${API_BASE_URL}/me/wrapped`;
}
