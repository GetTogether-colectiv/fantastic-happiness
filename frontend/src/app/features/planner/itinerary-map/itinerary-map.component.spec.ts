import { ComponentFixture, TestBed } from '@angular/core/testing';
import { PlannedStop } from '../../../core/models/planner.model';
import { ItineraryMapComponent } from './itinerary-map.component';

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

  it('shows no map when no stop has coordinates', () => {
    expect(render([stop(1, null)]).querySelector('.map')).toBeNull();
  });
});
