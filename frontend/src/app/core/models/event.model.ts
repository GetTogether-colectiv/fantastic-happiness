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
}

export interface EventDetails extends EventSummary {
  description: string | null;
  organizerId: number;
  createdAt: string;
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

export interface EventFilter {
  category?: EventCategory;
  city?: string;
  from?: string;
  to?: string;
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
  imageUrl: string | null;
  latitude: number | null;
  longitude: number | null;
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

/**
 * One color per category, shared by the category chips and the coverage map. All are dark enough for white text
 * and for colored text on a white background.
 */
export const CATEGORY_COLORS: Record<EventCategory, string> = {
  MUSIC: '#7b3fa0',
  SPORTS: '#b23a2f',
  ART: '#c2185b',
  FOOD: '#a85300',
  TECH: '#1f5fa8',
  NIGHTLIFE: '#3b3f8f',
  OUTDOORS: '#2e7d4f',
  EDUCATION: '#7a6000',
  OTHER: '#5a6b70',
};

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
