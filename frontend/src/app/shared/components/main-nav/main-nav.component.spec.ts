import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { MainNavComponent } from './main-nav.component';

describe('MainNavComponent', () => {
  it('links to the day planner after My events', () => {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(MainNavComponent);
    fixture.detectChanges();

    const links = Array.from<HTMLAnchorElement>(fixture.nativeElement.querySelectorAll('.links a'));
    const labels = links.map((link) => link.textContent?.trim());
    const planner = links[labels.indexOf('Plan my day')];

    expect(planner.getAttribute('href')).toBe('/planner');
    expect(labels.indexOf('Plan my day')).toBe(labels.indexOf('My events') + 1);
  });
});
