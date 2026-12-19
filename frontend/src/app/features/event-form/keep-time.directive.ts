import { AfterViewInit, DestroyRef, Directive, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NgControl } from '@angular/forms';
import { MatDatepickerInput } from '@angular/material/datepicker';

interface TimeOfDay {
  hours: number;
  minutes: number;
}

function isValid(value: unknown): value is Date {
  return value instanceof Date && !Number.isNaN(value.getTime());
}

function isMidnight(date: Date): boolean {
  return date.getHours() === 0 && date.getMinutes() === 0;
}

function sameDay(a: Date, b: Date): boolean {
  return a.toDateString() === b.toDateString();
}

function nextFullHour(now: Date): Date {
  const next = new Date(now);
  next.setHours(now.getHours() + 1, 0, 0, 0);
  return next;
}

/**
 * The date picker sets the time to 00:00 whenever the day changes.
 * On a date input that shares its control with a time input, this puts the time that was there back.
 * When no time was ever set, picking today gets the next full hour instead of a time that has passed.
 */
@Directive({ selector: 'input[appKeepTime]' })
export class KeepTimeDirective implements AfterViewInit {
  private readonly ngControl = inject(NgControl);
  private readonly datepicker = inject(MatDatepickerInput);
  private readonly destroyRef = inject(DestroyRef);
  private lastTime: TimeOfDay | null = null;
  private lastDay: Date | null = null;

  ngAfterViewInit(): void {
    const control = this.ngControl.control;
    this.remember(control?.value);
    control?.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((value: unknown) => {
      this.remember(value);
    });
    // Runs after the control has taken the picked date, so the time is put back on top of it.
    this.datepicker.dateInput.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => {
      const value: unknown = control?.value;
      if (!isValid(value) || !isMidnight(value)) {
        return;
      }
      if (this.lastTime) {
        const merged = new Date(value);
        merged.setHours(this.lastTime.hours, this.lastTime.minutes);
        control?.setValue(merged);
      } else if (sameDay(value, new Date())) {
        control?.setValue(nextFullHour(new Date()));
      }
    });
  }

  private remember(value: unknown): void {
    if (!isValid(value)) {
      return;
    }
    if (this.isTimeChange(value)) {
      this.lastTime = { hours: value.getHours(), minutes: value.getMinutes() };
    }
    this.lastDay = value;
  }

  /** A change of the day alone is not a time the user chose, unless it landed on a time other than 00:00. */
  private isTimeChange(value: Date): boolean {
    return !isMidnight(value) || (this.lastDay !== null && sameDay(value, this.lastDay));
  }
}
