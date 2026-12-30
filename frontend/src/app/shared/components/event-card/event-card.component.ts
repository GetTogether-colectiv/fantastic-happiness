import { Component, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { RouterLink } from '@angular/router';
import { EventSummary } from '../../../core/models/event.model';
import { EventDatePipe } from '../../pipes/event-date.pipe';
import { EventImagePipe } from '../../pipes/event-image.pipe';
import { CategoryChipComponent } from '../category-chip/category-chip.component';
import { ForYouTagComponent } from '../for-you-tag/for-you-tag.component';

@Component({
  selector: 'app-event-card',
  imports: [
    CategoryChipComponent,
    EventDatePipe,
    EventImagePipe,
    ForYouTagComponent,
    MatIconModule,
    RouterLink,
  ],
  templateUrl: './event-card.component.html',
  styleUrl: './event-card.component.scss',
})
export class EventCardComponent {
  readonly event = input.required<EventSummary>();
}
