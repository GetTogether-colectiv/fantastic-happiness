import { PlannedStop } from '../../core/models/planner.model';

const MS_PER_MINUTE = 60_000;
const MINUTES_PER_HOUR = 60;

export function walkLabel(stop: PlannedStop): string | null {
  if (stop.walkMinutesFromPrevious === null || stop.distanceFromPreviousKm === null) {
    return null;
  }
  return `${stop.walkMinutesFromPrevious} min walk · ${stop.distanceFromPreviousKm.toFixed(1)} km`;
}

/** Time left between arriving from the previous stop and the start of this one, or 0 when there is none. */
export function freeMinutesBefore(previous: PlannedStop, stop: PlannedStop): number {
  const gap = Date.parse(stop.event.startsAt) - Date.parse(previous.event.endsAt);
  return Math.max(0, Math.floor(gap / MS_PER_MINUTE) - (stop.walkMinutesFromPrevious ?? 0));
}

export function formatDuration(minutes: number): string {
  const hours = Math.floor(minutes / MINUTES_PER_HOUR);
  const rest = minutes % MINUTES_PER_HOUR;
  if (!hours) {
    return `${rest} min`;
  }
  return rest ? `${hours} h ${rest} min` : `${hours} h`;
}

/** The local date as yyyy-MM-dd, for date inputs and the planner request. */
export function toDateInputValue(date: Date): string {
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${date.getFullYear()}-${month}-${day}`;
}
