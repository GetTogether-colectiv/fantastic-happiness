import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { AppNotification } from '../../../core/models/notification.model';
import { NotificationService } from '../../../core/services/notification.service';
import { TOAST_DURATION_MS, ToastHostComponent } from './toast-host.component';

const RATE_EVENT: AppNotification = {
  id: 2,
  type: 'RATE_EVENT',
  payload: { eventId: 9, eventTitle: 'Cluj Tech Meetup' },
  createdAt: '2026-11-30T10:00:00Z',
  readAt: null,
};
const NEW_EVENT: AppNotification = {
  id: 1,
  type: 'NEW_EVENT',
  payload: { eventId: 5, eventTitle: 'Jazz Night at Form Space', category: 'MUSIC' },
  createdAt: '2026-11-30T10:00:00Z',
  readAt: null,
};

describe('ToastHostComponent', () => {
  let http: HttpTestingController;

  function show(...unread: AppNotification[]) {
    const fixture = TestBed.createComponent(ToastHostComponent);
    TestBed.inject(NotificationService).loadOnStart();
    http.expectOne('/api/notifications?unreadOnly=true').flush(unread);
    fixture.detectChanges();
    return fixture;
  }

  beforeEach(() => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    vi.useRealTimers();
  });

  it('shows one toast per notification with text, action button and close button', () => {
    const fixture = show(NEW_EVENT, RATE_EVENT);

    const toasts: HTMLElement[] = Array.from(fixture.nativeElement.querySelectorAll('.toast'));
    expect(toasts).toHaveLength(2);
    expect(toasts[0].querySelector('.text')?.textContent).toBe('New Music event: Jazz Night at Form Space');
    expect(toasts[0].querySelector('.action')?.textContent).toBe('View');
    expect(toasts[1].querySelector('.text')?.textContent).toBe('How was Cluj Tech Meetup? Rate it');
    expect(toasts[1].querySelector('.action')?.textContent).toBe('Write a post');
    expect(toasts[1].querySelector('.close')).not.toBeNull();
  });

  it('closes a toast after 6 seconds and marks it as read', () => {
    const fixture = show(NEW_EVENT);

    vi.advanceTimersByTime(TOAST_DURATION_MS - 1);
    expect(TestBed.inject(NotificationService).toasts()).toHaveLength(1);
    vi.advanceTimersByTime(1);

    http.expectOne('/api/notifications/1/read').flush(null);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelectorAll('.toast')).toHaveLength(0);
  });

  it('marks a toast as read when it is closed with the cross', () => {
    const fixture = show(NEW_EVENT);

    fixture.nativeElement.querySelector('.close').click();

    http.expectOne('/api/notifications/1/read').flush(null);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelectorAll('.toast')).toHaveLength(0);
  });

  it('opens the rating form of the event from the action button and marks the toast as read', () => {
    const fixture = show(RATE_EVENT);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    fixture.nativeElement.querySelector('.action').click();

    expect(navigate).toHaveBeenCalledWith(['/events', 9], { queryParams: { write: '1' } });
    http.expectOne('/api/notifications/2/read').flush(null);
  });

  it('keeps a toast open while it is hovered and closes it 6 seconds after the pointer leaves', () => {
    const fixture = show(NEW_EVENT);
    const toast: HTMLElement = fixture.nativeElement.querySelector('.toast');

    toast.dispatchEvent(new MouseEvent('mouseenter'));
    vi.advanceTimersByTime(TOAST_DURATION_MS * 3);
    expect(TestBed.inject(NotificationService).toasts()).toHaveLength(1);

    toast.dispatchEvent(new MouseEvent('mouseleave'));
    vi.advanceTimersByTime(TOAST_DURATION_MS);
    http.expectOne('/api/notifications/1/read').flush(null);
  });

  it('keeps a toast open while a button inside it has keyboard focus', () => {
    const fixture = show(NEW_EVENT);
    const toast: HTMLElement = fixture.nativeElement.querySelector('.toast');

    toast.dispatchEvent(new FocusEvent('focusin', { bubbles: true }));
    vi.advanceTimersByTime(TOAST_DURATION_MS * 3);
    expect(TestBed.inject(NotificationService).toasts()).toHaveLength(1);

    toast.dispatchEvent(new FocusEvent('focusout', { bubbles: true }));
    vi.advanceTimersByTime(TOAST_DURATION_MS);
    http.expectOne('/api/notifications/1/read').flush(null);
  });
});
