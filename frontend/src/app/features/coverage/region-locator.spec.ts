import { AttendedEvent, EventCategory } from '../../core/models/event.model';
import { CountyCollection, RegionLocator } from './region-locator';

// Two hand-made counties next to each other (coordinates are [longitude, latitude]):
// "AA" is the square 0..2 x 0..2; "BB" is a triangle east of it, between longitudes 2 and 4.
// "BB"'s bounding box also covers 2..4 x 0..2, but its upper-right half is not part of it.
// "CC" is a MultiPolygon made of two separate unit squares far to the north.
const COUNTIES: CountyCollection = {
  type: 'FeatureCollection',
  features: [
    {
      type: 'Feature',
      properties: { code: 'AA', name: 'Alpha' },
      geometry: {
        type: 'Polygon',
        coordinates: [
          [
            [0, 0],
            [2, 0],
            [2, 2],
            [0, 2],
            [0, 0],
          ],
        ],
      },
    },
    {
      type: 'Feature',
      properties: { code: 'BB', name: 'Beta' },
      geometry: {
        type: 'Polygon',
        coordinates: [
          [
            [2, 0],
            [4, 0],
            [2, 2],
            [2, 0],
          ],
        ],
      },
    },
    {
      type: 'Feature',
      properties: { code: 'CC', name: 'Gamma' },
      geometry: {
        type: 'MultiPolygon',
        coordinates: [
          [
            [
              [10, 10],
              [11, 10],
              [11, 11],
              [10, 11],
              [10, 10],
            ],
          ],
          [
            [
              [20, 10],
              [21, 10],
              [21, 11],
              [20, 11],
              [20, 10],
            ],
          ],
        ],
      },
    },
  ],
};

function event(
  id: number,
  category: EventCategory,
  latitude: number | null,
  longitude: number | null,
  startsAt = '2026-06-01T18:00:00Z',
): AttendedEvent {
  return { id, title: `Event ${id}`, category, startsAt, latitude, longitude };
}

describe('RegionLocator', () => {
  const locator = new RegionLocator(COUNTIES);

  it('finds the county containing a point', () => {
    expect(locator.countyAt(1, 1)).toBe('AA');
    expect(locator.countyAt(0.5, 2.5)).toBe('BB');
    expect(locator.countyAt(10.5, 20.5)).toBe('CC');
  });

  it('returns null for a point inside a bounding box but outside the shape', () => {
    expect(locator.countyAt(1.5, 3.5)).toBeNull();
  });

  it('counts events per county and category', () => {
    const result = locator.assign([
      event(1, 'MUSIC', 1, 1),
      event(2, 'MUSIC', 1.5, 0.5),
      event(3, 'FOOD', 0.5, 1.5),
      event(4, 'SPORTS', 0.5, 2.5),
    ]);

    expect(result.byCounty.get('AA')).toEqual(
      new Map<EventCategory, number>([
        ['MUSIC', 2],
        ['FOOD', 1],
      ]),
    );
    expect(result.byCounty.get('BB')).toEqual(new Map<EventCategory, number>([['SPORTS', 1]]));
    expect(result.byCounty.has('CC')).toBe(false);
    expect(result.outside).toEqual([]);
  });

  it('returns events outside every county and events without coordinates separately', () => {
    const inAlpha = event(1, 'ART', 1, 1);
    const vienna = event(2, 'MUSIC', 48.2, 16.37);
    const noLocation = event(3, 'TECH', null, null);

    const result = locator.assign([inAlpha, vienna, noLocation]);

    expect([...result.byCounty.keys()]).toEqual(['AA']);
    expect(result.outside).toEqual([vienna]);
    expect(result.withoutLocation).toEqual([noLocation]);
  });

  it('orders categories by their most recent event', () => {
    const result = locator.assign([
      event(1, 'FOOD', 1, 1, '2026-01-10T18:00:00Z'),
      event(2, 'MUSIC', 1, 1, '2026-03-10T18:00:00Z'),
      event(3, 'FOOD', 1, 1, '2026-02-10T18:00:00Z'),
      event(4, 'MUSIC', 1, 1, '2026-01-01T18:00:00Z'),
    ]);

    expect([...result.byCounty.get('AA')!.keys()]).toEqual(['MUSIC', 'FOOD']);
  });

  it('returns an empty assignment for no events', () => {
    const result = locator.assign([]);

    expect(result.byCounty.size).toBe(0);
    expect(result.outside).toEqual([]);
    expect(result.withoutLocation).toEqual([]);
  });
});
