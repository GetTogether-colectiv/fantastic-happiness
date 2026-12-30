import { ComponentFixture, TestBed } from '@angular/core/testing';
import { PlannedStop } from '../../../core/models/planner.model';
import { ItineraryMapComponent, createNumberedIcon, ringRadius } from './itinerary-map.component';

function stop(id: number, latitude: number | null): PlannedStop {
  return {
    event: {
      id,
      title: `Event ${id}`,
      category: 'MUSIC',
      startsAt: '2999-01-01T12:00:00Z',
      endsAt: '2999-01-01T13:00:00Z',
      city: 'Cluj-Napoca',
      locationName: 'Somewhere',
      latitude,
      longitude: latitude === null ? null : 23.59,
      imageUrl: null,
      capacity: null,
      goingCount: 0,
    },
    alreadyGoing: false,
    walkMinutesFromPrevious: null,
    distanceFromPreviousKm: null,
  };
}

describe('ItineraryMapComponent', () => {
  let fixture: ComponentFixture<ItineraryMapComponent>;

  function render(stops: PlannedStop[]): HTMLElement {
    fixture = TestBed.createComponent(ItineraryMapComponent);
    fixture.componentRef.setInput('stops', stops);
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  afterEach(() => fixture.destroy());

  it('numbers the located stops in visiting order and joins them with a line', () => {
    const map = render([stop(1, 46.77), stop(2, null), stop(3, 46.78)]);

    const numbers = Array.from(map.querySelectorAll('.stop-pin__body')).map((pin) => pin.textContent);
    expect(numbers).toEqual(['1', '3']);
    expect(map.querySelector('path.stop-route')).not.toBeNull();
  });

  it('stacks stops whose pins overlap into a single marker', () => {
    const map = render([stop(1, 46.77), stop(2, 46.78), stop(3, 46.77)]);

    const stacks = Array.from(map.querySelectorAll('.stop-pin__stack')).map((stack) =>
      Array.from(stack.querySelectorAll('.stop-pin__body')).map((pin) => pin.textContent),
    );
    expect(stacks).toEqual([['1', '3'], ['2']]);
  });

  it('puts the last stop on top and rings the ones underneath around it', () => {
    const host = document.createElement('div');
    host.innerHTML = createNumberedIcon([1, 2, 5]).createIcon().outerHTML;

    const ring = Array.from(host.querySelectorAll('.stop-pin__body--ring')).map((pin) => pin.textContent);
    expect(ring).toEqual(['1', '2']);
    expect(host.querySelector('.stop-pin__body:not(.stop-pin__body--ring)')?.textContent).toBe('5');
  });

  it('widens the ring so that any number of pins fit without touching', () => {
    [1, 2, 6, 20].forEach((count) => {
      const radius = ringRadius(count);
      expect(radius).toBeGreaterThanOrEqual(32);
      if (count > 1) {
        expect(2 * radius * Math.sin(Math.PI / count)).toBeGreaterThanOrEqual(32 - 1e-9);
      }
    });
  });

  it('shows no map when no stop has coordinates', () => {
    expect(render([stop(1, null)]).querySelector('.map')).toBeNull();
  });
});
