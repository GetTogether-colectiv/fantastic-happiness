import { Component, computed, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import {
  CATEGORY_COLORS,
  CATEGORY_ICONS,
  CATEGORY_LABELS,
  EventCategory,
} from '../../../core/models/event.model';

@Component({
  selector: 'app-category-chip',
  imports: [MatIconModule],
  templateUrl: './category-chip.component.html',
  styleUrl: './category-chip.component.scss',
  host: { '[style.--category-color]': 'color()' },
})
export class CategoryChipComponent {
  readonly category = input.required<EventCategory>();
  readonly selected = input(false);

  protected readonly label = computed(() => CATEGORY_LABELS[this.category()]);
  protected readonly icon = computed(() => CATEGORY_ICONS[this.category()]);
  protected readonly color = computed(() => CATEGORY_COLORS[this.category()]);
}
