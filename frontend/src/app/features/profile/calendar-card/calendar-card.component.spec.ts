import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DEFAULT_OPTIONS, MatDialogConfig } from '@angular/material/dialog';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { routes } from '../../../app.routes';
import { authInterceptor } from '../../../core/interceptors/auth.interceptor';
import { AuthService } from '../../../core/services/auth.service';
import { CalendarConnectionStatus } from '../../../core/services/calendar.service';
import { AUTH_STORAGE_KEY, signIn } from '../../../core/testing/auth-fixtures';
import { ProfilePageComponent } from '../profile-page.component';

const STATUS_URL = '/api/calendar/status';
const CONNECT_URL = '/api/calendar/connect-url';
const CONNECTION_URL = '/api/calendar/connection';
const GOOGLE_URL = 'https://accounts.google.com/o/oauth2/v2/auth?state=dummy-state';
const CONNECTED = { connected: true, email: 'calendar@example.test' };
const DISCONNECTED = { connected: false, email: null };
const SERVER_ERROR = { status: 500, statusText: 'Internal Server Error' };

describe('Profile Google Calendar card', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;
  let token: string;

  beforeEach(() => {
    localStorage.removeItem(AUTH_STORAGE_KEY);
    TestBed.configureTestingModule({
      providers: [
        provideRouter(routes),
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        {
          provide: MAT_DIALOG_DEFAULT_OPTIONS,
          useValue: {
            ...new MatDialogConfig(),
            enterAnimationDuration: 0,
            exitAnimationDuration: 0,
          },
        },
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    localStorage.removeItem(AUTH_STORAGE_KEY);
  });

  async function openProfile(url = '/profile'): Promise<void> {
    const auth = signIn();
    token = auth.token;
    harness = await RouterTestingHarness.create();
    await harness.navigateByUrl(url, ProfilePageComponent);
    http.expectOne('/api/users/me').flush({ ...auth.user, preferredCategories: [] });
    http.expectOne('/api/friends').flush([]);
    harness.detectChanges();
  }

  function card(): HTMLElement {
    return harness.routeNativeElement!.querySelector('app-calendar-card')!;
  }

  function button(selector: string): HTMLButtonElement {
    return card().querySelector<HTMLButtonElement>(selector)!;
  }

  function flushStatus(status: CalendarConnectionStatus = CONNECTED): void {
    const request = http.expectOne({ method: 'GET', url: STATUS_URL });
    expect(request.request.headers.get('Authorization')).toBe(`Bearer ${token}`);
    request.flush(status);
    harness.detectChanges();
  }

  async function confirmDisconnect(): Promise<void> {
    button('.disconnect').click();
    harness.detectChanges();
    http.expectNone(CONNECTION_URL);
    document.querySelector<HTMLButtonElement>('mat-dialog-actions .disconnect')!.click();
    await vi.waitFor(() => expect(document.querySelector('[role="dialog"]')).toBeNull());
    harness.detectChanges();
  }

  it('loads status through the authenticated API and explains what calendar data stays private', async () => {
    await openProfile();
    expect(card().querySelector('h2')?.textContent).toBe('Google Calendar');
    expect(card().querySelector('[role="status"]')?.textContent).toContain(
      'Checking calendar connection',
    );
    expect(card().querySelector('.connect, .disconnect')).toBeNull();
    expect(card().querySelector('.description')?.textContent).toMatch(
      /only checks when you're busy or free. Event titles, descriptions, and guest lists\s+stay private/,
    );

    flushStatus();
    expect(card().querySelector('.status')?.textContent?.trim()).toBe('Connected');
    expect(card().querySelector('.email')?.textContent).toBe(CONNECTED.email);
    expect(button('.disconnect').textContent?.trim()).toBe('Disconnect');
  });

  it('retries a failed status lookup without offering to connect before status is known', async () => {
    await openProfile();
    http.expectOne(STATUS_URL).flush({}, SERVER_ERROR);
    harness.detectChanges();
    expect(card().querySelector('[role="alert"]')?.textContent).toContain(
      'Could not check your calendar connection',
    );
    expect(card().querySelector('.connect, .disconnect')).toBeNull();
    button('.retry').click();
    flushStatus(DISCONNECTED);
    expect(card().querySelector('.status')?.textContent?.trim()).toBe('Not connected');
    expect(button('.connect').disabled).toBe(false);
  });

  it('requests a credentialed connect URL once and opens Google in the same tab', async () => {
    await openProfile();
    flushStatus(DISCONNECTED);
    button('.connect').click();
    button('.connect').dispatchEvent(new MouseEvent('click', { bubbles: true }));
    harness.detectChanges();
    expect(button('.connect').disabled).toBe(true);

    const request = http.expectOne({ method: 'GET', url: CONNECT_URL });
    expect(request.request.withCredentials).toBe(true);
    expect(request.request.headers.get('Authorization')).toBe(`Bearer ${token}`);
    const assign = vi.fn();
    const browser = vi
      .spyOn(document, 'defaultView', 'get')
      .mockReturnValue({ location: { assign } } as unknown as typeof window);
    try {
      request.flush({ url: GOOGLE_URL });
    } finally {
      browser.mockRestore();
    }
    expect(assign).toHaveBeenCalledExactlyOnceWith(GOOGLE_URL);
    expect(TestBed.inject(AuthService).isLoggedIn()).toBe(true);
  });

  it('shows a retryable message when the backend cannot start OAuth or returns an unexpected URL', async () => {
    await openProfile();
    flushStatus(DISCONNECTED);
    button('.connect').click();
    http.expectOne(CONNECT_URL).flush({}, { status: 503, statusText: 'Service Unavailable' });
    harness.detectChanges();
    expect(card().querySelector('[role="alert"]')?.textContent).toContain(
      'Google Calendar is unavailable',
    );
    expect(button('.connect').disabled).toBe(false);

    button('.connect').click();
    http.expectOne(CONNECT_URL).flush({ url: 'https://example.test/authorize' });
    harness.detectChanges();
    expect(card().querySelector('[role="alert"]')?.textContent).toContain('Could not open Google');
    expect(button('.connect').disabled).toBe(false);
  });

  it('confirms an OAuth success with the backend and removes only the calendar query parameter', async () => {
    await openProfile('/profile?calendar=connected&view=details#preferences');
    expect(card().querySelector('.feedback')).toBeNull();
    flushStatus();
    await harness.fixture.whenStable();
    harness.detectChanges();

    expect(card().querySelector('.feedback')?.textContent?.trim()).toBe(
      'Google Calendar connected.',
    );
    expect(card().querySelector('.email')?.textContent).toBe(CONNECTED.email);
    expect(TestBed.inject(Router).url).toBe('/profile?view=details#preferences');
    http.expectNone(STATUS_URL);
  });

  it('does not confirm a success redirect if the status lookup fails or reports disconnected', async () => {
    await openProfile('/profile?calendar=connected');
    http.expectOne(STATUS_URL).flush({}, SERVER_ERROR);
    harness.detectChanges();
    expect(card().querySelector('.feedback')).toBeNull();

    button('.retry').click();
    flushStatus(DISCONNECTED);
    expect(card().querySelector('.feedback[role="alert"]')?.textContent).toContain(
      'Could not confirm a Google Calendar connection',
    );
    expect(button('.connect').disabled).toBe(false);
  });

  it('keeps an existing connection visible after a failed OAuth redirect', async () => {
    await openProfile('/profile?calendar=error');
    flushStatus();
    await harness.fixture.whenStable();
    harness.detectChanges();

    expect(card().querySelector('.feedback[role="alert"]')?.textContent).toContain(
      'Your calendar is still connected',
    );
    expect(card().querySelector('.email')?.textContent).toBe(CONNECTED.email);
    expect(TestBed.inject(Router).url).toBe('/profile');
  });

  it('lets the user try again after a failed OAuth redirect with no connection', async () => {
    await openProfile('/profile?calendar=error');
    flushStatus(DISCONNECTED);
    expect(card().querySelector('.feedback[role="alert"]')?.textContent).toContain(
      'Try connecting again',
    );
    expect(button('.connect').disabled).toBe(false);
  });

  it('lets users cancel the disconnect confirmation without making a request', async () => {
    await openProfile();
    flushStatus();
    button('.disconnect').click();
    button('.disconnect').dispatchEvent(new MouseEvent('click', { bubbles: true }));
    harness.detectChanges();
    await vi.waitFor(() => expect(document.querySelectorAll('[role="dialog"]')).toHaveLength(1));
    expect(document.querySelector('[role="dialog"]')?.getAttribute('aria-labelledby')).toBe(
      'disconnect-calendar-title',
    );
    http.expectNone(CONNECTION_URL);
    document.querySelector<HTMLButtonElement>('.cancel-disconnect')!.click();
    await vi.waitFor(() => expect(document.querySelector('[role="dialog"]')).toBeNull());
    http.expectNone(CONNECTION_URL);
    expect(card().querySelector('.email')?.textContent).toBe(CONNECTED.email);
  });

  it('disconnects only after confirmation and preserves the GetTogether session', async () => {
    await openProfile();
    flushStatus();
    await confirmDisconnect();

    const request = http.expectOne({ method: 'DELETE', url: CONNECTION_URL });
    expect(request.request.headers.get('Authorization')).toBe(`Bearer ${token}`);
    expect(button('.disconnect').disabled).toBe(true);
    expect(card().querySelector('.email')?.textContent).toBe(CONNECTED.email);
    request.flush(null, { status: 204, statusText: 'No Content' });
    harness.detectChanges();

    expect(card().querySelector('.email')).toBeNull();
    expect(card().querySelector('.status')?.textContent?.trim()).toBe('Not connected');
    expect(button('.connect').disabled).toBe(false);
    expect(TestBed.inject(AuthService).isLoggedIn()).toBe(true);
  });

  it('preserves the displayed email and offers another attempt if disconnect fails', async () => {
    await openProfile();
    flushStatus();
    await confirmDisconnect();
    http.expectOne(CONNECTION_URL).flush({}, SERVER_ERROR);
    harness.detectChanges();

    expect(card().querySelector('.email')?.textContent).toBe(CONNECTED.email);
    expect(card().querySelector('[role="alert"]')?.textContent).toContain('Could not disconnect');
    expect(button('.disconnect').disabled).toBe(false);
  });
});
