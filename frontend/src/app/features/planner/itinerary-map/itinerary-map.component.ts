import { Component, ElementRef, computed, effect, input, viewChild } from '@angular/core';
import * as L from 'leaflet';
import { PlannedStop } from '../../../core/models/planner.model';
import { LocatedEvent, addOpenStreetMapTiles, hasLocation, toLatLng } from '../../../shared/map/map.utils';

const PIN_DIAMETER = 28;
const PIN_SIZE: L.PointTuple = [PIN_DIAMETER, PIN_DIAMETER];
const PIN_CENTER: L.PointTuple = [PIN_DIAMETER / 2, PIN_DIAMETER / 2];
const RING_GAP = 4;
const FIT_PADDING: L.PointTuple = [32, 32];
const SINGLE_STOP_ZOOM = 15;

interface NumberedEvent {
  number: number;
  event: LocatedEvent;
}

/** Far enough that ring pins clear the top pin and each other, so any number of them fits. */
export function ringRadius(count: number): number {
  const clearOfTopPin = PIN_DIAMETER + RING_GAP;
  return count < 2 ? clearOfTopPin : Math.max(clearOfTopPin, clearOfTopPin / 2 / Math.sin(Math.PI / count));
}

/** The last number sits on top; the ones below it fan out into a ring around it on hover. */
export function createNumberedIcon(numbers: number[]): L.DivIcon {
  const hidden = numbers.slice(0, -1);
  const radius = ringRadius(hidden.length);
  const ringPins = hidden.map((number, index) => {
    const angle = -Math.PI / 2 + (2 * Math.PI * index) / hidden.length;
    const x = Math.round(radius * Math.cos(angle));
    const y = Math.round(radius * Math.sin(angle));
    return `<span class="stop-pin__body stop-pin__body--ring" style="--ring-x: ${x}px; --ring-y: ${y}px">${number}</span>`;
  });
  const hoverArea = hidden.length
    ? `<span class="stop-pin__hover-area" style="--ring-size: ${2 * radius + PIN_DIAMETER}px"></span>`
    : '';
  return L.divIcon({
    className: 'stop-pin',
    html: `<span class="stop-pin__stack">${hoverArea}${ringPins.join('')}<span class="stop-pin__body">${numbers.at(-1)}</span></span>`,
    iconSize: PIN_SIZE,
    iconAnchor: PIN_CENTER,
  });
}

/** Groups stops whose pins would touch on screen at the map's current zoom, in visiting order. */
function groupOverlapping(map: L.Map, located: NumberedEvent[]): NumberedEvent[][] {
  const points = located.map(({ event }) => map.latLngToLayerPoint(toLatLng(event)));
  const groupOf = located.map((_, index) => index);
  const root = (index: number): number => (groupOf[index] === index ? index : (groupOf[index] = root(groupOf[index])));
  points.forEach((point, i) =>
    points.slice(i + 1).forEach((other, offset) => {
      if (point.distanceTo(other) < PIN_DIAMETER) {
        groupOf[root(i + 1 + offset)] = root(i);
      }
    }),
  );
  const groups = new Map<number, NumberedEvent[]>();
  located.forEach((stop, index) => groups.set(root(index), [...(groups.get(root(index)) ?? []), stop]));
  return [...groups.values()];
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
    if (points.length > 1) {
      L.polyline(points, { className: 'stop-route' }).addTo(map);
      map.fitBounds(L.latLngBounds(points), { padding: FIT_PADDING });
    } else {
      map.setView(points[0], SINGLE_STOP_ZOOM);
    }
    const pins = L.layerGroup().addTo(map);
    const placePins = () => {
      pins.clearLayers();
      groupOverlapping(map, located).forEach((group) =>
        L.marker(toLatLng(group.at(-1)!.event), {
          icon: createNumberedIcon(group.map(({ number }) => number)),
          title: group.map(({ number, event }) => `${number}. ${event.title}`).join('\n'),
          riseOnHover: true,
        }).addTo(pins),
      );
    };
    placePins();
    map.on('zoomend', placePins);
    return map;
  }
}
