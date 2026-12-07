import { Component, input, output } from '@angular/core';
import { EVENT_SORTS, EventSort, SORT_LABELS } from '../../../core/models/event.model';

@Component({
  selector: 'app-sort-switch',
  templateUrl: './sort-switch.component.html',
  styleUrl: './sort-switch.component.scss',
})
export class SortSwitchComponent {
  readonly sort = input.required<EventSort>();
  readonly sortChange = output<EventSort>();

  protected readonly options = EVENT_SORTS.map((value) => ({ value, label: SORT_LABELS[value] }));

  protected select(sort: EventSort): void {
    if (sort !== this.sort()) {
      this.sortChange.emit(sort);
    }
  }
}
