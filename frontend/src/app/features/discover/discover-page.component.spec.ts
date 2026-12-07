import { Location } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { NEVER, of, throwError } from 'rxjs';
import { EventSummary, Page } from '../../core/models/event.model';
import { FriendsEvent } from '../../core/models/friend.model';
import { EventsService } from '../../core/services/events.service';
import { FriendsService } from '../../core/services/friends.service';
import { DiscoverPageComponent } from './discover-page.component';
import { SEARCH_DEBOUNCE_MS } from './event-search-bar/event-search-bar.component';

const EMPTY_PAGE: Page<never> = { content: [], page: 0, totalPages: 0, last: true };

const EVENT: EventSummary = {
  id: 7,
  title: 'Evening concert',
  category: 'MUSIC',
  startsAt: '2999-01-01T18:00:00Z',
  endsAt: '2999-01-01T20:00:00Z',
  city: 'Cluj-Napoca',
  locationName: 'Central Park',
  latitude: null,
  longitude: null,
  imageUrl: null,
  capacity: null,
  goingCount: 5,
};

describe('DiscoverPageComponent search', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: 'discover', component: DiscoverPageComponent }]),
        provideHttpClient(),
        provideHttpClientTesting(),
        // The friends row has its own tests; here it stays empty so only event requests are open.
        { provide: FriendsService, useValue: { getFriendsEvents: () => of([]) } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  async function open(url: string): Promise<HTMLElement> {
    harness = await RouterTestingHarness.create();
    await harness.navigateByUrl(url, DiscoverPageComponent);
    TestBed.tick();
    return harness.routeNativeElement as HTMLElement;
  }

  function respond(page: Page<EventSummary> = EMPTY_PAGE): void {
    http.expectOne((req) => req.url === '/api/events').flush(page);
    harness.detectChanges();
  }

  function url(): string {
    return TestBed.inject(Location).path();
  }

  it('asks for the search from the URL together with the filters', async () => {
    await open('/discover?q=jazz&category=MUSIC');

    const pending = http.expectOne((req) => req.url === '/api/events');
    const { request } = pending;
    expect(request.params.get('q')).toBe('jazz');
    expect(request.params.get('category')).toBe('MUSIC');
    pending.flush(EMPTY_PAGE);
  });

  it('shows the search in the search bar after a refresh', async () => {
    const page = await open('/discover?q=jazz');
    respond();

    expect(page.querySelector<HTMLInputElement>('input')?.value).toBe('jazz');
  });

  it('tells the user nothing matches the search, and clears only the search', async () => {
    const page = await open('/discover?q=jazz%20brunch&category=MUSIC');
    respond();

    expect(page.querySelector('app-empty-state h2')?.textContent).toBe(
      'No events match "jazz brunch"',
    );
    const clear = page.querySelector<HTMLButtonElement>('app-empty-state button');
    expect(clear?.textContent?.trim()).toBe('Clear search');

    clear?.click();
    await harness.fixture.whenStable();
    TestBed.tick();

    expect(url()).toBe('/discover?category=MUSIC');
    const pending = http.expectOne((req) => req.url === '/api/events');
    const { request } = pending;
    expect(request.params.has('q')).toBe(false);
    expect(request.params.get('category')).toBe('MUSIC');
    pending.flush(EMPTY_PAGE);
  });

  it('keeps the filters message when nothing is searched', async () => {
    const page = await open('/discover?category=MUSIC');
    respond();

    expect(page.querySelector('app-empty-state h2')?.textContent).toBe(
      'No events match your filters',
    );
  });

  it('ignores a search of one character', async () => {
    const page = await open('/discover?q=j');

    const pending = http.expectOne((req) => req.url === '/api/events');
    const { request } = pending;
    expect(request.params.has('q')).toBe(false);
    pending.flush(EMPTY_PAGE);
    harness.detectChanges();
    expect(page.querySelector('app-empty-state h2')?.textContent).toBe(
      'No events match your filters',
    );
  });

  it('asks for the events that suit the user when no sort is chosen', async () => {
    const page = await open('/discover');

    const pending = http.expectOne((req) => req.url === '/api/events');
    expect(pending.request.params.has('sort')).toBe(false);
    pending.flush(EMPTY_PAGE);
    harness.detectChanges();
    const [forYou, soonest] = Array.from(
      page.querySelectorAll<HTMLButtonElement>('.options button[aria-pressed]'),
    );
    expect(forYou.getAttribute('aria-pressed')).toBe('true');
    expect(soonest.getAttribute('aria-pressed')).toBe('false');
  });

  it('asks for the soonest events when the URL says so', async () => {
    const page = await open('/discover?sort=soonest');

    const pending = http.expectOne((req) => req.url === '/api/events');
    expect(pending.request.params.get('sort')).toBe('soonest');
    pending.flush(EMPTY_PAGE);
    harness.detectChanges();
    const [forYou, soonest] = Array.from(
      page.querySelectorAll<HTMLButtonElement>('.options button[aria-pressed]'),
    );
    expect(forYou.getAttribute('aria-pressed')).toBe('false');
    expect(soonest.getAttribute('aria-pressed')).toBe('true');
  });

  it('puts Soonest in the URL and loads again from the first page', async () => {
    const page = await open('/discover?category=MUSIC');
    respond();

    page.querySelectorAll<HTMLButtonElement>('.options button[aria-pressed]')[1].click();
    await harness.fixture.whenStable();
    TestBed.tick();

    expect(url()).toBe('/discover?category=MUSIC&sort=soonest');
    const pending = http.expectOne((req) => req.url === '/api/events');
    expect(pending.request.params.get('sort')).toBe('soonest');
    expect(pending.request.params.get('category')).toBe('MUSIC');
    expect(pending.request.params.get('page')).toBe('0');
    pending.flush(EMPTY_PAGE);
  });

  it('takes Soonest out of the URL when For you is chosen again', async () => {
    const page = await open('/discover?sort=soonest&category=MUSIC');
    respond();

    page.querySelectorAll<HTMLButtonElement>('.options button[aria-pressed]')[0].click();
    await harness.fixture.whenStable();
    TestBed.tick();

    expect(url()).toBe('/discover?category=MUSIC');
    const pending = http.expectOne((req) => req.url === '/api/events');
    expect(pending.request.params.has('sort')).toBe(false);
    pending.flush(EMPTY_PAGE);
  });

  it('keeps the sort when the filters are cleared', async () => {
    const page = await open('/discover?sort=soonest&category=MUSIC');
    respond();

    page.querySelector<HTMLButtonElement>('app-empty-state button')?.click();
    await harness.fixture.whenStable();
    TestBed.tick();

    expect(url()).toBe('/discover?sort=soonest');
    const pending = http.expectOne((req) => req.url === '/api/events');
    expect(pending.request.params.get('sort')).toBe('soonest');
    expect(pending.request.params.has('category')).toBe(false);
    pending.flush(EMPTY_PAGE);
  });

  it('tags the events that suit the user', async () => {
    class IntersectionObserverStub {
      observe = vi.fn();
      disconnect = vi.fn();
    }
    vi.stubGlobal('IntersectionObserver', IntersectionObserverStub);
    const page = await open('/discover');
    respond({
      content: [EVENT, { ...EVENT, id: 8, forYou: true }],
      page: 0,
      totalPages: 1,
      last: true,
    });

    expect(page.querySelectorAll('app-event-card')).toHaveLength(2);
    expect(page.querySelectorAll('app-for-you-tag')).toHaveLength(1);
  });

  it('puts what the user types in the URL without resetting the filters', async () => {
    const page = await open('/discover?category=MUSIC&from=2999-01-01');
    respond();

    vi.useFakeTimers();
    const input = page.querySelector<HTMLInputElement>('input') as HTMLInputElement;
    input.value = 'jazz';
    input.dispatchEvent(new Event('input'));
    vi.advanceTimersByTime(SEARCH_DEBOUNCE_MS);
    vi.useRealTimers();
    await harness.fixture.whenStable();
    TestBed.tick();

    expect(url()).toBe('/discover?category=MUSIC&from=2999-01-01&q=jazz');
    const pending = http.expectOne((req) => req.url === '/api/events');
    const { request } = pending;
    expect(request.params.get('q')).toBe('jazz');
    expect(request.params.get('category')).toBe('MUSIC');
    expect(request.params.has('from')).toBe(true);
    expect(request.params.get('page')).toBe('0');
    pending.flush(EMPTY_PAGE);
  });
});

