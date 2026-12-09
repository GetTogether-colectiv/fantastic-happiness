import type { PathOptions } from 'leaflet';
import { EventCategory } from '../../core/models/event.model';
import { CategoryCounts } from './region-locator';

export const COUNTY_COUNT = 42;

/** Counties with no events show only their borders, so the map underneath stays visible. */
export const UNVISITED_FILL_OPACITY = 0;
const BORDER_COLOR = '#ffffff';

/**
 * The theme's primary color, used for every visited county. Leaflet needs a real color for its SVG attributes,
 * so it is read from the --primary-color CSS variable instead of being copied here.
 */
export function primaryColor(): string {
  return getComputedStyle(document.documentElement).getPropertyValue('--primary-color').trim();
}

export interface IntensityLevel {
  label: string;
  min: number;
  opacity: number;
}

/** Fill strength by number of events, weakest first. */
export const INTENSITY_LEVELS: readonly IntensityLevel[] = [
  { label: '1', min: 1, opacity: 0.25 },
  { label: '2–3', min: 2, opacity: 0.45 },
  { label: '4–6', min: 4, opacity: 0.65 },
  { label: '7+', min: 7, opacity: 0.85 },
];

export interface CountySummary {
  total: number;
  /** The most attended category; null when there are no events. */
  dominant: EventCategory | null;
  dominantCount: number;
}

/**
 * Totals for one county, counting only `category` when one is selected. Ties go to the category listed first,
 * which RegionLocator makes the one attended most recently.
 */
export function summarize(counts: CategoryCounts | undefined, category?: EventCategory): CountySummary {
  if (!counts) {
    return { total: 0, dominant: null, dominantCount: 0 };
  }
  if (category) {
    const count = counts.get(category) ?? 0;
    return { total: count, dominant: count > 0 ? category : null, dominantCount: count };
  }

  let total = 0;
  let dominant: EventCategory | null = null;
  let dominantCount = 0;
  for (const [current, count] of counts) {
    total += count;
    if (count > dominantCount) {
      dominant = current;
      dominantCount = count;
    }
  }
  return { total, dominant, dominantCount };
}

export function fillOpacity(total: number): number {
  const level = [...INTENSITY_LEVELS].reverse().find(({ min }) => total >= min);
  return level?.opacity ?? 1;
}

/** Visited counties all get `visitedFill`; only the strength changes with the number of events. */
export function countyStyle(summary: CountySummary, visitedFill: string): PathOptions {
  const base: PathOptions = { color: BORDER_COLOR, weight: 1, opacity: 1 };
  if (summary.total === 0) {
    // Still filled, just invisibly, so clicking inside the county opens its popup.
    return { ...base, fillColor: visitedFill, fillOpacity: UNVISITED_FILL_OPACITY };
  }
  return { ...base, fillColor: visitedFill, fillOpacity: fillOpacity(summary.total) };
}
