import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Wrapped, WrappedStatus } from '../models/wrapped.model';
import { AuthService } from './auth.service';
import { WRAPPED_POLL_MS, WrappedService } from './wrapped.service';

const WRAPPED = { headline: 'You were brave', pages: [] } as unknown as Wrapped;
const generating: WrappedStatus = { status: 'GENERATING', wrapped: null, message: null };
const ready: WrappedStatus = { status: 'READY', wrapped: WRAPPED, message: null };

describe('WrappedService', () => {
  let service: WrappedService;
  let http: HttpTestingController;
  const session = signal<unknown>(null);

  beforeEach(() => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: { session } },
      ],
    });
    service = TestBed.inject(WrappedService);
    http = TestBed.inject(HttpTestingController);
    TestBed.tick();
  });
  afterEach(() => {
    http.verify();
    vi.useRealTimers();
  });

  const poll = (response: WrappedStatus) => {
    vi.advanceTimersByTime(WRAPPED_POLL_MS);
    http.expectOne({ method: 'GET', url: '/api/me/wrapped' }).flush(response);
  };

  it('starts the job and polls until the wrapped is ready', () => {
    service.ensure();
    expect(service.state().status).toBe('generating');
    http.expectOne({ method: 'POST', url: '/api/me/wrapped' }).flush(generating);

    poll(generating);
    expect(service.state().status).toBe('generating');
    poll(ready);

    expect(service.state()).toEqual({ status: 'ready', wrapped: WRAPPED });
  });

  it('shows a result that is already ready without waiting', () => {
    service.ensure();
    http.expectOne('/api/me/wrapped').flush(ready);

    expect(service.state().status).toBe('ready');
  });

  it('does not start the job again while it runs or once it is ready', () => {
    service.ensure();
    http.expectOne('/api/me/wrapped').flush(generating);

    service.ensure();
    service.start(false);
    poll(ready);
    service.ensure();

    http.expectNone('/api/me/wrapped');
  });

  it('asks for a fresh one when writing it again', () => {
    service.ensure();
    http.expectOne('/api/me/wrapped').flush(ready);

    service.start(true);

    http.expectOne('/api/me/wrapped?fresh=true').flush(ready);
  });

  it('reports a failed job and the server messages', () => {
    service.ensure();
    http.expectOne('/api/me/wrapped').flush(generating);
    poll({ status: 'FAILED', wrapped: null, message: 'The model is down' });
    expect(service.state()).toEqual({ status: 'error', message: 'The model is down' });

    service.ensure();
    http
      .expectOne('/api/me/wrapped')
      .flush({ status: 400, message: 'Attend at least 3 events' }, { status: 400, statusText: 'Bad Request' });
    expect(service.state()).toEqual({ status: 'error', message: 'Attend at least 3 events' });
  });

  it('forgets the wrapped and stops polling when the session changes', () => {
    service.ensure();
    http.expectOne('/api/me/wrapped').flush(generating);

    session.set({ user: 'someone else' });
    TestBed.tick();
    vi.advanceTimersByTime(WRAPPED_POLL_MS * 2);

    expect(service.state().status).toBe('idle');
    http.expectNone('/api/me/wrapped');
  });
});