const FRIENDS_EVENT: FriendsEvent = {
  event: {
    id: 7,
    title: 'Evening concert',
    category: 'MUSIC',
    startsAt: '2999-01-01T18:00:00Z',
    endsAt: '2999-01-01T20:00:00Z',
    city: 'Cluj-Napoca',
    locationName: 'Central Park',
    latitude: null,
    longitude: null,
    imageUrl: null,
    capacity: null,
    goingCount: 5,
  },
  friends: [{ id: 2, displayName: 'Ana Pop', avatarUrl: null, city: null }],
};

describe('DiscoverPageComponent', () => {
  let fixture: ComponentFixture<DiscoverPageComponent>;
  let friendsEvents: ReturnType<typeof vi.fn>;

  function render(): HTMLElement {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: EventsService, useValue: { getEvents: vi.fn(() => NEVER) } },
        { provide: FriendsService, useValue: { getFriendsEvents: friendsEvents } },
      ],
    });
    fixture = TestBed.createComponent(DiscoverPageComponent);
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  it('shows the friends row above the filters', () => {
    friendsEvents = vi.fn(() => of([FRIENDS_EVENT]));
    const page = render();
    expect(friendsEvents).toHaveBeenCalledExactlyOnceWith(10);
    expect(page.querySelector('app-friends-events-row + .filters')).not.toBeNull();
    expect(page.querySelectorAll('app-friends-events-row a.card')).toHaveLength(1);
  });

  it('leaves out the friends row when no friend is going to anything', () => {
    friendsEvents = vi.fn(() => of([]));
    const page = render();
    expect(page.querySelector('app-friends-events-row section')).toBeNull();
    expect(page.querySelector('.filters')).not.toBeNull();
  });

  it('keeps the rest of the page when the friends row cannot load', () => {
    friendsEvents = vi.fn(() => throwError(() => new Error('failed')));
    const page = render();
    expect(page.querySelector('app-friends-events-row section')).toBeNull();
    expect(page.querySelector('.filters')).not.toBeNull();
  });
});
