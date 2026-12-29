import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { MatDatepickerInput } from '@angular/material/datepicker';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { EventDetails } from '../../core/models/event.model';
import { NOMINATIM_REVERSE_URL } from '../../core/services/geocoding.service';
import { AUTH_STORAGE_KEY, signIn } from '../../core/testing/auth-fixtures';
import { CoverPickerComponent } from './cover-picker/cover-picker.component';
import { EventFormPageComponent } from './event-form-page.component';
import { toInstant } from './event-form.validators';
import { LocationPickerComponent } from './location-picker/location-picker.component';

@Component({ selector: 'app-details-stub', template: '' })
class DetailsStubComponent {}

const ORGANIZER_ID = 3;
const OTHER_USER_ID = 1;
const START = new Date(2999, 0, 1, 10, 0);
const END = new Date(2999, 0, 1, 12, 0);

const TICKET_URL = 'https://www.eventim.ro/event/7';

const EVENT: EventDetails = {
  id: 7,
  title: 'Evening concert',
  category: 'MUSIC',
  startsAt: toInstant(START),
  endsAt: toInstant(END),
  city: 'Cluj-Napoca',
  locationName: 'Central Park',
  latitude: null,
  longitude: null,
  imageUrl: null,
  capacity: 30,
  goingCount: 0,
  description: 'Live music.',
  ticketUrl: null,
  organizerId: ORGANIZER_ID,
  createdAt: '2026-11-01T12:00:00Z',
};

