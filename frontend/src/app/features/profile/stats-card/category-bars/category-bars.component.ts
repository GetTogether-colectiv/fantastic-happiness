import { Component, computed, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import {
  CATEGORY_ICONS,
  CATEGORY_LABELS,
  EventCategory,
} from '../../../../core/models/event.model';

interface CategoryBar {
  category: EventCategory;
  label: string;
  icon: string;
  count: number;
  widthPercent: number;
}

@Component({
  selector: 'app-category-bars',
  imports: [MatIconModule],
  templateUrl: './category-bars.component.html',
  styleUrl: './category-bars.component.scss',
})
export class CategoryBarsComponent {
  readonly counts = input.required<Partial<Record<EventCategory, number>>>();

  protected readonly bars = computed((): CategoryBar[] => {
    const entries = Object.entries(this.counts()) as [EventCategory, number][];
    const max = Math.max(...entries.map(([, count]) => count));
    return entries
      .filter(([, count]) => count > 0)
      .sort(([, a], [, b]) => b - a) // stable, so ties keep the backend's order (most recent first)
      .map(([category, count]) => ({
        category,
        label: CATEGORY_LABELS[category],
        icon: CATEGORY_ICONS[category],
        count,
        widthPercent: (count / max) * 100,
      }));
  });
}
