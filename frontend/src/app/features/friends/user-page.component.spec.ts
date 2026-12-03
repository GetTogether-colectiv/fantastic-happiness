import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { FriendRelation } from '../../core/models/friend.model';
import { User } from '../../core/models/user.model';
import { NotificationService } from '../../core/services/notification.service';
import { AUTH_STORAGE_KEY, signIn } from '../../core/testing/auth-fixtures';
import { UserPageComponent } from './user-page.component';

const ANA: User = { id: 7, displayName: 'Ana Pop', avatarUrl: null, city: 'Cluj-Napoca' };

describe('UserPageComponent', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;

  beforeEach(async () => {
    localStorage.removeItem(AUTH_STORAGE_KEY);
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: 'users/:id', component: UserPageComponent }]),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    signIn(1);
    harness = await RouterTestingHarness.create();
  });

  afterEach(() => {
    http.verify();
    localStorage.removeItem(AUTH_STORAGE_KEY);
  });

  async function open(relation: FriendRelation, user: User = ANA): Promise<HTMLElement> {
    await harness.navigateByUrl(`/users/${user.id}`, UserPageComponent);
    http.expectOne(`/api/users/${user.id}`).flush(user);
    http.expectOne(`/api/users/${user.id}/relation`).flush({ relation });
    harness.detectChanges();
    return harness.routeNativeElement!;
  }

  function relationButton(page: HTMLElement): HTMLButtonElement | null {
    return page.querySelector<HTMLButtonElement>('button.relation');
  }

  function label(button: HTMLButtonElement | null): string | undefined {
    return button?.textContent?.replace(button.querySelector('mat-icon')!.textContent!, '').trim();
  }

  it('shows the name, avatar and city of the user', async () => {
    const page = await open('NONE');

    expect(page.querySelector('h1')?.textContent).toBe('Ana Pop');
    expect(page.querySelector('.city')?.textContent).toBe('Cluj-Napoca');
    expect(page.querySelector('app-avatar')?.textContent?.trim()).toBe('AP');
  });

  it.each([
    ['NONE', 'Add friend'],
    ['REQUESTED', 'Cancel request'],
    ['INCOMING', 'Accept request'],
    ['FRIENDS', 'Friends'],
  ] as const)('shows the %s relation as "%s"', async (relation, text) => {
    const button = relationButton(await open(relation));

    expect(label(button)).toBe(text);
    expect(button?.disabled).toBe(false);
  });

  it('shows "Add friend" again as soon as this user declines my request', async () => {
    const page = await open('REQUESTED');

    TestBed.inject(NotificationService).receive({
      type: 'FRIEND_REQUEST_DECLINED',
      payload: { requestId: 40, addresseeId: ANA.id },
    });
    harness.detectChanges();

    expect(label(relationButton(page))).toBe('Add friend');
  });

  it('shows "Friends" as soon as this user accepts my request', async () => {
    const page = await open('REQUESTED');

    TestBed.inject(NotificationService).receive({
      type: 'FRIEND_REQUEST_ACCEPTED',
      payload: { requestId: 40, addresseeId: ANA.id },
    });
    harness.detectChanges();

    expect(label(relationButton(page))).toBe('Friends');
  });

  it('ignores a decline from someone else', async () => {
    const page = await open('REQUESTED');

    TestBed.inject(NotificationService).receive({
      type: 'FRIEND_REQUEST_DECLINED',
      payload: { requestId: 41, addresseeId: ANA.id + 1 },
    });
    harness.detectChanges();

    expect(label(relationButton(page))).toBe('Cancel request');
  });

  it('sends a request and offers to cancel it once it is sent', async () => {
    const page = await open('NONE');

    relationButton(page)!.click();
    harness.detectChanges();
    expect(label(relationButton(page))).toBe('Cancel request');
    expect(relationButton(page)!.disabled).toBe(true);

    const request = http.expectOne('/api/friends/requests');
    expect(request.request.body).toEqual({ userId: ANA.id });
    request.flush({ id: 1, status: 'PENDING' }, { status: 201, statusText: 'Created' });
    harness.detectChanges();
    expect(label(relationButton(page))).toBe('Cancel request');
    expect(relationButton(page)!.disabled).toBe(false);
  });

  it('cancels a sent request and can send it again', async () => {
    const page = await open('REQUESTED');

    relationButton(page)!.click();
    harness.detectChanges();
    expect(label(relationButton(page))).toBe('Add friend');
    const cancel = http.expectOne(`/api/friends/requests/outgoing/${ANA.id}`);
    expect(cancel.request.method).toBe('DELETE');
    cancel.flush(null, { status: 204, statusText: 'No Content' });
    harness.detectChanges();

    relationButton(page)!.click();
    http
      .expectOne('/api/friends/requests')
      .flush({ id: 2, status: 'PENDING' }, { status: 201, statusText: 'Created' });
    harness.detectChanges();
    expect(label(relationButton(page))).toBe('Cancel request');
  });

  it('keeps offering to cancel when cancelling fails', async () => {
    const page = await open('REQUESTED');

    relationButton(page)!.click();
    http
      .expectOne(`/api/friends/requests/outgoing/${ANA.id}`)
      .flush(null, { status: 500, statusText: 'Error' });
    harness.detectChanges();

    expect(label(relationButton(page))).toBe('Cancel request');
    expect(page.querySelector('[role="alert"]')).not.toBeNull();
  });

  it('shows "Add friend" as soon as this user cancels their request to me', async () => {
    const page = await open('INCOMING');

    TestBed.inject(NotificationService).receive({
      type: 'FRIEND_REQUEST_CANCELLED',
      payload: { requestId: 40, requesterId: ANA.id },
    });
    http.expectOne('/api/notifications/unread-count').flush({ count: 0 });
    harness.detectChanges();

    expect(label(relationButton(page))).toBe('Add friend');
  });

  it('accepts their pending request and shows "Friends"', async () => {
    const page = await open('INCOMING');

    relationButton(page)!.click();
    http.expectOne('/api/friends/requests').flush({ id: 1, status: 'ACCEPTED' });
    harness.detectChanges();

    expect(label(relationButton(page))).toBe('Friends');
  });

  it('removes a friend and offers to add them again', async () => {
    const page = await open('FRIENDS');

    relationButton(page)!.click();
    harness.detectChanges();
    expect(label(relationButton(page))).toBe('Add friend');
    expect(relationButton(page)!.disabled).toBe(true);

    const remove = http.expectOne(`/api/friends/${ANA.id}`);
    expect(remove.request.method).toBe('DELETE');
    remove.flush(null, { status: 204, statusText: 'No Content' });
    harness.detectChanges();
    expect(relationButton(page)!.disabled).toBe(false);
  });

  it('stays friends when removing the friend fails', async () => {
    const page = await open('FRIENDS');

    relationButton(page)!.click();
    http.expectOne(`/api/friends/${ANA.id}`).flush(null, { status: 500, statusText: 'Error' });
    harness.detectChanges();

    expect(label(relationButton(page))).toBe('Friends');
    expect(page.querySelector('[role="alert"]')).not.toBeNull();
  });

  it('goes back to "Add friend" when the request fails', async () => {
    const page = await open('NONE');

    relationButton(page)!.click();
    http.expectOne('/api/friends/requests').flush(null, { status: 500, statusText: 'Error' });
    harness.detectChanges();

    expect(label(relationButton(page))).toBe('Add friend');
    expect(page.querySelector('[role="alert"]')).not.toBeNull();
  });

  it('shows no friend button on your own profile', async () => {
    await harness.navigateByUrl('/users/1', UserPageComponent);
    http.expectOne('/api/users/1').flush({ ...ANA, id: 1 });
    http.expectNone('/api/users/1/relation');
    harness.detectChanges();

    expect(relationButton(harness.routeNativeElement!)).toBeNull();
  });

  it('still shows the profile when the relation cannot be loaded', async () => {
    await harness.navigateByUrl('/users/7', UserPageComponent);
    http.expectOne('/api/users/7').flush(ANA);
    http.expectOne('/api/users/7/relation').flush(null, { status: 500, statusText: 'Error' });
    harness.detectChanges();

    expect(harness.routeNativeElement!.querySelector('h1')?.textContent).toBe('Ana Pop');
    expect(relationButton(harness.routeNativeElement!)).toBeNull();
  });

  it('retries after a failed load', async () => {
    await harness.navigateByUrl('/users/7', UserPageComponent);
    const relation = http.expectOne('/api/users/7/relation');
    http.expectOne('/api/users/7').flush(null, { status: 500, statusText: 'Server Error' });
    expect(relation.cancelled).toBe(true);
    harness.detectChanges();

    harness.routeNativeElement!.querySelector<HTMLButtonElement>('app-error-state button')!.click();
    http.expectOne('/api/users/7').flush(ANA);
    http.expectOne('/api/users/7/relation').flush({ relation: 'FRIENDS' });
    harness.detectChanges();

    expect(harness.routeNativeElement!.querySelector('h1')?.textContent).toBe('Ana Pop');
  });
});
