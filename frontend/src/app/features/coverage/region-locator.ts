import booleanPointInPolygon from '@turf/boolean-point-in-polygon';
import type { BBox, Feature, FeatureCollection, MultiPolygon, Polygon, Position } from 'geojson';
import { AttendedEvent, EventCategory } from '../../core/models/event.model';

/** Properties of each feature in assets/geo/ro-counties.geojson. */
export interface CountyProperties {
  /** County code, for example "CJ" for Cluj or "B" for București. */
  code: string;
  name: string;
}

export type CountyFeature = Feature<Polygon | MultiPolygon, CountyProperties>;
export type CountyCollection = FeatureCollection<Polygon | MultiPolygon, CountyProperties>;

/** Number of attended events per category in one county. */
export type CategoryCounts = Map<EventCategory, number>;

export interface RegionAssignment {
  /**
   * Category counts per county code; counties without events are absent. Categories are in the order of their
   * most recent event, newest first, so the first of several tied categories is the one attended most recently.
   */
  byCounty: Map<string, CategoryCounts>;
  /** Events with coordinates that fall in no county (outside Romania). */
  outside: AttendedEvent[];
  /** Events without coordinates. */
  withoutLocation: AttendedEvent[];
}

interface IndexedCounty {
  feature: CountyFeature;
  bbox: BBox;
}

/** Assigns attended events to the county that contains their location. */
export class RegionLocator {
  private readonly counties: IndexedCounty[];

  constructor(counties: CountyCollection) {
    this.counties = counties.features.map((feature) => ({ feature, bbox: boundingBox(feature) }));
  }

  /** The code of the county containing the point, or null if no county contains it. */
  countyAt(latitude: number, longitude: number): string | null {
    const point: Position = [longitude, latitude];
    const county = this.counties.find(
      ({ feature, bbox }) => inBox(point, bbox) && booleanPointInPolygon(point, feature),
    );
    return county?.feature.properties.code ?? null;
  }

  assign(events: readonly AttendedEvent[]): RegionAssignment {
    const result: RegionAssignment = { byCounty: new Map(), outside: [], withoutLocation: [] };
    const newestFirst = [...events].sort((a, b) => Date.parse(b.startsAt) - Date.parse(a.startsAt));

    for (const event of newestFirst) {
      if (event.latitude == null || event.longitude == null) {
        result.withoutLocation.push(event);
        continue;
      }
      const code = this.countyAt(event.latitude, event.longitude);
      if (code == null) {
        result.outside.push(event);
        continue;
      }
      let counts = result.byCounty.get(code);
      if (!counts) {
        counts = new Map();
        result.byCounty.set(code, counts);
      }
      counts.set(event.category, (counts.get(event.category) ?? 0) + 1);
    }
    return result;
  }
}

/** Every ring (outer boundary and holes) of the county's polygons. */
export function ringsOf(feature: CountyFeature): Position[][] {
  return feature.geometry.type === 'Polygon'
    ? feature.geometry.coordinates
    : feature.geometry.coordinates.flat();
}

/** [minLongitude, minLatitude, maxLongitude, maxLatitude] of the given counties. */
export function boundingBox(...features: CountyFeature[]): BBox {
  let minX = Infinity;
  let minY = Infinity;
  let maxX = -Infinity;
  let maxY = -Infinity;
  for (const ring of features.flatMap(ringsOf)) {
    for (const [x, y] of ring) {
      minX = Math.min(minX, x);
      minY = Math.min(minY, y);
      maxX = Math.max(maxX, x);
      maxY = Math.max(maxY, y);
    }
  }
  return [minX, minY, maxX, maxY];
}

function inBox([x, y]: Position, [minX, minY, maxX, maxY]: BBox): boolean {
  return x >= minX && x <= maxX && y >= minY && y <= maxY;
}
