import { Component, computed, input } from '@angular/core';
import { parseRichText } from './rich-text';

@Component({
  selector: 'app-rich-text',
  template: `@for (segment of segments(); track $index) {<span
      [class.bold]="segment.bold"
      [class.italic]="segment.italic"
      [class]="segment.color ? 'color-' + segment.color : ''"
      >{{ segment.text }}</span
    >}`,
  styleUrl: './rich-text.component.scss',
})
export class RichTextComponent {
  readonly text = input.required<string>();
  protected readonly segments = computed(() => parseRichText(this.text()));
}
