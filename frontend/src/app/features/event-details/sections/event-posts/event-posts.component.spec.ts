import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatBottomSheet, MatBottomSheetModule } from '@angular/material/bottom-sheet';
import { MAT_DIALOG_DEFAULT_OPTIONS, MatDialog, MatDialogConfig } from '@angular/material/dialog';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';
import { BehaviorSubject, of } from 'rxjs';
import { LIVE_REFRESH_MS } from '../../../../core/live-refresh';
import { EventDetails } from '../../../../core/models/event.model';
import { EventPostsResponse } from '../../../../core/models/post.model';
import { AuthService } from '../../../../core/services/auth.service';
import { EventPostsComponent } from './event-posts.component';

const EVENT: EventDetails = {
  id: 7,
  title: 'Past event',
  category: 'OTHER',
  startsAt: '2026-11-10T18:00:00Z',
  endsAt: '2026-11-10T20:00:00Z',
  city: 'Cluj-Napoca',
  locationName: 'Central Park',
  latitude: null,
  longitude: null,
  imageUrl: null,
  capacity: null,
  goingCount: 2,
  description: null,
  ticketUrl: null,
  organizerId: 1,
  createdAt: '2026-11-01T12:00:00Z',
};

const RESPONSE: EventPostsResponse = {
  averageRating: 4.3,
  count: 2,
  posts: [
    {
      id: 12,
      userId: 2,
      eventId: 7,
      authorName: 'Iulia Dragomir',
      authorAvatar: '/iulia.jpg',
      rating: 5,
      text: 'A wonderful evening.',
      createdAt: '2026-11-12T10:00:00Z',
      photoUrls: [],
      commentCount: 0,
    },
    {
      id: 11,
      userId: 1,
      eventId: 7,
      authorName: 'Alexandra Pop',
      authorAvatar: null,
      rating: 3,
      text: null,
      createdAt: '2026-11-11T10:00:00Z',
      photoUrls: [],
      commentCount: 0,
    },
  ],
};

