import { Injectable, signal } from '@angular/core';
import { Observable, from, map, of } from 'rxjs';
import { EventParams, EventQuery, needsLocation, toEventParams } from '../event-query';
import { Coordinates } from '../models/event.model';

export type LocationState = 'unknown' | 'locating' | 'ready' | 'denied';

const LOCATION_TIMEOUT_MS = 10_000;
const LOCATION_MAX_AGE_MS = 5 * 60_000;

@Injectable({ providedIn: 'root' })
export class LocationService {
  readonly state = signal<LocationState>('unknown');
  readonly coordinates = signal<Coordinates | null>(null);

  private pending?: Promise<Coordinates | null>;

  locate(): Promise<Coordinates | null> {
    const known = this.coordinates();
    if (known) {
      return Promise.resolve(known);
    }
    if (this.state() === 'denied') {
      return Promise.resolve(null);
    }
    this.pending ??= this.ask();
    return this.pending;
  }

  /** The API parameters of a query, asking for the user's position first when the query needs it. */
  eventParams(query: EventQuery): Observable<EventParams> {
    return needsLocation(query)
      ? from(this.locate()).pipe(map((coordinates) => toEventParams(query, coordinates)))
      : of(toEventParams(query));
  }

  private ask(): Promise<Coordinates | null> {
    if (!('geolocation' in navigator)) {
      this.state.set('denied');
      return Promise.resolve(null);
    }
    this.state.set('locating');
    return new Promise((resolve) => {
      navigator.geolocation.getCurrentPosition(
        ({ coords }) => {
          const position = { latitude: coords.latitude, longitude: coords.longitude };
          this.coordinates.set(position);
          this.state.set('ready');
          this.pending = undefined;
          resolve(position);
        },
        () => {
          this.state.set('denied');
          this.pending = undefined;
          resolve(null);
        },
        { timeout: LOCATION_TIMEOUT_MS, maximumAge: LOCATION_MAX_AGE_MS },
      );
    });
  }
}
