import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_BASE_URL } from '../api.config';
import { OrganizedEvent, ReviewItem } from '../models/review.model';

const REVIEW_URL = `${API_BASE_URL}/admin/events`;

@Injectable({ providedIn: 'root' })
export class ReviewService {
  private readonly http = inject(HttpClient);

  getOrganizedEvents(): Observable<OrganizedEvent[]> {
    return this.http.get<OrganizedEvent[]>(`${API_BASE_URL}/me/organized-events`);
  }

  getQueue(): Observable<ReviewItem[]> {
    return this.http.get<ReviewItem[]>(`${REVIEW_URL}/review`);
  }

  approve(item: ReviewItem): Observable<void> {
    return this.http.post<void>(`${REVIEW_URL}/${item.id}/approve`, { revision: item.revision });
  }

  reject(item: ReviewItem, reason: string): Observable<void> {
    return this.http.post<void>(`${REVIEW_URL}/${item.id}/reject`, {
      revision: item.revision,
      reason,
    });
  }
}
