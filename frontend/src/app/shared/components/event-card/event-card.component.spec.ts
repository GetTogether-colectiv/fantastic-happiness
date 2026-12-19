import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { EventSummary } from '../../../core/models/event.model';
import { DEFAULT_EVENT_IMAGE_URL } from '../../pipes/event-image.pipe';
import { EventCardComponent } from './event-card.component';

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
  goingCount: 0,
};

describe('EventCardComponent', () => {
  function imageSource(imageUrl: string | null): string | null | undefined {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(EventCardComponent);
    fixture.componentRef.setInput('event', { ...EVENT, imageUrl });
    fixture.detectChanges();
    return (fixture.nativeElement as HTMLElement).querySelector('img')?.getAttribute('src');
  }

  function organizerLine(organizerName: string | null | undefined): string | undefined {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(EventCardComponent);
    fixture.componentRef.setInput('event', { ...EVENT, organizerName });
    fixture.detectChanges();
    return (fixture.nativeElement as HTMLElement).querySelector('.organizer')?.textContent?.trim();
  }

  function tagCount(forYou: boolean | undefined): number {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(EventCardComponent);
    fixture.componentRef.setInput('event', { ...EVENT, forYou });
    fixture.detectChanges();
    return (fixture.nativeElement as HTMLElement).querySelectorAll('app-for-you-tag').length;
  }

  function similarUsersHint(similarUsersGoing: number | undefined): string | undefined {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(EventCardComponent);
    fixture.componentRef.setInput('event', { ...EVENT, similarUsersGoing });
    fixture.detectChanges();
    return (fixture.nativeElement as HTMLElement)
      .querySelector('.similar-users-hint')?.textContent?.trim();
  }

  it('tags the events picked for the user', () => {
    expect(tagCount(true)).toBe(1);
  });

  it('shows no tag when the event is not picked for the user', () => {
    expect(tagCount(false)).toBe(0);
  });

  it('shows no tag when the flag was not sent', () => {
    expect(tagCount(undefined)).toBe(0);
  });

  it('hints when at least two similar users are going', () => {
    expect(similarUsersHint(2)).toBe('Popular with people like you');
  });

  it.each([undefined, 0, 1])('shows no similar-user hint for %s', (count) => {
    expect(similarUsersHint(count)).toBeUndefined();
  });

  it('shows the city above the address', () => {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(EventCardComponent);
    fixture.componentRef.setInput('event', EVENT);
    fixture.detectChanges();
    const lines = Array.from(
      (fixture.nativeElement as HTMLElement).querySelectorAll('.city, .location'),
    );

    expect(lines.map((line) => line.className)).toEqual(['city', 'location']);
    expect(lines[0].textContent).toContain('Cluj-Napoca');
    expect(lines[1].textContent?.trim()).toBe('Central Park');
  });

  it('shows who organizes the event', () => {
    expect(organizerLine('Ana Pop')).toBe('by Ana Pop');
  });

  it('shows no organizer line when the organizer no longer exists', () => {
    expect(organizerLine(null)).toBeUndefined();
  });

  it('shows no organizer line when the name was not sent', () => {
    expect(organizerLine(undefined)).toBeUndefined();
  });

  it('shows the image of the event', () => {
    expect(imageSource('/concert.jpg')).toBe('/concert.jpg');
  });

  it('shows the default image when the event has none', () => {
    expect(imageSource(null)).toBe(DEFAULT_EVENT_IMAGE_URL);
  });
});
