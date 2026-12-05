import { EventCategory } from './event.model';

export type Weekday =
  'MONDAY' | 'TUESDAY' | 'WEDNESDAY' | 'THURSDAY' | 'FRIDAY' | 'SATURDAY' | 'SUNDAY';

export interface StatsTitle {
  emoji: string;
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
  title: StatsTitle;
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
