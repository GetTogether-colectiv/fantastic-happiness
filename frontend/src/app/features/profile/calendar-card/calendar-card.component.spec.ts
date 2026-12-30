import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DEFAULT_OPTIONS, MatDialogConfig } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { routes } from '../../../app.routes';
import { authInterceptor } from '../../../core/interceptors/auth.interceptor';
import { AuthService } from '../../../core/services/auth.service';
import { CalendarConnectionStatus } from '../../../core/services/calendar.service';
import { AUTH_STORAGE_KEY, signIn } from '../../../core/testing/auth-fixtures';
import { STUB_COVERAGE } from '../../../core/testing/coverage-fixtures';
import { ProfilePageComponent } from '../profile-page.component';

const STATUS_URL = '/api/calendar/status';
const BUSY_URL = '/api/calendar/busy';
const CONNECT_URL = '/api/calendar/connect-url';
const CONNECTION_URL = '/api/calendar/connection';
const GOOGLE_URL = 'https://accounts.google.com/o/oauth2/v2/auth?state=dummy-state';
const CONNECTED = { connected: true, email: 'calendar@example.test' };
const DISCONNECTED = { connected: false, email: null };
const SERVER_ERROR = { status: 500, statusText: 'Internal Server Error' };
const BUSY_SLOTS = [
  { start: '2026-03-24T10:00:00Z', end: '2026-03-24T11:00:00Z' },
  { start: '2026-03-25T13:00:00Z', end: '2026-03-25T14:00:00Z' },
];

