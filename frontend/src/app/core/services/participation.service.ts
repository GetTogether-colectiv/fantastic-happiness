import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_BASE_URL } from '../api.config';
import { EventParams } from '../event-query';
import { AttendedEvent, EventSummary, SwipeFeed } from '../models/event.model';
import { withFilter } from './events.service';
import { ParticipationResponse, ParticipationStatus } from '../models/participation.model';
import { MyEventsWhen } from '../models/participation.model'
export const FEED_SIZE = 10;

@Injectable({ providedIn: 'root' })
export class ParticipationService {
  private readonly http = inject(HttpClient);

  getFeed(size = FEED_SIZE, filter: EventParams = {}): Observable<SwipeFeed> {
    const params = withFilter(new HttpParams().set('size', size), filter);
    return this.http.get<SwipeFeed>(`${API_BASE_URL}/participation/feed`, { params });
  }

  getParticipation(eventId: number): Observable<ParticipationResponse> {
    return this.http.get<ParticipationResponse>(`${API_BASE_URL}/events/${eventId}/participation`);
  }


  getMyEvents(when: MyEventsWhen): Observable<EventSummary[]> {
    const params = new HttpParams().set('when', when);
    return this.http.get<EventSummary[]>(`${API_BASE_URL}/me/events`, { params });
  }


  /** Past events the current user went to, newest first. */
  getAttendedEvents(): Observable<AttendedEvent[]> {
    return this.http.get<AttendedEvent[]>(`${API_BASE_URL}/me/attended-events`);
  }

  removeParticipation(eventId: number): Observable<void> {
    return this.http.delete<void>(`${API_BASE_URL}/events/${eventId}/participation`);
  }

  setStatus(eventId: number, status: ParticipationStatus): Observable<ParticipationResponse> {
    return this.http.put<ParticipationResponse>(`${API_BASE_URL}/events/${eventId}/participation`, {
      status,
    });
  }
}
