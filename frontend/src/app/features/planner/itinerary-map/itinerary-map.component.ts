import { Component, ElementRef, computed, effect, input, viewChild } from '@angular/core';
import * as L from 'leaflet';
import { PlannedStop } from '../../../core/models/planner.model';
import { LocatedEvent, addOpenStreetMapTiles, hasLocation, toLatLng } from '../../../shared/map/map.utils';

const PIN_SIZE: L.PointTuple = [28, 28];
const PIN_CENTER: L.PointTuple = [14, 14];
const FIT_PADDING: L.PointTuple = [32, 32];
const SINGLE_STOP_ZOOM = 15;

interface NumberedEvent {
  number: number;
  event: LocatedEvent;
}

export function createNumberedIcon(number: number): L.DivIcon {
  return L.divIcon({
    className: 'stop-pin',
    html: `<span class="stop-pin__body">${number}</span>`,
    iconSize: PIN_SIZE,
    iconAnchor: PIN_CENTER,
  });
}

@Component({
  selector: 'app-itinerary-map',
  templateUrl: './itinerary-map.component.html',
  styleUrl: './itinerary-map.component.scss',
})
export class ItineraryMapComponent {
  private readonly mapElement = viewChild<ElementRef<HTMLElement>>('map');

  readonly stops = input.required<PlannedStop[]>();

  /** Numbered in visiting order, so a stop without coordinates still takes its number. */
  protected readonly located = computed<NumberedEvent[]>(() =>
    this.stops().flatMap((stop, index) =>
      hasLocation(stop.event) ? [{ number: index + 1, event: stop.event }] : [],
    ),
  );

  constructor() {
    effect((onCleanup) => {
      const element = this.mapElement()?.nativeElement;
      const located = this.located();
      if (!element || !located.length) {
        return;
      }
      const map = this.createMap(element, located);
      onCleanup(() => map.remove());
    });
  }

  private createMap(element: HTMLElement, located: NumberedEvent[]): L.Map {
    const map = L.map(element, { scrollWheelZoom: false });
    addOpenStreetMapTiles(map);
    const points = located.map(({ event }) => toLatLng(event));
    located.forEach(({ number, event }) =>
      L.marker(toLatLng(event), { icon: createNumberedIcon(number), title: `${number}. ${event.title}` })
        .addTo(map),
    );
    if (points.length > 1) {
      L.polyline(points, { className: 'stop-route' }).addTo(map);
      map.fitBounds(L.latLngBounds(points), { padding: FIT_PADDING });
    } else {
      map.setView(points[0], SINGLE_STOP_ZOOM);
    }
    return map;
  }
}
