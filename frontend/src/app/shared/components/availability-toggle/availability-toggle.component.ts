import { Component, computed, inject, input, output } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatIcon } from '@angular/material/icon';
import { RouterLink } from '@angular/router';
import { catchError, map, of } from 'rxjs';
import { AvailabilityPreferenceService } from '../../../core/services/availability-preference.service';
import { CalendarService } from '../../../core/services/calendar.service';

/**
 * "Only when I'm free" switch, shown only with a connected calendar. Without one it can show a
 * dismissible hint that links to Profile instead.
 */
@Component({
  selector: 'app-availability-toggle',
  imports: [MatIcon, RouterLink],
  templateUrl: './availability-toggle.component.html',
  styleUrl: './availability-toggle.component.scss',
})
export class AvailabilityToggleComponent {
  private readonly preference = inject(AvailabilityPreferenceService);

  readonly checked = input(false);
  readonly disabled = input(false);
  readonly hiddenCount = input(0);
  readonly calendarUnavailable = input(false);
  /** Show the connect hint to users without a calendar. */
  readonly connectHint = input(false);
  readonly checkedChange = output<boolean>();

  /** Undefined while loading; a failed check hides both the switch and the hint. */
  protected readonly connected = toSignal(
    inject(CalendarService)
      .getStatus()
      .pipe(
        map((status) => status.connected),
        catchError(() => of(null)),
      ),
  );
  protected readonly showHint = computed(
    () => this.connectHint() && this.connected() === false && !this.preference.hintDismissed(),
  );
  protected readonly hiddenLabel = computed(() => {
    const count = this.hiddenCount();
    return `${count} ${count === 1 ? 'event' : 'events'} hidden because you're busy`;
  });

  protected toggle(target: EventTarget | null): void {
    this.checkedChange.emit((target as HTMLInputElement).checked);
  }

  protected dismissHint(): void {
    this.preference.dismissHint();
  }
}
