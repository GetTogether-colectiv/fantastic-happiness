import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, forkJoin, map, shareReplay } from 'rxjs';
import { ParticipationService } from '../../core/services/participation.service';
import { CountyCollection, RegionAssignment, RegionLocator } from './region-locator';

const COUNTIES_URL = 'assets/geo/ro-counties.geojson';

export interface Coverage {
  counties: CountyCollection;
  assignment: RegionAssignment;
}

/** Loads the county shapes and the user's attended events, and assigns each event to its county. */
@Injectable({ providedIn: 'root' })
export class CoverageService {
  private readonly http = inject(HttpClient);
  private readonly participationService = inject(ParticipationService);

  // The shapes never change while the app runs, so they are downloaded once and shared.
  private readonly counties$ = this.http.get<CountyCollection>(COUNTIES_URL).pipe(
    map((counties) => ({ counties, locator: new RegionLocator(counties) })),
    shareReplay({ bufferSize: 1, refCount: false }),
  );

  loadCoverage(): Observable<Coverage> {
    return forkJoin({
      shapes: this.counties$,
      events: this.participationService.getAttendedEvents(),
    }).pipe(
      map(({ shapes, events }) => ({
        counties: shapes.counties,
        assignment: shapes.locator.assign(events),
      })),
    );
  }
}
