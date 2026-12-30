import { Component } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { CategoryChipComponent } from '../../shared/components/category-chip/category-chip.component';

/** Filters and a day plan that fills in line by line. */
@Component({
  selector: 'app-plan-demo',
  imports: [CategoryChipComponent, MatIconModule],
  template: `
    <div class="plan">
      <div class="filters">
        <app-category-chip category="MUSIC" [selected]="true" />
        <app-category-chip category="FOOD" />
        <app-category-chip category="OUTDOORS" />
      </div>
      <ol>
        @for (stop of stops; track stop.time) {
          <li [style.--d]="$index">
            <time>{{ stop.time }}</time>
            <span><mat-icon>{{ stop.icon }}</mat-icon> {{ stop.name }}</span>
          </li>
        }
      </ol>
    </div>
  `,
  styleUrl: './plan-demo.component.scss',
})
export class PlanDemoComponent {
  protected readonly stops = [
    { time: '10:00', icon: 'local_cafe', name: 'Coffee at the Central Park' },
    { time: '13:00', icon: 'restaurant', name: 'Street Food Weekend' },
    { time: '16:30', icon: 'palette', name: 'Street Art Walk' },
    { time: '20:00', icon: 'music_note', name: 'Jazz in the Park' },
  ];
}
