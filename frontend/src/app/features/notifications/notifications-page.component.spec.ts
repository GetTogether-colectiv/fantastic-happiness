import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { AppNotification } from '../../core/models/notification.model';
import { NotificationsPageComponent } from './notifications-page.component';

const UNREAD: AppNotification = {
  id: 2,
  type: 'FRIEND_REQUEST',
  payload: { requestId: 1, requesterName: 'Ana Pop' },
  createdAt: new Date().toISOString(),
  readAt: null,
};
const READ: AppNotification = {
  id: 1,
  type: 'NEW_EVENT',
  payload: { eventId: 5, eventTitle: 'Jazz Night', category: 'MUSIC' },
  createdAt: new Date(Date.now() - 3_600_000).toISOString(),
  readAt: new Date().toISOString(),
};

describe('NotificationsPageComponent', () => {
  let http: HttpTestingController;

  function open(notifications: AppNotification[]) {
    const fixture = TestBed.createComponent(NotificationsPageComponent);
    fixture.detectChanges();
    http.expectOne('/api/notifications').flush(notifications);
    fixture.detectChanges();
    return fixture;
  }

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lists notifications in the order received and shows unread ones in bold', () => {
    const fixture = open([UNREAD, READ]);

    const items: HTMLElement[] = Array.from(fixture.nativeElement.querySelectorAll('.item'));
    expect(items.map((item) => item.querySelector('.text')?.textContent)).toEqual([
      'Ana Pop wants to be your friend',
      'New Music event: Jazz Night',
    ]);
    expect(items[0].classList).toContain('unread');
    expect(items[1].classList).not.toContain('unread');
  });

  it('marks everything as read from the button at the top', () => {
    const fixture = open([UNREAD, READ]);

    fixture.nativeElement.querySelector('.mark-all').click();
    const request = http.expectOne('/api/notifications/read-all');
    expect(request.request.method).toBe('POST');
    request.flush(null);
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.unread')).toBeNull();
    expect(fixture.nativeElement.querySelector('.mark-all')).toBeNull();
  });

  it('marks a notification as read and goes to its page when it is opened', () => {
    const fixture = open([UNREAD]);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    fixture.nativeElement.querySelector('.item').click();
    http.expectOne('/api/notifications/2/read').flush(null);
    http.expectOne('/api/notifications/unread-count').flush({ count: 0 });
    fixture.detectChanges();

    expect(navigate).toHaveBeenCalledWith(['/friends'], { queryParams: undefined });
    expect(fixture.nativeElement.querySelector('.unread')).toBeNull();
  });

  it('shows an empty state and an error state', () => {
    expect(open([]).nativeElement.querySelector('app-empty-state')).not.toBeNull();

    const failing = TestBed.createComponent(NotificationsPageComponent);
    failing.detectChanges();
    http.expectOne('/api/notifications').flush(null, { status: 500, statusText: 'Server Error' });
    failing.detectChanges();
    expect(failing.nativeElement.querySelector('app-error-state')).not.toBeNull();
  });
});
