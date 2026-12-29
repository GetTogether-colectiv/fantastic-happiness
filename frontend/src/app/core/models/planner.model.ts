import { EventSummary } from './event.model';

/** One event of a day plan. The walk and distance are null for the first stop or without coordinates. */
export interface PlannedStop {
  event: EventSummary;
  alreadyGoing: boolean;
  walkMinutesFromPrevious: number | null;
  distanceFromPreviousKm: number | null;
}

export interface DayPlan {
  stops: PlannedStop[];
}

export interface DayPlanRequest {
  city: string;
  /** yyyy-MM-dd */
  date: string;
  /** HH:mm */
  from: string;
  /** HH:mm */
  to: string;
  exclude: number[];
}
