import { Component, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';

export interface StoryFeature {
  title: string;
  text: string;
}

/** One stop on the route: a heading and two features next to a little animated picture of them. */
@Component({
  selector: 'app-landing-story',
  imports: [MatIconModule],
  templateUrl: './landing-story.component.html',
  styleUrl: './landing-story.component.scss',
})
export class LandingStoryComponent {
  readonly icon = input.required<string>();
  readonly heading = input.required<string>();
  readonly features = input.required<readonly StoryFeature[]>();
  readonly flip = input(false);
}
