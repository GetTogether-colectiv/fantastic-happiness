import { Component, computed, inject, input } from '@angular/core';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { MatIconModule } from '@angular/material/icon';
import { RouterLink } from '@angular/router';
import { catchError, distinctUntilChanged, of, startWith, switchMap } from 'rxjs';
import { DEFAULT_EVENT_QUERY, EventQuery, activeSearch, sameEventQuery } from '../../../core/event-query';
import { FriendsEvent } from '../../../core/models/friend.model';
import { withOnlyAvailable } from '../../../core/services/availability-preference.service';
import { FriendsService } from '../../../core/services/friends.service';
import { LocationService } from '../../../core/services/location.service';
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
  readonly filter = input(DEFAULT_EVENT_QUERY);
  readonly onlyAvailable = input(false);

  private readonly friendsService = inject(FriendsService);
  private readonly location = inject(LocationService);

  // The row has its own ranking. Neutralize sorting before comparing queries or asking for location.
  private readonly criteria = computed(() => {
    const filter = this.filter();
    const query: EventQuery = {
      ...filter,
      q: activeSearch(filter),
      sort: 'STARTS_AT',
      direction: 'ASC',
    };
    return { query, onlyAvailable: this.onlyAvailable() };
  });

  protected readonly items = toSignal(
    toObservable(this.criteria).pipe(
      distinctUntilChanged((a, b) => {
        if (a.onlyAvailable !== b.onlyAvailable) {
          return false;
        }
        // Once location is denied, both the previous and next radius are inactive.
        return this.location.state() === 'denied'
          ? sameEventQuery({ ...a.query, radiusKm: undefined }, { ...b.query, radiusKm: undefined })
          : sameEventQuery(a.query, b.query);
      }),
      switchMap(({ query, onlyAvailable }) =>
        this.location.eventParams(query).pipe(
          // Unlike the main list, this endpoint includes ongoing events if "when" is omitted.
          switchMap((params) =>
            this.friendsService.getFriendsEvents(
              ROW_SIZE,
              withOnlyAvailable({ when: query.when, ...params }, onlyAvailable),
            ),
          ),
          startWith([] as FriendsEvent[]),
          catchError(() => of<FriendsEvent[]>([])),
        ),
      ),
    ),
    { initialValue: [] as FriendsEvent[] },
  );
}
