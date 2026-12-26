import { Injectable, signal } from '@angular/core';
import { EventParams } from '../event-query';

/** Query parameter used both in the Discover URL and in the events and feed API requests. */
export const ONLY_AVAILABLE_PARAM = 'onlyAvailable';

const ONLY_AVAILABLE_KEY = 'gettogether.onlyAvailable';
const HINT_DISMISSED_KEY = 'gettogether.calendarHintDismissed';

function read(key: string): boolean {
  try {
    return localStorage.getItem(key) === 'true';
  } catch {
    return false;
  }
}

function write(key: string, value: boolean): void {
  try {
    localStorage.setItem(key, String(value));
  } catch {
    // Storage can be unavailable (private mode); the choice then lasts only for this visit.
  }
}

/** Adds the request parameter that hides busy events, only when it is on. */
export function withOnlyAvailable(params: EventParams, onlyAvailable: boolean): EventParams {
  return onlyAvailable ? { ...params, [ONLY_AVAILABLE_PARAM]: 'true' } : params;
}

/** Remembers between visits whether to hide busy events, and whether the connect-calendar hint was dismissed. */
@Injectable({ providedIn: 'root' })
export class AvailabilityPreferenceService {
  private readonly onlyAvailableState = signal(read(ONLY_AVAILABLE_KEY));
  private readonly hintDismissedState = signal(read(HINT_DISMISSED_KEY));

  readonly onlyAvailable = this.onlyAvailableState.asReadonly();
  readonly hintDismissed = this.hintDismissedState.asReadonly();

  setOnlyAvailable(value: boolean): void {
    this.onlyAvailableState.set(value);
    write(ONLY_AVAILABLE_KEY, value);
  }

  dismissHint(): void {
    this.hintDismissedState.set(true);
    write(HINT_DISMISSED_KEY, true);
  }
}
