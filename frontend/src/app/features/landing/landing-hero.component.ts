import { Component } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { CategoryChipComponent } from '../../shared/components/category-chip/category-chip.component';
import { LandingActionsComponent } from './landing-actions.component';
import { LandingMapComponent } from './landing-map.component';
import { ScrollProgressDirective } from './scroll-progress.directive';

@Component({
  selector: 'app-landing-hero',
  imports: [
    CategoryChipComponent,
    LandingActionsComponent,
    LandingMapComponent,
    MatIconModule,
    ScrollProgressDirective,
  ],
  templateUrl: './landing-hero.component.html',
  styleUrl: './landing-hero.component.scss',
})
export class LandingHeroComponent {
  protected readonly mottoWords = 'FOMO is a past fear with us'.split(' ');
}
