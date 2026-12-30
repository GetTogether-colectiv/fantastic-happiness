import { Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { LOGIN_PATH, REGISTER_PATH } from '../../core/auth/auth-navigation';

@Component({
  selector: 'app-landing-actions',
  host: { '[class.on-dark]': 'onDark()' },
  imports: [RouterLink],
  template: `
    <a class="button primary" [routerLink]="registerPath">Sign up</a>
    <a class="button secondary" [routerLink]="loginPath">Sign in</a>
  `,
  styles: `
    :host {
      display: flex;
      flex-wrap: wrap;
      justify-content: center;
      gap: var(--space-md);
      margin-top: var(--space-xl);
    }

    .button {
      display: inline-flex;
      align-items: center;
      justify-content: center;
      min-width: 10rem;
      min-height: 3rem;
      padding: 0 var(--space-xl);
      border: 1px solid var(--primary-color);
      border-radius: var(--radius-pill);
      font-weight: 600;
      text-decoration: none;
      transition:
        transform 0.2s ease,
        background 0.2s ease;

      &:hover {
        transform: translateY(-2px);
      }

      @media (max-width: 30rem) {
        flex: 1 1 100%;
      }
    }

    .primary {
      background: var(--primary-color);
      color: var(--on-primary-color);

      &:hover {
        background: var(--primary-hover-color);
      }
    }

    .secondary {
      background: var(--surface-color);
      color: var(--primary-color);

      &:hover {
        background: var(--primary-container-color);
      }
    }

    :host(.on-dark) {
      .primary {
        border-color: var(--surface-color);
        background: var(--surface-color);
        color: var(--primary-color);

        &:hover {
          background: var(--primary-container-color);
        }
      }

      .secondary {
        border-color: var(--on-primary-color);
        background: transparent;
        color: var(--on-primary-color);

        &:hover {
          background: color-mix(in srgb, var(--on-primary-color) 15%, transparent);
        }
      }
    }
  `,
})
export class LandingActionsComponent {
  readonly loginPath = `/${LOGIN_PATH}`;
  readonly registerPath = `/${REGISTER_PATH}`;
  readonly onDark = input(false);
}
