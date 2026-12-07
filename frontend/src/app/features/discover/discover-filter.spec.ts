import { convertToParamMap } from '@angular/router';
import { activeSearch, parseDiscoverFilter, toEventFilter } from './discover-filter';

describe('discover filter sort', () => {
  it('reads Soonest from the URL', () => {
    expect(parseDiscoverFilter(convertToParamMap({ sort: 'soonest' })).sort).toBe('soonest');
  });

  it('treats a missing, default or unknown sort as the default', () => {
    expect(parseDiscoverFilter(convertToParamMap({})).sort).toBeUndefined();
    expect(parseDiscoverFilter(convertToParamMap({ sort: 'forYou' })).sort).toBeUndefined();
    expect(parseDiscoverFilter(convertToParamMap({ sort: 'best' })).sort).toBeUndefined();
  });

  it('asks the API for Soonest only when it is chosen', () => {
    expect(toEventFilter({ sort: 'soonest' }).sort).toBe('soonest');
    expect(toEventFilter({}).sort).toBeUndefined();
  });

  it('keeps the sort next to the other filters', () => {
    const filter = parseDiscoverFilter(convertToParamMap({ sort: 'soonest', category: 'MUSIC' }));

    expect(toEventFilter(filter)).toMatchObject({ sort: 'soonest', category: 'MUSIC' });
  });
});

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
