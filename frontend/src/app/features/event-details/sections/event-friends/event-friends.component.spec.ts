import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatBottomSheet } from '@angular/material/bottom-sheet';
import { EventDetails } from '../../../../core/models/event.model';
import { User } from '../../../../core/models/user.model';
import { EventFriendsComponent } from './event-friends.component';
import { FriendsGoingSheetComponent } from './friends-going-sheet.component';

const EVENT: EventDetails = {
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
  goingCount: 0,
  description: null,
  ticketUrl: null,
  organizerId: 3,
  createdAt: '2026-11-01T12:00:00Z',
};

const FRIENDS: User[] = [
  { id: 2, displayName: 'Ana Pop', avatarUrl: null, city: null },
  { id: 3, displayName: 'Mihai Ionescu', avatarUrl: '/mihai.jpg', city: 'Cluj-Napoca' },
  { id: 4, displayName: 'Radu Stan', avatarUrl: null, city: null },
];

describe('EventFriendsComponent', () => {
  let fixture: ComponentFixture<EventFriendsComponent>;
  let http: HttpTestingController;
  let section: HTMLElement;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(EventFriendsComponent);
    section = fixture.nativeElement;
    fixture.componentRef.setInput('event', EVENT);
  });

  afterEach(() => http.verify());

  function respondWith(eventId: number, friends: User[]): void {
    TestBed.tick();
    http.expectOne(`/api/events/${eventId}/friends-going`).flush(friends);
    fixture.detectChanges();
  }

  it('shows the friends going as avatars and a sentence', () => {
    respondWith(7, FRIENDS);
    expect(section.querySelectorAll('app-avatar-stack app-avatar')).toHaveLength(3);
    expect(section.querySelector('.text')?.textContent).toBe(
      'Ana, Mihai and 1 other friend are going',
    );
  });

  it('shows nothing when no friend is going', () => {
    respondWith(7, []);
    expect(section.querySelector('button')).toBeNull();
    expect(section.textContent?.trim()).toBe('');
  });

  it('shows nothing when the friends cannot be loaded', () => {
    TestBed.tick();
    http
      .expectOne('/api/events/7/friends-going')
      .flush(null, { status: 500, statusText: 'Server Error' });
    fixture.detectChanges();
    expect(section.querySelector('button')).toBeNull();
  });

  it('opens the full list of friends', () => {
    const open = vi
      .spyOn(TestBed.inject(MatBottomSheet), 'open')
      .mockReturnValue(undefined as never);
    respondWith(7, FRIENDS);
    section.querySelector('button')!.click();
    expect(open).toHaveBeenCalledWith(FriendsGoingSheetComponent, {
      data: { friends: FRIENDS },
      panelClass: 'friends-going-sheet',
    });
  });

  it('loads the friends again when the event changes', () => {
    respondWith(7, FRIENDS);
    fixture.componentRef.setInput('event', { ...EVENT, id: 8 });
    fixture.detectChanges();
    expect(section.querySelector('button')).toBeNull();
    respondWith(8, [FRIENDS[0]]);
    expect(section.querySelector('.text')?.textContent).toBe('Ana is going');
  });
});
