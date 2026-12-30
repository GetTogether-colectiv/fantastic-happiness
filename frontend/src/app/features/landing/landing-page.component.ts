import { Component } from '@angular/core';
import { ChatDemoComponent } from './chat-demo.component';
import { LandingClosingComponent } from './landing-closing.component';
import { LandingHeroComponent } from './landing-hero.component';
import { LandingRouteComponent } from './landing-route.component';
import { LandingStatementComponent } from './landing-statement.component';
import { LandingStoryComponent, StoryFeature } from './landing-story.component';
import { PlanDemoComponent } from './plan-demo.component';
import { RevealDirective } from './reveal.directive';
import { ScrollProgressDirective } from './scroll-progress.directive';
import { StatsDemoComponent } from './stats-demo.component';
import { SwipeDemoComponent } from './swipe-demo.component';

@Component({
  selector: 'app-landing-page',
  imports: [
    ChatDemoComponent,
    LandingClosingComponent,
    LandingHeroComponent,
    LandingRouteComponent,
    LandingStatementComponent,
    LandingStoryComponent,
    PlanDemoComponent,
    RevealDirective,
    ScrollProgressDirective,
    StatsDemoComponent,
    SwipeDemoComponent,
  ],
  templateUrl: './landing-page.component.html',
  styles: `
    :host {
      display: block;
      overflow-x: clip;
      background: var(--background-color);
      color: var(--text-color);
    }
  `,
})
export class LandingPageComponent {
  protected readonly swipe: readonly StoryFeature[] = [
    { title: 'Swipe to join', text: 'Swipe through events and join the ones you like.' },
    {
      title: 'Recommendations',
      text: 'Events picked for you from your interests and people with similar taste.',
    },
  ];
  protected readonly around: readonly StoryFeature[] = [
    { title: 'Discover & map', text: 'Find events near you, filter them and see them on a map.' },
    { title: 'Plan my day', text: 'Get a ready-made plan for a day in a city.' },
  ];
  protected readonly together: readonly StoryFeature[] = [
    { title: 'Friends going', text: 'See which friends are attending and go together.' },
    {
      title: 'Chat & posts',
      text: 'Talk with other participants and share memories after the event.',
    },
  ];
  protected readonly count: readonly StoryFeature[] = [
    {
      title: 'Calendar sync',
      text: "Connect Google Calendar and hide the events you can't make it to.",
    },
    { title: 'Stats & My Map', text: "See your stats and the places you've explored." },
  ];
}
