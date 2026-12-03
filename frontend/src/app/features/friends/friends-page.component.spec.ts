import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { FriendRequest, UserSearchResult } from '../../core/models/friend.model';
import { User } from '../../core/models/user.model';
import { NotificationService } from '../../core/services/notification.service';
import { FriendsPageComponent, SEARCH_DEBOUNCE_MS } from './friends-page.component';

const ANA: User = { id: 2, displayName: 'Ana Pop', avatarUrl: null, city: 'Cluj-Napoca' };
const BOGDAN: User = { id: 3, displayName: 'Bogdan Ilie', avatarUrl: null, city: null };
const CARLA: User = { id: 4, displayName: 'Carla Rus', avatarUrl: null, city: 'Iasi' };
const CARLA_REQUEST: FriendRequest = { id: 40, user: CARLA, createdAt: '2026-11-20T10:00:00Z' };

function result(user: User, relation: UserSearchResult['relation']): UserSearchResult {
  return { ...user, relation };
}

describe('FriendsPageComponent', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<FriendsPageComponent>;
  let page: HTMLElement;

  beforeEach(() => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(FriendsPageComponent);
    page = fixture.nativeElement;
    http.expectOne('/api/friends').flush([ANA]);
    http.expectOne('/api/friends/requests/incoming').flush([CARLA_REQUEST]);
    fixture.detectChanges();
  });

  afterEach(() => {
    vi.useRealTimers();
    http.verify();
  });

  function type(text: string): void {
    const input = page.querySelector<HTMLInputElement>('input[type="search"]')!;
    input.value = text;
    input.dispatchEvent(new Event('input'));
    vi.advanceTimersByTime(SEARCH_DEBOUNCE_MS);
  }

  function search(text: string, results: UserSearchResult[]): void {
    type(text);
    const request = http.expectOne((req) => req.url === '/api/users/search');
    expect(request.request.params.get('q')).toBe(text.trim());
    request.flush(results);
    fixture.detectChanges();
  }

  function buttonIn(container: string, label: string): HTMLButtonElement {
    return Array.from(page.querySelectorAll<HTMLButtonElement>(`${container} button`)).find(
      (button) => button.textContent?.trim() === label,
    )!;
  }

  function names(container: string): string[] {
    return Array.from(page.querySelectorAll(`${container} .name`)).map((n) => n.textContent!);
  }

  it('shows the incoming requests with a badge and the friends list', () => {
    expect(page.querySelector('.requests .badge')?.textContent?.trim()).toBe('1');
    expect(names('.requests')).toEqual(['Carla Rus']);
    expect(names('.friends')).toEqual(['Ana Pop']);
    expect(page.querySelector('.friends .city')?.textContent).toBe('Cluj-Napoca');
    expect(page.querySelector('#friends-title')?.textContent).toContain('Friends · 1');
    expect(page.querySelector('.friends .identity')?.getAttribute('href')).toBe('/users/2');
  });

  it('shows a friend request as soon as it arrives and updates that person in the results', () => {
    search('Bo', [result(BOGDAN, 'NONE')]);
    const bogdanRequest: FriendRequest = {
      id: 41,
      user: BOGDAN,
      createdAt: '2026-11-21T10:00:00Z',
    };

    TestBed.inject(NotificationService).receive({
      type: 'FRIEND_REQUEST',
      payload: { requestId: 41, requesterId: BOGDAN.id, requesterName: BOGDAN.displayName },
    });
    http.expectOne('/api/notifications?unreadOnly=true').flush([]);
    http.expectOne('/api/friends/requests/incoming').flush([bogdanRequest, CARLA_REQUEST]);
    fixture.detectChanges();

    expect(names('.requests')).toEqual(['Bogdan Ilie', 'Carla Rus']);
    expect(buttonIn('.results', 'Accept')).toBeDefined();
  });

  it('shows "Add" again as soon as my request is declined', () => {
    search('Bo', [result(BOGDAN, 'REQUESTED')]);

    TestBed.inject(NotificationService).receive({
      type: 'FRIEND_REQUEST_DECLINED',
      payload: { requestId: 42, addresseeId: BOGDAN.id },
    });
    fixture.detectChanges();

    expect(buttonIn('.results', 'Add').disabled).toBe(false);
  });

  it('adds the person to my friends as soon as they accept my request', () => {
    search('Bo', [result(BOGDAN, 'REQUESTED')]);

    TestBed.inject(NotificationService).receive({
      type: 'FRIEND_REQUEST_ACCEPTED',
      payload: { requestId: 43, addresseeId: BOGDAN.id },
    });
    http.expectOne('/api/friends').flush([ANA, BOGDAN]);
    fixture.detectChanges();

    expect(names('.friends')).toEqual(['Ana Pop', 'Bogdan Ilie']);
    expect(buttonIn('.results', 'Friends').disabled).toBe(true);
  });

  it('searches only after two letters, once typing pauses, and drops repeated queries', () => {
    type('B');
    http.expectNone((req) => req.url === '/api/users/search');

    type('Bo');
    type(' Bo ');
    http.expectOne((req) => req.url === '/api/users/search').flush([result(BOGDAN, 'NONE')]);
    fixture.detectChanges();

    expect(names('.results')).toEqual(['Bogdan Ilie']);
  });

  it('cancels a slower search when the query changes', () => {
    type('Bo');
    const stale = http.expectOne((req) => req.url === '/api/users/search');
    search('Bog', [result(BOGDAN, 'NONE')]);

    expect(stale.cancelled).toBe(true);
  });

  it('labels each result by its relation', () => {
    search('ra', [
      result(ANA, 'FRIENDS'),
      result(BOGDAN, 'REQUESTED'),
      result(CARLA, 'INCOMING'),
      result({ ...BOGDAN, id: 9, displayName: 'Dan' }, 'NONE'),
    ]);

    const labels = Array.from(page.querySelectorAll<HTMLButtonElement>('.results .relation')).map(
      (button) => [button.textContent?.trim(), button.disabled],
    );
    expect(labels).toEqual([
      ['Friends', true],
      ['Cancel request', false],
      ['Accept', false],
      ['Add', false],
    ]);
  });

  it('offers to cancel right after tapping Add, once the request succeeds', () => {
    search('Bo', [result(BOGDAN, 'NONE')]);

    buttonIn('.results', 'Add').click();
    fixture.detectChanges();
    expect(buttonIn('.results', 'Cancel request').disabled).toBe(true);

    const request = http.expectOne('/api/friends/requests');
    expect(request.request.body).toEqual({ userId: BOGDAN.id });
    request.flush({ id: 50, status: 'PENDING' }, { status: 201, statusText: 'Created' });
    fixture.detectChanges();
    expect(buttonIn('.results', 'Cancel request').disabled).toBe(false);
  });

  it('cancels a sent request and lets me send it again', () => {
    search('Bo', [result(BOGDAN, 'REQUESTED')]);

    buttonIn('.results', 'Cancel request').click();
    fixture.detectChanges();
    expect(buttonIn('.results', 'Add').disabled).toBe(true);
    const cancel = http.expectOne(`/api/friends/requests/outgoing/${BOGDAN.id}`);
    expect(cancel.request.method).toBe('DELETE');
    cancel.flush(null, { status: 204, statusText: 'No Content' });
    fixture.detectChanges();

    buttonIn('.results', 'Add').click();
    http
      .expectOne('/api/friends/requests')
      .flush({ id: 51, status: 'PENDING' }, { status: 201, statusText: 'Created' });
    fixture.detectChanges();
    expect(buttonIn('.results', 'Cancel request').disabled).toBe(false);
  });

  it('keeps offering to cancel and reports the failure when cancelling fails', () => {
    search('Bo', [result(BOGDAN, 'REQUESTED')]);

    buttonIn('.results', 'Cancel request').click();
    http
      .expectOne(`/api/friends/requests/outgoing/${BOGDAN.id}`)
      .flush(null, { status: 500, statusText: 'Error' });
    fixture.detectChanges();

    expect(buttonIn('.results', 'Cancel request')).toBeTruthy();
    expect(page.querySelector('[role="alert"]')).not.toBeNull();
  });

  it('removes a request as soon as its sender cancels it', () => {
    search('Ca', [result(CARLA, 'INCOMING')]);

    TestBed.inject(NotificationService).receive({
      type: 'FRIEND_REQUEST_CANCELLED',
      payload: { requestId: CARLA_REQUEST.id, requesterId: CARLA.id },
    });
    http.expectOne('/api/notifications/unread-count').flush({ count: 0 });
    fixture.detectChanges();

    expect(page.querySelector('.requests')).toBeNull();
    expect(buttonIn('.results', 'Add').disabled).toBe(false);
  });

  it('goes back to "Add" and reports the failure when the request fails', () => {
    search('Bo', [result(BOGDAN, 'NONE')]);

    buttonIn('.results', 'Add').click();
    http
      .expectOne('/api/friends/requests')
      .flush(
        { status: 409, message: 'REQUEST_ALREADY_SENT' },
        { status: 409, statusText: 'Conflict' },
      );
    fixture.detectChanges();

    expect(buttonIn('.results', 'Add')).toBeTruthy();
    expect(page.querySelector('[role="alert"]')).not.toBeNull();
  });

  it('accepts an incoming request when tapping Accept on a search result', () => {
    search('Ca', [result(CARLA, 'INCOMING')]);

    buttonIn('.results', 'Accept').click();
    fixture.detectChanges();

    expect(page.querySelector('.requests')).toBeNull();
    expect(names('.friends')).toEqual(['Ana Pop', 'Carla Rus']);
    expect(buttonIn('.results', 'Friends').disabled).toBe(true);
    const request = http.expectOne('/api/friends/requests');
    expect(request.request.body).toEqual({ userId: CARLA.id });
    request.flush({ id: CARLA_REQUEST.id, status: 'ACCEPTED' });
  });

  it('moves an accepted request into the friends list immediately', () => {
    buttonIn('.requests', 'Accept').click();
    fixture.detectChanges();

    expect(page.querySelector('.requests')).toBeNull();
    expect(names('.friends')).toEqual(['Ana Pop', 'Carla Rus']);
    http.expectOne('/api/friends/requests/40/accept').flush({ id: 40, status: 'ACCEPTED' });
  });

  it('puts a declined request back when declining fails', () => {
    buttonIn('.requests', 'Decline').click();
    fixture.detectChanges();
    expect(page.querySelector('.requests')).toBeNull();

    http
      .expectOne('/api/friends/requests/40/decline')
      .flush(null, { status: 500, statusText: 'Server Error' });
    fixture.detectChanges();

    expect(names('.requests')).toEqual(['Carla Rus']);
  });

  it('removes a friend from the ⋯ menu', () => {
    const toggle = page.querySelector<HTMLButtonElement>('.menu-toggle')!;
    toggle.click();
    fixture.detectChanges();
    expect(toggle.getAttribute('aria-expanded')).toBe('true');

    buttonIn('.menu', 'Remove friend').click();
    fixture.detectChanges();

    expect(names('.friends')).toEqual([]);
    expect(page.querySelector('.friends app-empty-state')).not.toBeNull();
    expect(http.expectOne('/api/friends/2').request.method).toBe('DELETE');
  });

  it('closes the ⋯ menu when clicking elsewhere', () => {
    page.querySelector<HTMLButtonElement>('.menu-toggle')!.click();
    fixture.detectChanges();
    expect(page.querySelector('.menu')).not.toBeNull();

    document.body.click();
    fixture.detectChanges();

    expect(page.querySelector('.menu')).toBeNull();
  });
});
