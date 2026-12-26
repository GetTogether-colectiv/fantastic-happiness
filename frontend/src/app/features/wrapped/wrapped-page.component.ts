import { Component, computed, inject, signal } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { RouterLink } from '@angular/router';
import { CATEGORY_ICONS, CATEGORY_LABELS } from '../../core/models/event.model';
import { WrappedPage } from '../../core/models/wrapped.model';
import { WrappedService } from '../../core/services/wrapped.service';
import { EventImagePipe } from '../../shared/pipes/event-image.pipe';
import { ErrorStateComponent } from '../../shared/components/error-state/error-state.component';
import { RichTextComponent } from '../../shared/components/rich-text/rich-text.component';

type Slide = { kind: 'INTRO' } | WrappedPage;

const KICKERS: Record<WrappedPage['kind'], string> = {
  MAIN_TYPE: 'Your vibe',
  NUMBERS: 'By the numbers',
  MEMORIES: 'Moments to remember',
};

@Component({
  selector: 'app-wrapped-page',
  imports: [ErrorStateComponent, EventImagePipe, MatIconModule, RichTextComponent, RouterLink],
  templateUrl: './wrapped-page.component.html',
  styleUrl: './wrapped-page.component.scss',
  host: {
    '(window:keydown.arrowRight)': 'next()',
    '(window:keydown.arrowLeft)': 'previous()',
  },
})
export class WrappedPageComponent {
  private readonly wrappedService = inject(WrappedService);

  protected readonly state = this.wrappedService.state;
  protected readonly index = signal(0);
  protected readonly categoryLabels = CATEGORY_LABELS;
  protected readonly categoryIcons = CATEGORY_ICONS;
  protected readonly kickers = KICKERS;

  protected readonly slides = computed<Slide[]>(() => {
    const state = this.state();
    return state.status === 'ready' ? [{ kind: 'INTRO' }, ...state.wrapped.pages] : [];
  });
  protected readonly current = computed(() => this.slides()[this.index()]);
  protected readonly loaded = computed(() => {
    const state = this.state();
    return state.status === 'ready' ? state.wrapped : null;
  });
  protected readonly errorMessage = computed(() => {
    const state = this.state();
    return state.status === 'error' ? state.message : '';
  });
  protected readonly isFirst = computed(() => this.index() === 0);
  protected readonly isLast = computed(() => this.index() === this.slides().length - 1);

  constructor() {
    this.wrappedService.ensure();
  }

  protected load(fresh: boolean): void {
    this.index.set(0);
    this.wrappedService.start(fresh);
  }

  protected next(): void {
    this.index.update((index) => Math.min(index + 1, this.slides().length - 1));
  }

  protected previous(): void {
    this.index.update((index) => Math.max(index - 1, 0));
  }

  protected tone(slide: Slide): string {
    return slide.kind === 'INTRO' ? 'intro' : slide.kind.toLowerCase().replace('_', '-');
  }
}
