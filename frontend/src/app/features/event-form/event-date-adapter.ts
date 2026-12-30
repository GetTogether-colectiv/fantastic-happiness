import { Injectable } from '@angular/core';
import { MatDateFormats, NativeDateAdapter } from '@angular/material/core';

export const EVENT_DATE_LOCALE = 'en-GB';

/** Dates read and shown as DD/MM/YYYY and times as 24-hour HH:mm. */
export const EVENT_DATE_FORMATS: MatDateFormats = {
  parse: { dateInput: null, timeInput: null },
  display: {
    dateInput: { day: '2-digit', month: '2-digit', year: 'numeric' },
    timeInput: { hour: '2-digit', minute: '2-digit', hour12: false },
    monthYearLabel: { year: 'numeric', month: 'short' },
    dateA11yLabel: { day: 'numeric', month: 'long', year: 'numeric' },
    monthYearA11yLabel: { year: 'numeric', month: 'long' },
    timeOptionLabel: { hour: '2-digit', minute: '2-digit', hour12: false },
  },
};

const DAY_MONTH_YEAR = /^\s*(\d{1,2})[\s./-]+(\d{1,2})[\s./-]+(\d{4})\s*$/;

/**
 * The native adapter reads typed dates as MM/DD/YYYY.
 * This one reads them day first, with a space, dot, dash or slash between the parts.
 */
@Injectable()
export class EventDateAdapter extends NativeDateAdapter {
  override parse(value: unknown, parseFormat?: unknown): Date | null {
    if (typeof value !== 'string') {
      return super.parse(value, parseFormat);
    }
    if (!value.trim()) {
      return null;
    }
    const parts = DAY_MONTH_YEAR.exec(value);
    if (!parts) {
      return this.invalid();
    }
    const [, day, month, year] = parts.map(Number);
    try {
      return this.createDate(year, month - 1, day);
    } catch {
      return this.invalid();
    }
  }
}
