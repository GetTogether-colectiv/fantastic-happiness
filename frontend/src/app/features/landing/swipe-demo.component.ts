import { Component } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { CategoryChipComponent } from '../../shared/components/category-chip/category-chip.component';
import { ForYouTagComponent } from '../../shared/components/for-you-tag/for-you-tag.component';

/** Two event cards; the top one is swiped away with a "Going!" stamp, over and over. */
@Component({
  selector: 'app-swipe-demo',
  imports: [CategoryChipComponent, ForYouTagComponent, MatIconModule],
  template: `
    <div class="deck">
      <div class="swipe-card back">
        <mat-icon class="picture">palette</mat-icon>
        <app-category-chip category="ART" [selected]="true" />
        <strong>Street Art Walk</strong>
        <span>Sat · 11:00</span>
      </div>
      <div class="swipe-card front">
        <mat-icon class="picture">nightlife</mat-icon>
        <app-category-chip category="NIGHTLIFE" [selected]="true" />
        <strong>Silent Disco in the Square</strong>
        <span>Fri · 22:00</span>
        <app-for-you-tag />
        <span class="stamp">Going!</span>
      </div>
    </div>
  `,
  styleUrl: './swipe-demo.component.scss',
})
export class SwipeDemoComponent {}
