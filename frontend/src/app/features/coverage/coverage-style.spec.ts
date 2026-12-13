import { EventCategory } from '../../core/models/event.model';
import { UNVISITED_FILL_OPACITY, countyStyle, fillOpacity, summarize } from './coverage-style';

function counts(...entries: [EventCategory, number][]): Map<EventCategory, number> {
  return new Map(entries);
}

describe('coverage style', () => {
  it('picks the most attended category and totals all events', () => {
    expect(summarize(counts(['FOOD', 1], ['MUSIC', 5], ['ART', 3]))).toEqual({
      total: 9,
      dominant: 'MUSIC',
      dominantCount: 5,
    });
  });

  it('breaks ties in favor of the category listed first', () => {
    expect(summarize(counts(['ART', 2], ['FOOD', 2])).dominant).toBe('ART');
  });

  it('counts only the selected category', () => {
    const county = counts(['MUSIC', 5], ['FOOD', 1]);

    expect(summarize(county, 'FOOD')).toEqual({ total: 1, dominant: 'FOOD', dominantCount: 1 });
    expect(summarize(county, 'TECH')).toEqual({ total: 0, dominant: null, dominantCount: 0 });
  });

  it('maps the number of events to the four intensity levels', () => {
    expect([1, 2, 3, 4, 6, 7, 20].map(fillOpacity)).toEqual([0.25, 0.45, 0.45, 0.65, 0.65, 0.85, 0.85]);
  });

  it('leaves unvisited counties transparent and fills visited ones with the same color whatever the category', () => {
    const visitedFill = '#123456';
    expect(countyStyle(summarize(undefined), visitedFill).fillOpacity).toBe(UNVISITED_FILL_OPACITY);

    const tech = countyStyle(summarize(counts(['TECH', 4])), visitedFill);
    const music = countyStyle(summarize(counts(['MUSIC', 1])), visitedFill);
    expect(tech.fillColor).toBe(visitedFill);
    expect(tech.fillOpacity).toBe(0.65);
    expect(music.fillColor).toBe(visitedFill);
    expect(music.fillOpacity).toBe(0.25);
  });
});
