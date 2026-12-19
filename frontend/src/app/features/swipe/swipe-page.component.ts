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
import {
  AvailabilityPreferenceService,
  withOnlyAvailable,
} from '../../core/services/availability-preference.service';
import { FriendsService } from '../../core/services/friends.service';
import { LocationService } from '../../core/services/location.service';
import { FEED_SIZE, ParticipationService } from '../../core/services/participation.service';
import { AvailabilityToggleComponent } from '../../shared/components/availability-toggle/availability-toggle.component';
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
    AvailabilityToggleComponent,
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
  private readonly preference = inject(AvailabilityPreferenceService);
  private readonly decidedIds = new Set<number>();
  private readonly joinedIds = signal<ReadonlySet<number>>(new Set());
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
  protected readonly currentJoined = computed(() => {
    const current = this.events()[0];
    return !!current && this.joinedIds().has(current.id);
  });
  protected readonly loading = signal(false);
  protected readonly feedError = signal(false);
  protected readonly message = signal('');
  protected readonly busy = signal(false);
  protected readonly decision = signal<ParticipationStatus | null>(null);
  private readonly query = signal<EventQuery>(DEFAULT_EVENT_QUERY);
  protected readonly onlyAvailable = this.preference.onlyAvailable;
  protected readonly hiddenCount = signal(0);
  protected readonly calendarUnavailable = signal(false);
  protected readonly emptyTitle = computed(() => {
    if (this.onlyAvailable() && this.hiddenCount() > 0) {
      return "The upcoming events overlap your busy time — turn off \"Only when I'm free\" to see them";
    }
    // Hiding joined events is the default, so it does not count as the user's own filter.
    return filterChips(this.query(), 'swipe').some((chip) => chip.id !== 'joined')
      ? 'No events match your filters — try changing them or browse Discover'
      : "You're all caught up — check back later or browse Discover";
  });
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
        this.restartFeed();
      });
  }

  protected setOnlyAvailable(onlyAvailable: boolean): void {
    if (this.busy()) {
      return;
    }
    this.preference.setOnlyAvailable(onlyAvailable);
    // Queued cards may overlap busy time, or hidden ones may now belong, so the stack starts over.
    this.message.set('');
    this.restartFeed();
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
        switchMap((params) =>
          this.participation.getFeed(this.feedSize(), withOnlyAvailable(params, this.onlyAvailable())),
        ),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: ({ content: incoming, hiddenCount, calendarUnavailable, joinedIds }) => {
          // Each refill starts again from the earliest undecided events, so the latest count is the right one.
          this.hiddenCount.set(hiddenCount);
          this.calendarUnavailable.set(calendarUnavailable);
          this.joinedIds.update((ids) => new Set([...ids, ...joinedIds]));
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
    const joined = this.currentJoined();
    // Nothing is saved for a joined event: swiping left there must not make the user leave it.
    this.requestSucceeded = joined;
    this.animationFinished = false;
    this.busy.set(true);
    this.decision.set(status);
    if (joined) {
      return;
    }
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

  /** When joined events are shown the API returns them every time, so it has to look past the decided ones. */
  private feedSize(): number {
    return this.query().hideJoined ? FEED_SIZE : FEED_SIZE + this.decidedIds.size;
  }

  private restartFeed(): void {
    this.feedRequest?.unsubscribe();
    this.decidedIds.clear();
    this.joinedIds.set(new Set());
    this.events.set([]);
    this.hiddenCount.set(0);
    this.calendarUnavailable.set(false);
    this.loading.set(false);
    this.loadFeed();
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
