import { AfterViewInit, Directive, ElementRef, NgZone, OnDestroy, inject, input } from '@angular/core';

export type ScrollProgressMode = 'leave' | 'read' | 'travel';

function clamp(value: number): number {
  return Math.min(1, Math.max(0, value));
}

/**
 * Sets --progress (0 to 1) on the element while the page scrolls, and the styles decide what it moves.
 * leave: how far the element has scrolled out of the top. read: how far the element has been read.
 * travel: how far the page has travelled along the element.
 */
@Directive({
  selector: '[appScrollProgress]',
  host: { '(window:scroll)': 'queueUpdate()', '(window:resize)': 'queueUpdate()' },
})
export class ScrollProgressDirective implements AfterViewInit, OnDestroy {
  readonly mode = input.required<ScrollProgressMode>({ alias: 'appScrollProgress' });
  private readonly element = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
  private readonly zone = inject(NgZone);
  private frame = 0;

  ngAfterViewInit(): void {
    this.update();
  }

  ngOnDestroy(): void {
    cancelAnimationFrame(this.frame);
  }

  protected queueUpdate(): void {
    if (this.frame) {
      return;
    }
    this.zone.runOutsideAngular(() => {
      this.frame = requestAnimationFrame(() => {
        this.frame = 0;
        this.update();
      });
    });
  }

  private update(): void {
    const viewport = window.innerHeight;
    const { top, height } = this.element.getBoundingClientRect();
    const progress = {
      leave: -top / height,
      read: (viewport * 0.8 - top) / (height + viewport * 0.25),
      travel: (viewport * 0.55 - top) / height,
    }[this.mode()];
    this.element.style.setProperty('--progress', String(clamp(progress)));
  }
}
