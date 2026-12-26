import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Wrapped } from '../../core/models/wrapped.model';
import { AuthService } from '../../core/services/auth.service';
import { WrappedPageComponent } from './wrapped-page.component';

const WRAPPED: Wrapped = {
  year: 2026,
  eventsAttended: 12,
  hoursSpent: 30,
  favoriteCategory: 'OUTDOORS',
  provider: 'gemini',
  headline: 'You were very brave',
  personality: 'You never said no to a trail',
  pages: [
    { kind: 'MAIN_TYPE', title: 'Adventurer', body: 'Mostly outdoors', events: [] },
    { kind: 'NUMBERS', title: 'Your numbers', body: 'Twelve events', events: [] },
    {
      kind: 'MEMORIES',
      title: 'Memories',
      body: 'Remember the hike',
      events: [{ id: 5, title: 'Sunday Hike', imageUrl: null }],
    },
  ],
};

const readyStatus = (wrapped: Wrapped) => ({ status: 'READY', wrapped, message: null });

describe('WrappedPageComponent', () => {
  let fixture: ComponentFixture<WrappedPageComponent>;
  let http: HttpTestingController;

  const text = () => (fixture.nativeElement as HTMLElement).textContent ?? '';
  const click = (label: string) =>
    (fixture.nativeElement as HTMLElement)
      .querySelector<HTMLButtonElement>(`button[aria-label="${label}"]`)!
      .click();

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: AuthService, useValue: { session: signal(null) } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(WrappedPageComponent);
    fixture.detectChanges();
  });
  afterEach(() => http.verify());

  it('shows a loading message while the AI writes, and keeps polling', () => {
    expect(text()).toContain('The AI is reading your year');
    http.expectOne('/api/me/wrapped').flush(readyStatus(WRAPPED));
  });

  it('shows the intro and then each page as plain text', () => {
    http.expectOne('/api/me/wrapped').flush(readyStatus(WRAPPED));
    fixture.detectChanges();
    expect(text()).toContain('You were very brave');
    expect(text()).toContain('Outdoors');

    click('Next page');
    fixture.detectChanges();
    expect(text()).toContain('Mostly outdoors');

    click('Next page');
    click('Next page');
    fixture.detectChanges();
    expect(text()).toContain('Sunday Hike');
    expect(text()).toContain('Write it again');
  });

  it('styles the allowed highlight tags and never renders other html', () => {
    http.expectOne('/api/me/wrapped').flush(
      readyStatus({ ...WRAPPED, headline: 'You went to <b>12</b> events <script>alert(1)</script>' }),
    );
    fixture.detectChanges();

    const root = fixture.nativeElement as HTMLElement;
    expect(root.querySelector('h1 .bold')?.textContent).toBe('12');
    expect(root.querySelector('h1 script')).toBeNull();
    expect(root.querySelector('h1')?.textContent).toContain('<script>alert(1)</script>');
  });

  it('shows the server message when the wrapped cannot be made', () => {
    http
      .expectOne('/api/me/wrapped')
      .flush({ status: 400, message: 'Attend at least 3 events this year' }, { status: 400, statusText: 'Bad Request' });
    fixture.detectChanges();

    expect(text()).toContain('Attend at least 3 events this year');
  });

  it('asks for a fresh wrapped when writing it again', () => {
    http.expectOne('/api/me/wrapped').flush(readyStatus(WRAPPED));
    fixture.detectChanges();
    click('Next page');
    click('Next page');
    click('Next page');
    fixture.detectChanges();

    (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('.again')!.click();

    http.expectOne('/api/me/wrapped?fresh=true').flush(readyStatus(WRAPPED));
  });
});
