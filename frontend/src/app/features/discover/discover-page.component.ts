import { Component, ElementRef, computed, effect, inject, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, ParamMap, Router, RouterLink } from '@angular/router';
import { EMPTY, Subject, catchError, combineLatest, distinctUntilChanged, map, merge, switchMap, tap } from 'rxjs';
import { EventQuery, activeSearch, parseEventQuery, resetFilters, sameEventQuery, toQueryParams } from '../../core/event-query';
import { EventPage, EventSummary } from '../../core/models/event.model';
import {
  AvailabilityPreferenceService,
  ONLY_AVAILABLE_PARAM,
  withOnlyAvailable,
} from '../../core/services/availability-preference.service';
import { EventsService } from '../../core/services/events.service';
import { LocationService } from '../../core/services/location.service';
import { AvailabilityToggleComponent } from '../../shared/components/availability-toggle/availability-toggle.component';
import { EmptyStateComponent } from '../../shared/components/empty-state/empty-state.component';
import { ErrorStateComponent } from '../../shared/components/error-state/error-state.component';
import { EventCardComponent } from '../../shared/components/event-card/event-card.component';
import { EventFiltersPanelComponent } from '../../shared/components/event-filters-panel/event-filters-panel.component';
import { SkeletonCardComponent } from '../../shared/components/skeleton-card/skeleton-card.component';
import { EventSearchBarComponent } from './event-search-bar/event-search-bar.component';
import { FriendsEventsRowComponent } from './friends-events-row/friends-events-row.component';

type DiscoverState = 'loading' | 'loaded' | 'empty' | 'error';

interface PageRequest {
  filter: EventQuery;
  onlyAvailable: boolean;
  page: number;
}

const SKELETON_CARD_COUNT = 3;
const PREFETCH_THRESHOLD = 0.6;

@Component({
  selector: 'app-discover-page',
  imports: [
    RouterLink,
    AvailabilityToggleComponent,
    EmptyStateComponent,
    ErrorStateComponent,
    EventCardComponent,
    EventFiltersPanelComponent,
    EventSearchBarComponent,
    FriendsEventsRowComponent,
    SkeletonCardComponent,
  ],
  templateUrl: './discover-page.component.html',
  styleUrl: './discover-page.component.scss',
})
export class DiscoverPageComponent {
  private readonly eventsService = inject(EventsService);
  private readonly location = inject(LocationService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly preference = inject(AvailabilityPreferenceService);
  private readonly pageRequests = new Subject<PageRequest>();
  private readonly sentinel = viewChild<ElementRef<HTMLElement>>('sentinel');

  protected readonly skeletons = Array.from({ length: SKELETON_CARD_COUNT });
  private readonly filter$ = this.route.queryParamMap.pipe(
    map(parseEventQuery),
    // Opening or closing the panel changes the URL too, but not what the list shows.
    distinctUntilChanged(sameEventQuery),
  );

  // Not part of EventQuery: it depends on the user's calendar, so the filters panel leaves it alone.
  private readonly onlyAvailable$ = this.route.queryParamMap.pipe(
    map((params) => this.parseOnlyAvailable(params)),
    distinctUntilChanged(),
  );

  protected readonly filter = toSignal(this.filter$, { requireSync: true });
  protected readonly onlyAvailable = toSignal(this.onlyAvailable$, { requireSync: true });
  protected readonly search = computed(() => activeSearch(this.filter()));
  protected readonly state = signal<DiscoverState>('loading');
  protected readonly events = signal<EventSummary[]>([]);
  protected readonly loadingMore = signal(false);
  protected readonly prefetchIndex = computed(() =>
    Math.floor(this.events().length * PREFETCH_THRESHOLD),
  );
  protected readonly lastPage = signal(true);
  protected readonly hiddenCount = signal(0);
  protected readonly calendarUnavailable = signal(false);
  private loadedPage = 0;

  constructor() {
    // A filter change cancels any request still in flight, so a late page never lands in the new list.
    merge(
      combineLatest([this.filter$, this.onlyAvailable$]).pipe(
        map(([filter, onlyAvailable]) => ({ filter, onlyAvailable, page: 0 })),
      ),
      this.pageRequests,
    )
      .pipe(
        switchMap((request) => this.load(request)),
        takeUntilDestroyed(),
      )
      .subscribe();

    // The sentinel sits on the card at PREFETCH_THRESHOLD of the loaded list and moves after every page.
    // Observing it again makes the callback fire if it is already on screen.
    effect((onCleanup) => {
      const sentinel = this.sentinel()?.nativeElement;
      if (!sentinel) {
        return;
      }
      const observer = new IntersectionObserver(([entry]) => {
        if (entry.isIntersecting) {
          this.loadMore();
        }
      });
      observer.observe(sentinel);
      onCleanup(() => observer.disconnect());
    });
  }

  protected setOnlyAvailable(onlyAvailable: boolean): void {
    this.preference.setOnlyAvailable(onlyAvailable);
    // Written as true or false: dropping the param could leave the URL unchanged and skip the reload.
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: { [ONLY_AVAILABLE_PARAM]: onlyAvailable },
      queryParamsHandling: 'merge',
    });
  }

  protected clearFilters(): void {
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: toQueryParams(resetFilters(this.filter())),
      queryParamsHandling: 'merge',
    });
  }

  protected clearSearch(): void {
    this.setSearch(undefined);
  }

  protected setSearch(q: string | undefined): void {
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: { q: q ?? null },
      queryParamsHandling: 'merge',
    });
  }

  protected retry(): void {
    this.pageRequests.next({ filter: this.filter(), onlyAvailable: this.onlyAvailable(), page: 0 });
  }

  private loadMore(): void {
    if (this.state() === 'loaded' && !this.loadingMore() && !this.lastPage()) {
      this.pageRequests.next({
        filter: this.filter(),
        onlyAvailable: this.onlyAvailable(),
        page: this.loadedPage + 1,
      });
    }
  }

  private load(request: PageRequest) {
    const { filter, onlyAvailable, page } = request;
    if (page === 0) {
      this.state.set('loading');
      this.events.set([]);
      this.hiddenCount.set(0);
      this.calendarUnavailable.set(false);
      this.loadingMore.set(false);
    } else {
      this.loadingMore.set(true);
    }
    return this.location.eventParams(filter).pipe(
      switchMap((params) => this.eventsService.getEvents(withOnlyAvailable(params, onlyAvailable), page)),
      tap((result) => this.showPage(request, result)),
      catchError(() => {
        this.state.set('error');
        this.loadingMore.set(false);
        return EMPTY;
      }),
    );
  }

  /** The URL value wins; without one, the choice remembered from earlier visits applies. */
  private parseOnlyAvailable(params: ParamMap): boolean {
    const value = params.get(ONLY_AVAILABLE_PARAM);
    return value === null ? this.preference.onlyAvailable() : value === 'true';
  }

  private showPage(request: PageRequest, result: EventPage): void {
    this.events.update((events) => [...events, ...result.content]);
    this.hiddenCount.update((count) => count + (result.hiddenCount ?? 0));
    this.calendarUnavailable.update((unavailable) => unavailable || !!result.calendarUnavailable);
    this.loadedPage = result.page;
    this.lastPage.set(result.last);
    // Hiding busy events can empty a whole page; fetch the next one so the list never stalls.
    if (!result.content.length && !result.last) {
      this.pageRequests.next({ ...request, page: result.page + 1 });
      return;
    }
    this.loadingMore.set(false);
    this.state.set(this.events().length ? 'loaded' : 'empty');
  }
}
