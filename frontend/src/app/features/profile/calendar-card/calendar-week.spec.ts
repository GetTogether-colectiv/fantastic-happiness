import { currentCalendarWeek } from './calendar-week';

describe('currentCalendarWeek', () => {
  it('starts at local midnight on Monday and ends at the next local Monday', () => {
    expect(currentCalendarWeek(new Date(2030, 0, 7, 18, 30))).toEqual({
      from: new Date(2030, 0, 7).toISOString(),
      to: new Date(2030, 0, 14).toISOString(),
    });
  });

  it('keeps Sunday in the week starting the previous Monday across a year boundary', () => {
    expect(currentCalendarWeek(new Date(2030, 0, 6, 23, 59))).toEqual({
      from: new Date(2029, 11, 31).toISOString(),
      to: new Date(2030, 0, 7).toISOString(),
    });
  });

  it('uses local calendar midnights across the spring daylight-saving transition', () => {
    expect(currentCalendarWeek(new Date(2026, 2, 29, 12))).toEqual({
      from: new Date(2026, 2, 23).toISOString(),
      to: new Date(2026, 2, 30).toISOString(),
    });
  });
});
