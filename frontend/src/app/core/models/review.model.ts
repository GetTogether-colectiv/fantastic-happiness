import { EventCategory } from './event.model';

export type EventStatus = 'PENDING' | 'PUBLISHED' | 'REJECTED';

/** An event the current user created, as returned by GET /me/organized-events. */
export interface OrganizedEvent {
  id: number;
  title: string;
  startsAt: string;
  city: string;
  imageUrl: string | null;
  status: EventStatus;
  rejectionReason: string | null;
}

/** An event waiting for an admin, as returned by GET /admin/events/review. */
export interface ReviewItem {
  id: number;
  revision: number;
  title: string;
  description: string | null;
  category: EventCategory;
  startsAt: string;
  endsAt: string;
  city: string;
  locationName: string;
  imageUrl: string | null;
  ticketUrl: string | null;
  organizerName: string | null;
  reason: string | null;
  flaggedAt: string;
}

export const EVENT_STATUS_LABELS: Record<EventStatus, string> = {
  PENDING: 'Under review',
  PUBLISHED: 'Published',
  REJECTED: 'Rejected',
};
