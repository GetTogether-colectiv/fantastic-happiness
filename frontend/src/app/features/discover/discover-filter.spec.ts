import { convertToParamMap } from '@angular/router';
import { activeSearch, parseDiscoverFilter, toEventFilter } from './discover-filter';

describe('discover filter search', () => {
  it('reads the search from the URL without surrounding spaces', () => {
    expect(parseDiscoverFilter(convertToParamMap({ q: '  jazz brunch ' })).q).toBe('jazz brunch');
  });

  it('treats a missing or blank search as no search', () => {
    expect(parseDiscoverFilter(convertToParamMap({})).q).toBeUndefined();
    expect(parseDiscoverFilter(convertToParamMap({ q: '   ' })).q).toBeUndefined();
  });

  it('keeps the other filters next to the search', () => {
    const filter = parseDiscoverFilter(
      convertToParamMap({ q: 'jazz', category: 'MUSIC', from: '2999-01-01' }),
    );

    expect(filter).toMatchObject({ q: 'jazz', category: 'MUSIC', from: '2999-01-01' });
    expect(toEventFilter(filter)).toMatchObject({ q: 'jazz', category: 'MUSIC' });
  });

  it('ignores a search shorter than 2 characters', () => {
    expect(activeSearch({ q: 'j' })).toBeUndefined();
    expect(activeSearch({ q: 'ja' })).toBe('ja');
    expect(toEventFilter({ q: 'j' }).q).toBeUndefined();
    expect(toEventFilter({ q: 'ja' }).q).toBe('ja');
  });
});
