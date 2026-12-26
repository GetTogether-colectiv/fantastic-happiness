import { Component } from '@angular/core';
import { AvatarComponent } from '../../shared/components/avatar/avatar.component';

/** Friends who are going, and a short group chat that types itself out. */
@Component({
  selector: 'app-chat-demo',
  imports: [AvatarComponent],
  template: `
    <div class="chat">
      <div class="friends">
        <app-avatar name="Ana Pop" />
        <app-avatar name="Mihai Radu" />
        <app-avatar name="Ioana Dan" />
        <span>Ana, Mihai and 3 more are going</span>
      </div>
      <p class="bubble them" style="--d: 0">Who's coming to the run tomorrow?</p>
      <p class="bubble me" style="--d: 1">Me! Meet at the main entrance?</p>
      <p class="bubble them" style="--d: 2">Perfect, I'll bring coffee ☕</p>
    </div>
  `,
  styleUrl: './chat-demo.component.scss',
})
export class ChatDemoComponent {}
