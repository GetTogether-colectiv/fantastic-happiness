import { PlannedStop } from '../../core/models/planner.model';
import { formatDuration, freeMinutesBefore, toDateInputValue, walkLabel } from './itinerary.utils';

function stop(startsAt: string, endsAt: string, walk: number | null, km: number | null): PlannedStop {
  return {
    event: {
      id: 1,
      title: 'Event',
      category: 'MUSIC',
      startsAt,
      endsAt,
      city: 'Cluj-Napoca',
      locationName: 'Somewhere',
      latitude: null,
      longitude: null,
      imageUrl: null,
      capacity: null,
      goingCount: 0,
    },
    alreadyGoing: false,
    walkMinutesFromPrevious: walk,
    distanceFromPreviousKm: km,
  };
}

describe('itinerary utils', () => {
  it('describes the walk from the previous stop', () => {
    expect(walkLabel(stop('2026-12-19T12:00:00Z', '2026-12-19T13:00:00Z', 12, 0.94))).toBe(
      '12 min walk · 0.9 km',
    );
    expect(walkLabel(stop('2026-12-19T12:00:00Z', '2026-12-19T13:00:00Z', null, null))).toBeNull();
  });

  it('counts the free time left after walking, never below zero', () => {
    const previous = stop('2026-12-19T10:00:00Z', '2026-12-19T12:00:00Z', null, null);
    expect(freeMinutesBefore(previous, stop('2026-12-19T13:00:00Z', '2026-12-19T14:00:00Z', 15, 1.2))).toBe(45);
    expect(freeMinutesBefore(previous, stop('2026-12-19T12:05:00Z', '2026-12-19T14:00:00Z', 15, 1.2))).toBe(0);
  });

  it('formats durations in hours and minutes', () => {
    expect(formatDuration(45)).toBe('45 min');
    expect(formatDuration(60)).toBe('1 h');
    expect(formatDuration(75)).toBe('1 h 15 min');
  });

  it('formats a date for date inputs', () => {
    expect(toDateInputValue(new Date(2026, 0, 5))).toBe('2026-01-05');
  });
});
