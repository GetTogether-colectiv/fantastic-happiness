import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReviewItem } from '../../core/models/review.model';
import { ReviewPageComponent } from './review-page.component';

const ITEM: ReviewItem = {
  id: 7,
  revision: 2,
  title: 'Get rich fast',
  description: 'Send money',
  category: 'OTHER',
  startsAt: '2998-06-01T10:00:00Z',
  endsAt: '2998-06-01T12:00:00Z',
  city: 'Cluj-Napoca',
  locationName: 'Somewhere',
  imageUrl: null,
  ticketUrl: 'https://bit.example/tickets',
  organizerName: 'Sam',
  reason: 'Looks like a scam',
  flaggedAt: '2998-05-01T10:00:00Z',
};

describe('ReviewPageComponent', () => {
  let fixture: ComponentFixture<ReviewPageComponent>;
  let http: HttpTestingController;

  const element = () => fixture.nativeElement as HTMLElement;
  const click = (selector: string) => element().querySelector<HTMLButtonElement>(selector)!.click();

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(ReviewPageComponent);
    http.expectOne('/api/admin/events/review').flush([ITEM]);
    fixture.detectChanges();
  });
  afterEach(() => http.verify());

  it('shows why the event needs a decision', () => {
    expect(element().textContent).toContain('Get rich fast');
    expect(element().textContent).toContain('Looks like a scam');
    expect(element().textContent).toContain('https://bit.example/tickets');
    expect(element().querySelector('a[href="https://bit.example/tickets"]')).toBeNull();
  });

  it('approves the version that was shown and drops it from the list', () => {
    click('.approve');

    const request = http.expectOne('/api/admin/events/7/approve');
    expect(request.request.body).toEqual({ revision: 2 });
    request.flush(null);
    fixture.detectChanges();
    expect(element().textContent).toContain('Nothing to review');
  });

  it('sends the typed reason when rejecting', () => {
    element().querySelector('input')!.value = 'Asks for money';
    click('.reject');

    const request = http.expectOne('/api/admin/events/7/reject');
    expect(request.request.body).toEqual({ revision: 2, reason: 'Asks for money' });
    request.flush(null);
  });

  it('reloads when the event changed in the meantime', () => {
    click('.approve');
    http
      .expectOne('/api/admin/events/7/approve')
      .flush({ message: 'This event changed' }, { status: 409, statusText: 'Conflict' });
    http.expectOne('/api/admin/events/review').flush([]);
    fixture.detectChanges();

    expect(element().textContent).toContain('This event changed');
  });
});
