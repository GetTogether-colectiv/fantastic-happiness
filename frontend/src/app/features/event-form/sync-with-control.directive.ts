import { AfterViewInit, DestroyRef, Directive, ElementRef, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NgControl } from '@angular/forms';

@Directive({ selector: 'input[appSyncWithControl]' })
export class SyncWithControlDirective implements AfterViewInit {
  private readonly ngControl = inject(NgControl);
  private readonly input = inject<ElementRef<HTMLInputElement>>(ElementRef).nativeElement;
  private readonly destroyRef = inject(DestroyRef);

  ngAfterViewInit(): void {
    this.ngControl.control?.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((value: unknown) => {
        if (this.input.ownerDocument.activeElement !== this.input) {
          this.ngControl.valueAccessor?.writeValue(value);
        }
      });
  }
}
