import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_BASE_URL } from '../api.config';
import { DayPlan, DayPlanRequest } from '../models/planner.model';

@Injectable({ providedIn: 'root' })
export class PlannerService {
  private readonly http = inject(HttpClient);

  planDay(request: DayPlanRequest): Observable<DayPlan> {
    let params = new HttpParams()
      .set('city', request.city)
      .set('date', request.date)
      .set('from', request.from)
      .set('to', request.to);
    if (request.exclude.length) {
      params = params.set('exclude', request.exclude.join(','));
    }
    return this.http.get<DayPlan>(`${API_BASE_URL}/planner`, { params });
  }
}
