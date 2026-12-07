import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { NEVER, of, throwError } from 'rxjs';
import { FriendsEvent } from '../../core/models/friend.model';
import { EventsService } from '../../core/services/events.service';
import { FriendsService } from '../../core/services/friends.service';
import { DiscoverPageComponent } from './discover-page.component';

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
