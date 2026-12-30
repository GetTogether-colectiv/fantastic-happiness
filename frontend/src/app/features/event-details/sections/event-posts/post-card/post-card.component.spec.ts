import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DEFAULT_OPTIONS, MatDialog, MatDialogConfig } from '@angular/material/dialog';
import { EventPost } from '../../../../../core/models/post.model';
import { AuthService } from '../../../../../core/services/auth.service';
import { PostCardComponent } from './post-card.component';

const POST: EventPost = {
  id: 12,
  userId: 2,
  eventId: 7,
  authorName: 'Iulia Dragomir',
  authorAvatar: null,
  rating: 5,
  text: 'A wonderful evening.',
  createdAt: '2026-11-12T10:00:00Z',
  photoUrls: [],
  commentCount: 3,
};

describe('PostCardComponent', () => {
  let fixture: ComponentFixture<PostCardComponent>;
  let http: HttpTestingController;
  let root: HTMLElement;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: AuthService,
          useValue: {
            currentUser: signal({ id: 1, displayName: 'Alexandra Pop', avatarUrl: null, city: null }),
          },
        },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(PostCardComponent);
    fixture.componentRef.setInput('post', POST);
    root = fixture.nativeElement;
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  const toggle = () => root.querySelector<HTMLButtonElement>('.comments-toggle')!;

  it('shows the comment count without loading the comments', () => {
    expect(toggle().textContent?.trim()).toBe('3 comments');
    expect(toggle().getAttribute('aria-expanded')).toBe('false');
    expect(root.querySelector('app-post-comments')).toBeNull();
    http.expectNone('/api/posts/12/comments');
  });

  it('uses the singular for one comment', () => {
    fixture.componentRef.setInput('post', { ...POST, commentCount: 1 });
    fixture.detectChanges();

    expect(toggle().textContent?.trim()).toBe('1 comment');
  });

  it('loads and shows the comments when expanded, and hides them again', () => {
    toggle().click();
    fixture.detectChanges();

    http.expectOne('/api/posts/12/comments').flush([]);
    fixture.detectChanges();
    expect(toggle().getAttribute('aria-expanded')).toBe('true');
    expect(root.querySelector('app-post-comments')).not.toBeNull();

    toggle().click();
    fixture.detectChanges();
    expect(root.querySelector('app-post-comments')).toBeNull();
  });

  it('updates the counter when a comment is added', () => {
    toggle().click();
    fixture.detectChanges();
    http.expectOne('/api/posts/12/comments').flush([
      { id: 1, postId: 12, userId: 1, authorName: 'A', authorAvatar: null, text: 'x', createdAt: POST.createdAt },
    ]);
    fixture.detectChanges();

    expect(toggle().textContent?.trim()).toBe('1 comment');
  });
});

describe('PostCardComponent for the signed-in author', () => {
  let fixture: ComponentFixture<PostCardComponent>;
  let root: HTMLElement;
  const edited: EventPost[] = [];
  const deleted: EventPost[] = [];

  function render(post: EventPost): void {
    vi.useFakeTimers();
    edited.length = 0;
    deleted.length = 0;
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
      ],
    });
    fixture = TestBed.createComponent(PostCardComponent);
    fixture.componentRef.setInput('post', post);
    fixture.componentInstance.editRequested.subscribe((value) => edited.push(value));
    fixture.componentInstance.deleteConfirmed.subscribe((value) => deleted.push(value));
    root = fixture.nativeElement;
    fixture.detectChanges();
  }

  afterEach(() => {
    TestBed.inject(MatDialog).closeAll();
    vi.useRealTimers();
  });

  const button = (label: string) =>
    Array.from(root.querySelectorAll<HTMLButtonElement>('button')).find(
      (item) => item.textContent?.trim() === label,
    );

  const dialogButton = (label: string) =>
    Array.from(document.querySelectorAll<HTMLButtonElement>('mat-dialog-actions button')).find(
      (item) => item.textContent?.trim() === label,
    );

  it('offers no edit or delete on the post of somebody else', () => {
    render(POST);

    expect(button('Edit')).toBeUndefined();
    expect(button('Delete')).toBeUndefined();
  });

  it('asks to edit the post', () => {
    render({ ...POST, userId: 1 });

    button('Edit')!.click();

    expect(edited).toEqual([{ ...POST, userId: 1 }]);
  });

  it('deletes only after the author confirms in the popup', async () => {
    render({ ...POST, userId: 1 });

    button('Delete')!.click();
    fixture.detectChanges();
    expect(deleted).toEqual([]);
    expect(dialogButton('Yes, delete')).toBeDefined();
    expect(button('Edit')).toBeDefined();

    dialogButton('Yes, delete')!.click();
    fixture.detectChanges();
    await vi.advanceTimersByTimeAsync(500);
    await fixture.whenStable();
    fixture.detectChanges();

    expect(deleted).toEqual([{ ...POST, userId: 1 }]);
  });

  it('keeps the post when the author changes their mind', async () => {
    render({ ...POST, userId: 1 });

    button('Delete')!.click();
    fixture.detectChanges();
    dialogButton('Keep it')!.click();
    fixture.detectChanges();
    await vi.advanceTimersByTimeAsync(500);
    await fixture.whenStable();
    fixture.detectChanges();

    expect(deleted).toEqual([]);
    expect(button('Edit')).toBeDefined();
  });

  it('disables the actions while a change is being saved', () => {
    render({ ...POST, userId: 1 });
    fixture.componentRef.setInput('busy', true);
    fixture.detectChanges();

    expect(button('Edit')!.disabled).toBe(true);
    expect(button('Delete')!.disabled).toBe(true);
  });
});
