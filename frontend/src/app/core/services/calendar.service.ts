import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_BASE_URL } from '../api.config';

const CALENDAR_API_URL = `${API_BASE_URL}/calendar`;

export interface CalendarConnectionStatus {
  connected: boolean;
  email: string | null;
}

export interface CalendarBusySlot {
  start: string;
  end: string;
}

@Injectable({ providedIn: 'root' })
export class CalendarService {
  private readonly http = inject(HttpClient);

  getStatus(): Observable<CalendarConnectionStatus> {
    return this.http.get<CalendarConnectionStatus>(`${CALENDAR_API_URL}/status`);
  }

  getBusySlots(from: string, to: string): Observable<CalendarBusySlot[]> {
    return this.http.get<CalendarBusySlot[]>(`${CALENDAR_API_URL}/busy`, { params: { from, to } });
  }

  getConnectUrl(): Observable<{ url: string }> {
    return this.http.get<{ url: string }>(`${CALENDAR_API_URL}/connect-url`, {
      withCredentials: true,
    });
  }

  disconnect(): Observable<void> {
    return this.http.delete<void>(`${CALENDAR_API_URL}/connection`);
  }
}
