import { Component } from '@angular/core';

/** The dashed route the stories sit on. It fills in as the visitor scrolls down the page. */
@Component({
  selector: 'app-landing-route',
  template: `
    <div class="route-line" aria-hidden="true"><span class="route-fill"></span></div>
    <ng-content />
  `,
  styleUrl: './landing-route.component.scss',
})
export class LandingRouteComponent {}
