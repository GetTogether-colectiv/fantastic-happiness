import { Component, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatIconModule } from '@angular/material/icon';
import { RouterLink } from '@angular/router';
import { catchError, of } from 'rxjs';
import { FriendsEvent } from '../../../core/models/friend.model';
import { FriendsService } from '../../../core/services/friends.service';
import { AvatarStackComponent } from '../../../shared/components/avatar-stack/avatar-stack.component';
import { EventDatePipe } from '../../../shared/pipes/event-date.pipe';
import { EventImagePipe } from '../../../shared/pipes/event-image.pipe';
import { FriendsGoingPipe } from '../../../shared/pipes/friends-going.pipe';

const ROW_SIZE = 10;

@Component({
  selector: 'app-friends-events-row',
  imports: [
    AvatarStackComponent,
    EventDatePipe,
    EventImagePipe,
    FriendsGoingPipe,
    MatIconModule,
    RouterLink,
  ],
  templateUrl: './friends-events-row.component.html',
  styleUrl: './friends-events-row.component.scss',
})
export class FriendsEventsRowComponent {
  private readonly friendsService = inject(FriendsService);

  protected readonly items = toSignal(
    this.friendsService.getFriendsEvents(ROW_SIZE).pipe(catchError(() => of<FriendsEvent[]>([]))),
    { initialValue: [] as FriendsEvent[] },
  );
}
