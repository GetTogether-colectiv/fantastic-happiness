import { Location } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { NEVER, of, throwError } from 'rxjs';
import { EventSummary, Page } from '../../core/models/event.model';
import { FriendsEvent } from '../../core/models/friend.model';
import { AvailabilityPreferenceService } from '../../core/services/availability-preference.service';
import { CalendarService } from '../../core/services/calendar.service';
import { EventsService } from '../../core/services/events.service';
import { FriendsService } from '../../core/services/friends.service';
import { LocationService } from '../../core/services/location.service';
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
        { provide: CalendarService, useValue: { getStatus: () => of({ connected: false, email: null }) } },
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
    await open('/discover?q=jazz&categories=MUSIC');

    const pending = http.expectOne((req) => req.url === '/api/events');
    const { request } = pending;
    expect(request.params.get('q')).toBe('jazz');
    expect(request.params.get('categories')).toBe('MUSIC');
    pending.flush(EMPTY_PAGE);
  });

  it('asks for joined events only when the URL says so', async () => {
    await open('/discover');
    const byDefault = http.expectOne((req) => req.url === '/api/events');
    expect(byDefault.request.params.has('hideJoined')).toBe(false);
    byDefault.flush(EMPTY_PAGE);

    await harness.navigateByUrl('/discover?joined=1');
    TestBed.tick();
    const withJoined = http.expectOne((req) => req.url === '/api/events');
    expect(withJoined.request.params.get('hideJoined')).toBe('false');
    withJoined.flush(EMPTY_PAGE);
  });

  it('shows the search in the search bar after a refresh', async () => {
    const page = await open('/discover?q=jazz');
    respond();

    expect(page.querySelector<HTMLInputElement>('input')?.value).toBe('jazz');
  });

  it('tells the user nothing matches the search, and clears only the search', async () => {
    const page = await open('/discover?q=jazz%20brunch&categories=MUSIC');
    respond();

    expect(page.querySelector('app-empty-state h2')?.textContent).toBe(
      'No events match "jazz brunch"',
    );
    const clear = page.querySelector<HTMLButtonElement>('app-empty-state button');
    expect(clear?.textContent?.trim()).toBe('Clear search');

    clear?.click();
    await harness.fixture.whenStable();
    TestBed.tick();

    expect(url()).toBe('/discover?categories=MUSIC');
    const pending = http.expectOne((req) => req.url === '/api/events');
    const { request } = pending;
    expect(request.params.has('q')).toBe(false);
    expect(request.params.get('categories')).toBe('MUSIC');
    pending.flush(EMPTY_PAGE);
  });

  it('keeps the filters message when nothing is searched', async () => {
    const page = await open('/discover?categories=MUSIC');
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
    await open('/discover');

    const pending = http.expectOne((req) => req.url === '/api/events');
    expect(pending.request.params.get('sort')).toBe('FOR_YOU');
    pending.flush(EMPTY_PAGE);
  });

  it('asks for the start order when the URL says so', async () => {
    await open('/discover?sort=STARTS_AT');

    const pending = http.expectOne((req) => req.url === '/api/events');
    expect(pending.request.params.has('sort')).toBe(false);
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
    const page = await open('/discover?categories=MUSIC&from=2999-01-01');
    respond();

    vi.useFakeTimers();
    const input = page.querySelector<HTMLInputElement>('input') as HTMLInputElement;
    input.value = 'jazz';
    input.dispatchEvent(new Event('input'));
    vi.advanceTimersByTime(SEARCH_DEBOUNCE_MS);
    vi.useRealTimers();
    await harness.fixture.whenStable();
    TestBed.tick();

    expect(url()).toBe('/discover?categories=MUSIC&from=2999-01-01&q=jazz');
    const pending = http.expectOne((req) => req.url === '/api/events');
    const { request } = pending;
    expect(request.params.get('q')).toBe('jazz');
    expect(request.params.get('categories')).toBe('MUSIC');
    expect(request.params.has('from')).toBe(true);
    expect(request.params.get('page')).toBe('0');
    pending.flush(EMPTY_PAGE);
  });
});

