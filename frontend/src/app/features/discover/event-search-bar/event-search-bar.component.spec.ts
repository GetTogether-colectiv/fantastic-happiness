import { TestBed } from '@angular/core/testing';
import { EventSearchBarComponent, SEARCH_DEBOUNCE_MS } from './event-search-bar.component';

describe('EventSearchBarComponent', () => {
  let changes: (string | undefined)[];

  beforeEach(() => {
    vi.useFakeTimers();
    changes = [];
  });

  afterEach(() => vi.useRealTimers());

  function create(value?: string) {
    const fixture = TestBed.createComponent(EventSearchBarComponent);
    fixture.componentRef.setInput('value', value);
    fixture.componentInstance.searchChange.subscribe((text) => changes.push(text));
    fixture.detectChanges();
    return fixture;
  }

  function input(fixture: ReturnType<typeof create>): HTMLInputElement {
    return fixture.nativeElement.querySelector('input');
  }

  function type(fixture: ReturnType<typeof create>, text: string): void {
    const field = input(fixture);
    field.value = text;
    field.dispatchEvent(new Event('input'));
    fixture.detectChanges();
  }

  it('shows the search from the URL and the placeholder', () => {
    const fixture = create('jazz');

    expect(input(fixture).value).toBe('jazz');
    expect(input(fixture).placeholder).toBe('Search events, organizers…');
    expect(fixture.nativeElement.querySelector('.icon').textContent.trim()).toBe('search');
  });

  it('waits for the user to stop typing before it searches', () => {
    const fixture = create();

    type(fixture, 'ja');
    vi.advanceTimersByTime(SEARCH_DEBOUNCE_MS - 1);
    type(fixture, 'jazz');
    vi.advanceTimersByTime(SEARCH_DEBOUNCE_MS - 1);
    expect(changes).toEqual([]);

    vi.advanceTimersByTime(1);
    expect(changes).toEqual(['jazz']);
  });

  it('trims the text and does not repeat a search that is already applied', () => {
    const fixture = create('jazz');

    type(fixture, '  jazz  ');
    vi.advanceTimersByTime(SEARCH_DEBOUNCE_MS);
    expect(changes).toEqual([]);

    type(fixture, ' brunch ');
    vi.advanceTimersByTime(SEARCH_DEBOUNCE_MS);
    expect(changes).toEqual(['brunch']);
  });

  it('can search for the same text again after the search was changed from outside', () => {
    const fixture = create('jazz');
    type(fixture, 'brunch');
    vi.advanceTimersByTime(SEARCH_DEBOUNCE_MS);
    fixture.componentRef.setInput('value', undefined);
    fixture.detectChanges();
    expect(input(fixture).value).toBe('');

    type(fixture, 'brunch');
    vi.advanceTimersByTime(SEARCH_DEBOUNCE_MS);

    expect(changes).toEqual(['brunch', 'brunch']);
  });

  it('clears the search at once, and a search that was still waiting does not come back', () => {
    const fixture = create('jazz');
    type(fixture, 'jazz brunch');

    fixture.nativeElement.querySelector('.clear').click();
    fixture.detectChanges();
    expect(input(fixture).value).toBe('');
    expect(changes).toEqual([undefined]);

    vi.advanceTimersByTime(SEARCH_DEBOUNCE_MS * 2);
    expect(changes).toEqual([undefined]);
  });

  it('shows the clear button only while there is text', () => {
    const fixture = create();
    expect(fixture.nativeElement.querySelector('.clear')).toBeNull();

    type(fixture, 'jazz');
    expect(fixture.nativeElement.querySelector('.clear')).not.toBeNull();
  });

  it('clears a search that was typed but not applied yet without reporting a change', () => {
    const fixture = create();
    type(fixture, 'jazz');

    fixture.nativeElement.querySelector('.clear').click();
    vi.advanceTimersByTime(SEARCH_DEBOUNCE_MS * 2);

    expect(changes).toEqual([]);
  });
});
