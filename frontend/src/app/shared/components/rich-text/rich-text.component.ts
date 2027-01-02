import { Component, computed, input } from '@angular/core';
import { parseRichText, splitSentences } from './rich-text';

@Component({
  selector: 'app-rich-text',
  template: `@for (line of lines(); track $index) {<span
      class="line"
      [class.sentence]="bySentence()"
      [style.--line]="$index"
      >@for (segment of line; track $index) {<span
          [class.bold]="segment.bold"
          [class.italic]="segment.italic"
          [class]="segment.color ? 'color-' + segment.color : ''"
          >{{ segment.text }}</span
        >}</span
    >}`,
  styleUrl: './rich-text.component.scss',
})
export class RichTextComponent {
  readonly text = input.required<string>();
  /** Puts every sentence on its own line, so that longer texts are easier to read. */
  readonly bySentence = input(false);
  protected readonly lines = computed(() => {
    const segments = parseRichText(this.text());
    return this.bySentence() ? splitSentences(segments) : [segments];
  });
}
