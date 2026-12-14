import { DatePipe } from '@angular/common';
import { Component, computed, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { PlannedStop } from '../../../core/models/planner.model';
import { CompactEventCardComponent } from '../../../shared/components/compact-event-card/compact-event-card.component';
import { formatDuration, freeMinutesBefore, walkLabel } from '../itinerary.utils';

interface TimelineItem {
  stop: PlannedStop;
  walk: string | null;
  freeTime: string | null;
}

@Component({
  selector: 'app-itinerary-timeline',
  imports: [CompactEventCardComponent, DatePipe, RouterLink],
  templateUrl: './itinerary-timeline.component.html',
  styleUrl: './itinerary-timeline.component.scss',
})
export class ItineraryTimelineComponent {
  readonly stops = input.required<PlannedStop[]>();

  protected readonly items = computed<TimelineItem[]>(() =>
    this.stops().map((stop, index, stops) => {
      const freeMinutes = index ? freeMinutesBefore(stops[index - 1], stop) : 0;
      return {
        stop,
        walk: walkLabel(stop),
        freeTime: freeMinutes ? `${formatDuration(freeMinutes)} free` : null,
      };
    }),
  );
}
