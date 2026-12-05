import { Component, input } from '@angular/core';

@Component({
  selector: 'app-stat-tile',
  templateUrl: './stat-tile.component.html',
  styleUrl: './stat-tile.component.scss',
})
export class StatTileComponent {
  readonly emoji = input.required<string>();
  readonly value = input.required<string>();
  readonly label = input.required<string>();
  readonly comment = input<string | null>(null);
}
