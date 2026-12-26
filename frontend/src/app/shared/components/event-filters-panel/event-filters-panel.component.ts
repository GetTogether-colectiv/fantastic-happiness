import { Component, computed, effect, inject, input, linkedSignal, signal, untracked } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatIconModule } from '@angular/material/icon';
import { ActivatedRoute, Router } from '@angular/router';
import { catchError, of } from 'rxjs';
import {
  DEFAULT_SORT_DIRECTION,
  EVENT_TIMES,
  EventQuery,
  EventSort,
  EventTime,
  FiltersMode,
  RADIUS_OPTIONS_KM,
  SORT_OPTIONS,
  filterChips,
  forMode,
  parseEventQuery,
  resetFilters,
  toQueryParams,
  withoutChip,
} from '../../../core/event-query';
import { EventCategory } from '../../../core/models/event.model';
import { EventsService } from '../../../core/services/events.service';
import { LocationService } from '../../../core/services/location.service';
import { DateRangeComponent } from '../../../features/discover/date-range/date-range.component';
import { DateRange } from '../../../features/discover/date-range/date-range.utils';
import { CategoryFilterComponent } from '../category-filter/category-filter.component';

const PANEL_PARAM = 'filters';
const PANEL_OPEN = 'open';
const SWIPE_TIMES: EventTime[] = ['UPCOMING', 'HAPPENING_NOW'];

/**
 * The filters and sorting of the event lists. It reads and writes the URL, so Discover, Swipe and Map show
 * the same state and the pages only have to react to the query parameters.
 */
@Component({
  selector: 'app-event-filters-panel',
  imports: [CategoryFilterComponent, DateRangeComponent, MatIconModule],
  templateUrl: './event-filters-panel.component.html',
  styleUrl: './event-filters-panel.component.scss',
})
export class EventFiltersPanelComponent {
  readonly mode = input<FiltersMode>('discover');

  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly events = inject(EventsService);
  protected readonly location = inject(LocationService);

  private readonly params = toSignal(this.route.queryParamMap, { requireSync: true });
  protected readonly applied = computed(() => forMode(parseEventQuery(this.params()), this.mode()));
  protected readonly open = computed(() => this.params().get(PANEL_PARAM) === PANEL_OPEN);
  /** What the user is editing; it starts over from the applied query whenever the panel opens or the URL changes. */
  protected readonly draft = linkedSignal<[EventQuery, boolean], EventQuery>({
    source: () => [this.applied(), this.open()],
    computation: ([applied]) => applied,
  });

  private readonly loadedCities = signal<string[]>([]);
  private citiesRequested = false;
  protected readonly cities = computed(() => {
    const city = this.draft().city;
    const cities = this.loadedCities();
    return city && !cities.includes(city) ? [...cities, city].sort() : cities;
  });

  protected readonly times = computed(() =>
    this.mode() === 'swipe'
      ? EVENT_TIMES.filter((time) => SWIPE_TIMES.includes(time.value))
      : EVENT_TIMES,
  );
  protected readonly sortOptions = SORT_OPTIONS;
  protected readonly radii = RADIUS_OPTIONS_KM;
  protected readonly showHideJoined = computed(() => this.mode() !== 'swipe');
  protected readonly showSort = computed(() => this.mode() !== 'map');
  protected readonly locationRefused = computed(() => this.location.state() === 'denied');
  protected readonly chips = computed(() =>
    filterChips(this.applied(), this.mode(), this.locationRefused()),
  );

  constructor() {
    effect(() => {
      if (this.open() && !untracked(() => this.citiesRequested)) {
        this.citiesRequested = true;
        this.events
          .getCities()
          .pipe(catchError(() => of([] as string[])))
          .subscribe((cities) => this.loadedCities.set(cities));
      }
    });
  }

  protected toggle(): void {
    this.update({ [PANEL_PARAM]: this.open() ? null : PANEL_OPEN });
  }

  protected removeChip(chipId: string): void {
    this.update(this.urlParams(withoutChip(this.applied(), chipId)));
  }

  protected apply(): void {
    this.update({ ...this.urlParams(this.draft()), [PANEL_PARAM]: null });
  }

  protected reset(): void {
    this.draft.update(resetFilters);
  }

  protected setCategories(categories: EventCategory[]): void {
    this.draft.update((query) => ({ ...query, categories }));
  }

  protected setCity(city: string): void {
    this.draft.update((query) => ({ ...query, city: city || undefined }));
  }

  protected setWhen(when: EventTime): void {
    this.draft.update((query) => ({ ...query, when }));
  }

  protected setDates(range: DateRange): void {
    this.draft.update((query) => ({ ...query, from: range.from, to: range.to }));
  }

  protected setFreeSpots(hasFreeSpots: boolean): void {
    this.draft.update((query) => ({ ...query, hasFreeSpots }));
  }

  protected setHideJoined(hideJoined: boolean): void {
    this.draft.update((query) => ({ ...query, hideJoined }));
  }

  protected async setRadius(radiusKm: number | undefined): Promise<void> {
    if (radiusKm && !(await this.location.locate())) {
      return;
    }
    this.draft.update((query) => ({ ...query, radiusKm }));
  }

  protected async setSort(sort: EventSort): Promise<void> {
    if (sort === 'DISTANCE' && !(await this.location.locate())) {
      return;
    }
    this.draft.update((query) => ({ ...query, sort, direction: DEFAULT_SORT_DIRECTION[sort] }));
  }

  protected flipDirection(): void {
    this.draft.update((query) => ({
      ...query,
      direction: query.direction === 'ASC' ? 'DESC' : 'ASC',
    }));
  }

  private urlParams(query: EventQuery): Record<string, string | null> {
    const params = toQueryParams(query);
    return this.showSort() ? params : { ...params, sort: null, dir: null };
  }

  private update(queryParams: Record<string, string | null>): void {
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams,
      queryParamsHandling: 'merge',
    });
  }
}
