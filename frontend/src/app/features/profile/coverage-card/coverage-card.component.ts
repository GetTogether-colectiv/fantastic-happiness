import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import type { Position } from 'geojson';
import { COUNTY_COUNT, countyStyle, summarize } from '../../coverage/coverage-style';
import { Coverage, CoverageService } from '../../coverage/coverage.service';
import { CountyFeature } from '../../coverage/region-locator';

interface LoadedCard {
  state: 'loaded';
  explored: number;
  counties: CountyShape[];
  viewBox: string;
}

type CardState = { state: 'loading' | 'error' } | LoadedCard;

interface CountyShape {
  code: string;
  path: string;
  fill: string;
  fillOpacity: number;
}

// Degrees of longitude are shorter than degrees of latitude this far north (about cos 46°).
const LONGITUDE_SCALE = 0.7;
const PREVIEW_PADDING = 0.1;

@Component({
  selector: 'app-coverage-card',
  imports: [RouterLink],
  templateUrl: './coverage-card.component.html',
  styleUrl: './coverage-card.component.scss',
})
export class CoverageCardComponent {
  private readonly coverageService = inject(CoverageService);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly countyCount = COUNTY_COUNT;
  protected readonly card = signal<CardState>({ state: 'loading' });
  protected readonly loaded = computed(() => {
    const card = this.card();
    return card.state === 'loaded' ? card : null;
  });

  constructor() {
    this.load();
  }

  protected load(): void {
    this.card.set({ state: 'loading' });
    this.coverageService
      .loadCoverage()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (coverage) => this.show(coverage),
        error: () => this.card.set({ state: 'error' }),
      });
  }

  private show({ counties, assignment }: Coverage): void {
    const shapes = counties.features.map((feature) => {
      const style = countyStyle(summarize(assignment.byCounty.get(feature.properties.code)));
      return {
        code: feature.properties.code,
        path: toSvgPath(feature),
        fill: style.fillColor ?? '',
        fillOpacity: style.fillOpacity ?? 1,
      };
    });
    this.card.set({
      state: 'loaded',
      explored: assignment.byCounty.size,
      counties: shapes,
      viewBox: viewBoxOf(counties.features),
    });
  }
}

function project([longitude, latitude]: Position): [number, number] {
  return [longitude * LONGITUDE_SCALE, -latitude];
}

function polygonsOf(feature: CountyFeature): Position[][][] {
  return feature.geometry.type === 'Polygon'
    ? [feature.geometry.coordinates]
    : feature.geometry.coordinates;
}

function toSvgPath(feature: CountyFeature): string {
  return polygonsOf(feature)
    .flat()
    .map(
      (ring) =>
        ring
          .map((position, index) => {
            const [x, y] = project(position);
            return `${index === 0 ? 'M' : 'L'}${x.toFixed(3)} ${y.toFixed(3)}`;
          })
          .join('') + 'Z',
    )
    .join('');
}

function viewBoxOf(features: CountyFeature[]): string {
  let minX = Infinity;
  let minY = Infinity;
  let maxX = -Infinity;
  let maxY = -Infinity;
  for (const position of features.flatMap((feature) => polygonsOf(feature).flat(2))) {
    const [x, y] = project(position);
    minX = Math.min(minX, x);
    minY = Math.min(minY, y);
    maxX = Math.max(maxX, x);
    maxY = Math.max(maxY, y);
  }
  const pad = PREVIEW_PADDING;
  return `${minX - pad} ${minY - pad} ${maxX - minX + 2 * pad} ${maxY - minY + 2 * pad}`;
}
