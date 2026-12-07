import { Component, computed, inject, input } from '@angular/core';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { MatBottomSheet } from '@angular/material/bottom-sheet';
import { catchError, distinctUntilChanged, map, of, startWith, switchMap } from 'rxjs';
import { EventDetails } from '../../../../core/models/event.model';
import { User } from '../../../../core/models/user.model';
import { FriendsService } from '../../../../core/services/friends.service';
import { AvatarStackComponent } from '../../../../shared/components/avatar-stack/avatar-stack.component';
import { FriendsGoingSheetComponent, FriendsGoingSheetData } from './friends-going-sheet.component';
import { friendsGoingText } from './friends-going-text';

@Component({
  selector: 'app-event-friends',
  imports: [AvatarStackComponent],
  templateUrl: './event-friends.component.html',
  styleUrl: './event-friends.component.scss',
})
export class EventFriendsComponent {
  readonly event = input.required<EventDetails>();
  private readonly friendsService = inject(FriendsService);
  private readonly bottomSheet = inject(MatBottomSheet);

  protected readonly friends = toSignal(
    toObservable(this.event).pipe(
      map((event) => event.id),
      distinctUntilChanged(),
      switchMap((eventId) =>
        this.friendsService.getFriendsGoing(eventId).pipe(
          catchError(() => of<User[]>([])),
          startWith<User[]>([]),
        ),
      ),
    ),
    { initialValue: [] as User[] },
  );
  protected readonly text = computed(() =>
    friendsGoingText(this.friends().map((friend) => friend.displayName)),
  );

  protected openList(): void {
    this.bottomSheet.open<FriendsGoingSheetComponent, FriendsGoingSheetData>(
      FriendsGoingSheetComponent,
      { data: { friends: this.friends() }, panelClass: 'friends-going-sheet' },
    );
  }
}
