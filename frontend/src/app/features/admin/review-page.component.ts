import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { CATEGORY_LABELS } from '../../core/models/event.model';
import { ReviewItem } from '../../core/models/review.model';
import { ReviewService } from '../../core/services/review.service';
import { EmptyStateComponent } from '../../shared/components/empty-state/empty-state.component';
import { ErrorStateComponent } from '../../shared/components/error-state/error-state.component';
import { EventImagePipe } from '../../shared/pipes/event-image.pipe';

@Component({
  selector: 'app-review-page',
  imports: [DatePipe, EmptyStateComponent, ErrorStateComponent, EventImagePipe],
  templateUrl: './review-page.component.html',
  styleUrl: './review-page.component.scss',
})
export class ReviewPageComponent {
  private readonly reviews = inject(ReviewService);

  protected readonly categoryLabels = CATEGORY_LABELS;
  protected readonly state = signal<'loading' | 'loaded' | 'error'>('loading');
  protected readonly items = signal<ReviewItem[]>([]);
  /** The event whose decision is being sent, so it can't be sent twice. */
  protected readonly deciding = signal<number | null>(null);
  protected readonly notice = signal('');

  constructor() {
    this.load();
  }

  protected load(): void {
    this.state.set('loading');
    this.reviews.getQueue().subscribe({
      next: (items) => {
        this.items.set(items);
        this.state.set('loaded');
      },
      error: () => this.state.set('error'),
    });
  }

  protected approve(item: ReviewItem): void {
    this.decide(item, this.reviews.approve(item));
  }

  protected reject(item: ReviewItem, reason: string): void {
    this.decide(item, this.reviews.reject(item, reason));
  }

  private decide(item: ReviewItem, request: ReturnType<ReviewService['approve']>): void {
    this.deciding.set(item.id);
    this.notice.set('');
    request.subscribe({
      next: () => {
        this.items.update((items) => items.filter((other) => other.id !== item.id));
        this.deciding.set(null);
      },
      error: (error: HttpErrorResponse) => {
        this.deciding.set(null);
        this.notice.set(error.error?.message ?? "We couldn't save your decision.");
        // A conflict means the list is out of date.
        if (error.status === 409) this.load();
      },
    });
  }
}