describe('EventPostsComponent', () => {
  let fixture: ComponentFixture<EventPostsComponent>;
  let http: HttpTestingController;
  const currentUser = signal({ id: 1, displayName: 'Alexandra Pop', avatarUrl: null, city: null });
  const bottomSheet = { open: vi.fn() };
  const queryParams = new BehaviorSubject(convertToParamMap({}));
  const fragment = new BehaviorSubject<string | null>(null);
  const router = { navigate: vi.fn().mockResolvedValue(true) };

  beforeEach(() => {
    bottomSheet.open.mockReset();
    router.navigate.mockClear();
    queryParams.next(convertToParamMap({}));
    fragment.next(null);
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: { currentUser } },
        { provide: MatBottomSheet, useValue: bottomSheet },
        {
          provide: ActivatedRoute,
          useValue: {
            queryParamMap: queryParams.asObservable(),
            fragment: fragment.asObservable(),
            snapshot: { queryParamMap: convertToParamMap({}), fragment: null },
          },
        },
        { provide: Router, useValue: router },
      ],
    });
    TestBed.overrideComponent(EventPostsComponent, {
      remove: { imports: [MatBottomSheetModule] },
    });
    fixture = TestBed.createComponent(EventPostsComponent);
    fixture.componentRef.setInput('event', EVENT);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    vi.useRealTimers();
  });

  function flushLoad(response: EventPostsResponse, status: 'GOING' | 'NOT_INTERESTED' | null): void {
    http.expectOne('/api/events/7/posts').flush(response);
    http
      .expectOne('/api/events/7/participation')
      .flush({ status, goingCount: 2, capacity: null });
    fixture.detectChanges();
  }

  it('shows the average and newest-first post cards returned by the API', () => {
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Loading posts');
    flushLoad(RESPONSE, 'GOING');

    const root = fixture.nativeElement as HTMLElement;
    expect(root.textContent).toContain('How was it?');
    expect(root.textContent).toContain('4.3 ★');
    expect(root.textContent).toContain('from 2 posts');
    const cards = root.querySelectorAll('app-post-card');
    expect(cards).toHaveLength(2);
    expect(cards[0].textContent).toContain('Iulia Dragomir');
    expect(cards[0].textContent).toContain('A wonderful evening.');
    expect(cards[0].querySelector('img')?.getAttribute('src')).toBe('/iulia.jpg');
    expect(cards[0].querySelector('time')?.getAttribute('datetime')).toBe(
      RESPONSE.posts[0].createdAt,
    );
    expect(cards[1].textContent).toContain('Alexandra Pop');
    expect(cards[1].querySelector('p')).toBeNull();
    expect(root.querySelector('.write-post')).toBeNull();
  });

  it('shows an empty state when nobody has posted', () => {
    fixture.detectChanges();
    flushLoad({ averageRating: null, count: 0, posts: [] }, 'NOT_INTERESTED');

    expect(fixture.nativeElement.textContent).toContain('No posts yet.');
    expect(fixture.nativeElement.querySelector('app-post-card')).toBeNull();
  });

  it('offers a retry after the request fails', () => {
    fixture.detectChanges();
    http
      .expectOne('/api/events/7/posts')
      .flush(null, { status: 500, statusText: 'Server Error' });
    http
      .expectOne('/api/events/7/participation')
      .flush({ status: 'GOING', goingCount: 2, capacity: null });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain("Posts couldn't be loaded.");

    fixture.nativeElement.querySelector('app-error-state button').click();
    TestBed.tick();
    fixture.detectChanges();
    flushLoad({ averageRating: null, count: 0, posts: [] }, 'GOING');
  });

  it('shows the form only to an attendee who has not posted and prepends its result', () => {
    const initial: EventPostsResponse = {
      averageRating: 5,
      count: 1,
      posts: [RESPONSE.posts[0]],
    };
    const created = {
      id: 13,
      userId: 1,
      eventId: 7,
      authorName: 'Alexandra Pop',
      authorAvatar: null,
      rating: 4,
      text: 'My post',
      createdAt: '2026-11-23T12:00:00Z',
      photoUrls: [],
      commentCount: 0,
    };
    bottomSheet.open.mockReturnValue({ afterDismissed: () => of(created) });
    fixture.detectChanges();
    flushLoad(initial, 'GOING');

    const root = fixture.nativeElement as HTMLElement;
    root.querySelector<HTMLButtonElement>('.write-post')!.click();
    fixture.detectChanges();

    expect(bottomSheet.open).toHaveBeenCalledOnce();
    expect(root.querySelector('.write-post')).toBeNull();
    expect(root.querySelectorAll('app-post-card')[0].textContent).toContain('My post');
    expect(root.textContent).toContain('4.5 ★');
    expect(root.textContent).toContain('from 2 posts');
  });

  it('opens the form automatically for the write query parameter', () => {
    bottomSheet.open.mockReturnValue({ afterDismissed: () => of(undefined) });
    queryParams.next(convertToParamMap({ write: '1' }));
    fixture.detectChanges();
    flushLoad(
      { averageRating: 5, count: 1, posts: [RESPONSE.posts[0]] },
      'GOING',
    );
    TestBed.tick();

    expect(bottomSheet.open).toHaveBeenCalledOnce();
    expect(router.navigate).toHaveBeenCalledWith([], {
      relativeTo: TestBed.inject(ActivatedRoute),
      queryParams: { write: null },
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
  });

  describe('live refresh', () => {

    beforeEach(() => vi.useFakeTimers());

    it('shows new comment counts and posts from other users without interaction', () => {
      fixture.detectChanges();
      flushLoad(RESPONSE, 'NOT_INTERESTED');
      const root = fixture.nativeElement as HTMLElement;
      expect(root.querySelectorAll('app-post-card')[0].textContent).toContain('0 comments');

      vi.advanceTimersByTime(LIVE_REFRESH_MS);
      http.expectOne('/api/events/7/posts').flush({
        averageRating: 4,
        count: 3,
        posts: [
          { ...RESPONSE.posts[0], id: 14, text: 'Brand new post' },
          { ...RESPONSE.posts[0], commentCount: 2 },
          RESPONSE.posts[1],
        ],
      });
      fixture.detectChanges();

      const cards = root.querySelectorAll('app-post-card');
      expect(cards).toHaveLength(3);
      expect(cards[0].textContent).toContain('Brand new post');
      expect(cards[1].textContent).toContain('2 comments');
    });

    it('drops a refresh that started before the user published a post', () => {
      const created = { ...RESPONSE.posts[1], id: 13, text: 'My post' };
      bottomSheet.open.mockReturnValue({ afterDismissed: () => of(created) });
      fixture.detectChanges();
      flushLoad({ averageRating: 5, count: 1, posts: [RESPONSE.posts[0]] }, 'GOING');
      vi.advanceTimersByTime(LIVE_REFRESH_MS);
      const staleRefresh = http.expectOne('/api/events/7/posts');

      (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('.write-post')!.click();
      staleRefresh.flush({ averageRating: 5, count: 1, posts: [RESPONSE.posts[0]] });
      fixture.detectChanges();

      expect(fixture.nativeElement.querySelectorAll('app-post-card')).toHaveLength(2);
      expect(fixture.nativeElement.textContent).toContain('My post');
    });
  });

  it('scrolls to the posts section after loading a posts fragment', () => {
    const scrollIntoView = vi.fn();
    fixture.nativeElement.scrollIntoView = scrollIntoView;
    fragment.next('posts');
    fixture.detectChanges();
    flushLoad(RESPONSE, 'GOING');

    expect(scrollIntoView).toHaveBeenCalledWith({ behavior: 'smooth', block: 'start' });
  });
});

describe('EventPostsComponent changing your own post', () => {
  let fixture: ComponentFixture<EventPostsComponent>;
  let http: HttpTestingController;
  const bottomSheet = { open: vi.fn() };

  beforeEach(() => {
    vi.useFakeTimers();
    bottomSheet.open.mockReset();
    TestBed.configureTestingModule({
      providers: [
        {
          provide: MAT_DIALOG_DEFAULT_OPTIONS,
          useValue: { ...new MatDialogConfig(), enterAnimationDuration: 0, exitAnimationDuration: 0 },
        },
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: AuthService,
          useValue: {
            currentUser: signal({ id: 1, displayName: 'Alexandra Pop', avatarUrl: null, city: null }),
          },
        },
        { provide: MatBottomSheet, useValue: bottomSheet },
        {
          provide: ActivatedRoute,
          useValue: {
            queryParamMap: new BehaviorSubject(convertToParamMap({})).asObservable(),
            fragment: new BehaviorSubject<string | null>(null).asObservable(),
            snapshot: { queryParamMap: convertToParamMap({}), fragment: null },
          },
        },
        { provide: Router, useValue: { navigate: vi.fn().mockResolvedValue(true) } },
      ],
    });
    TestBed.overrideComponent(EventPostsComponent, { remove: { imports: [MatBottomSheetModule] } });
    fixture = TestBed.createComponent(EventPostsComponent);
    fixture.componentRef.setInput('event', EVENT);
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    http.expectOne('/api/events/7/posts').flush(RESPONSE);
    http.expectOne('/api/events/7/participation').flush({ status: 'GOING', goingCount: 2, capacity: null });
    fixture.detectChanges();
  });

  afterEach(() => {
    TestBed.inject(MatDialog).closeAll();
    http.verify();
    vi.useRealTimers();
  });

  const root = () => fixture.nativeElement as HTMLElement;
  const dialogButton = (label: string) =>
    Array.from(document.querySelectorAll<HTMLButtonElement>('mat-dialog-actions button')).find(
      (item) => item.textContent?.trim() === label,
    )!;

  const button = (label: string) =>
    Array.from(root().querySelectorAll<HTMLButtonElement>('button')).find(
      (item) => item.textContent?.trim() === label,
    )!;

  it('shows Edit and Delete only on the post of the signed-in user', () => {
    const cards = root().querySelectorAll('app-post-card');

    expect(cards[0].querySelector('.owner-actions')).toBeNull();
    expect(cards[1].querySelector('.owner-actions')).not.toBeNull();
  });

  it('puts the edited post in place and recomputes the average', () => {
    const edited = { ...RESPONSE.posts[1], rating: 5, text: 'Much better' };
    bottomSheet.open.mockReturnValue({ afterDismissed: () => of(edited) });

    button('Edit').click();
    fixture.detectChanges();

    expect(bottomSheet.open.mock.calls[0][1].data).toEqual({ eventId: 7, post: RESPONSE.posts[1] });
    const cards = root().querySelectorAll('app-post-card');
    expect(cards).toHaveLength(2);
    expect(cards[1].textContent).toContain('Much better');
    expect(root().textContent).toContain('5.0 ★');
  });

  it('keeps the post when the edit sheet is closed without saving', () => {
    bottomSheet.open.mockReturnValue({ afterDismissed: () => of(undefined) });

    button('Edit').click();
    fixture.detectChanges();

    expect(root().textContent).toContain('4.3 ★');
  });

  it('removes a deleted post, updates the average and lets the user write again', async () => {
    button('Delete').click();
    fixture.detectChanges();
    fixture.detectChanges();
    dialogButton('Yes, delete').click();
    fixture.detectChanges();
    await vi.advanceTimersByTimeAsync(500);
    await fixture.whenStable();
    fixture.detectChanges();

    const request = http.expectOne('/api/events/7/posts/11');
    expect(request.request.method).toBe('DELETE');
    request.flush(null, { status: 204, statusText: 'No Content' });
    fixture.detectChanges();

    expect(root().querySelectorAll('app-post-card')).toHaveLength(1);
    expect(root().textContent).toContain('5.0 ★');
    expect(root().textContent).toContain('from 1 post');
    expect(root().querySelector('.write-post')).not.toBeNull();
  });

  it('keeps the post and shows an error when deleting fails', async () => {
    button('Delete').click();
    fixture.detectChanges();
    fixture.detectChanges();
    dialogButton('Yes, delete').click();
    fixture.detectChanges();
    await vi.advanceTimersByTimeAsync(500);
    await fixture.whenStable();
    fixture.detectChanges();

    http.expectOne('/api/events/7/posts/11').flush({}, { status: 500, statusText: 'Server Error' });
    fixture.detectChanges();

    expect(root().querySelectorAll('app-post-card')).toHaveLength(2);
    expect(root().querySelector('.action-error')?.textContent).toContain("couldn't be deleted");
  });

  it('drops a post that was already deleted elsewhere', async () => {
    button('Delete').click();
    fixture.detectChanges();
    fixture.detectChanges();
    dialogButton('Yes, delete').click();
    fixture.detectChanges();
    await vi.advanceTimersByTimeAsync(500);
    await fixture.whenStable();
    fixture.detectChanges();

    http.expectOne('/api/events/7/posts/11').flush({}, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();

    expect(root().querySelectorAll('app-post-card')).toHaveLength(1);
    expect(root().querySelector('.action-error')).toBeNull();
  });
});
