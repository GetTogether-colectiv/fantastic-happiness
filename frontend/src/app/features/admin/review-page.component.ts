import { Component } from '@angular/core';
import { EmptyStateComponent } from '../../shared/components/empty-state/empty-state.component';

@Component({
  selector: 'app-review-page',
  imports: [EmptyStateComponent],
  template: `<app-empty-state icon="fact_check" title="Nothing to review yet" />`,
})
export class ReviewPageComponent {}
