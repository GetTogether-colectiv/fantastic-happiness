import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { NotificationService } from '../../../core/services/notification.service';
import { BELL_REFRESH_MS, NotificationBellComponent } from './notification-bell.component';

describe('NotificationBellComponent', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    vi.useRealTimers();
  });

  it('hides the badge when there is nothing unread', () => {
    const fixture = TestBed.createComponent(NotificationBellComponent);
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.badge')).toBeNull();
    expect(fixture.nativeElement.querySelector('a').getAttribute('href')).toBe('/notifications');
  });

  it('counts only the unread notifications that are not shown as toasts', () => {
    const service = TestBed.inject(NotificationService);
    service.unreadCount.set(5);
    service.toasts.set([1, 2, 3].map((id) => ({
      id,
      type: 'NEW_EVENT' as const,
      payload: {},
      createdAt: '',
      readAt: null,
    })));
    const fixture = TestBed.createComponent(NotificationBellComponent);
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.badge').textContent.trim()).toBe('2');
    expect(fixture.nativeElement.querySelector('a').getAttribute('aria-label')).toBe(
      'Notifications, 2 unread',
    );
  });

  it('refreshes the unread count every 60 seconds', () => {
    const fixture = TestBed.createComponent(NotificationBellComponent);
    fixture.detectChanges();

    vi.advanceTimersByTime(BELL_REFRESH_MS);
    http.expectOne('/api/notifications/unread-count').flush({ count: 3 });
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.badge').textContent.trim()).toBe('3');
  });
});
