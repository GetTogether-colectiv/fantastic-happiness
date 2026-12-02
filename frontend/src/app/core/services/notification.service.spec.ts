import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { AppNotification } from '../models/notification.model';
import { NotificationService } from './notification.service';

function notification(id: number): AppNotification {
  return {
    id,
    type: 'NEW_EVENT',
    payload: { eventId: id, eventTitle: `Event ${id}`, category: 'TECH' },
    createdAt: '2026-11-30T10:00:00Z',
    readAt: null,
  };
}

describe('NotificationService', () => {
  let service: NotificationService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(NotificationService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  function loadOnStart(unread: AppNotification[]): void {
    service.loadOnStart();
    http.expectOne('/api/notifications?unreadOnly=true').flush(unread);
  }

  it('shows the first three unread notifications as toasts and counts the rest in the badge', () => {
    loadOnStart([1, 2, 3, 4, 5].map(notification));

    expect(service.toasts().map((toast) => toast.id)).toEqual([1, 2, 3]);
    expect(service.unreadCount()).toBe(5);
    expect(service.badgeCount()).toBe(2);
  });

  it('announces a live notification and shows it as a toast', () => {
    loadOnStart([notification(1)]);
    const received = vi.fn();
    service.received$.subscribe(received);
    const live = { type: 'NEW_EVENT' as const, payload: notification(2).payload };

    service.receive(live);
    http.expectOne('/api/notifications?unreadOnly=true').flush([notification(2), notification(1)]);

    expect(received).toHaveBeenCalledWith(live);
    expect(service.toasts().map((toast) => toast.id)).toEqual([1, 2]);
    expect(service.unreadCount()).toBe(2);
  });

  it.each(['FRIEND_REQUEST_ACCEPTED', 'FRIEND_REQUEST_DECLINED'] as const)(
    'announces %s without reloading notifications',
    (type) => {
      const received = vi.fn();
      service.received$.subscribe(received);
      const answer = { type, payload: { addresseeId: 3 } };

      service.receive(answer);

      expect(received).toHaveBeenCalledWith(answer);
      http.expectNone('/api/notifications?unreadOnly=true');
    },
  );

  it('removes the toast of a cancelled friend request and refreshes the count', () => {
    const request: AppNotification = {
      ...notification(2),
      type: 'FRIEND_REQUEST',
      payload: { requestId: 40, requesterId: 3, requesterName: 'Bogdan' },
    };
    loadOnStart([notification(1), request]);

    service.receive({ type: 'FRIEND_REQUEST_CANCELLED', payload: { requestId: 40, requesterId: 3 } });
    http.expectOne('/api/notifications/unread-count').flush({ count: 1 });

    expect(service.toasts().map((toast) => toast.id)).toEqual([1]);
    expect(service.unreadCount()).toBe(1);
    http.expectNone('/api/notifications?unreadOnly=true');
  });

  it('marks a toast as read when it closes', () => {
    loadOnStart([notification(1), notification(2)]);

    service.dismiss(1);

    const request = http.expectOne('/api/notifications/1/read');
    expect(request.request.method).toBe('POST');
    request.flush(null);
    expect(service.toasts().map((toast) => toast.id)).toEqual([2]);
    expect(service.unreadCount()).toBe(1);
  });

  it('never shows the same notification twice', () => {
    loadOnStart([notification(1)]);
    http.expectNone('/api/notifications/1/read');
    service.dismiss(1);
    http.expectOne('/api/notifications/1/read').flush(null);

    loadOnStart([notification(1)]);

    expect(service.toasts()).toEqual([]);
  });

  it('does not exceed three toasts when loaded again', () => {
    loadOnStart([1, 2, 3].map(notification));
    loadOnStart([1, 2, 3, 4].map(notification));

    expect(service.toasts().map((toast) => toast.id)).toEqual([1, 2, 3]);
  });

  it('refreshes the unread count', () => {
    service.refreshUnreadCount();
    http.expectOne('/api/notifications/unread-count').flush({ count: 4 });

    expect(service.unreadCount()).toBe(4);
  });

  it('clears toasts and count when everything is marked as read', () => {
    loadOnStart([notification(1)]);

    service.markAllRead().subscribe();
    const request = http.expectOne('/api/notifications/read-all');
    expect(request.request.method).toBe('POST');
    request.flush(null);

    expect(service.toasts()).toEqual([]);
    expect(service.unreadCount()).toBe(0);
  });

  it('forgets the previous user on reset', () => {
    loadOnStart([notification(1)]);

    service.reset();
    loadOnStart([notification(1)]);

    expect(service.toasts().map((toast) => toast.id)).toEqual([1]);
  });

  it('ignores a load that was still running when the user changed', () => {
    service.loadOnStart();
    const request = http.expectOne('/api/notifications?unreadOnly=true');

    service.reset();

    expect(request.cancelled).toBe(true);
    expect(service.toasts()).toEqual([]);
  });

  it('does not let a count refresh add a just-read notification back, and asks again afterwards', () => {
    loadOnStart([notification(1), notification(2)]);
    service.dismiss(1);
    const read = http.expectOne('/api/notifications/1/read');

    service.refreshUnreadCount();
    http.expectNone('/api/notifications/unread-count');
    expect(service.unreadCount()).toBe(1);

    read.flush(null);
    http.expectOne('/api/notifications/unread-count').flush({ count: 1 });
    expect(service.unreadCount()).toBe(1);
  });

  it('drops a count answer that was requested before a toast was read', () => {
    loadOnStart([notification(1), notification(2)]);
    service.refreshUnreadCount();
    const count = http.expectOne('/api/notifications/unread-count');

    service.dismiss(1);

    expect(count.cancelled).toBe(true);
    http.expectOne('/api/notifications/1/read').flush(null);
    http.expectOne('/api/notifications/unread-count').flush({ count: 1 });
    expect(service.unreadCount()).toBe(1);
  });

  it('removes a toast whose notification was read elsewhere, so it is not counted twice', () => {
    loadOnStart([notification(1), notification(2)]);

    service.markRead(1).subscribe();
    http.expectOne('/api/notifications/1/read').flush(null);
    http.expectOne('/api/notifications/unread-count').flush({ count: 1 });

    expect(service.toasts().map((toast) => toast.id)).toEqual([2]);
    expect(service.unreadCount()).toBe(1);
    service.dismiss(1);
    http.expectNone('/api/notifications/1/read');
  });
});
