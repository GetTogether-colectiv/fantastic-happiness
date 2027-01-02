import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_BASE_URL } from '../api.config';
import { EventParams } from '../event-query';
import {
  EventDetails,
  EventPage,
  EventRequest,
  EventSummary,
  MapArea,
  Page,
} from '../models/event.model';

const DEFAULT_PAGE_SIZE = 10;
const MAP_AREA_LIMIT = 200;

/** Adds the filters to the parameters, a list as repeated values. */
export function withFilter(params: HttpParams, filter: EventParams): HttpParams {
  return params.appendAll(filter);
}

@Injectable({ providedIn: 'root' })
export class EventsService {
  private readonly http = inject(HttpClient);

  getEvents(filter: EventParams = {}, page = 0, size = DEFAULT_PAGE_SIZE): Observable<EventPage> {
    const params = withFilter(new HttpParams().set('page', page).set('size', size), filter);
    return this.http.get<EventPage>(`${API_BASE_URL}/events`, { params });
  }

  getEventsInArea(area: MapArea, filter: EventParams = {}): Observable<Page<EventSummary>> {
    const params = withFilter(
      new HttpParams()
        .set('minLatitude', area.minLatitude)
        .set('maxLatitude', area.maxLatitude)
        .set('minLongitude', area.minLongitude)
        .set('maxLongitude', area.maxLongitude)
        .set('size', MAP_AREA_LIMIT),
      filter,
    );
    return this.http.get<Page<EventSummary>>(`${API_BASE_URL}/events`, { params });
  }

  getCities(): Observable<string[]> {
    return this.http.get<string[]>(`${API_BASE_URL}/events/cities`);
  }

  /** Cities with events that have not started yet. */
  getUpcomingCities(): Observable<string[]> {
    const params = new HttpParams().set('upcoming', true);
    return this.http.get<string[]>(`${API_BASE_URL}/events/cities`, { params });
  }

  getEvent(id: number): Observable<EventDetails> {
    return this.http.get<EventDetails>(`${API_BASE_URL}/events/${id}`);
  }

  createEvent(request: EventRequest): Observable<EventDetails> {
    return this.http.post<EventDetails>(`${API_BASE_URL}/events`, request);
  }

  updateEvent(id: number, request: EventRequest): Observable<EventDetails> {
    return this.http.put<EventDetails>(`${API_BASE_URL}/events/${id}`, request);
  }

  uploadCover(id: number, file: File): Observable<EventDetails> {
    const formData = new FormData();
    formData.append('file', file);
    return this.http.put<EventDetails>(`${API_BASE_URL}/events/${id}/cover`, formData);
  }

  removeCover(id: number): Observable<EventDetails> {
    return this.http.delete<EventDetails>(`${API_BASE_URL}/events/${id}/cover`);
  }
}