describe('Profile Google Calendar card', () => {
  const snackBar = { open: vi.fn() };
  let http: HttpTestingController;
  let harness: RouterTestingHarness;
  let token: string;

  beforeEach(() => {
    localStorage.removeItem(AUTH_STORAGE_KEY);
    snackBar.open.mockClear();
    TestBed.configureTestingModule({
      providers: [
        provideRouter(routes),
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        STUB_COVERAGE,
        { provide: MatSnackBar, useValue: snackBar },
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
    vi.useRealTimers();
  });

  async function openProfile(url = '/profile'): Promise<void> {
    const auth = signIn();
    token = auth.token;
    harness = await RouterTestingHarness.create();
    await harness.navigateByUrl(url, ProfilePageComponent);
    http.expectOne('/api/users/me').flush({ ...auth.user, preferredCategories: [] });
    http.expectOne('/api/friends').flush([]);
    harness.detectChanges();
    http.expectOne('/api/me/stats').flush({ unlocked: false, eventsAttended: 0 });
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

  function expectPreviewRequest() {
    const request = http.expectOne(
      (request) => request.method === 'GET' && request.url === BUSY_URL,
      'weekly busy slots',
    );
    expect(request.request.headers.get('Authorization')).toBe(`Bearer ${token}`);
    return request;
  }

  function flushPreview(slots = BUSY_SLOTS): void {
    expectPreviewRequest().flush(slots);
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
    expect(card().querySelector('.calendar-icon')?.getAttribute('src')).toBe(
      'images/google-calendar.svg',
    );
    expect(card().querySelector('.purpose')?.textContent).toBe(
      'Connect your calendar to hide events you can’t attend',
    );
    expect(card().querySelector('[role="status"]')?.textContent).toContain(
      'Checking calendar connection',
    );
    expect(card().querySelector('.connect, .disconnect')).toBeNull();
    http.expectNone((request) => request.url === BUSY_URL);
    expect(card().querySelector('.description')?.textContent).toMatch(
      /only checks when you're busy or free. Event titles, descriptions, and guest lists\s+stay private/,
    );

    flushStatus();
    flushPreview();
    expect(card().querySelector('.status')?.textContent?.trim()).toBe('Connected');
    expect(card().querySelector('.email')?.textContent).toBe(CONNECTED.email);
    expect(button('.disconnect').textContent?.trim()).toBe('Disconnect');
    expect(card().querySelector('.purpose')).toBeNull();
    expect(card().querySelector('#calendar-permission-hint')).toBeNull();
  });

  it('loads the browser-local week and displays the returned number of busy slots', async () => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date(2026, 2, 29, 12));
    await openProfile();
    flushStatus();
    expect(card().querySelector('.preview [role="status"]')?.textContent).toContain(
      'Checking this week’s availability',
    );

    const request = expectPreviewRequest();
    expect(request.request.params.get('from')).toBe(new Date(2026, 2, 23).toISOString());
    expect(request.request.params.get('to')).toBe(new Date(2026, 2, 30).toISOString());
    request.flush(BUSY_SLOTS);
    harness.detectChanges();
    expect(card().querySelector('.preview-count')?.textContent?.trim()).toBe(
      'Busy this week: 2 time slots',
    );
  });

  it('uses the singular label when the preview contains one busy slot', async () => {
    await openProfile();
    flushStatus();
    flushPreview(BUSY_SLOTS.slice(0, 1));
    expect(card().querySelector('.preview-count')?.textContent?.trim()).toBe(
      'Busy this week: 1 time slot',
    );
  });

  it('offers a preview retry on failure and shows zero slots only after an empty success', async () => {
    await openProfile();
    flushStatus();
    expectPreviewRequest().flush({}, SERVER_ERROR);
    harness.detectChanges();
    expect(card().querySelector('.preview [role="alert"]')?.textContent).toContain(
      'Could not load this week’s availability',
    );
    expect(card().querySelector('.preview-count')).toBeNull();
    expect(card().querySelector('.email')?.textContent).toBe(CONNECTED.email);

    button('.retry-preview').click();
    button('.retry-preview').dispatchEvent(new MouseEvent('click', { bubbles: true }));
    flushPreview([]);
    expect(card().querySelector('.preview-count')?.textContent?.trim()).toBe(
      'Busy this week: 0 time slots',
    );
    expect(card().querySelector('.retry-preview')).toBeNull();
    http.expectNone(STATUS_URL);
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
    http.expectNone((request) => request.url === BUSY_URL);
  });

  it('requests a credentialed connect URL once and opens Google in the same tab', async () => {
    await openProfile();
    flushStatus(DISCONNECTED);
    expect(button('.connect').getAttribute('aria-describedby')).toBe('calendar-permission-hint');
    expect(card().querySelector('#calendar-permission-hint')?.textContent?.trim()).toBe(
      "On Google's consent screen, select the calendar availability permission.",
    );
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

  it('shows a themed snackbar once after confirming OAuth success and preserves the other URL state', async () => {
    await openProfile('/profile?calendar=connected&view=details#preferences');
    expect(snackBar.open).not.toHaveBeenCalled();
    flushStatus();
    flushPreview();
    await harness.fixture.whenStable();
    harness.detectChanges();

    expect(snackBar.open).toHaveBeenCalledExactlyOnceWith('Google Calendar connected.', undefined, {
      duration: 3000,
      panelClass: 'app-snack-bar',
    });
    expect(card().querySelector('.feedback')).toBeNull();
    expect(card().querySelector('.email')?.textContent).toBe(CONNECTED.email);
    expect(TestBed.inject(Router).url).toBe('/profile?view=details#preferences');
    http.expectNone(STATUS_URL);
  });

  it('does not confirm a success redirect if the status lookup fails or reports disconnected', async () => {
    await openProfile('/profile?calendar=connected');
    http.expectOne(STATUS_URL).flush({}, SERVER_ERROR);
    harness.detectChanges();
    expect(snackBar.open).not.toHaveBeenCalled();

    button('.retry').click();
    flushStatus(DISCONNECTED);
    expect(snackBar.open).toHaveBeenCalledExactlyOnceWith(
      'Could not confirm a Google Calendar connection. Try connecting again.',
      undefined,
      { duration: 3000, panelClass: 'app-snack-bar' },
    );
    expect(button('.connect').disabled).toBe(false);
  });

  it('keeps an existing connection visible after a failed OAuth redirect', async () => {
    await openProfile('/profile?calendar=error');
    flushStatus();
    flushPreview();
    await harness.fixture.whenStable();
    harness.detectChanges();

    expect(snackBar.open).toHaveBeenCalledExactlyOnceWith(
      'The connection attempt did not finish. Your calendar is still connected.',
      undefined,
      { duration: 3000, panelClass: 'app-snack-bar' },
    );
    expect(card().querySelector('.email')?.textContent).toBe(CONNECTED.email);
    expect(TestBed.inject(Router).url).toBe('/profile');
  });

  it('lets the user try again after a failed OAuth redirect with no connection', async () => {
    await openProfile('/profile?calendar=error');
    flushStatus(DISCONNECTED);
    expect(snackBar.open).toHaveBeenCalledExactlyOnceWith(
      'Could not confirm a Google Calendar connection. Try connecting again.',
      undefined,
      { duration: 3000, panelClass: 'app-snack-bar' },
    );
    expect(button('.connect').disabled).toBe(false);
  });

  it('explains partial consent and cleans up only the Calendar callback parameter', async () => {
    await openProfile('/profile?calendar=missing_permissions&view=details#preferences');
    expect(snackBar.open).not.toHaveBeenCalled();
    flushStatus(DISCONNECTED);
    await harness.fixture.whenStable();

    expect(snackBar.open).toHaveBeenCalledExactlyOnceWith(
      'Google Calendar access was not granted. Reconnect and select the calendar availability permission.',
      undefined,
      { duration: 10000, panelClass: 'app-snack-bar' },
    );
    expect(TestBed.inject(Router).url).toBe('/profile?view=details#preferences');
    expect(button('.connect').disabled).toBe(false);
  });

  it('keeps the existing calendar and preview after partial replacement consent', async () => {
    await openProfile('/profile?calendar=missing_permissions');
    flushStatus();
    flushPreview();
    expect(card().querySelector('.email')?.textContent).toBe(CONNECTED.email);
    expect(card().querySelector('.preview-count')).not.toBeNull();
    expect(snackBar.open.mock.calls[0][0]).toContain('Your existing calendar is still connected.');
  });

  it('lets users cancel the disconnect confirmation without making a request', async () => {
    await openProfile();
    flushStatus();
    flushPreview();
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
    const preview = expectPreviewRequest();
    await confirmDisconnect();

    const request = http.expectOne({ method: 'DELETE', url: CONNECTION_URL });
    expect(request.request.headers.get('Authorization')).toBe(`Bearer ${token}`);
    expect(button('.disconnect').disabled).toBe(true);
    expect(card().querySelector('.email')?.textContent).toBe(CONNECTED.email);
    request.flush(null, { status: 204, statusText: 'No Content' });
    harness.detectChanges();

    expect(preview.cancelled).toBe(true);
    expect(card().querySelector('.preview')).toBeNull();
    expect(card().querySelector('.email')).toBeNull();
    expect(card().querySelector('.status')?.textContent?.trim()).toBe('Not connected');
    expect(button('.connect').disabled).toBe(false);
    expect(TestBed.inject(AuthService).isLoggedIn()).toBe(true);
  });

  it('preserves the displayed email and offers another attempt if disconnect fails', async () => {
    await openProfile();
    flushStatus();
    flushPreview();
    await confirmDisconnect();
    http.expectOne(CONNECTION_URL).flush({}, SERVER_ERROR);
    harness.detectChanges();

    expect(card().querySelector('.email')?.textContent).toBe(CONNECTED.email);
    expect(card().querySelector('.preview-count')?.textContent?.trim()).toBe(
      'Busy this week: 2 time slots',
    );
    expect(card().querySelector('[role="alert"]')?.textContent).toContain('Could not disconnect');
    expect(button('.disconnect').disabled).toBe(false);
  });
});
