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
  imageUrl: null,
  latitude: 46.7712,
  longitude: 23.6236,
};

describe('EventsService', () => {
  let service: EventsService;
  let controller: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(EventsService);
    controller = TestBed.inject(HttpTestingController);
  });

  it('sends only the filters that are set', () => {
    service.getEvents({ category: 'MUSIC', city: undefined }, 2, 5).subscribe();

    const { request } = controller.expectOne((req) => req.url === '/api/events');
    expect(request.params.get('category')).toBe('MUSIC');
    expect(request.params.has('city')).toBe(false);
    expect(request.params.get('page')).toBe('2');
    expect(request.params.get('size')).toBe('5');
  });

  it('sends the search text with the other filters', () => {
    service.getEvents({ category: 'MUSIC', q: 'jazz brunch' }).subscribe();

    const { request } = controller.expectOne((req) => req.url === '/api/events');
    expect(request.params.get('q')).toBe('jazz brunch');
    expect(request.params.get('category')).toBe('MUSIC');
  });

  it('sends the sort when it is chosen', () => {
    service.getEvents({ sort: 'soonest' }).subscribe();

    const { request } = controller.expectOne((req) => req.url === '/api/events');
    expect(request.params.get('sort')).toBe('soonest');
  });

  it('leaves the sort out when it is not chosen', () => {
    service.getEvents({ category: 'MUSIC', sort: undefined }).subscribe();

    const { request } = controller.expectOne((req) => req.url === '/api/events');
    expect(request.params.has('sort')).toBe(false);
  });

  it('does not send an empty search', () => {
    service.getEvents({ q: undefined }).subscribe();

    const { request } = controller.expectOne((req) => req.url === '/api/events');
    expect(request.params.has('q')).toBe(false);
  });

  it('loads the events inside a map area, including edges at zero', () => {
    const area: MapArea = { minLatitude: 0, maxLatitude: 1, minLongitude: -1, maxLongitude: 0 };
    service.getEventsInArea(area, 'MUSIC').subscribe();

    const { request } = controller.expectOne((req) => req.url === '/api/events');
    expect(request.params.get('minLatitude')).toBe('0');
    expect(request.params.get('maxLatitude')).toBe('1');
    expect(request.params.get('minLongitude')).toBe('-1');
    expect(request.params.get('maxLongitude')).toBe('0');
    expect(request.params.get('category')).toBe('MUSIC');
    expect(request.params.get('size')).toBe('200');
    expect(request.params.get('sort')).toBe('soonest');
  });

  it('loads a map area without a category', () => {
    const area: MapArea = { minLatitude: 46, maxLatitude: 47, minLongitude: 23, maxLongitude: 24 };
    service.getEventsInArea(area).subscribe();

    const { request } = controller.expectOne((req) => req.url === '/api/events');
    expect(request.params.has('category')).toBe(false);
    expect(request.params.get('sort')).toBe('soonest');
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
