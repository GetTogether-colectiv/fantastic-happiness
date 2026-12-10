import { Component, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';

@Component({
  selector: 'app-stat-tile',
  imports: [MatIconModule],
  templateUrl: './stat-tile.component.html',
  styleUrl: './stat-tile.component.scss',
})
export class StatTileComponent {
  /** A Material icon name. */
  readonly icon = input.required<string>();
  readonly value = input.required<string>();
  readonly label = input.required<string>();
  readonly comment = input<string | null>(null);
}
