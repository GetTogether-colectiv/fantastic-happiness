import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { EventRequest, MapArea } from '../models/event.model';
import { EventsService } from './events.service';

const REQUEST: EventRequest = {
  title: 'Board game night',
  description: null,
  category: 'OTHER',
  startsAt: '2999-01-01T18:00:00.000Z',
  endsAt: '2999-01-01T21:00:00.000Z',
  locationName: 'Game Cafe',
  city: 'Cluj-Napoca',
  capacity: null,
  latitude: 46.7712,
  longitude: 23.6236,
  ticketUrl: null,
};

describe('EventsService', () => {
  let service: EventsService;
  let controller: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(EventsService);
    controller = TestBed.inject(HttpTestingController);
  });

  it('sends the page and every filter, a list as repeated values', () => {
    service.getEvents({ categories: ['MUSIC', 'TECH'], city: 'Cluj-Napoca', sort: 'PUBLISHED' }, 2, 5).subscribe();

    const { request } = controller.expectOne((req) => req.url === '/api/events');
    expect(request.params.getAll('categories')).toEqual(['MUSIC', 'TECH']);
    expect(request.params.get('city')).toBe('Cluj-Napoca');
    expect(request.params.get('sort')).toBe('PUBLISHED');
    expect(request.params.get('page')).toBe('2');
    expect(request.params.get('size')).toBe('5');
  });

  it('sends nothing extra without filters', () => {
    service.getEvents().subscribe();

    const { request } = controller.expectOne((req) => req.url === '/api/events');
    expect(request.params.keys().sort()).toEqual(['page', 'size']);
  });

  it('loads the events inside a map area, including edges at zero, with the filters', () => {
    const area: MapArea = { minLatitude: 0, maxLatitude: 1, minLongitude: -1, maxLongitude: 0 };
    service.getEventsInArea(area, { categories: ['MUSIC'], hasFreeSpots: 'true' }).subscribe();

    const { request } = controller.expectOne((req) => req.url === '/api/events');
    expect(request.params.get('minLatitude')).toBe('0');
    expect(request.params.get('maxLatitude')).toBe('1');
    expect(request.params.get('minLongitude')).toBe('-1');
    expect(request.params.get('maxLongitude')).toBe('0');
    expect(request.params.getAll('categories')).toEqual(['MUSIC']);
    expect(request.params.get('hasFreeSpots')).toBe('true');
    expect(request.params.get('size')).toBe('200');
  });

  it('loads a map area without filters', () => {
    const area: MapArea = { minLatitude: 46, maxLatitude: 47, minLongitude: 23, maxLongitude: 24 };
    service.getEventsInArea(area).subscribe();

    const { request } = controller.expectOne((req) => req.url === '/api/events');
    expect(request.params.has('categories')).toBe(false);
  });

  it('loads the cities that have events', () => {
    let cities: string[] = [];
    service.getCities().subscribe((result) => (cities = result));

    controller.expectOne('/api/events/cities').flush(['Cluj-Napoca', 'Turda']);
    expect(cities).toEqual(['Cluj-Napoca', 'Turda']);
  });

  it('loads a single event', () => {
    service.getEvent(7).subscribe();

    controller.expectOne('/api/events/7');
  });

  it('creates an event', () => {
    service.createEvent(REQUEST).subscribe();

    const { request } = controller.expectOne('/api/events');
    expect(request.method).toBe('POST');
    expect(request.body).toEqual(REQUEST);
  });

  it('updates an event', () => {
    service.updateEvent(7, REQUEST).subscribe();

    const { request } = controller.expectOne('/api/events/7');
    expect(request.method).toBe('PUT');
    expect(request.body).toEqual(REQUEST);
  });
});
