import { TestBed } from '@angular/core/testing';
import { EventDateAdapter } from './event-date-adapter';

describe('EventDateAdapter', () => {
  const adapter = TestBed.runInInjectionContext(() => new EventDateAdapter());

  it('reads a typed date day first', () => {
    expect(adapter.parse('05/03/2030')).toEqual(new Date(2030, 2, 5));
    expect(adapter.parse('5 3 2030')).toEqual(new Date(2030, 2, 5));
    expect(adapter.parse('5.3.2030')).toEqual(new Date(2030, 2, 5));
    expect(adapter.parse('05-03-2030')).toEqual(new Date(2030, 2, 5));
  });

  it('treats empty input as no date and nonsense as an invalid one', () => {
    expect(adapter.parse('  ')).toBeNull();
    expect(adapter.isValid(adapter.parse('tomorrow') as Date)).toBe(false);
    expect(adapter.isValid(adapter.parse('31/02/2030') as Date)).toBe(false);
    expect(adapter.isValid(adapter.parse('1/13/2030') as Date)).toBe(false);
  });

  it('shows a date as DD/MM/YYYY', () => {
    adapter.setLocale('en-GB');

    expect(adapter.format(new Date(2030, 2, 5), { day: '2-digit', month: '2-digit', year: 'numeric' })).toBe(
      '05/03/2030',
    );
  });
});
