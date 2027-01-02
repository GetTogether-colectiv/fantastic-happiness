import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { EventSummary } from '../../core/models/event.model';
import { PlannedStop } from '../../core/models/planner.model';
import { PlannerPageComponent } from './planner-page.component';

const CITIES_URL = '/api/events/cities?upcoming=true';

function event(id: number, title: string, startsAt: string, endsAt: string): EventSummary {
  return {
    id,
    title,
    category: 'MUSIC',
    startsAt,
    endsAt,
    city: 'Cluj-Napoca',
    locationName: 'Somewhere',
    latitude: null,
    longitude: null,
    imageUrl: null,
    capacity: null,
    goingCount: 0,
  };
}

const STOPS: PlannedStop[] = [
  {
    event: event(1, 'Brunch', '2999-01-01T09:00:00Z', '2999-01-01T10:00:00Z'),
    alreadyGoing: true,
    walkMinutesFromPrevious: null,
    distanceFromPreviousKm: null,
  },
  {
    event: event(2, 'Concert', '2999-01-01T12:00:00Z', '2999-01-01T14:00:00Z'),
    alreadyGoing: false,
    walkMinutesFromPrevious: 12,
    distanceFromPreviousKm: 0.9,
  },
  {
    event: event(3, 'Party', '2999-01-01T18:00:00Z', '2999-01-01T20:00:00Z'),
    alreadyGoing: false,
    walkMinutesFromPrevious: null,
    distanceFromPreviousKm: null,
  },
];

describe('PlannerPageComponent', () => {
  let fixture: ComponentFixture<PlannerPageComponent>;
  let http: HttpTestingController;
  let page: HTMLElement;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(PlannerPageComponent);
    page = fixture.nativeElement;
    fixture.detectChanges();
    http.expectOne(CITIES_URL).flush(['Bucharest', 'Cluj-Napoca']);
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  function setValue(selector: string, value: string): void {
    const input = page.querySelector<HTMLInputElement | HTMLSelectElement>(selector)!;
    input.value = value;
    input.dispatchEvent(new Event(input instanceof HTMLSelectElement ? 'change' : 'input'));
  }

  function submit(): void {
    page.querySelector<HTMLFormElement>('form')!.dispatchEvent(new Event('submit'));
    fixture.detectChanges();
  }

  function planRequest() {
    return http.expectOne((request) => request.url === '/api/planner');
  }

  function button(label: string): HTMLButtonElement {
    return Array.from(page.querySelectorAll('button')).find(
      (candidate) => candidate.textContent?.trim() === label,
    )!;
  }

  function showPlan(): void {
    submit();
    planRequest().flush({ stops: STOPS });
    fixture.detectChanges();
  }

  it('preselects Cluj-Napoca and sends the city, date and default window', () => {
    setValue('#planner-date', '2999-01-01');
    submit();

    const request = planRequest();
    expect(request.request.params.get('city')).toBe('Cluj-Napoca');
    expect(request.request.params.get('date')).toBe('2999-01-01');
    expect(request.request.params.get('from')).toBe('10:00');
    expect(request.request.params.get('to')).toBe('23:00');
    request.flush({ stops: [] });
  });

  it('does not plan when the window ends before it starts', () => {
    setValue('#planner-from', '18:00');
    setValue('#planner-to', '09:00');
    submit();

    http.expectNone((request) => request.url === '/api/planner');
    expect(page.querySelector('.error')?.textContent).toContain('end time must be after');
  });

  it('shows the stops in order with walks and marks the ones already joined', () => {
    showPlan();

    const titles = Array.from(page.querySelectorAll('.stop .title')).map((title) => title.textContent);
    expect(titles).toEqual(['Brunch', 'Concert', 'Party']);
    expect(page.querySelectorAll('.going').length).toBe(1);
    expect(page.querySelector('.walk')?.textContent).toContain('12 min walk · 0.9 km');
  });

  it('says there is nothing that day', () => {
    setValue('#planner-date', '2999-11-15');
    submit();
    planRequest().flush({ stops: [] });
    fixture.detectChanges();

    expect(page.textContent).toContain('No events in Cluj-Napoca on Fri, 15 Nov');
  });

  it('joins the suggested events and lists a full one instead of failing', () => {
    showPlan();
    button('Join all').click();

    http.expectOne('/api/events/2/participation').flush({ status: 'GOING', goingCount: 1, capacity: null });
    http
      .expectOne('/api/events/3/participation')
      .flush({ status: 409, message: 'Event is full' }, { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();

    expect(page.textContent).toContain('Added 1 event to My events');
    expect(page.textContent).toContain('Full, not added: Party');
    expect(page.querySelectorAll('.going').length).toBe(2);
  });
  it('shows the last itinerary and its filters again after navigating back', () => {
    setValue('#planner-date', '2999-01-01');
    setValue('#planner-from', '12:00');
    showPlan();
    fixture.destroy();

    const revisited = TestBed.createComponent(PlannerPageComponent);
    revisited.detectChanges();
    http.expectOne(CITIES_URL).flush(['Bucharest', 'Cluj-Napoca']);
    revisited.detectChanges();
    const revisitedPage: HTMLElement = revisited.nativeElement;

    http.expectNone((request) => request.url === '/api/planner');
    expect(revisitedPage.querySelectorAll('.stop .title').length).toBe(3);
    expect(revisitedPage.querySelector<HTMLInputElement>('#planner-date')!.value).toBe('2999-01-01');
    expect(revisitedPage.querySelector<HTMLInputElement>('#planner-from')!.value).toBe('12:00');
  });
});
