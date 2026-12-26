import { DecimalPipe } from '@angular/common';
import { Component, ElementRef, computed, effect, inject, input, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';
import { MatBottomSheet, MatBottomSheetModule } from '@angular/material/bottom-sheet';
import { ActivatedRoute, Router } from '@angular/router';
import { take } from 'rxjs';
import { refreshEvery } from '../../../../core/live-refresh';
import { EventDetails } from '../../../../core/models/event.model';
import { EventPost, EventPostsResponse } from '../../../../core/models/post.model';
import { ParticipationStatus } from '../../../../core/models/participation.model';
import { AuthService } from '../../../../core/services/auth.service';
import { ParticipationService } from '../../../../core/services/participation.service';
import { PostsService } from '../../../../core/services/posts.service';
import { ErrorStateComponent } from '../../../../shared/components/error-state/error-state.component';
import { StarRatingComponent } from '../../../../shared/components/star-rating/star-rating.component';
import { PostCardComponent } from './post-card/post-card.component';
import { PostFormComponent } from './post-form/post-form.component';

const HTTP_NOT_FOUND = 404;

type PostsState =
  | { status: 'loading' }
  | { status: 'error' }
  | { status: 'loaded'; response: EventPostsResponse };

@Component({
  selector: 'app-event-posts',
  imports: [
    DecimalPipe,
    ErrorStateComponent,
    MatBottomSheetModule,
    PostCardComponent,
    StarRatingComponent,
  ],
  templateUrl: './event-posts.component.html',
  styleUrl: './event-posts.component.scss',
})
export class EventPostsComponent {
  readonly event = input.required<EventDetails>();
  private readonly posts = inject(PostsService);
  private readonly participation = inject(ParticipationService);
  private readonly auth = inject(AuthService);
  private readonly bottomSheet = inject(MatBottomSheet);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly retryCount = signal(0);
  private readonly participationStatus = signal<ParticipationStatus | null>(null);
  private readonly queryParams = toSignal(this.route.queryParamMap, {
    initialValue: this.route.snapshot.queryParamMap,
  });
  private readonly fragment = toSignal(this.route.fragment, {
    initialValue: this.route.snapshot.fragment,
  });
  private readonly autoOpenedFor = signal<number | null>(null);
  private readonly scrolledToPostsFor = signal<number | null>(null);
  private sheetOpen = false;
  private changes = 0;

  protected readonly state = signal<PostsState>({ status: 'loading' });
  protected readonly busyPostId = signal<number | null>(null);
  protected readonly actionError = signal<string | null>(null);
  protected readonly canWrite = computed(() => {
    const currentUserId = this.auth.currentUser()?.id;
    const state = this.state();
    return (
      currentUserId !== undefined &&
      this.participationStatus() === 'GOING' &&
      state.status === 'loaded' &&
      !state.response.posts.some((post) => post.userId === currentUserId)
    );
  });

  constructor() {
    effect((onCleanup) => {
      const eventId = this.event().id;
      this.retryCount();
      this.state.set({ status: 'loading' });
      this.participationStatus.set(null);
      const postsRequest = this.posts.getPosts(eventId).subscribe({
        next: (response) => this.state.set({ status: 'loaded', response }),
        error: () => this.state.set({ status: 'error' }),
      });
      const participationRequest = this.participation.getParticipation(eventId).subscribe({
        next: (response) => this.participationStatus.set(response.status),
        error: () => this.participationStatus.set(null),
      });
      const refresh = refreshEvery(
        () => this.posts.getPosts(eventId),
        () => this.changes,
      ).subscribe(({ value, changesBefore }) => {
        if (changesBefore === this.changes && this.state().status === 'loaded') {
          this.state.set({ status: 'loaded', response: value });
        }
      });
      onCleanup(() => {
        postsRequest.unsubscribe();
        participationRequest.unsubscribe();
        refresh.unsubscribe();
      });
    });

    effect(() => {
      const eventId = this.event().id;
      if (
        this.queryParams().get('write') === '1' &&
        this.canWrite() &&
        this.autoOpenedFor() !== eventId
      ) {
        this.autoOpenedFor.set(eventId);
        this.openForm(true);
      }
    });

    effect(() => {
      const eventId = this.event().id;
      if (
        this.fragment() === 'posts' &&
        this.state().status === 'loaded' &&
        this.scrolledToPostsFor() !== eventId
      ) {
        this.scrolledToPostsFor.set(eventId);
        this.host.nativeElement.scrollIntoView({ behavior: 'smooth', block: 'start' });
      }
    });
  }

  protected retry(): void {
    this.retryCount.update((count) => count + 1);
  }

  protected openForm(fromQueryParam = false): void {
    if (!this.canWrite() || this.sheetOpen) {
      return;
    }
    this.sheetOpen = true;
    if (fromQueryParam) {
      void this.router.navigate([], {
        relativeTo: this.route,
        queryParams: { write: null },
        queryParamsHandling: 'merge',
        replaceUrl: true,
      });
    }
    this.bottomSheet
      .open<PostFormComponent, { eventId: number }, EventPost>(PostFormComponent, {
        data: { eventId: this.event().id },
        panelClass: 'post-form-sheet',
      })
      .afterDismissed()
      .pipe(take(1))
      .subscribe((post) => {
        this.sheetOpen = false;
        if (post) {
          this.prepend(post);
        }
      });
  }

  protected editPost(post: EventPost): void {
    if (this.sheetOpen || this.busyPostId() !== null) {
      return;
    }
    this.sheetOpen = true;
    this.actionError.set(null);
    this.bottomSheet
      .open<PostFormComponent, { eventId: number; post: EventPost }, EventPost>(PostFormComponent, {
        data: { eventId: this.event().id, post },
        panelClass: 'post-form-sheet',
      })
      .afterDismissed()
      .pipe(take(1))
      .subscribe((updated) => {
        this.sheetOpen = false;
        if (updated) {
          this.replace(updated);
        }
      });
  }

  protected deletePost(post: EventPost): void {
    if (this.busyPostId() !== null) {
      return;
    }
    this.busyPostId.set(post.id);
    this.actionError.set(null);
    this.posts.deletePost(post.eventId, post.id).subscribe({
      next: () => {
        this.busyPostId.set(null);
        this.remove(post.id);
      },
      error: (error: HttpErrorResponse) => {
        this.busyPostId.set(null);
        // The post is already gone (deleted elsewhere), so the list only has to catch up.
        if (error.status === HTTP_NOT_FOUND) {
          this.remove(post.id);
          return;
        }
        this.actionError.set("The post couldn't be deleted. Please try again.");
      },
    });
  }

  private prepend(post: EventPost): void {
    this.changeList((posts) =>
      posts.some((item) => item.id === post.id) ? posts : [post, ...posts],
    );
  }

  /** Keeps the comments and photos the list already has when the edit answer is the only change. */
  private replace(post: EventPost): void {
    this.changeList((posts) => posts.map((item) => (item.id === post.id ? post : item)));
  }

  private remove(postId: number): void {
    this.changeList((posts) => posts.filter((item) => item.id !== postId));
  }

  private changeList(change: (posts: EventPost[]) => EventPost[]): void {
    this.changes++;
    this.state.update((state) => {
      if (state.status !== 'loaded') {
        return state;
      }
      const posts = change(state.response.posts);
      const averageRating = posts.length
        ? Math.round((posts.reduce((sum, item) => sum + item.rating, 0) / posts.length) * 10) / 10
        : null;
      return { status: 'loaded', response: { averageRating, count: posts.length, posts } };
    });
  }
}
