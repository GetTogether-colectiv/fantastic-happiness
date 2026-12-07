import { ParamMap } from '@angular/router';
import {
  EVENT_CATEGORIES,
  EventCategory,
  EventFilter,
  EventSort,
} from '../../core/models/event.model';
import { endOfDay, parseIsoDate } from './date-range/date-range.utils';

/** The API ignores shorter searches, so the page treats them as no search too. */
export const MIN_SEARCH_LENGTH = 2;

export interface DiscoverFilter {
  category?: EventCategory;
  from?: string;
  to?: string;
  q?: string;
  sort?: EventSort;
}

export function parseDiscoverFilter(params: ParamMap): DiscoverFilter {
  const from = params.get('from');
  const to = params.get('to');
  const q = params.get('q')?.trim();
  return {
    category: EVENT_CATEGORIES.find((category) => category === params.get('category')),
    from: from && parseIsoDate(from) ? from : undefined,
    to: to && parseIsoDate(to) ? to : undefined,
    q: q || undefined,
    sort: params.get('sort') === 'soonest' ? 'soonest' : undefined,
  };
}

/** The text that is really searched for, or undefined when there is none or it is too short. */
export function activeSearch({ q }: DiscoverFilter): string | undefined {
  return q && q.length >= MIN_SEARCH_LENGTH ? q : undefined;
}

/** The URL holds whole local days, while the API compares instants, so `to` runs until the end of its day. */
export function toEventFilter(filter: DiscoverFilter): EventFilter {
  const { category, from, to, sort } = filter;
  const fromDate = from ? parseIsoDate(from) : undefined;
  const toDate = to ? parseIsoDate(to) : undefined;
  return {
    category,
    from: fromDate?.toISOString(),
    to: toDate ? endOfDay(toDate).toISOString() : undefined,
    q: activeSearch(filter),
    sort,
  };
}
