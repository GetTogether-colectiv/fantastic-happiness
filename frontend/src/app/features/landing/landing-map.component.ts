import { AfterViewInit, Component, ElementRef, OnDestroy, viewChild } from '@angular/core';
import * as L from 'leaflet';
import { EventCategory } from '../../core/models/event.model';
import { addOpenStreetMapTiles, createCategoryIcon } from '../../shared/map/map.utils';

interface DemoPin {
  category: EventCategory;
  position: L.LatLngTuple;
}

const CENTER: L.LatLngTuple = [46.7712, 23.5936];
const ZOOM = 13;
const FIRST_PIN_DELAY_MS = 700;
const PIN_STAGGER_MS = 260;

const PINS: readonly DemoPin[] = [
  { category: 'MUSIC', position: [46.808, 23.57] },
  { category: 'FOOD', position: [46.743, 23.63] },
  { category: 'OUTDOORS', position: [46.738, 23.565] },
  { category: 'TECH', position: [46.815, 23.622] },
  { category: 'ART', position: [46.79, 23.64] },
  { category: 'NIGHTLIFE', position: [46.765, 23.55] },
  { category: 'SPORTS', position: [46.722, 23.6] },
  { category: 'EDUCATION', position: [46.796, 23.548] },
  { category: 'FOOD', position: [46.775, 23.646] },
  { category: 'MUSIC', position: [46.752, 23.545] },
];

/** A real map of Cluj-Napoca that only sets the mood: nothing on it can be moved or clicked. */
@Component({
  selector: 'app-landing-map',
  template: '<div #map class="map" aria-hidden="true"></div>',
  styles: `
    :host {
      display: block;
      position: absolute;
      inset: 0;
      overflow: hidden;
      pointer-events: none;
    }

    .map {
      position: absolute;
      inset: -8%;
      filter: saturate(0.65) contrast(0.95) brightness(1.06);
      animation: drift 70s ease-in-out infinite alternate;
    }

    @keyframes drift {
      from {
        transform: translate3d(-2%, -1%, 0) scale(1);
      }
      to {
        transform: translate3d(2%, 1.5%, 0) scale(1.06);
      }
    }

    @media (prefers-reduced-motion: reduce) {
      .map {
        animation: none;
      }
    }
  `,
})
export class LandingMapComponent implements AfterViewInit, OnDestroy {
  private readonly mapElement = viewChild.required<ElementRef<HTMLElement>>('map');
  private map?: L.Map;
  private readonly timers: ReturnType<typeof setTimeout>[] = [];

  ngAfterViewInit(): void {
    const map = L.map(this.mapElement().nativeElement, {
      zoomControl: false,
      dragging: false,
      scrollWheelZoom: false,
      doubleClickZoom: false,
      boxZoom: false,
      keyboard: false,
      touchZoom: false,
    }).setView(CENTER, ZOOM);
    addOpenStreetMapTiles(map);
    this.map = map;
    PINS.forEach((pin, index) => {
      this.timers.push(
        setTimeout(
          () => this.drop(map, pin),
          FIRST_PIN_DELAY_MS + index * PIN_STAGGER_MS,
        ),
      );
    });
  }

  ngOnDestroy(): void {
    this.timers.forEach(clearTimeout);
    this.map?.remove();
  }

  private drop(map: L.Map, pin: DemoPin): void {
    const icon = createCategoryIcon(pin.category);
    icon.options.className = 'category-pin landing-pin';
    L.marker(pin.position, { icon, interactive: false, keyboard: false }).addTo(map);
  }
}
