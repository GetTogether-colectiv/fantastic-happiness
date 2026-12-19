import { ParamMap } from '@angular/router';
import { endOfDay, parseIsoDate } from '../features/discover/date-range/date-range.utils';
import { Coordinates, EVENT_CATEGORIES, EventCategory } from './models/event.model';

export type EventTime = 'UPCOMING' | 'HAPPENING_NOW' | 'PAST' | 'ALL';
export type EventSort =
  'FOR_YOU' | 'STARTS_AT' | 'DISTANCE' | 'PUBLISHED' | 'PARTICIPANTS' | 'FILL_RATE';
export type SortDirection = 'ASC' | 'DESC';
export type FiltersMode = 'discover' | 'swipe' | 'map';

export interface EventQuery {
  q?: string;
  categories: EventCategory[];
  city?: string;
  when: EventTime;
  from?: string;
  to?: string;
  hasFreeSpots: boolean;
  hideJoined: boolean;
  radiusKm?: number;
  sort: EventSort;
  direction: SortDirection;
}

export type EventParams = Record<string, string | string[]>;

export interface FilterChip {
  id: string;
  label: string;
  /** The filter is in the URL but cannot be applied, because the user's location is not available. */
  inactive?: boolean;
}

export const EVENT_TIMES: { value: EventTime; label: string }[] = [
  { value: 'UPCOMING', label: 'Upcoming' },
  { value: 'HAPPENING_NOW', label: 'Happening now' },
  { value: 'PAST', label: 'Past' },
  { value: 'ALL', label: 'All' },
];

export const SORT_OPTIONS: { value: EventSort; label: string }[] = [
  { value: 'FOR_YOU', label: 'For you' },
  { value: 'STARTS_AT', label: 'Start date' },
  { value: 'DISTANCE', label: 'Distance' },
  { value: 'PUBLISHED', label: 'Publication date' },
  { value: 'PARTICIPANTS', label: 'Number of participants' },
  { value: 'FILL_RATE', label: 'How full' },
];

export const RADIUS_OPTIONS_KM = [2, 5, 10, 25];

export const DEFAULT_SORT_DIRECTION: Record<EventSort, SortDirection> = {
  FOR_YOU: 'DESC',
  STARTS_AT: 'ASC',
  DISTANCE: 'ASC',
  PUBLISHED: 'DESC',
  PARTICIPANTS: 'DESC',
  FILL_RATE: 'DESC',
};

export const DEFAULT_EVENT_QUERY: EventQuery = {
  categories: [],
  when: 'UPCOMING',
  hasFreeSpots: false,
  hideJoined: true,
  sort: 'FOR_YOU',
  direction: 'DESC',
};

/** The query parameters that make up an EventQuery. Anything else in the URL belongs to the page. */
export const EVENT_QUERY_PARAMS = [
  'q',
  'categories',
  'city',
  'when',
  'from',
  'to',
  'free',
  'joined',
  'radius',
  'sort',
  'dir',
] as const;

/** The API ignores shorter searches, so the pages treat them as no search too. */
export const MIN_SEARCH_LENGTH = 2;

const LIST_SEPARATOR = ',';
const LOCATION_OFF = ' (location off)';

function pick<T extends string>(values: readonly T[], value: string | null): T | undefined {
  return values.find((candidate) => candidate === value);
}

function validDate(value: string | null): string | undefined {
  return value && parseIsoDate(value) ? value : undefined;
}

export function parseEventQuery(params: ParamMap): EventQuery {
  const sort = pick(
    SORT_OPTIONS.map((option) => option.value),
    params.get('sort'),
  ) ?? DEFAULT_EVENT_QUERY.sort;
  const radius = Number(params.get('radius'));
  const categories = (params.get('categories') ?? '').split(LIST_SEPARATOR);
  return {
    q: params.get('q')?.trim() || undefined,
    categories: EVENT_CATEGORIES.filter((category) => categories.includes(category)),
    city: params.get('city')?.trim() || undefined,
    when:
      pick(
        EVENT_TIMES.map((time) => time.value),
        params.get('when'),
      ) ?? DEFAULT_EVENT_QUERY.when,
    from: validDate(params.get('from')),
    to: validDate(params.get('to')),
    hasFreeSpots: params.get('free') === '1',
    hideJoined: params.get('joined') !== '1',
    radiusKm: RADIUS_OPTIONS_KM.includes(radius) ? radius : undefined,
    sort,
    direction:
      sort === 'FOR_YOU'
        ? DEFAULT_SORT_DIRECTION[sort]
        : (pick(['ASC', 'DESC'], params.get('dir')) ?? DEFAULT_SORT_DIRECTION[sort]),
  };
}

/**
 * The URL parameters of a query. Defaults are `null`, so that navigating with them removes the parameter
 * instead of leaving the previous value in place.
 */
export function toQueryParams(query: EventQuery): Record<string, string | null> {
  return {
    q: query.q ?? null,
    categories: query.categories.length ? query.categories.join(LIST_SEPARATOR) : null,
    city: query.city ?? null,
    when: query.when === DEFAULT_EVENT_QUERY.when ? null : query.when,
    from: query.from ?? null,
    to: query.to ?? null,
    free: query.hasFreeSpots ? '1' : null,
    joined: query.hideJoined ? null : '1',
    radius: query.radiusKm ? String(query.radiusKm) : null,
    sort: query.sort === DEFAULT_EVENT_QUERY.sort ? null : query.sort,
    dir: query.direction === DEFAULT_SORT_DIRECTION[query.sort] ? null : query.direction,
  };
}

