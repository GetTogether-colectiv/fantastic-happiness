import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { EVENT_STATUS_LABELS, OrganizedEvent } from '../../../core/models/review.model';
import { ReviewService } from '../../../core/services/review.service';
import { EmptyStateComponent } from '../../../shared/components/empty-state/empty-state.component';
import { ErrorStateComponent } from '../../../shared/components/error-state/error-state.component';

@Component({
  selector: 'app-created-events',
  imports: [DatePipe, EmptyStateComponent, ErrorStateComponent, RouterLink],
  templateUrl: './created-events.component.html',
  styleUrl: './created-events.component.scss',
})
export class CreatedEventsComponent {
  private readonly reviews = inject(ReviewService);
  private readonly router = inject(Router);

  protected readonly statusLabels = EVENT_STATUS_LABELS;
  protected readonly state = signal<'loading' | 'loaded' | 'error'>('loading');
  protected readonly events = signal<OrganizedEvent[]>([]);

  constructor() {
    this.load();
  }

  protected load(): void {
    this.state.set('loading');
    this.reviews.getOrganizedEvents().subscribe({
      next: (events) => {
        this.events.set(events);
        this.state.set('loaded');
      },
      error: () => this.state.set('error'),
    });
  }

  protected createEvent(): void {
    void this.router.navigate(['/events/new']);
  }
}
