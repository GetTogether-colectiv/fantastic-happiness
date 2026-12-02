import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { MatIconModule } from '@angular/material/icon';
import { ActivatedRoute } from '@angular/router';
import {
  EMPTY,
  Observable,
  Subject,
  catchError,
  filter,
  finalize,
  forkJoin,
  map,
  merge,
  of,
  switchMap,
  tap,
} from 'rxjs';
import { FriendRelation } from '../../core/models/friend.model';
import {
  FRIEND_REQUEST_CANCELLED,
  FriendRequestAnswer,
  isFriendRequestAnswer,
} from '../../core/models/notification.model';
import { User } from '../../core/models/user.model';
import { AuthService } from '../../core/services/auth.service';
import { FriendsService } from '../../core/services/friends.service';
import { NotificationService } from '../../core/services/notification.service';
import { UsersService } from '../../core/services/users.service';
import { AvatarComponent } from '../../shared/components/avatar/avatar.component';
import { ErrorStateComponent } from '../../shared/components/error-state/error-state.component';
import { SkeletonCardComponent } from '../../shared/components/skeleton-card/skeleton-card.component';

type UserPageState = 'loading' | 'loaded' | 'error';

interface RelationButton {
  label: string;
  icon: string;
}

const RELATION_AFTER_ANSWER: Record<FriendRequestAnswer, FriendRelation> = {
  FRIEND_REQUEST_ACCEPTED: 'FRIENDS',
  FRIEND_REQUEST_DECLINED: 'NONE',
};

const RELATION_BUTTONS: Record<FriendRelation, RelationButton> = {
  NONE: { label: 'Add friend', icon: 'person_add' },
  REQUESTED: { label: 'Cancel request', icon: 'close' },
  INCOMING: { label: 'Accept request', icon: 'how_to_reg' },
  FRIENDS: { label: 'Friends', icon: 'check' },
};

@Component({
  selector: 'app-user-page',
  imports: [MatIconModule, AvatarComponent, ErrorStateComponent, SkeletonCardComponent],
  templateUrl: './user-page.component.html',
  styleUrl: './user-page.component.scss',
})
export class UserPageComponent {
  private readonly usersService = inject(UsersService);
  private readonly friendsService = inject(FriendsService);
  private readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly retryRequests = new Subject<void>();
  private readonly userId$ = inject(ActivatedRoute).paramMap.pipe(
    map((params) => Number(params.get('id'))),
  );
  private readonly userId = toSignal(this.userId$, { requireSync: true });

  protected readonly state = signal<UserPageState>('loading');
  protected readonly user = signal<User | null>(null);
  protected readonly relation = signal<FriendRelation | null>(null);
  protected readonly actionFailed = signal(false);
  protected readonly busy = signal(false);
  protected readonly relationButton = computed(() => {
    const relation = this.relation();
    return relation && RELATION_BUTTONS[relation];
  });

  constructor() {
    merge(this.userId$, this.retryRequests.pipe(map(() => this.userId())))
      .pipe(
        switchMap((id) => this.load(id)),
        takeUntilDestroyed(),
      )
      .subscribe();
    const notifications = inject(NotificationService);
    notifications.received$
      .pipe(
        filter(
          (notification) =>
            notification.type === FRIEND_REQUEST_CANCELLED &&
            Number(notification.payload['requesterId']) === this.userId() &&
            this.relation() === 'INCOMING',
        ),
        takeUntilDestroyed(),
      )
      .subscribe(() => this.relation.set('NONE'));
    notifications.received$
      .pipe(
        filter(
          (notification) =>
            Number(notification.payload['addresseeId']) === this.userId() &&
            this.relation() === 'REQUESTED',
        ),
        map((notification) => notification.type),
        filter(isFriendRequestAnswer),
        takeUntilDestroyed(),
      )
      .subscribe((answer) => this.relation.set(RELATION_AFTER_ANSWER[answer]));
  }

  protected retry(): void {
    this.retryRequests.next();
  }

  protected act(): void {
    if (this.busy()) return;
    if (this.relation() === 'REQUESTED') {
      this.cancelRequest();
    } else if (this.relation() === 'FRIENDS') {
      this.removeFriend();
    } else {
      this.addFriend();
    }
  }

  private removeFriend(): void {
    this.revertOnFailure(this.friendsService.removeFriend(this.userId()), 'NONE', 'FRIENDS');
  }

  private cancelRequest(): void {
    this.revertOnFailure(this.friendsService.cancelRequest(this.userId()), 'NONE', 'REQUESTED');
  }

  private revertOnFailure(
    request: Observable<void>,
    optimistic: FriendRelation,
    previous: FriendRelation,
  ): void {
    this.actionFailed.set(false);
    this.busy.set(true);
    this.relation.set(optimistic);
    request
      .pipe(
        finalize(() => this.busy.set(false)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        error: () => {
          this.relation.set(previous);
          this.actionFailed.set(true);
        },
      });
  }

  private addFriend(): void {
    const previous = this.relation();
    if (previous !== 'NONE' && previous !== 'INCOMING') return;

    this.actionFailed.set(false);
    this.busy.set(true);
    this.relation.set(previous === 'INCOMING' ? 'FRIENDS' : 'REQUESTED');
    this.friendsService
      .sendRequest(this.userId())
      .pipe(
        finalize(() => this.busy.set(false)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: (response) =>
          this.relation.set(response.status === 'ACCEPTED' ? 'FRIENDS' : 'REQUESTED'),
        error: () => {
          this.relation.set(previous);
          this.actionFailed.set(true);
        },
      });
  }

  private load(id: number) {
    this.state.set('loading');
    this.actionFailed.set(false);
    return forkJoin({
      user: this.usersService.getUser(id),
      relation: this.loadRelation(id),
    }).pipe(
      tap(({ user, relation }) => {
        this.user.set(user);
        this.relation.set(relation);
        this.state.set('loaded');
      }),
      catchError(() => {
        this.state.set('error');
        return EMPTY;
      }),
    );
  }

  private loadRelation(id: number): Observable<FriendRelation | null> {
    if (id === this.auth.currentUser()?.id) return of(null);
    return this.friendsService.getRelation(id).pipe(catchError(() => of(null)));
  }
}
