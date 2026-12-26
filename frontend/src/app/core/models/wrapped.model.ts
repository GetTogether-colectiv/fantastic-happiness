import { EventCategory } from './event.model';

export type WrappedPageKind = 'MAIN_TYPE' | 'NUMBERS' | 'MEMORIES';

export interface WrappedEventRef {
  id: number;
  title: string;
  imageUrl: string | null;
}

export interface WrappedPage {
  kind: WrappedPageKind;
  title: string;
  body: string;
  events: WrappedEventRef[];
}

/** Text written by the AI: always render it as plain text. */
export interface Wrapped {
  year: number;
  eventsAttended: number;
  hoursSpent: number;
  favoriteCategory: EventCategory;
  provider: string;
  headline: string;
  personality: string;
  pages: WrappedPage[];
}

/** What the server says about the user's wrapped. */
export interface WrappedStatus {
  status: 'NONE' | 'GENERATING' | 'READY' | 'FAILED';
  wrapped: Wrapped | null;
  message: string | null;
}
