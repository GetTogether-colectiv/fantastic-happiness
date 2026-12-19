import { Component } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { LandingActionsComponent } from './landing-actions.component';

@Component({
  selector: 'app-landing-closing',
  imports: [LandingActionsComponent, MatIconModule],
  template: `
    <section class="closing" aria-labelledby="closing-title">
      <div class="confetti" aria-hidden="true">
        @for (icon of icons; track icon) {
          <mat-icon [style.--x]="$index * 16 + 6 + '%'" [style.--s]="$index">{{ icon }}</mat-icon>
        }
      </div>
      <h2 id="closing-title">See you out there.</h2>
      <app-landing-actions [onDark]="true" />
    </section>
  `,
  styleUrl: './landing-closing.component.scss',
})
export class LandingClosingComponent {
  protected readonly icons = ['music_note', 'restaurant', 'park', 'palette', 'sports_soccer', 'nightlife'];
}
