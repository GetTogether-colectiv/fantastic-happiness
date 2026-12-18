import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { LandingPageComponent } from './landing-page.component';

describe('LandingPageComponent', () => {
  function render(): HTMLElement {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(LandingPageComponent);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  afterEach(() => document.querySelectorAll('.leaflet-container').forEach((map) => map.remove()));

  it('shows the app name and the motto', () => {
    const root = render();

    expect(root.querySelector('h1')?.textContent).toBe('GetTogether');
    expect(root.querySelector('.motto')?.getAttribute('aria-label')).toBe(
      'FOMO is a past fear with us',
    );
    expect(
      Array.from(root.querySelectorAll('.motto .word'))
        .map((word) => word.textContent)
        .join(' '),
    ).toBe('FOMO is a past fear with us');
    expect(root.querySelector('img.logo')?.getAttribute('src')).toBe('LOGO.svg');
  });

  it('offers sign up and sign in at the top and at the bottom', () => {
    const root = render();
    const links = (selector: string) =>
      Array.from(root.querySelectorAll<HTMLAnchorElement>(`${selector} app-landing-actions .button`)).map(
        (link) => [link.textContent?.trim(), link.getAttribute('href')],
      );

    expect(links('.hero')).toEqual([
      ['Sign up', '/register'],
      ['Sign in', '/login'],
    ]);
    expect(links('.closing')).toEqual(links('.hero'));
    expect(root.querySelector('.bar-link')?.getAttribute('href')).toBe('/login');
  });

  it('describes the features of the app', () => {
    const root = render();
    const titles = Array.from(root.querySelectorAll('.features h3')).map((item) => item.textContent);

    expect(titles).toEqual([
      'Swipe to join',
      'Recommendations',
      'Discover & map',
      'Plan my day',
      'Friends going',
      'Chat & posts',
      'Calendar sync',
      'Stats & My Map',
    ]);
    expect(root.querySelectorAll('.features li p')).toHaveLength(8);
  });

  it('shows a map behind the hero', () => {
    const root = render();

    expect(root.querySelector('.hero app-landing-map .leaflet-container')).not.toBeNull();
  });
});