/** The text that is really searched for, or undefined when there is none or it is too short. */
export function activeSearch({ q }: Pick<EventQuery, 'q'>): string | undefined {
  return q && q.length >= MIN_SEARCH_LENGTH ? q : undefined;
}

export function needsLocation(query: EventQuery): boolean {
  return query.radiusKm !== undefined || query.sort === 'DISTANCE';
}

/**
 * The API parameters of a query. The URL holds whole local days, while the API compares instants, so `to`
 * runs until the end of its day. Distance needs the user's coordinates; without them it is left out.
 */
export function toEventParams(query: EventQuery, coordinates?: Coordinates | null): EventParams {
  const params: EventParams = {};
  const search = activeSearch(query);
  if (search) {
    params['q'] = search;
  }
  if (query.categories.length) {
    params['categories'] = query.categories;
  }
  if (query.city) {
    params['city'] = query.city;
  }
  if (query.when !== DEFAULT_EVENT_QUERY.when) {
    params['when'] = query.when;
  }
  const from = query.from ? parseIsoDate(query.from) : undefined;
  const to = query.to ? parseIsoDate(query.to) : undefined;
  if (from) {
    params['from'] = from.toISOString();
  }
  if (to) {
    params['to'] = endOfDay(to).toISOString();
  }
  if (query.hasFreeSpots) {
    params['hasFreeSpots'] = 'true';
  }
  if (!query.hideJoined) {
    params['hideJoined'] = 'false';
  }
  const located = !!coordinates;
  if (located) {
    params['latitude'] = String(coordinates.latitude);
    params['longitude'] = String(coordinates.longitude);
  }
  if (located && query.radiusKm) {
    params['radiusKm'] = String(query.radiusKm);
  }
  if (query.sort !== 'STARTS_AT' && (located || query.sort !== 'DISTANCE')) {
    params['sort'] = query.sort;
  }
  if (query.direction !== DEFAULT_SORT_DIRECTION[query.sort]) {
    params['direction'] = query.direction;
  }
  return params;
}

/** Applies what a page can show: the swipe stack has no past events, the map has no sorting. */
export function forMode(query: EventQuery, mode: FiltersMode): EventQuery {
  if (mode === 'swipe' && (query.when === 'PAST' || query.when === 'ALL')) {
    return { ...query, when: DEFAULT_EVENT_QUERY.when };
  }
  if (mode === 'map' && (query.sort !== 'STARTS_AT' || query.direction !== 'ASC')) {
    return { ...query, sort: 'STARTS_AT', direction: 'ASC' };
  }
  return query;
}

export function isSortChanged(query: EventQuery): boolean {
  return (
    query.sort !== DEFAULT_EVENT_QUERY.sort || query.direction !== DEFAULT_SORT_DIRECTION[query.sort]
  );
}

/** One chip per active filter, as shown on the collapsed panel. */
export function filterChips(
  query: EventQuery,
  mode: FiltersMode,
  locationOff = false,
): FilterChip[] {
  const chips: FilterChip[] = query.categories.map((category) => ({
    id: `category:${category}`,
    label: category.charAt(0) + category.slice(1).toLowerCase(),
  }));
  if (query.city) {
    chips.push({ id: 'city', label: query.city });
  }
  if (query.when !== DEFAULT_EVENT_QUERY.when) {
    chips.push({ id: 'when', label: EVENT_TIMES.find((time) => time.value === query.when)!.label });
  }
  if (query.from || query.to) {
    chips.push({ id: 'dates', label: [query.from, query.to].filter(Boolean).join(' – ') });
  }
  if (query.hasFreeSpots) {
    chips.push({ id: 'free', label: 'Free spots' });
  }
  // Shown although it is the default, because missing events are easy to overlook.
  if (query.hideJoined) {
    chips.push({ id: 'joined', label: 'Joined events hidden' });
  }
  if (query.radiusKm) {
    chips.push({
      id: 'radius',
      label: `Within ${query.radiusKm} km${locationOff ? LOCATION_OFF : ''}`,
      inactive: locationOff,
    });
  }
  if (mode !== 'map' && isSortChanged(query)) {
    const label = SORT_OPTIONS.find((option) => option.value === query.sort)!.label;
    const unavailable = locationOff && query.sort === 'DISTANCE';
    chips.push({
      id: 'sort',
      label: `${label} ${query.direction === 'ASC' ? '↑' : '↓'}${unavailable ? LOCATION_OFF : ''}`,
      inactive: unavailable,
    });
  }
  return chips;
}

/** The query without the filter a chip stands for. */
export function withoutChip(query: EventQuery, chipId: string): EventQuery {
  if (chipId.startsWith('category:')) {
    return { ...query, categories: query.categories.filter((c) => `category:${c}` !== chipId) };
  }
  switch (chipId) {
    case 'city':
      return { ...query, city: undefined };
    case 'when':
      return { ...query, when: DEFAULT_EVENT_QUERY.when };
    case 'dates':
      return { ...query, from: undefined, to: undefined };
    case 'free':
      return { ...query, hasFreeSpots: false };
    case 'joined':
      return { ...query, hideJoined: false };
    case 'radius':
      return { ...query, radiusKm: undefined };
    case 'sort':
      return { ...query, sort: DEFAULT_EVENT_QUERY.sort, direction: DEFAULT_EVENT_QUERY.direction };
    default:
      return query;
  }
}

/** Everything the panel resets, keeping the search text, which the panel does not edit. */
export function resetFilters(query: EventQuery): EventQuery {
  return { ...DEFAULT_EVENT_QUERY, q: query.q };
}

export function sameEventQuery(a: EventQuery, b: EventQuery): boolean {
  return JSON.stringify(toQueryParams(a)) === JSON.stringify(toQueryParams(b));
}
