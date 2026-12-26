import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { DEFAULT_EVENT_QUERY } from '../../../core/event-query';
import { EventSummary } from '../../../core/models/event.model';
import { FriendsEvent } from '../../../core/models/friend.model';
import { User } from '../../../core/models/user.model';
import { LocationService } from '../../../core/services/location.service';
import { FriendsEventsRowComponent } from './friends-events-row.component';

const FRIENDS_EVENTS_URL = '/api/me/friends-events?size=10&when=UPCOMING';

function event(id: number, title: string, imageUrl: string | null = null): EventSummary {
  return {
    id,
    title,
    category: 'MUSIC',
    startsAt: '2999-01-01T18:00:00Z',
    endsAt: '2999-01-01T20:00:00Z',
    city: 'Cluj-Napoca',
    locationName: 'Central Park',
    latitude: null,
    longitude: null,
    imageUrl,
    capacity: null,
    goingCount: 5,
  };
}

function friends(count: number): User[] {
  return Array.from({ length: count }, (_, index) => ({
    id: index + 1,
    displayName: `Friend ${index + 1}`,
    avatarUrl: null,
    city: null,
  }));
}

const ITEMS: FriendsEvent[] = [
  { event: event(7, 'Evening concert', '/concert.jpg'), friends: friends(6) },
  { event: event(8, 'Morning run'), friends: friends(1) },
];

describe('FriendsEventsRowComponent', () => {
  let fixture: ComponentFixture<FriendsEventsRowComponent>;
  let http: HttpTestingController;
  let row: HTMLElement;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(FriendsEventsRowComponent);
    row = fixture.nativeElement;
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  function search(q: string) {
    fixture.componentRef.setInput('filter', { ...DEFAULT_EVENT_QUERY, q });
    fixture.detectChanges();
    return http.expectOne(`${FRIENDS_EVENTS_URL}&q=${q}`);
  }

  it('clears stale cards immediately and cancels superseded requests', () => {
    http.expectOne(FRIENDS_EVENTS_URL).flush(ITEMS);
    fixture.detectChanges();
    expect(row.querySelectorAll('a.card')).toHaveLength(2);
    const pending = search('concert');
    expect(row.querySelector('section')).toBeNull();
    search('run').flush([ITEMS[1]]);
    expect(pending.cancelled).toBe(true);
    fixture.detectChanges();
    expect(row.querySelector('h3')?.textContent).toBe('Morning run');
  });

  it('recovers after empty results and an HTTP failure', () => {
    http.expectOne(FRIENDS_EVENTS_URL).flush([]);
    fixture.detectChanges();
    expect(row.querySelector('section')).toBeNull();
    search('run').flush([ITEMS[1]]);
    fixture.detectChanges();
    expect(row.querySelector('h3')?.textContent).toBe('Morning run');
    search('jazz').flush(null, { status: 500, statusText: 'Server Error' });
    fixture.detectChanges();
    expect(row.querySelector('section')).toBeNull();
    search('concert').flush([ITEMS[0]]);
    fixture.detectChanges();
    expect(row.querySelector('h3')?.textContent).toBe('Evening concert');
  });

  it('ignores a late location resolution after clearing the radius', async () => {
    const location = TestBed.inject(LocationService);
    let resolve!: (value: { latitude: number; longitude: number }) => void;
    vi.spyOn(location, 'locate').mockReturnValue(new Promise((done) => (resolve = done)));
    http.expectOne(FRIENDS_EVENTS_URL).flush(ITEMS);
    fixture.detectChanges();
    fixture.componentRef.setInput('filter', { ...DEFAULT_EVENT_QUERY, radiusKm: 5 });
    fixture.detectChanges();
    expect(row.querySelector('section')).toBeNull();
    search('run').flush([ITEMS[1]]);
    resolve({ latitude: 46, longitude: 23 });
    await fixture.whenStable();
    expect(row.querySelector('h3')?.textContent).toBe('Morning run');
  });

  it('ignores inactive radius changes when location is denied', () => {
    http.expectOne(FRIENDS_EVENTS_URL).flush(ITEMS);
    TestBed.inject(LocationService).state.set('denied');
    fixture.componentRef.setInput('filter', { ...DEFAULT_EVENT_QUERY, radiusKm: 5 });
    fixture.detectChanges();
    expect(row.querySelectorAll('a.card')).toHaveLength(2);
  });

  it('shows a heading and one card per event with a link to its details', () => {
    http.expectOne(FRIENDS_EVENTS_URL).flush(ITEMS);
    fixture.detectChanges();
    expect(row.querySelector('h2')?.textContent).toBe('Friends are going');
    expect(row.querySelector('section')?.getAttribute('aria-labelledby')).toBe(
      row.querySelector('h2')?.id,
    );
    const cards = Array.from(row.querySelectorAll('a.card'));
    expect(cards.map((card) => card.getAttribute('href'))).toEqual(['/events/7', '/events/8']);
    expect(cards.map((card) => card.querySelector('h3')?.textContent)).toEqual([
      'Evening concert',
      'Morning run',
    ]);
    expect(cards[0].querySelector('img')?.getAttribute('src')).toBe('/concert.jpg');
  });

  it('shows the city of each event under its date', () => {
    http.expectOne(FRIENDS_EVENTS_URL).flush(ITEMS);
    fixture.detectChanges();
    const cities = Array.from(row.querySelectorAll('a.card .city')).map((city) =>
      city.textContent?.replace('location_on', '').trim(),
    );
    expect(cities).toEqual(['Cluj-Napoca', 'Cluj-Napoca']);
    expect(row.querySelector('.city + p')?.textContent).toBe('6 friends going');
  });

  it('puts the friends avatars in the corner of the image and says how many are going', () => {
    http.expectOne(FRIENDS_EVENTS_URL).flush(ITEMS);
    fixture.detectChanges();
    const cards = Array.from(row.querySelectorAll('a.card'));
    expect(cards[0].querySelectorAll('.image app-avatar-stack app-avatar')).toHaveLength(4);
    expect(cards[0].querySelector('.image app-avatar-stack .more')?.textContent).toBe('+2');
    expect(cards[0].querySelector('.body p:last-child')?.textContent).toBe('6 friends going');
    expect(cards[1].querySelector('.body p:last-child')?.textContent).toBe('1 friend going');
  });

  it('loads the events again, with the joined ones, when they are no longer hidden', () => {
    http.expectOne(FRIENDS_EVENTS_URL).flush([ITEMS[0]]);

    fixture.componentRef.setInput('filter', { ...DEFAULT_EVENT_QUERY, hideJoined: false });
    fixture.detectChanges();
    http.expectOne(`${FRIENDS_EVENTS_URL}&hideJoined=false`).flush(ITEMS);
    fixture.detectChanges();

    expect(row.querySelectorAll('a.card')).toHaveLength(2);
  });

  it('shows nothing while loading', () => {
    expect(row.querySelector('section')).toBeNull();
    http.expectOne(FRIENDS_EVENTS_URL);
  });

  it('is hidden when no friend is going to anything', () => {
    http.expectOne(FRIENDS_EVENTS_URL).flush([]);
    fixture.detectChanges();
    expect(row.querySelector('section')).toBeNull();
    expect(row.textContent?.trim()).toBe('');
  });

  it('is hidden when the events cannot be loaded', () => {
    http.expectOne(FRIENDS_EVENTS_URL).flush(null, { status: 500, statusText: 'Server Error' });
    fixture.detectChanges();
    expect(row.querySelector('section')).toBeNull();
  });
});
