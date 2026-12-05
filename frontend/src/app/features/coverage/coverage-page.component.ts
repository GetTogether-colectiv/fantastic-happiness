import {
  AfterViewInit,
  Component,
  DestroyRef,
  ElementRef,
  OnDestroy,
  computed,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router } from '@angular/router';
import * as L from 'leaflet';
import {
  CATEGORY_COLORS,
  CATEGORY_LABELS,
  EVENT_CATEGORIES,
  EventCategory,
} from '../../core/models/event.model';
import { CategoryFilterComponent } from '../../shared/components/category-filter/category-filter.component';
import { ErrorStateComponent } from '../../shared/components/error-state/error-state.component';
import { addOpenStreetMapTiles } from '../../shared/map/map.utils';
import {
  COUNTY_COUNT,
  INTENSITY_LEVELS,
  UNVISITED_FILL,
  countyStyle,
  summarize,
} from './coverage-style';
import { Coverage, CoverageService } from './coverage.service';
import { CountyProperties } from './region-locator';

const ROMANIA_CENTER: L.LatLngTuple = [45.94, 24.97];
const COUNTRY_ZOOM = 6;
// Used in an HTML style binding, so a CSS variable works here (unlike in Leaflet's SVG attributes).
const NEUTRAL_LEGEND_COLOR = 'var(--primary-color)';
const COUNTIES_ATTRIBUTION =
  'Counties: <a href="https://www.geoboundaries.org">geoBoundaries</a> (CC BY 4.0)';

@Component({
  selector: 'app-coverage-page',
  imports: [CategoryFilterComponent, ErrorStateComponent],
  templateUrl: './coverage-page.component.html',
  styleUrl: './coverage-page.component.scss',
})
export class CoveragePageComponent implements AfterViewInit, OnDestroy {
  private readonly coverageService = inject(CoverageService);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  private readonly mapElement = viewChild.required<ElementRef<HTMLElement>>('map');

  private map!: L.Map;
  private countiesLayer?: L.GeoJSON<CountyProperties>;

  protected readonly coverage = signal<Coverage | null>(null);
  protected readonly loadFailed = signal(false);
  protected readonly selectedCategory = signal<EventCategory | undefined>(undefined);

  protected readonly countyCount = COUNTY_COUNT;
  protected readonly categories = EVENT_CATEGORIES.map((category) => ({
    category,
    label: CATEGORY_LABELS[category],
    color: CATEGORY_COLORS[category],
  }));
  protected readonly intensityLevels = INTENSITY_LEVELS;
  protected readonly unvisitedColor = UNVISITED_FILL;

  protected readonly exploredCount = computed(() => this.coverage()?.assignment.byCounty.size ?? 0);
  protected readonly outsideCount = computed(() => this.coverage()?.assignment.outside.length ?? 0);
  protected readonly withoutLocationCount = computed(
    () => this.coverage()?.assignment.withoutLocation.length ?? 0,
  );
  protected readonly intensityColor = computed(() => {
    const category = this.selectedCategory();
    return category ? CATEGORY_COLORS[category] : NEUTRAL_LEGEND_COLOR;
  });

  ngAfterViewInit(): void {
    this.map = L.map(this.mapElement().nativeElement).setView(ROMANIA_CENTER, COUNTRY_ZOOM);
    addOpenStreetMapTiles(this.map);
    this.map.attributionControl.addAttribution(COUNTIES_ATTRIBUTION);
    this.load();
  }

  // Leaflet keeps its own listeners and DOM, so it has to be cleaned up by hand.
  ngOnDestroy(): void {
    this.map.remove();
  }

  protected load(): void {
    this.loadFailed.set(false);
    this.coverageService
      .loadCoverage()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (coverage) => this.show(coverage),
        error: () => this.loadFailed.set(true),
      });
  }

  protected selectCategory(category: EventCategory | undefined): void {
    this.selectedCategory.set(category);
    this.map.closePopup();
    // Restyles the existing shapes instead of rebuilding the layer.
    this.countiesLayer?.setStyle((feature) => this.styleFor(feature?.properties));
  }

  private show(coverage: Coverage): void {
    this.coverage.set(coverage);
    this.countiesLayer?.remove();
    this.countiesLayer = L.geoJSON<CountyProperties>(coverage.counties, {
      style: (feature) => this.styleFor(feature?.properties),
      onEachFeature: (feature, layer) =>
        layer.bindPopup(() => this.popupFor(feature.properties)),
    }).addTo(this.map);
    this.map.fitBounds(this.countiesLayer.getBounds());
  }

  private styleFor(county: CountyProperties | undefined): L.PathOptions {
    const counts = county ? this.coverage()?.assignment.byCounty.get(county.code) : undefined;
    return countyStyle(summarize(counts, this.selectedCategory()));
  }

  private popupFor(county: CountyProperties): HTMLElement {
    const counts = this.coverage()?.assignment.byCounty.get(county.code);
    const category = this.selectedCategory();
    const summary = summarize(counts, category);

    const popup = element('div', 'county-popup');
    const heading = element('p', 'county-popup__heading');
    heading.append(element('strong', '', county.name), ` · ${headline(summary.total, category)}`);
    if (!category && summary.dominant) {
      heading.append(` · mostly ${CATEGORY_LABELS[summary.dominant]} (${summary.dominantCount})`);
    }
    popup.append(heading);

    if (counts && summary.total > 0) {
      const breakdown = element('ul', 'county-popup__breakdown');
      for (const [current, count] of [...counts].sort(([, a], [, b]) => b - a)) {
        const row = element('li');
        const swatch = element('span', 'county-popup__swatch');
        swatch.style.background = CATEGORY_COLORS[current];
        row.append(swatch, `${CATEGORY_LABELS[current]} ${count}`);
        breakdown.append(row);
      }
      popup.append(breakdown, this.eventsLink());
    }
    return popup;
  }

  private eventsLink(): HTMLAnchorElement {
    const tree = this.router.createUrlTree(['/my-events'], { queryParams: { tab: 'past' } });
    const link = element('a', 'county-popup__link', 'See these events');
    link.href = this.router.serializeUrl(tree);
    link.addEventListener('click', (event) => {
      event.preventDefault();
      void this.router.navigateByUrl(tree);
    });
    return link;
  }
}

function headline(total: number, category: EventCategory | undefined): string {
  const kind = category ? `${CATEGORY_LABELS[category]} ` : '';
  if (total === 0) {
    return `No ${kind}events yet`;
  }
  return `${total} ${kind}${total === 1 ? 'event' : 'events'}`;
}

function element<K extends keyof HTMLElementTagNameMap>(
  tag: K,
  className = '',
  text?: string,
): HTMLElementTagNameMap[K] {
  const node = document.createElement(tag);
  if (className) {
    node.className = className;
  }
  if (text !== undefined) {
    node.textContent = text;
  }
  return node;
}
