import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { UnlockedStats } from '../../../core/models/stats.model';
import { StatsCardComponent } from './stats-card.component';

const STATS_URL = '/api/me/stats';

const UNLOCKED: UnlockedStats = {
  unlocked: true,
  title: { emoji: '🦉', name: 'Night Owl', reason: '7 of your 10 events started after 20:00' },
  eventsAttended: 10,
  hoursSpent: 31,
  favoriteCategory: { category: 'MUSIC', events: 6 },
  favoriteWeekday: 'FRIDAY',
  topLocation: { name: 'Form Space', visits: 4 },
  averageRating: 4.3,
  buddy: { userId: 2, name: 'Ana', avatarUrl: null, sharedEvents: 5 },
  rightSwipePercent: 35,
  categoryCounts: { MUSIC: 6, SPORTS: 4 },
};

describe('StatsCardComponent', () => {
  let fixture: ComponentFixture<StatsCardComponent>;
  let http: HttpTestingController;
  let card: HTMLElement;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(StatsCardComponent);
    card = fixture.nativeElement;
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  function respond(body: object): void {
    http.expectOne(STATS_URL).flush(body);
    fixture.detectChanges();
  }

  /** Each tile as "emoji value label", one space between its parts. */
  function tileTexts(): string[] {
    return Array.from(card.querySelectorAll('app-stat-tile'), (tile) =>
      Array.from(tile.children, (part) => part.textContent!.trim()).join(' '),
    );
  }

  it('shows a loading message until the stats arrive', () => {
    expect(card.querySelector('[role="status"]')?.textContent).toContain('Loading your stats');
    respond(UNLOCKED);
    expect(card.querySelector('[role="status"]')).toBeNull();
  });

  it('shows the title badge and one tile per stat', () => {
    respond(UNLOCKED);

    expect(card.querySelector('.badge-emoji')?.textContent).toBe('🦉');
    expect(card.querySelector('.badge-name')?.textContent).toBe('Night Owl');
    expect(card.querySelector('.badge-reason')?.textContent).toBe(
      '7 of your 10 events started after 20:00',
    );
    expect(tileTexts()).toEqual([
      '🎟️ 10 events attended',
      '⏱️ 31 h spent at events',
      '❤️ Music favorite category (6 events)',
      '📅 Friday your favorite day out',
      '📍 Form Space your most visited place (4 times)',
      '⭐ 4.3 average rating you give',
      '🤝 Ana your event buddy (5 events together)',
      '👉 35% right swipes',
    ]);
    expect(card.querySelectorAll('app-category-bars li')).toHaveLength(2);
  });

  it('hides the tiles of stats without data', () => {
    respond({
      ...UNLOCKED,
      favoriteCategory: null,
      favoriteWeekday: null,
      topLocation: null,
      averageRating: null,
      buddy: null,
      rightSwipePercent: null,
    });

    expect(tileTexts()).toEqual(['🎟️ 10 events attended', '⏱️ 31 h spent at events']);
  });

  it('uses the singular for one event or visit', () => {
    respond({
      ...UNLOCKED,
      favoriteCategory: { category: 'ART', events: 1 },
      topLocation: { name: 'Gallery', visits: 1 },
    });

    expect(tileTexts()).toContain('❤️ Art favorite category (1 event)');
    expect(tileTexts()).toContain('📍 Gallery your most visited place (1 time)');
  });

  it.each([
    [29, "You're picky!"],
    [30, null],
    [70, null],
    [71, "You're up for anything!"],
  ])('comments on %i%% right swipes', (percent, comment) => {
    respond({ ...UNLOCKED, rightSwipePercent: percent });

    const swipeTile = Array.from(card.querySelectorAll('app-stat-tile')).at(-1)!;
    expect(swipeTile.querySelector('.comment')?.textContent ?? null).toBe(comment);
  });

  it('shows the locked state with a link to Discover', () => {
    respond({ unlocked: false, eventsAttended: 2 });

    expect(card.querySelector('.locked')?.textContent).toContain(
      'Attend a few events to unlock your stats',
    );
    expect(card.querySelector('.discover-link')?.getAttribute('href')).toBe('/discover');
    expect(card.querySelector('.badge')).toBeNull();
    expect(card.querySelector('app-stat-tile')).toBeNull();
    expect(card.querySelector('app-category-bars')).toBeNull();
  });

  it('offers a retry when loading fails', () => {
    http.expectOne(STATS_URL).flush(null, { status: 500, statusText: 'Server Error' });
    fixture.detectChanges();
    expect(card.querySelector('[role="alert"]')?.textContent).toContain(
      'Could not load your stats',
    );

    card.querySelector<HTMLButtonElement>('.retry')!.click();
    fixture.detectChanges();
    respond(UNLOCKED);

    expect(card.querySelector('[role="alert"]')).toBeNull();
    expect(card.querySelector('.badge-name')?.textContent).toBe('Night Owl');
  });
});
