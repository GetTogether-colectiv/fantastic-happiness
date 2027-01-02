import { EventStatus } from './review.model';
export type EventCategory =
  'MUSIC' | 'SPORTS' | 'ART' | 'FOOD' | 'TECH' | 'NIGHTLIFE' | 'OUTDOORS' | 'EDUCATION' | 'OTHER';

export interface EventSummary {
  id: number;
  title: string;
  category: EventCategory;
  startsAt: string;
  endsAt: string;
  city: string;
  locationName: string;
  latitude: number | null;
  longitude: number | null;
  imageUrl: string | null;
  capacity: number | null;
  goingCount: number;
  /** Sent with the event lists only, and null when the organizer no longer exists. The details have `organizerId`. */
  organizerName?: string | null;
  forYou?: boolean;
  similarUsersGoing?: number;
}

export interface EventDetails extends EventSummary {
  description: string | null;
  ticketUrl: string | null;
  organizerId: number;
  createdAt: string;
  status?: EventStatus;
  rejectionReason?: string | null;
}

/** A past event the current user went to, as returned by GET /me/attended-events. */
export interface AttendedEvent {
  id: number;
  title: string;
  category: EventCategory;
  startsAt: string;
  latitude: number | null;
  longitude: number | null;
}

export interface Page<T> {
  content: T[];
  page: number;
  totalPages: number;
  last: boolean;
}

/** Events hidden because the user is busy, and whether the calendar could not be checked. */
export interface AvailabilityInfo {
  hiddenCount: number;
  calendarUnavailable: boolean;
}

export type EventPage = Page<EventSummary> & AvailabilityInfo;

export interface SwipeFeed extends AvailabilityInfo {
  content: EventSummary[];
}

export interface MapArea {
  minLatitude: number;
  maxLatitude: number;
  minLongitude: number;
  maxLongitude: number;
}

export interface Coordinates {
  latitude: number;
  longitude: number;
}

export interface EventRequest {
  title: string;
  description: string | null;
  category: EventCategory;
  startsAt: string;
  endsAt: string;
  locationName: string;
  city: string;
  capacity: number | null;
  latitude: number | null;
  longitude: number | null;
  ticketUrl: string | null;
}

export const CATEGORY_LABELS: Record<EventCategory, string> = {
  MUSIC: 'Music',
  SPORTS: 'Sports',
  ART: 'Art',
  FOOD: 'Food',
  TECH: 'Tech',
  NIGHTLIFE: 'Nightlife',
  OUTDOORS: 'Outdoors',
  EDUCATION: 'Education',
  OTHER: 'Other',
};

export const EVENT_CATEGORIES = Object.keys(CATEGORY_LABELS) as EventCategory[];

export const CATEGORY_ICONS: Record<EventCategory, string> = {
  MUSIC: 'music_note',
  SPORTS: 'sports_soccer',
  ART: 'palette',
  FOOD: 'restaurant',
  TECH: 'computer',
  NIGHTLIFE: 'nightlife',
  OUTDOORS: 'park',
  EDUCATION: 'school',
  OTHER: 'category',
};
