import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { AbstractControl, NonNullableFormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { EMPTY, Subject, catchError, forkJoin, map, of, switchMap, tap } from 'rxjs';
import { EventSummary } from '../../core/models/event.model';
import { DayPlanRequest, PlannedStop } from '../../core/models/planner.model';
import { EventsService } from '../../core/services/events.service';
import { ParticipationService } from '../../core/services/participation.service';
import { PlannerService } from '../../core/services/planner.service';
import { EmptyStateComponent } from '../../shared/components/empty-state/empty-state.component';
import { ErrorStateComponent } from '../../shared/components/error-state/error-state.component';
import { ItineraryMapComponent } from './itinerary-map/itinerary-map.component';
import { ItineraryTimelineComponent } from './itinerary-timeline/itinerary-timeline.component';
import { PlannerStateService } from './planner-state.service';
import { toDateInputValue } from './itinerary.utils';

type PlanState = 'idle' | 'loading' | 'loaded' | 'empty' | 'error';
type JoinOutcome = 'joined' | 'full' | 'failed';

interface JoinAttempt {
  event: EventSummary;
  outcome: JoinOutcome;
}

export interface JoinSummary {
  joinedCount: number;
  fullTitles: string[];
  failedTitles: string[];
}

const PREFERRED_CITY = 'Cluj-Napoca';
const DEFAULT_FROM = '10:00';
const DEFAULT_TO = '23:00';
const HTTP_CONFLICT = 409;

function windowEndsAfterStart(group: AbstractControl): ValidationErrors | null {
  const { from, to } = group.value as { from: string; to: string };
  return from && to && to <= from ? { windowOrder: true } : null;
}

export function joinedMessage(count: number): string {
  return `Added ${count} ${count === 1 ? 'event' : 'events'} to My events`;
}

@Component({
  selector: 'app-planner-page',
  imports: [
    DatePipe,
    EmptyStateComponent,
    ErrorStateComponent,
    ItineraryMapComponent,
    ItineraryTimelineComponent,
    ReactiveFormsModule,
  ],
  templateUrl: './planner-page.component.html',
  styleUrl: './planner-page.component.scss',
})
export class PlannerPageComponent {
  private readonly plannerService = inject(PlannerService);
  private readonly participationService = inject(ParticipationService);
  private readonly plannerState = inject(PlannerStateService);
  private readonly planRequests = new Subject<DayPlanRequest>();

  protected readonly today = toDateInputValue(new Date());
  protected readonly form = inject(NonNullableFormBuilder).group(
    {
      city: ['', Validators.required],
      date: [this.today, Validators.required],
      from: [DEFAULT_FROM, Validators.required],
      to: [DEFAULT_TO, Validators.required],
    },
    { validators: windowEndsAfterStart },
  );

  protected readonly cities = toSignal(
    inject(EventsService)
      .getUpcomingCities()
      .pipe(
        tap((cities) => this.selectDefaultCity(cities)),
        catchError(() => of<string[]>([])),
      ),
    { initialValue: [] as string[] },
  );

  protected readonly state = signal<PlanState>('idle');
  protected readonly stops = signal<PlannedStop[]>([]);
  protected readonly plannedFor = signal<DayPlanRequest | null>(null);
  protected readonly joining = signal(false);
  protected readonly joinSummary = signal<JoinSummary | null>(null);
  protected readonly joinedMessage = joinedMessage;

  protected readonly suggestedIds = computed(() =>
    this.stops()
      .filter((stop) => !stop.alreadyGoing)
      .map((stop) => stop.event.id),
  );

  constructor() {
    this.restoreLastPlan();
    this.planRequests
      .pipe(
        switchMap((request) => this.load(request)),
        takeUntilDestroyed(),
      )
      .subscribe();
  }

  protected plan(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.planRequests.next(this.form.getRawValue());
  }

  protected retry(): void {
    const previous = this.plannedFor();
    if (previous) {
      this.planRequests.next(previous);
    }
  }

  protected joinAll(): void {
    const events = this.stops()
      .filter((stop) => !stop.alreadyGoing)
      .map((stop) => stop.event);
    if (!events.length || this.joining()) {
      return;
    }
    this.joining.set(true);
    this.joinSummary.set(null);
    forkJoin(events.map((event) => this.join(event))).subscribe((attempts) => {
      const joinedIds = new Set(
        attempts.filter((attempt) => attempt.outcome === 'joined').map((attempt) => attempt.event.id),
      );
      this.stops.update((stops) =>
        stops.map((stop) => (joinedIds.has(stop.event.id) ? { ...stop, alreadyGoing: true } : stop)),
      );
      this.saveCurrentPlan();
      this.joinSummary.set({
        joinedCount: joinedIds.size,
        fullTitles: titlesWith(attempts, 'full'),
        failedTitles: titlesWith(attempts, 'failed'),
      });
      this.joining.set(false);
    });
  }

  private join(event: EventSummary) {
    return this.participationService.setStatus(event.id, 'GOING').pipe(
      map((): JoinAttempt => ({ event, outcome: 'joined' })),
      catchError((error: unknown) =>
        of<JoinAttempt>({
          event,
          outcome:
            error instanceof HttpErrorResponse && error.status === HTTP_CONFLICT ? 'full' : 'failed',
        }),
      ),
    );
  }

  private load(request: DayPlanRequest) {
    this.state.set('loading');
    this.plannedFor.set(request);
    this.joinSummary.set(null);
    return this.plannerService.planDay(request).pipe(
      tap((plan) => {
        this.stops.set(plan.stops);
        this.state.set(plan.stops.length ? 'loaded' : 'empty');
        this.saveCurrentPlan();
      }),
      catchError(() => {
        this.plannerState.clear();
        this.stops.set([]);
        this.state.set('error');
        return EMPTY;
      }),
    );
  }

  private restoreLastPlan(): void {
    const saved = this.plannerState.lastPlan();
    if (!saved) {
      return;
    }
    this.form.setValue(saved.request);
    this.plannedFor.set(saved.request);
    this.stops.set(saved.stops);
    this.state.set(saved.stops.length ? 'loaded' : 'empty');
  }

  private saveCurrentPlan(): void {
    const request = this.plannedFor();
    if (request) {
      this.plannerState.save({ request, stops: this.stops() });
    }
  }

  private selectDefaultCity(cities: string[]): void {
    const city = this.form.controls.city;
    if (!city.value && cities.length) {
      city.setValue(cities.includes(PREFERRED_CITY) ? PREFERRED_CITY : cities[0]);
    }
  }
}

function titlesWith(attempts: JoinAttempt[], outcome: JoinOutcome): string[] {
  return attempts.filter((attempt) => attempt.outcome === outcome).map((attempt) => attempt.event.title);
}
