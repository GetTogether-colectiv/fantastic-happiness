import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { Subscription, catchError, distinctUntilChanged, map, of, switchMap } from 'rxjs';
import {
  DEFAULT_EVENT_QUERY,
  EventQuery,
  filterChips,
  forMode,
  parseEventQuery,
  sameEventQuery,
} from '../../core/event-query';
import { EventSummary } from '../../core/models/event.model';
import { ParticipationStatus } from '../../core/models/participation.model';
import { FriendsService } from '../../core/services/friends.service';
import { LocationService } from '../../core/services/location.service';
import { ParticipationService } from '../../core/services/participation.service';
import { EmptyStateComponent } from '../../shared/components/empty-state/empty-state.component';
import { ErrorStateComponent } from '../../shared/components/error-state/error-state.component';
import { EventFiltersPanelComponent } from '../../shared/components/event-filters-panel/event-filters-panel.component';
import { SkeletonCardComponent } from '../../shared/components/skeleton-card/skeleton-card.component';
import { EventImagePipe } from '../../shared/pipes/event-image.pipe';
import { SwipeCardComponent } from './swipe-card/swipe-card.component';

const REFILL_THRESHOLD = 3;
const FRIENDS_EVENTS_SIZE = 50;

function isTypingTarget(target: EventTarget | null): boolean {
  return (
    target instanceof HTMLElement &&
    (target.isContentEditable || target.closest('input, textarea, select') !== null)
  );
}

@Component({
  selector: 'app-swipe-page',
  imports: [
    EmptyStateComponent,
    ErrorStateComponent,
    EventFiltersPanelComponent,
    SkeletonCardComponent,
    SwipeCardComponent,
    EventImagePipe,
  ],
  templateUrl: './swipe-page.component.html',
  styleUrl: './swipe-page.component.scss',
  host: {
    '(document:keydown.arrowright)': 'decideWithKeyboard($event, "GOING")',
    '(document:keydown.arrowleft)': 'decideWithKeyboard($event, "NOT_INTERESTED")',
  },
})
export class SwipePageComponent {
  private readonly participation = inject(ParticipationService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly location = inject(LocationService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly friendsService = inject(FriendsService);
  private readonly decidedIds = new Set<number>();
  protected readonly friendsGoingCounts = toSignal(
    this.friendsService.getFriendsEvents(FRIENDS_EVENTS_SIZE).pipe(
      map(
        (items) =>
          new Map(items.map((item): [number, number] => [item.event.id, item.friends.length])),
      ),
      catchError(() => of(new Map<number, number>())),
    ),
    { initialValue: new Map<number, number>() },
  );
  protected readonly events = signal<EventSummary[]>([]);
  protected readonly currentEvents = computed(() => this.events().slice(0, 1));
  protected readonly loading = signal(false);
  protected readonly feedError = signal(false);
  protected readonly message = signal('');
  protected readonly busy = signal(false);
  protected readonly decision = signal<ParticipationStatus | null>(null);
  private readonly query = signal<EventQuery>(DEFAULT_EVENT_QUERY);
  protected readonly emptyTitle = computed(() =>
    filterChips(this.query(), 'swipe').length
      ? 'No events match your filters — try changing them or browse Discover'
      : "You're all caught up — check back later or browse Discover",
  );
  private feedRequest?: Subscription;
  private requestSucceeded = false;
  private animationFinished = false;

  constructor() {
    // A new filter or sorting replaces the stack. Opening or closing the panel changes the URL, not the query.
    this.route.queryParamMap
      .pipe(
        map((params) => forMode(parseEventQuery(params), 'swipe')),
        distinctUntilChanged(sameEventQuery),
        takeUntilDestroyed(),
      )
      .subscribe((query) => {
        this.query.set(query);
        this.feedRequest?.unsubscribe();
        this.events.set([]);
        this.loading.set(false);
        this.loadFeed();
      });
  }

  protected loadFeed(): void {
    if (this.loading() || this.busy()) {
      return;
    }
    this.loading.set(true);
    this.feedError.set(false);
    this.feedRequest = this.location
      .eventParams(this.query())
      .pipe(
        switchMap((params) => this.participation.getFeed(undefined, params)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: (incoming) => {
          this.events.update((events) => {
            const ids = new Set([...events.map((event) => event.id), ...this.decidedIds]);
            const additions = incoming.filter((event) => {
              if (ids.has(event.id)) {
                return false;
              }
              ids.add(event.id);
              return true;
            });
            return [...events, ...additions];
          });
          this.loading.set(false);
          // Refill only after another decision or an explicit retry, avoiding duplicate-only loops.
        },
        error: () => {
          this.loading.set(false);
          this.feedError.set(true);
        },
      });
  }

  protected decide(status: ParticipationStatus): void {
    const event = this.events()[0];
    if (!event || this.busy()) {
      return;
    }
    this.message.set('');
    this.requestSucceeded = false;
    this.animationFinished = false;
    this.busy.set(true);
    this.decision.set(status);
    this.participation
      .setStatus(event.id, status)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.requestSucceeded = true;
          this.advance();
        },
        error: (error: unknown) => {
          this.message.set(
            error instanceof HttpErrorResponse && error.status === 409
              ? 'This event is full'
              : "Couldn't save your choice. Please try again.",
          );
          this.decision.set(null);
          this.busy.set(false);
        },
      });
  }

  protected decideWithKeyboard(event: Event, status: ParticipationStatus): void {
    if (!this.events().length || isTypingTarget(event.target)) {
      return;
    }
    event.preventDefault();
    this.decide(status);
  }

  protected exited(): void {
    if (this.busy()) {
      this.animationFinished = true;
      this.advance();
    }
  }

  protected openEvent(eventId: number): void {
    if (!this.busy()) {
      void this.router.navigate(['/events', eventId]);
    }
  }

  protected goToDiscover(): void {
    void this.router.navigate(['/discover']);
  }

  private advance(): void {
    if (!this.requestSucceeded || !this.animationFinished) {
      return;
    }
    const decided = this.events()[0];
    if (decided) {
      this.decidedIds.add(decided.id);
    }
    this.events.update((events) => events.slice(1));
    this.decision.set(null);
    this.busy.set(false);
    if (this.events().length < REFILL_THRESHOLD) {
      this.loadFeed();
    }
  }
}