describe('Discover friends requests', () => {
  const endpoint = '/api/me/friends-events';
  let http: HttpTestingController;
  let harness: RouterTestingHarness;
  let getEvents: ReturnType<typeof vi.fn>;

  beforeEach(async () => {
    getEvents = vi.fn(() => of(EMPTY_PAGE));
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: 'discover', component: DiscoverPageComponent }]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: EventsService, useValue: { getEvents, getCities: () => of([]) } },
        { provide: CalendarService, useValue: { getStatus: () => of({ connected: true }) } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    harness = await RouterTestingHarness.create();
  });

  afterEach(() => {
    http.verify();
    vi.unstubAllGlobals();
  });

  async function navigate(query = '') {
    await harness.navigateByUrl('/discover' + query, DiscoverPageComponent);
    TestBed.tick();
    return harness.routeNativeElement as HTMLElement;
  }

  it('sends explicit upcoming and one request for a combined navigation', async () => {
    await navigate('?onlyAvailable=false');
    const initial = http.expectOne((req) => req.url === endpoint);
    expect(initial.request.urlWithParams).toBe(endpoint + '?size=10&when=UPCOMING');
    initial.flush([]);
    await navigate('?q=jazz&categories=MUSIC,ART&city=Cluj&when=ALL&from=2027-01-01&to=2027-01-02' +
      '&free=1&joined=1&onlyAvailable=true&sort=PUBLISHED&dir=ASC');
    const pending = http.expectOne((req) => req.url === endpoint);
    const params = pending.request.params;
    expect(Object.fromEntries(params.keys().map((key) => [key, params.getAll(key)]))).toEqual({
      size: ['10'], when: ['ALL'], q: ['jazz'], categories: ['MUSIC', 'ART'], city: ['Cluj'],
      from: [new Date(2027, 0, 1).toISOString()], to: [new Date(2027, 0, 2, 23, 59, 59, 999).toISOString()],
      hasFreeSpots: ['true'], hideJoined: ['false'], onlyAvailable: ['true'],
    });
    pending.flush([]);
  });

  it('updates search, clear, chip removal and availability independently', async () => {
    await navigate('?city=Cluj&onlyAvailable=false');
    http.expectOne((req) => req.url === endpoint).flush([]);
    await navigate('?city=Cluj&q=jazz&onlyAvailable=false');
    http.expectOne((req) => req.params.get('q') === 'jazz' && req.params.get('city') === 'Cluj').flush([]);
    const page = await navigate('?city=Cluj&onlyAvailable=false');
    http.expectOne((req) => !req.params.has('q') && req.params.get('city') === 'Cluj').flush([]);
    page.querySelector<HTMLButtonElement>('.chip')!.click();
    await harness.fixture.whenStable();
    TestBed.tick();
    http.expectOne(endpoint + '?size=10&when=UPCOMING').flush([]);
    await navigate('?onlyAvailable=true');
    http.expectOne((req) => req.params.get('onlyAvailable') === 'true').flush([]);
  });

  it('keeps search and remembered availability when resetting the applied filters', async () => {
    vi.spyOn(TestBed.inject(AvailabilityPreferenceService), 'onlyAvailable').mockReturnValue(true);
    const page = await navigate('?filters=open&city=Cluj&q=jazz&when=PAST');
    http.expectOne((req) => req.url === endpoint && req.params.get('city') === 'Cluj').flush([]);
    page.querySelector<HTMLButtonElement>('.reset')!.click();
    TestBed.tick();
    http.expectNone((req) => req.url === endpoint);
    page.querySelector<HTMLButtonElement>('.apply')!.click();
    await harness.fixture.whenStable();
    TestBed.tick();
    http.expectOne(endpoint + '?size=10&when=UPCOMING&q=jazz&onlyAvailable=true').flush([]);
  });

  it('ignores panel drafts, equivalent searches and sorting, including distance', async () => {
    const locate = vi.spyOn(TestBed.inject(LocationService), 'locate').mockResolvedValue(null);
    await navigate();
    http.expectOne((req) => req.url === endpoint).flush([]);
    const page = await navigate('?filters=open');
    page.querySelector<HTMLInputElement>('.switch input')!.click();
    TestBed.tick();
    await navigate('?q=x');
    await navigate('?sort=STARTS_AT&dir=DESC');
    await navigate('?sort=DISTANCE');
    expect(locate).toHaveBeenCalledTimes(1); // Only the main list needs distance sorting.
    http.expectNone((req) => req.url === endpoint);
  });

  it('resolves coordinates for radius and preserves explicit time selections', async () => {
    vi.spyOn(TestBed.inject(LocationService), 'locate').mockResolvedValue({ latitude: 46, longitude: 23 });
    for (const when of ['PAST', 'HAPPENING_NOW']) {
      await navigate('?radius=5&when=' + when);
      const pending = http.expectOne((req) => req.url === endpoint);
      expect(pending.request.params.get('when')).toBe(when);
      expect(pending.request.params.get('latitude')).toBe('46');
      expect(pending.request.params.get('longitude')).toBe('23');
      expect(pending.request.params.get('radiusKm')).toBe('5');
      pending.flush([]);
    }
  });

  it('loads the next main page without fetching the row again', async () => {
    getEvents.mockReturnValueOnce(of({ ...EMPTY_PAGE, last: false, content: [EVENT] }));
    let intersect!: () => void;
    vi.stubGlobal('IntersectionObserver', class {
      constructor(callback: (entries: Partial<IntersectionObserverEntry>[]) => void) {
        intersect = () => callback([{ isIntersecting: true }]);
      }
      observe = vi.fn();
      disconnect = vi.fn();
    });
    await navigate();
    http.expectOne((req) => req.url === endpoint).flush([]);
    intersect();
    TestBed.tick();
    expect(getEvents).toHaveBeenLastCalledWith(expect.anything(), 1);
    http.expectNone((req) => req.url === endpoint);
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
        { provide: CalendarService, useValue: { getStatus: () => of({ connected: false, email: null }) } },
      ],
    });
    fixture = TestBed.createComponent(DiscoverPageComponent);
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  it('shows the friends row below the filters', () => {
    friendsEvents = vi.fn(() => of([FRIENDS_EVENT]));
    const page = render();
    expect(friendsEvents).toHaveBeenCalledExactlyOnceWith(10, { when: 'UPCOMING' });
    expect(page.querySelector('.filters + app-friends-events-row')).not.toBeNull();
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
