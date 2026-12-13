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
import { CATEGORY_LABELS, EventCategory } from '../../core/models/event.model';
import { CategoryFilterComponent } from '../../shared/components/category-filter/category-filter.component';
import { ErrorStateComponent } from '../../shared/components/error-state/error-state.component';
import { addOpenStreetMapTiles } from '../../shared/map/map.utils';
import {
  COUNTY_COUNT,
  INTENSITY_LEVELS,
  countyStyle,
  primaryColor,
  summarize,
} from './coverage-style';
import { Coverage, CoverageService } from './coverage.service';
import { CountyProperties } from './region-locator';

/** Romania's south-west and north-east corners, so the map opens on the country before the counties load. */
const ROMANIA_BOUNDS: L.LatLngBoundsLiteral = [
  [43.62, 20.26],
  [48.27, 29.76],
];
// Whole zoom levels would leave a wide margin around the country; quarter steps let the fit hug it.
const ZOOM_SNAP = 0.25;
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
  private visitedFill = '';

  protected readonly coverage = signal<Coverage | null>(null);
  protected readonly loadFailed = signal(false);
  protected readonly selectedCategory = signal<EventCategory | undefined>(undefined);
  /** The shared category filter takes a list; the map shows one category at a time. */
  protected readonly selectedCategories = computed(() => {
    const category = this.selectedCategory();
    return category ? [category] : [];
  });

  protected readonly countyCount = COUNTY_COUNT;
  protected readonly intensityLevels = INTENSITY_LEVELS;

  protected readonly exploredCount = computed(() => this.coverage()?.assignment.byCounty.size ?? 0);
  protected readonly outsideCount = computed(() => this.coverage()?.assignment.outside.length ?? 0);
  protected readonly withoutLocationCount = computed(
    () => this.coverage()?.assignment.withoutLocation.length ?? 0,
  );

  ngAfterViewInit(): void {
    this.visitedFill = primaryColor();
    this.map = L.map(this.mapElement().nativeElement, { zoomSnap: ZOOM_SNAP }).fitBounds(ROMANIA_BOUNDS);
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

  /** The filter adds a tapped category at the end of the list, so the last one is the newly chosen one. */
  protected selectCategories(categories: EventCategory[]): void {
    this.selectCategory(categories.at(-1));
  }

  private selectCategory(category: EventCategory | undefined): void {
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
    return countyStyle(summarize(counts, this.selectedCategory()), this.visitedFill);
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
        breakdown.append(element('li', '', `${CATEGORY_LABELS[current]} ${count}`));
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
