import { Component } from '@angular/core';

const STATEMENT =
  'Your city is full of things happening tonight. Swipe to join, find your people and show up. Nobody left out.';

/** A sentence whose words light up one after the other as the visitor scrolls past it. */
@Component({
  selector: 'app-landing-statement',
  template: `
    <p [style.--n]="words.length">
      @for (word of words; track $index) {
        <span class="word" [style.--i]="$index">{{ word }} </span>
      }
    </p>
  `,
  styles: `
    :host {
      --progress: 0;
      display: block;
      max-width: 54rem;
      margin: 0 auto;
      padding: 22vh var(--space-lg);
    }

    p {
      margin: 0;
      font-size: clamp(1.75rem, 5vw, 3.5rem);
      font-weight: 700;
      line-height: 1.2;
      letter-spacing: -0.01em;
    }

    .word {
      opacity: clamp(0.13, calc(var(--progress) * (var(--n) + 4) - var(--i)), 1);
    }

    @media (prefers-reduced-motion: reduce) {
      .word {
        opacity: 1;
      }
    }
  `,
})
export class LandingStatementComponent {
  protected readonly words = STATEMENT.split(' ');
}
