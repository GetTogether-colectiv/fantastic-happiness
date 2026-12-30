import { FormControl, FormGroup } from '@angular/forms';
import {
  endAfterStartValidator,
  futureDateValidator,
  integerValidator,
  notBlankValidator,
  oneHourAfter,
  toDate,
  toInstant,
} from './event-form.validators';

const PAST = new Date('2000-01-01T10:00:00');
const FUTURE = new Date('2999-01-01T10:00:00');
const LATER = new Date('2999-01-01T12:00:00');

describe('event form validators', () => {
  it('rejects a start in the past and accepts a future or empty one', () => {
    expect(futureDateValidator(new FormControl(PAST))).toEqual({ pastDate: true });
    expect(futureDateValidator(new FormControl(FUTURE))).toBeNull();
    expect(futureDateValidator(new FormControl(null))).toBeNull();
  });

  it('requires the end to be after the start', () => {
    const group = (startsAt: Date | null, endsAt: Date | null) =>
      new FormGroup({ startsAt: new FormControl(startsAt), endsAt: new FormControl(endsAt) });

    expect(endAfterStartValidator(group(FUTURE, LATER))).toBeNull();
    expect(endAfterStartValidator(group(LATER, FUTURE))).toEqual({ endBeforeStart: true });
    expect(endAfterStartValidator(group(FUTURE, FUTURE))).toEqual({ endBeforeStart: true });
    expect(endAfterStartValidator(group(FUTURE, null))).toBeNull();
  });

  it('rejects blank text', () => {
    expect(notBlankValidator(new FormControl('   '))).toEqual({ required: true });
    expect(notBlankValidator(new FormControl(null))).toEqual({ required: true });
    expect(notBlankValidator(new FormControl(' Party '))).toBeNull();
  });

  it('accepts only whole numbers or an empty capacity', () => {
    expect(integerValidator(new FormControl(null))).toBeNull();
    expect(integerValidator(new FormControl(12))).toBeNull();
    expect(integerValidator(new FormControl(2.5))).toEqual({ integer: true });
  });

  it('converts between instants and dates', () => {
    const instant = '2999-01-01T10:30:00.000Z';

    expect(toInstant(toDate(instant))).toBe(instant);
  });

  it('puts the end one hour after the start, across midnight too', () => {
    expect(oneHourAfter(new Date(2999, 0, 1, 10, 0))).toEqual(new Date(2999, 0, 1, 11, 0));
    expect(oneHourAfter(new Date(2999, 0, 1, 23, 30))).toEqual(new Date(2999, 0, 2, 0, 30));
  });
});
