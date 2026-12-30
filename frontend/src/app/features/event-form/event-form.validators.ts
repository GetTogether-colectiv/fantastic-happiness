import { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';

export function toDate(instant: string): Date {
  return new Date(instant);
}

export function toInstant(date: Date): string {
  return date.toISOString();
}

const MS_PER_HOUR = 3_600_000;

export function oneHourAfter(start: Date): Date {
  return new Date(start.getTime() + MS_PER_HOUR);
}

function isValidDate(value: unknown): value is Date {
  return value instanceof Date && !Number.isNaN(value.getTime());
}

export const notBlankValidator: ValidatorFn = (
  control: AbstractControl,
): ValidationErrors | null => (String(control.value ?? '').trim() ? null : { required: true });

export const integerValidator: ValidatorFn = (
  control: AbstractControl,
): ValidationErrors | null => {
  const value: unknown = control.value;
  return value === null || value === '' || Number.isInteger(value) ? null : { integer: true };
};

export const futureDateValidator: ValidatorFn = (
  control: AbstractControl,
): ValidationErrors | null => {
  const value: unknown = control.value;
  if (!isValidDate(value)) {
    return null;
  }
  return value.getTime() > Date.now() ? null : { pastDate: true };
};

export const endAfterStartValidator: ValidatorFn = (
  group: AbstractControl,
): ValidationErrors | null => {
  const start: unknown = group.get('startsAt')?.value;
  const end: unknown = group.get('endsAt')?.value;
  if (!isValidDate(start) || !isValidDate(end)) {
    return null;
  }
  return end.getTime() > start.getTime() ? null : { endBeforeStart: true };
};
