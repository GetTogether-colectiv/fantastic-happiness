import { Component, computed, input } from '@angular/core';
import { User } from '../../../core/models/user.model';
import { AvatarComponent } from '../avatar/avatar.component';

const DEFAULT_MAX_AVATARS = 4;

@Component({
  selector: 'app-avatar-stack',
  imports: [AvatarComponent],
  templateUrl: './avatar-stack.component.html',
  styleUrl: './avatar-stack.component.scss',
  host: { 'aria-hidden': 'true' },
})
export class AvatarStackComponent {
  readonly users = input.required<Pick<User, 'id' | 'displayName' | 'avatarUrl'>[]>();
  readonly max = input(DEFAULT_MAX_AVATARS);

  protected readonly visible = computed(() => this.users().slice(0, this.max()));
  protected readonly hiddenCount = computed(() => this.users().length - this.visible().length);
}
