import { AppNotification } from '../models/notification.model';

export interface NotificationAction {
  label: string;
  commands: (string | number)[];
  queryParams?: Record<string, string>;
}

export function notificationText(notification: AppNotification): string {
  const { payload } = notification;
  switch (notification.type) {
    case 'NEW_EVENT':
      return `New ${capitalize(text(payload['category']))} event: ${text(payload['eventTitle'])}`;
    case 'RATE_EVENT':
      return `How was ${text(payload['eventTitle'])}? Rate it`;
    case 'FRIEND_REQUEST':
      return `${text(payload['requesterName'])} wants to be your friend`;
  }
}

export function notificationIcon(notification: AppNotification): string {
  switch (notification.type) {
    case 'NEW_EVENT':
      return 'event';
    case 'RATE_EVENT':
      return 'rate_review';
    case 'FRIEND_REQUEST':
      return 'person_add';
  }
}

export function notificationAction(notification: AppNotification): NotificationAction {
  const eventId = Number(notification.payload['eventId']);
  switch (notification.type) {
    case 'NEW_EVENT':
      return { label: 'View', commands: ['/events', eventId] };
    case 'RATE_EVENT':
      return { label: 'Write a post', commands: ['/events', eventId], queryParams: { write: '1' } };
    case 'FRIEND_REQUEST':
      return { label: 'See request', commands: ['/friends'] };
  }
}

function text(value: unknown): string {
  return typeof value === 'string' ? value : '';
}

function capitalize(value: string): string {
  const lower = value.toLowerCase();
  return lower.charAt(0).toUpperCase() + lower.slice(1);
}
