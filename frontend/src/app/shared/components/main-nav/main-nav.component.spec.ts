import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { MainNavComponent } from './main-nav.component';

describe('MainNavComponent', () => {
  const render = (isAdmin: boolean) => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { isAdmin: signal(isAdmin) } },
      ],
    });
    const fixture = TestBed.createComponent(MainNavComponent);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  };

  it('links to the day planner after My events', () => {
    const links = Array.from(render(false).querySelectorAll<HTMLAnchorElement>('.links a'));
    const labels = links.map((link) => link.textContent?.trim());
    const planner = links[labels.indexOf('Plan my day')];

    expect(planner.getAttribute('href')).toBe('/planner');
    expect(labels.indexOf('Plan my day')).toBe(labels.indexOf('My events') + 1);
  });

  it('offers Review events to an admin', () => {
    expect(render(true).querySelector('a[href="/admin/review"]')?.textContent).toContain(
      'Review events',
    );
  });

  it('hides it from everyone else', () => {
    expect(render(false).querySelector('a[href="/admin/review"]')).toBeNull();
  });
});