describe('EventFormPageComponent', () => {
  const snackBar = { open: vi.fn() };
  let http: HttpTestingController;

  beforeEach(() => {
    localStorage.removeItem(AUTH_STORAGE_KEY);
    snackBar.open.mockClear();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          { path: 'events/new', component: EventFormPageComponent },
          { path: 'events/:id/edit', component: EventFormPageComponent },
          { path: 'events/:id', component: DetailsStubComponent },
        ]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: MatSnackBar, useValue: snackBar },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    // jsdom does not implement object URLs.
    URL.createObjectURL = vi.fn(() => 'blob:preview');
    URL.revokeObjectURL = vi.fn();
  });

  afterEach(() => {
    http.verify();
    localStorage.removeItem(AUTH_STORAGE_KEY);
  });

  function field(
    root: HTMLElement,
    id: string,
  ): HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement {
    const element = root.querySelector<HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement>(
      `#${id}`,
    );
    if (!element) {
      throw new Error(`Missing field ${id}`);
    }
    return element;
  }

  function fill(root: HTMLElement, id: string, value: string): void {
    const element = field(root, id);
    element.value = value;
    element.dispatchEvent(new Event(element instanceof HTMLSelectElement ? 'change' : 'input'));
  }

  function fillDateTime(root: HTMLElement, name: string, date: string, time: string): void {
    fill(root, `${name}Date`, date);
    fill(root, `${name}Time`, time);
  }

  function leave(root: HTMLElement, id: string): void {
    field(root, id).dispatchEvent(new Event('blur'));
  }

  function fillValidForm(root: HTMLElement): void {
    fill(root, 'title', 'Board game night');
    fill(root, 'category', 'OTHER');
    fillDateTime(root, 'startsAt', '01/01/2999', '10:00');
    fillDateTime(root, 'endsAt', '01/01/2999', '12:00');
    fill(root, 'locationName', 'Game Cafe');
    fill(root, 'city', 'Cluj-Napoca');
  }

  function submitButton(root: HTMLElement): HTMLButtonElement {
    const button = root.querySelector<HTMLButtonElement>('button[type="submit"]');
    if (!button) {
      throw new Error('Missing submit button');
    }
    return button;
  }

  async function openForm(url: string) {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl(url, EventFormPageComponent);
    harness.detectChanges();
    return harness;
  }

  it('keeps Create disabled until the form is valid', async () => {
    const harness = await openForm('/events/new');
    const root = harness.routeNativeElement as HTMLElement;

    expect(submitButton(root).disabled).toBe(true);
    expect(submitButton(root).textContent).toContain('Create');

    fillValidForm(root);
    harness.detectChanges();

    expect(submitButton(root).disabled).toBe(false);
  });

  it('shows errors under a field once it is left', async () => {
    const harness = await openForm('/events/new');
    const root = harness.routeNativeElement as HTMLElement;

    expect(root.textContent).not.toContain('Title is required');

    leave(root, 'title');
    fillDateTime(root, 'startsAt', '01/01/2000', '10:00');
    leave(root, 'startsAtDate');
    fillDateTime(root, 'endsAt', '01/01/1999', '10:00');
    leave(root, 'endsAtDate');
    harness.detectChanges();

    expect(root.textContent).toContain('Title is required');
    expect(root.textContent).toContain("Start can't be in the past");
    expect(root.textContent).toContain('End must be after start');
  });

  it('creates the event, opens its details and shows a message', async () => {
    const harness = await openForm('/events/new');
    const root = harness.routeNativeElement as HTMLElement;
    fillValidForm(root);
    harness.detectChanges();

    submitButton(root).click();

    const pending = http.expectOne('/api/events');
    expect(pending.request.method).toBe('POST');
    expect(pending.request.body).toEqual({
      title: 'Board game night',
      description: null,
      category: 'OTHER',
      startsAt: toInstant(START),
      endsAt: toInstant(END),
      locationName: 'Game Cafe',
      city: 'Cluj-Napoca',
      capacity: null,
      latitude: null,
      longitude: null,
      ticketUrl: null,
    });
    pending.flush({ ...EVENT, id: 9 });

    await vi.waitFor(() => expect(snackBar.open).toHaveBeenCalled());
    expect(TestBed.inject(Router).url).toBe('/events/9');
    expect(snackBar.open.mock.calls[0][0]).toBe('Event created');
  });

  describe('ticket link', () => {
    const INVALID_LINK_MESSAGE = 'Enter a valid link starting with http:// or https://';

    it('is sent when creating an event', async () => {
      const harness = await openForm('/events/new');
      const root = harness.routeNativeElement as HTMLElement;
      fillValidForm(root);
      fill(root, 'ticketUrl', TICKET_URL);
      harness.detectChanges();

      submitButton(root).click();

      const pending = http.expectOne('/api/events');
      expect(pending.request.body.ticketUrl).toBe(TICKET_URL);
      pending.flush({ ...EVENT, ticketUrl: TICKET_URL });
      await vi.waitFor(() => expect(snackBar.open).toHaveBeenCalled());
    });

    it.each(['eventim', 'www.eventim.ro', 'ftp://eventim.ro', 'javascript:alert(1)', 'https://'])(
      'rejects %s',
      async (link) => {
        const harness = await openForm('/events/new');
        const root = harness.routeNativeElement as HTMLElement;
        fillValidForm(root);
        fill(root, 'ticketUrl', link);
        leave(root, 'ticketUrl');
        harness.detectChanges();

        expect(root.textContent).toContain(INVALID_LINK_MESSAGE);
        expect(submitButton(root).disabled).toBe(true);
      },
    );

    it('is filled in when editing and removed when cleared', async () => {
      signIn(ORGANIZER_ID);
      const harness = await openForm(`/events/${EVENT.id}/edit`);
      http.expectOne(`/api/events/${EVENT.id}`).flush({ ...EVENT, ticketUrl: TICKET_URL });
      harness.detectChanges();
      const root = harness.routeNativeElement as HTMLElement;
      expect(field(root, 'ticketUrl').value).toBe(TICKET_URL);

      fill(root, 'ticketUrl', '');
      harness.detectChanges();
      submitButton(root).click();

      const pending = http.expectOne(`/api/events/${EVENT.id}`);
      expect(pending.request.body.ticketUrl).toBeNull();
      pending.flush(EVENT);
      await vi.waitFor(() => expect(snackBar.open).toHaveBeenCalled());
    });
  });

  describe('calendar limits', () => {
    const firstPickable = (harness: RouterTestingHarness, id: string) =>
      harness.fixture.debugElement
        .queryAll(By.directive(MatDatepickerInput))
        .find((item) => item.nativeElement.id === id)!
        .injector.get(MatDatepickerInput<Date>).min;

    it('does not offer days before today for the start, nor before the start for the end', async () => {
      const harness = await openForm('/events/new');
      const root = harness.routeNativeElement as HTMLElement;

      const today = new Date();
      const startOfToday = new Date(today.getFullYear(), today.getMonth(), today.getDate());
      expect(firstPickable(harness, 'startsAtDate')).toEqual(startOfToday);
      expect(firstPickable(harness, 'endsAtDate')).toEqual(startOfToday);

      fillDateTime(root, 'startsAt', '05/03/2999', '10:00');
      harness.detectChanges();

      expect(firstPickable(harness, 'endsAtDate')).toEqual(new Date(2999, 2, 5));
    });
  });

  describe('end time', () => {
    async function openNewForm() {
      const harness = await openForm('/events/new');
      return { harness, root: harness.routeNativeElement as HTMLElement };
    }

    it('is set one hour after the start', async () => {
      const { harness, root } = await openNewForm();

      fillDateTime(root, 'startsAt', '01/01/2999', '10:00');
      harness.detectChanges();

      expect(field(root, 'endsAtDate').value).toBe('01/01/2999');
      expect(field(root, 'endsAtTime').value).toBe('11:00');
    });

    it('moves to the next day when the start is at 23:30', async () => {
      const { harness, root } = await openNewForm();

      fillDateTime(root, 'startsAt', '01/01/2999', '23:30');
      harness.detectChanges();

      expect(field(root, 'endsAtDate').value).toBe('02/01/2999');
      expect(field(root, 'endsAtTime').value).toBe('00:30');
    });

    it('follows the start until the user sets it by hand', async () => {
      const { harness, root } = await openNewForm();
      fillDateTime(root, 'startsAt', '01/01/2999', '10:00');

      fill(root, 'startsAtTime', '14:00');
      harness.detectChanges();

      expect(field(root, 'endsAtTime').value).toBe('15:00');
    });

    it('keeps an end chosen by hand when the start moves but stays before it', async () => {
      const { harness, root } = await openNewForm();
      fillDateTime(root, 'startsAt', '01/01/2999', '10:00');
      fill(root, 'endsAtTime', '18:00');

      fill(root, 'startsAtTime', '12:00');
      harness.detectChanges();

      expect(field(root, 'endsAtTime').value).toBe('18:00');
    });

    it('keeps its time when only its day is changed', async () => {
      const { harness, root } = await openNewForm();
      fillDateTime(root, 'startsAt', '01/01/2999', '10:00');
      fill(root, 'endsAtTime', '18:30');

      fill(root, 'endsAtDate', '31/12/2998');
      harness.detectChanges();
      expect(field(root, 'endsAtTime').value).toBe('18:30');

      fill(root, 'endsAtDate', '01/01/2999');
      harness.detectChanges();
      expect(field(root, 'endsAtTime').value).toBe('18:30');
      expect(root.textContent).not.toContain('End must be after start');
    });

    it('is replaced when the new start is not before an end chosen by hand', async () => {
      const { harness, root } = await openNewForm();
      fillDateTime(root, 'startsAt', '01/01/2999', '10:00');
      fill(root, 'endsAtTime', '12:00');

      fill(root, 'startsAtTime', '15:00');
      harness.detectChanges();

      expect(field(root, 'endsAtTime').value).toBe('16:00');
    });
  });

  describe('time of a picked day', () => {
    afterEach(() => vi.useRealTimers());

    it('is kept from the saved event when only the day is changed while editing', async () => {
      signIn(ORGANIZER_ID);
      const harness = await openForm(`/events/${EVENT.id}/edit`);
      http.expectOne(`/api/events/${EVENT.id}`).flush(EVENT);
      harness.detectChanges();
      const root = harness.routeNativeElement as HTMLElement;

      fill(root, 'startsAtDate', '02/01/2999');
      harness.detectChanges();

      expect(field(root, 'startsAtDate').value).toBe('02/01/2999');
      expect(field(root, 'startsAtTime').value).toBe('10:00');
      expect(field(root, 'endsAtTime').value).toBe('11:00');
    });

    it('is the next full hour when today is picked on a new event', async () => {
      vi.useFakeTimers({ toFake: ['Date'] });
      vi.setSystemTime(new Date(2030, 5, 10, 14, 20));
      const harness = await openForm('/events/new');
      const root = harness.routeNativeElement as HTMLElement;

      fill(root, 'startsAtDate', '10/06/2030');
      harness.detectChanges();

      expect(field(root, 'startsAtTime').value).toBe('15:00');
      expect(field(root, 'endsAtTime').value).toBe('16:00');
      expect(root.textContent).not.toContain("Start can't be in the past");
    });

    it('stays 00:00 on a new event for a day after today', async () => {
      vi.useFakeTimers({ toFake: ['Date'] });
      vi.setSystemTime(new Date(2030, 5, 10, 14, 20));
      const harness = await openForm('/events/new');
      const root = harness.routeNativeElement as HTMLElement;

      fill(root, 'startsAtDate', '11/06/2030');
      harness.detectChanges();

      expect(field(root, 'startsAtTime').value).toBe('00:00');
    });
  });

  it('puts backend field errors back on the fields', async () => {
    const harness = await openForm('/events/new');
    const root = harness.routeNativeElement as HTMLElement;
    fillValidForm(root);
    harness.detectChanges();

    submitButton(root).click();
    http
      .expectOne('/api/events')
      .flush(
        { status: 400, message: 'Validation failed', fieldErrors: { title: 'Title is required' } },
        { status: 400, statusText: 'Bad Request' },
      );
    harness.detectChanges();

    expect(root.textContent).toContain('Title is required');
    expect(submitButton(root).disabled).toBe(true);
  });

  it('fills the form for the organizer and saves the changes', async () => {
    signIn(ORGANIZER_ID);
    const harness = await openForm(`/events/${EVENT.id}/edit`);
    http.expectOne(`/api/events/${EVENT.id}`).flush(EVENT);
    harness.detectChanges();
    const root = harness.routeNativeElement as HTMLElement;

    expect(field(root, 'title').value).toBe('Evening concert');
    expect(field(root, 'category').value).toBe('MUSIC');
    expect(field(root, 'capacity').value).toBe('30');
    expect(field(root, 'startsAtDate').value).toBe('01/01/2999');
    expect(field(root, 'startsAtTime').value).toBe('10:00');
    expect(field(root, 'endsAtDate').value).toBe('01/01/2999');
    expect(field(root, 'endsAtTime').value).toBe('12:00');
    expect(submitButton(root).textContent).toContain('Save changes');
    expect(submitButton(root).disabled).toBe(false);

    fill(root, 'title', 'Night concert');
    harness.detectChanges();
    submitButton(root).click();

    const pending = http.expectOne(`/api/events/${EVENT.id}`);
    expect(pending.request.method).toBe('PUT');
    expect(pending.request.body.title).toBe('Night concert');
    pending.flush({ ...EVENT, title: 'Night concert' });

    await vi.waitFor(() => expect(snackBar.open).toHaveBeenCalled());
    expect(snackBar.open.mock.calls[0][0]).toBe('Changes saved');
  });

  function coverPicker(harness: RouterTestingHarness): CoverPickerComponent {
    return harness.fixture.debugElement.query(By.directive(CoverPickerComponent))
      .componentInstance as CoverPickerComponent;
  }

  it('uploads the cover after creating the event and retries only the cover', async () => {
    const harness = await openForm('/events/new');
    const root = harness.routeNativeElement as HTMLElement;
    const cover = new File(['photo'], 'cover.jpg', { type: 'image/jpeg' });
    fillValidForm(root);
    coverPicker(harness).file.set(cover);
    harness.detectChanges();

    submitButton(root).click();
    http.expectOne({ method: 'POST', url: '/api/events' }).flush({ ...EVENT, id: 9 });
    const upload = http.expectOne({ method: 'PUT', url: '/api/events/9/cover' });
    expect((upload.request.body as FormData).get('file')).toEqual(cover);
    upload.flush(null, { status: 500, statusText: 'Server Error' });
    harness.detectChanges();

    expect(root.textContent).toContain("Your event was saved, but the cover photo couldn't be updated");
    expect(snackBar.open).not.toHaveBeenCalled();

    submitButton(root).click();
    http.expectOne({ method: 'PUT', url: '/api/events/9' }).flush({ ...EVENT, id: 9 });
    http.expectOne({ method: 'PUT', url: '/api/events/9/cover' }).flush({ ...EVENT, id: 9 });

    await vi.waitFor(() => expect(snackBar.open).toHaveBeenCalled());
    expect(TestBed.inject(Router).url).toBe('/events/9');
  });

  it('shows the current cover when editing and removes it on save', async () => {
    const event = { ...EVENT, imageUrl: 'https://example.com/cover.jpg' };
    signIn(ORGANIZER_ID);
    const harness = await openForm(`/events/${EVENT.id}/edit`);
    http.expectOne(`/api/events/${EVENT.id}`).flush(event);
    harness.detectChanges();
    const root = harness.routeNativeElement as HTMLElement;
    expect(root.querySelector('.preview')?.getAttribute('src')).toBe(event.imageUrl);

    coverPicker(harness).savedUrl.set(null);
    harness.detectChanges();
    submitButton(root).click();

    http.expectOne({ method: 'PUT', url: `/api/events/${EVENT.id}` }).flush(event);
    http.expectOne({ method: 'DELETE', url: `/api/events/${EVENT.id}/cover` }).flush(EVENT);
    await vi.waitFor(() => expect(snackBar.open).toHaveBeenCalled());
  });

  it('sends anyone but the organizer back to the details page', async () => {
    signIn(OTHER_USER_ID);
    const harness = await openForm(`/events/${EVENT.id}/edit`);
    http.expectOne(`/api/events/${EVENT.id}`).flush(EVENT);

    await vi.waitFor(() => expect(TestBed.inject(Router).url).toBe(`/events/${EVENT.id}`));
    expect(harness.routeNativeElement?.querySelector('form')).toBeNull();
  });

  it('fills in the location name and city from the picked point, keeping them editable', async () => {
    const harness = await openForm('/events/new');
    const root = harness.routeNativeElement as HTMLElement;
    const picker = harness.fixture.debugElement.query(By.directive(LocationPickerComponent))
      .componentInstance as LocationPickerComponent;

    picker.picked.emit({ latitude: 46.77, longitude: 23.59 });
    http
      .expectOne((request) => request.url === NOMINATIM_REVERSE_URL)
      .flush({ name: 'Central Park', address: { city: 'Cluj-Napoca' } });
    harness.detectChanges();

    expect(field(root, 'locationName').value).toBe('Central Park');
    expect(field(root, 'city').value).toBe('Cluj-Napoca');

    fill(root, 'city', 'Florești');
    harness.detectChanges();

    expect(field(root, 'city').value).toBe('Florești');
  });
});
