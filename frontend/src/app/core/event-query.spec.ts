import { convertToParamMap } from '@angular/router';
import {
  DEFAULT_EVENT_QUERY,
  activeSearch,
  EventQuery,
  filterChips,
  forMode,
  needsLocation,
  parseEventQuery,
  resetFilters,
  toEventParams,
  toQueryParams,
  withoutChip,
} from './event-query';

function fromUrl(params: Record<string, string>): EventQuery {
  return parseEventQuery(convertToParamMap(params));
}

function toUrl(query: EventQuery): Record<string, string> {
  return Object.fromEntries(
    Object.entries(toQueryParams(query)).filter((entry): entry is [string, string] => entry[1] !== null),
  );
}

describe('event query', () => {
  const FULL: EventQuery = {
    q: 'jazz',
    categories: ['MUSIC', 'TECH'],
    city: 'Cluj-Napoca',
    when: 'HAPPENING_NOW',
    from: '2026-12-01',
    to: '2026-12-31',
    hasFreeSpots: true,
    hideJoined: false,
    radiusKm: 10,
    sort: 'PARTICIPANTS',
    direction: 'ASC',
  };

  it('is the default for an empty URL', () => {
    expect(fromUrl({})).toEqual({ ...DEFAULT_EVENT_QUERY, q: undefined, city: undefined });
  });

  it('survives a round trip through the URL', () => {
    expect(fromUrl(toUrl(FULL))).toEqual(FULL);
  });

  it('leaves defaults out of the URL', () => {
    expect(toUrl(DEFAULT_EVENT_QUERY)).toEqual({});
    expect(toUrl({ ...DEFAULT_EVENT_QUERY, sort: 'STARTS_AT', direction: 'ASC' })).toEqual({
      sort: 'STARTS_AT',
    });
    expect(toUrl({ ...DEFAULT_EVENT_QUERY, sort: 'PUBLISHED', direction: 'DESC' })).toEqual({ sort: 'PUBLISHED' });
    expect(toUrl({ ...DEFAULT_EVENT_QUERY, sort: 'PUBLISHED', direction: 'ASC' })).toEqual({
      sort: 'PUBLISHED',
      dir: 'ASC',
    });
  });

  it('uses the default direction of the sort when the URL has none', () => {
    expect(fromUrl({ sort: 'FILL_RATE' }).direction).toBe('DESC');
    expect(fromUrl({ sort: 'DISTANCE' }).direction).toBe('ASC');
  });

  it('ignores the direction when the events are ranked for the user', () => {
    expect(fromUrl({ sort: 'FOR_YOU', dir: 'ASC' }).direction).toBe('DESC');
    expect(fromUrl({ dir: 'ASC' }).direction).toBe('DESC');
    expect(fromUrl({ sort: 'STARTS_AT', dir: 'DESC' }).direction).toBe('DESC');
  });

  it('ignores values it does not know', () => {
    const query = fromUrl({
      categories: 'MUSIC,NOPE',
      when: 'SOMETIME',
      sort: 'LUCK',
      dir: 'UP',
      radius: '7',
      from: '2026-13-45',
      free: 'yes',
    });

    expect(query).toEqual({ ...DEFAULT_EVENT_QUERY, categories: ['MUSIC'] });
  });

  it('asks the URL to drop parameters that went back to their default', () => {
    expect(toQueryParams(DEFAULT_EVENT_QUERY)).toEqual({
      q: null,
      categories: null,
      city: null,
      when: null,
      from: null,
      to: null,
      free: null,
      joined: null,
      radius: null,
      sort: null,
      dir: null,
    });
  });

  describe('API parameters', () => {
    it('asks for the events that suit the user by default', () => {
      expect(toEventParams(DEFAULT_EVENT_QUERY)).toEqual({ sort: 'FOR_YOU' });
    });

    it('leaves the start order out, since the API has it by default', () => {
      expect(
        toEventParams({ ...DEFAULT_EVENT_QUERY, sort: 'STARTS_AT', direction: 'ASC' }),
      ).toEqual({});
    });

    it('sends every filter, with the last day running until its end', () => {
      const params = toEventParams(FULL, { latitude: 46.77, longitude: 23.6 });

      expect(params).toMatchObject({
        q: 'jazz',
        categories: ['MUSIC', 'TECH'],
        city: 'Cluj-Napoca',
        when: 'HAPPENING_NOW',
        hasFreeSpots: 'true',
        hideJoined: 'false',
        latitude: '46.77',
        longitude: '23.6',
        radiusKm: '10',
        sort: 'PARTICIPANTS',
        direction: 'ASC',
      });
      expect(new Date(params['from'] as string).getTime()).toBe(new Date(2026, 11, 1).getTime());
      expect(new Date(params['to'] as string).getTime()).toBe(new Date(2026, 11, 31, 23, 59, 59, 999).getTime());
    });

    it('leaves distance out when the location is unknown', () => {
      const params = toEventParams({ ...FULL, sort: 'DISTANCE', direction: 'ASC' });

      expect(params['radiusKm']).toBeUndefined();
      expect(params['latitude']).toBeUndefined();
      expect(params['sort']).toBeUndefined();
    });

    it('tells which queries need the location', () => {
      expect(needsLocation(DEFAULT_EVENT_QUERY)).toBe(false);
      expect(needsLocation({ ...DEFAULT_EVENT_QUERY, radiusKm: 5 })).toBe(true);
      expect(needsLocation({ ...DEFAULT_EVENT_QUERY, sort: 'DISTANCE' })).toBe(true);
    });
  });

  describe('search', () => {
    it('reads the search without surrounding spaces', () => {
      expect(fromUrl({ q: '  jazz brunch ' }).q).toBe('jazz brunch');
    });

    it('treats a blank search as no search', () => {
      expect(fromUrl({ q: '   ' }).q).toBeUndefined();
    });

    it('ignores a search shorter than 2 characters', () => {
      expect(activeSearch({ q: 'j' })).toBeUndefined();
      expect(activeSearch({ q: 'ja' })).toBe('ja');
      expect(toEventParams({ ...DEFAULT_EVENT_QUERY, q: 'j' })['q']).toBeUndefined();
      expect(toEventParams({ ...DEFAULT_EVENT_QUERY, q: 'ja' })['q']).toBe('ja');
    });
  });

  describe('per page', () => {
    it('keeps past and all events out of the swipe stack', () => {
      expect(forMode({ ...FULL, when: 'PAST' }, 'swipe').when).toBe('UPCOMING');
      expect(forMode({ ...FULL, when: 'ALL' }, 'swipe').when).toBe('UPCOMING');
      expect(forMode({ ...FULL, when: 'HAPPENING_NOW' }, 'swipe').when).toBe('HAPPENING_NOW');
    });

    it.each(['discover', 'map', 'swipe'] as const)('can show joined events on %s', (mode) => {
      expect(forMode(FULL, mode).hideJoined).toBe(false);
      expect(forMode(DEFAULT_EVENT_QUERY, mode).hideJoined).toBe(true);
    });

    it('drops the sorting on the map', () => {
      const query = forMode(FULL, 'map');

      expect(query.sort).toBe('STARTS_AT');
      expect(query.direction).toBe('ASC');
      expect(query.categories).toEqual(FULL.categories);
    });

    it('shows the map by start time even for the default query', () => {
      expect(forMode(DEFAULT_EVENT_QUERY, 'map')).toMatchObject({
        sort: 'STARTS_AT',
        direction: 'ASC',
      });
    });

    it('changes nothing on Discover', () => {
      expect(forMode(FULL, 'discover')).toBe(FULL);
    });
  });

  describe('chips', () => {
    it('shows one chip per active filter, and says whether joined events are hidden', () => {
      expect(filterChips({ ...DEFAULT_EVENT_QUERY, hideJoined: false }, 'discover')).toEqual([]);
      expect(filterChips(DEFAULT_EVENT_QUERY, 'discover')).toEqual([
        { id: 'joined', label: 'Joined events hidden' },
      ]);
      expect(filterChips(FULL, 'discover').map((chip) => chip.id)).toEqual([
        'category:MUSIC',
        'category:TECH',
        'city',
        'when',
        'dates',
        'free',
        'radius',
        'sort',
      ]);
    });

    it('shows a chip when the start order is chosen instead of the default', () => {
      const query: EventQuery = { ...DEFAULT_EVENT_QUERY, sort: 'STARTS_AT', direction: 'ASC' };

      expect(filterChips(query, 'discover').map((chip) => chip.label)).toEqual([
        'Joined events hidden',
        'Start date ↑',
      ]);
    });

    it('marks distance chips as inactive while the location is off', () => {
      const query = {
        ...DEFAULT_EVENT_QUERY,
        radiusKm: 5,
        sort: 'DISTANCE' as const,
        direction: 'ASC' as const,
      };

      expect(filterChips(query, 'discover', true)).toEqual([
        { id: 'joined', label: 'Joined events hidden' },
        { id: 'radius', label: 'Within 5 km (location off)', inactive: true },
        { id: 'sort', label: 'Distance ↑ (location off)', inactive: true },
      ]);
      expect(filterChips(query, 'discover').every((chip) => !chip.inactive)).toBe(true);
    });

    it('leaves other chips alone while the location is off', () => {
      const chips = filterChips({ ...DEFAULT_EVENT_QUERY, hasFreeSpots: true }, 'discover', true);

      expect(chips).toEqual([
        { id: 'free', label: 'Free spots' },
        { id: 'joined', label: 'Joined events hidden' },
      ]);
    });

    it('has no sort chip on the map', () => {
      expect(filterChips(FULL, 'map').map((chip) => chip.id)).not.toContain('sort');
    });

    it('removes exactly the filter of a chip', () => {
      expect(withoutChip(FULL, 'category:MUSIC').categories).toEqual(['TECH']);
      expect(withoutChip(FULL, 'city').city).toBeUndefined();
      expect(withoutChip(FULL, 'when').when).toBe('UPCOMING');
      expect(withoutChip(FULL, 'dates')).toMatchObject({ from: undefined, to: undefined });
      expect(withoutChip(FULL, 'free').hasFreeSpots).toBe(false);
      expect(withoutChip(DEFAULT_EVENT_QUERY, 'joined').hideJoined).toBe(false);
      expect(withoutChip(FULL, 'radius').radiusKm).toBeUndefined();
      expect(withoutChip(FULL, 'sort')).toMatchObject({ sort: 'FOR_YOU', direction: 'DESC' });
    });

    it('resets every filter but keeps the search text', () => {
      expect(resetFilters(FULL)).toEqual({ ...DEFAULT_EVENT_QUERY, q: 'jazz' });
    });
  });
});
