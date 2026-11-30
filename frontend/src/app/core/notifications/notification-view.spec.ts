import { AppNotification } from '../models/notification.model';
import { notificationAction, notificationText } from './notification-view';

function notification(type: AppNotification['type'], payload: Record<string, unknown>): AppNotification {
  return { id: 1, type, payload, createdAt: '2026-11-30T10:00:00Z', readAt: null };
}

describe('notification view', () => {
  const newEvent = notification('NEW_EVENT', {
    eventId: 5,
    eventTitle: 'Jazz Night at Form Space',
    category: 'MUSIC',
  });
  const rateEvent = notification('RATE_EVENT', { eventId: 9, eventTitle: 'Cluj Tech Meetup' });
  const friendRequest = notification('FRIEND_REQUEST', { requestId: 3, requesterName: 'Ana Pop' });

  it('words each notification type', () => {
    expect(notificationText(newEvent)).toBe('New Music event: Jazz Night at Form Space');
    expect(notificationText(rateEvent)).toBe('How was Cluj Tech Meetup? Rate it');
    expect(notificationText(friendRequest)).toBe('Ana Pop wants to be your friend');
  });

  it('sends each action button to the right page', () => {
    expect(notificationAction(newEvent)).toEqual({ label: 'View', commands: ['/events', 5] });
    expect(notificationAction(rateEvent)).toEqual({
      label: 'Write a post',
      commands: ['/events', 9],
      queryParams: { write: '1' },
    });
    expect(notificationAction(friendRequest)).toEqual({
      label: 'See request',
      commands: ['/friends'],
    });
  });
});
