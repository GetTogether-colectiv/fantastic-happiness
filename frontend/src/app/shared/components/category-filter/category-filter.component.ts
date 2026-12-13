import { Component, input, output } from '@angular/core';
import { EVENT_CATEGORIES, EventCategory } from '../../../core/models/event.model';
import { DragScrollDirective } from '../../directives/drag-scroll.directive';
import { CategoryChipComponent } from '../category-chip/category-chip.component';

@Component({
  selector: 'app-category-filter',
  imports: [CategoryChipComponent, DragScrollDirective],
  templateUrl: './category-filter.component.html',
  styleUrl: './category-filter.component.scss',
})
export class CategoryFilterComponent {
  readonly selected = input<EventCategory[]>([]);
  readonly selectedChange = output<EventCategory[]>();

  protected readonly categories = EVENT_CATEGORIES;

  protected isSelected(category: EventCategory): boolean {
    return this.selected().includes(category);
  }

  protected toggle(category: EventCategory): void {
    this.selectedChange.emit(
      this.isSelected(category)
        ? this.selected().filter((selected) => selected !== category)
        : [...this.selected(), category],
    );
  }

  protected clear(): void {
    this.selectedChange.emit([]);
  }
}
