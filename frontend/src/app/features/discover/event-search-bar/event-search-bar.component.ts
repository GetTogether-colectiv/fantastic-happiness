import { Component, DestroyRef, inject, input, linkedSignal, output } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatIcon } from '@angular/material/icon';
import { EMPTY, Subject, filter, map, switchMap, timer } from 'rxjs';

export const SEARCH_DEBOUNCE_MS = 300;

@Component({
  selector: 'app-event-search-bar',
  imports: [MatIcon],
  templateUrl: './event-search-bar.component.html',
  styleUrl: './event-search-bar.component.scss',
})
export class EventSearchBarComponent {
  /** The search that is applied right now, usually read from the URL. */
  readonly value = input<string>();
  /** The new search, or undefined when it was cleared, a moment after the user stops typing. */
  readonly searchChange = output<string | undefined>();

  // The typed text, or null to drop a search that is still waiting for the user to stop typing.
  private readonly typed = new Subject<string | null>();
  // Shows what is applied, and what the user types on top of it, until the next search is applied.
  protected readonly text = linkedSignal(() => this.value() ?? '');

  constructor() {
    this.typed
      .pipe(
        // Like debounceTime, but a clear can also cancel the search that is waiting.
        switchMap((text) => (text === null ? EMPTY : timer(SEARCH_DEBOUNCE_MS).pipe(map(() => text.trim())))),
        // Compared with what is applied, not with the previous keystroke, so a search that was undone by
        // the Back button can be typed again.
        filter((text) => text !== (this.value() ?? '')),
        takeUntilDestroyed(inject(DestroyRef)),
      )
      .subscribe((text) => this.searchChange.emit(text || undefined));
  }

  protected type(text: string): void {
    this.text.set(text);
    this.typed.next(text);
  }

  protected clear(): void {
    this.text.set('');
    this.typed.next(null);
    if (this.value()) {
      this.searchChange.emit(undefined);
    }
  }
}
