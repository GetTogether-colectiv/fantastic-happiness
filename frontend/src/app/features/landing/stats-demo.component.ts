import { Component } from '@angular/core';

/** A calendar event that gets hidden, and counters that count up. */
@Component({
  selector: 'app-stats-demo',
  template: `
    <div class="stats">
      <div class="busy">
        <img src="images/google-calendar.svg" alt="" />
        <span>Dentist · 18:00</span>
        <em>Hidden for you</em>
      </div>
      <div class="numbers">
        <p><span class="count events"></span> events attended</p>
        <p><span class="count places"></span> places explored</p>
      </div>
      <div class="bar-track"><span class="bar-fill"></span></div>
    </div>
  `,
  styleUrl: './stats-demo.component.scss',
})
export class StatsDemoComponent {}
