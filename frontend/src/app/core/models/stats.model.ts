import { EventCategory } from './event.model';

export type Weekday =
  'MONDAY' | 'TUESDAY' | 'WEDNESDAY' | 'THURSDAY' | 'FRIDAY' | 'SATURDAY' | 'SUNDAY';

/** One of the user's two titles. `type` is a stable id, e.g. NIGHT_OWL, used to pick the icon. */
export interface StatsTitle {
  type: string;
  name: string;
  reason: string;
}

export interface LockedStats {
  unlocked: false;
  eventsAttended: number;
}

/** Fields are null when the user has no data for them; their tiles are hidden. */
export interface UnlockedStats {
  unlocked: true;
  /** What kind of events the user loves, e.g. Melomaniac. */
  philus: StatsTitle;
  /** How the user goes out, e.g. Night Owl. */
  animus: StatsTitle;
  eventsAttended: number;
  hoursSpent: number;
  favoriteCategory: { category: EventCategory; events: number } | null;
  favoriteWeekday: Weekday | null;
  topLocation: { name: string; visits: number } | null;
  averageRating: number | null;
  buddy: { userId: number; name: string; avatarUrl: string | null; sharedEvents: number } | null;
  rightSwipePercent: number | null;
  categoryCounts: Partial<Record<EventCategory, number>>;
}

export type MyStats = LockedStats | UnlockedStats;
