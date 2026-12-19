import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, ParamMap, Router, convertToParamMap } from '@angular/router';
import { BehaviorSubject, of } from 'rxjs';
import { FiltersMode } from '../../../core/event-query';
import { EventsService } from '../../../core/services/events.service';
import { LocationService, LocationState } from '../../../core/services/location.service';
import { EventFiltersPanelComponent } from './event-filters-panel.component';

describe('EventFiltersPanelComponent', () => {
  let fixture: ComponentFixture<EventFiltersPanelComponent>;
  let root: HTMLElement;
  let params: BehaviorSubject<ParamMap>;
  let router: { navigate: ReturnType<typeof vi.fn> };
  let events: { getCities: ReturnType<typeof vi.fn> };
  let location: { state: ReturnType<typeof signal<LocationState>>; locate: ReturnType<typeof vi.fn> };

  function create(urlParams: Record<string, string> = {}, mode: FiltersMode = 'discover'): void {
    params = new BehaviorSubject(convertToParamMap(urlParams));
    router = { navigate: vi.fn() };
    events = { getCities: vi.fn(() => of(['Cluj-Napoca', 'Turda'])) };
    location = {
      state: signal<LocationState>('unknown'),
      locate: vi.fn(() => Promise.resolve({ latitude: 46.77, longitude: 23.6 })),
    };
    TestBed.configureTestingModule({
      providers: [
        { provide: ActivatedRoute, useValue: { queryParamMap: params } },
        { provide: Router, useValue: router },
        { provide: EventsService, useValue: events },
        { provide: LocationService, useValue: location },
      ],
    });
    fixture = TestBed.createComponent(EventFiltersPanelComponent);
    fixture.componentRef.setInput('mode', mode);
    root = fixture.nativeElement;
    fixture.detectChanges();
  }

  function click(selector: string, text?: string): void {
    const buttons = Array.from(root.querySelectorAll<HTMLButtonElement>(selector));
    const button = text ? buttons.find((candidate) => {
          const label = candidate.textContent?.trim() ?? '';
          return label === text || label.endsWith(` ${text}`);
        }) : buttons[0];
    button!.click();
    fixture.detectChanges();
  }

  const lastNavigation = () => router.navigate.mock.calls.at(-1)![1].queryParams;

  it('shows a collapsed line without a count when nothing is filtered', () => {
    create();

    expect(root.querySelector('.toggle')!.textContent).toContain('Filters');
    expect(root.querySelector('.toggle')!.textContent).not.toContain('(');
    expect(root.querySelector('.chip')).toBeNull();
    expect(root.querySelector('.body')).toBeNull();
  });

  it('counts the active filters and shows a removable chip for each', () => {
    create({ categories: 'MUSIC,TECH', free: '1' });

    expect(root.querySelector('.toggle')!.textContent).toContain('Filters (3)');
    expect(Array.from(root.querySelectorAll('.chip')).map((chip) => chip.textContent?.trim())).toEqual([
      'Music close',
      'Tech close',
      'Free spots close',
    ]);
  });

  it('shows the distance chip as inactive when the location is off', () => {
    create({ radius: '5' });
    expect(root.querySelector('.chip')!.classList).not.toContain('inactive');

    location.state.set('denied');
    fixture.detectChanges();

    const chip = root.querySelector('.chip')!;
    expect(chip.classList).toContain('inactive');
    expect(chip.textContent).toContain('Within 5 km (location off)');
  });

  it('removes a filter when its chip is clicked and leaves the others', () => {
    create({ categories: 'MUSIC,TECH', free: '1' });

    click('.chip', 'Music close');

    expect(lastNavigation()).toMatchObject({ categories: 'TECH', free: '1' });
  });

  it('keeps being open in the URL', () => {
    create();
    click('.toggle');
    expect(lastNavigation()).toEqual({ filters: 'open' });

    params.next(convertToParamMap({ filters: 'open' }));
    fixture.detectChanges();
    expect(root.querySelector('.body')).not.toBeNull();

    click('.toggle');
    expect(lastNavigation()).toEqual({ filters: null });
  });

  it('loads the cities once, when the panel opens', () => {
    create();
    expect(events.getCities).not.toHaveBeenCalled();

    params.next(convertToParamMap({ filters: 'open' }));
    fixture.detectChanges();
    params.next(convertToParamMap({ filters: 'open', city: 'Turda' }));
    fixture.detectChanges();

    expect(events.getCities).toHaveBeenCalledOnce();
    const options = Array.from(root.querySelectorAll('.city option')).map((option) => option.textContent?.trim());
    expect(options).toEqual(['Any city', 'Cluj-Napoca', 'Turda']);
  });

  it('applies several edits at once and closes', () => {
    create({ filters: 'open' });

    click('app-category-filter button', 'Music');
    click('.option', 'Happening now');
    root.querySelector<HTMLInputElement>('input[role="switch"]')!.click();
    fixture.detectChanges();
    click('.apply');

    expect(lastNavigation()).toMatchObject({
      categories: 'MUSIC',
      when: 'HAPPENING_NOW',
      free: '1',
      filters: null,
    });
  });

  function hideJoinedSwitch(): HTMLInputElement | null | undefined {
    return Array.from(root.querySelectorAll('.switch'))
      .find((label) => label.textContent?.includes('Hide joined events'))
      ?.querySelector('input');
  }

  it.each(['discover', 'map'] as const)('can stop hiding joined events on %s', (mode) => {
    create({ filters: 'open' }, mode);
    expect(hideJoinedSwitch()?.checked).toBe(true);

    hideJoinedSwitch()!.click();
    fixture.detectChanges();
    click('.apply');

    expect(lastNavigation()).toMatchObject({ joined: '1', filters: null });
  });

  it('restores the joined events switch from the URL, with a chip that turns it back on', () => {
    create({ joined: '1' });
    expect(root.querySelector('.chip')!.textContent).toContain('Joined events shown');

    click('.chip');
    expect(lastNavigation()).toMatchObject({ joined: null });

    params.next(convertToParamMap({ joined: '1', filters: 'open' }));
    fixture.detectChanges();
    expect(hideJoinedSwitch()?.checked).toBe(false);
  });

  it('has no joined events switch or chip on swipe, which always hides them', () => {
    create({ filters: 'open', joined: '1' }, 'swipe');

    expect(hideJoinedSwitch()).toBeUndefined();
    expect(root.querySelector('.toggle')!.textContent).not.toContain('(');
  });

  it('does not touch the URL until Apply is pressed', () => {
    create({ filters: 'open' });

    click('.option', 'Past');

    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('resets every filter in the draft', () => {
    create({ filters: 'open', categories: 'MUSIC', when: 'PAST', free: '1', sort: 'PUBLISHED' });

    click('.reset');
    click('.apply');

    expect(lastNavigation()).toMatchObject({
      categories: null,
      when: null,
      free: null,
      sort: null,
      dir: null,
    });
  });

  it('sorts with a direction that starts at the default of the chosen sort', async () => {
    create({ filters: 'open' });
    const select = root.querySelector<HTMLSelectElement>('#event-sort')!;

    select.value = 'PARTICIPANTS';
    select.dispatchEvent(new Event('change'));
    await fixture.whenStable();
    fixture.detectChanges();
    expect(root.querySelector('.direction')!.textContent?.trim()).toBe('↓');

    click('.direction');
    expect(root.querySelector('.direction')!.textContent?.trim()).toBe('↑');
    click('.apply');
    expect(lastNavigation()).toMatchObject({ sort: 'PARTICIPANTS', dir: 'ASC' });
  });

  it('offers For you first, with no direction to flip', () => {
    create({ filters: 'open' });

    const options = Array.from(root.querySelectorAll<HTMLOptionElement>('#event-sort option'));
    expect(options[0].textContent?.trim()).toBe('For you');
    expect(options[0].selected).toBe(true);
    expect(root.querySelector('.direction')).toBeNull();
  });

  it('puts the start order in the URL, since For you is the default', async () => {
    create({ filters: 'open' });
    const select = root.querySelector<HTMLSelectElement>('#event-sort')!;

    select.value = 'STARTS_AT';
    select.dispatchEvent(new Event('change'));
    await fixture.whenStable();
    fixture.detectChanges();
    expect(root.querySelector('.direction')!.textContent?.trim()).toBe('↑');
    click('.apply');

    expect(lastNavigation()).toMatchObject({ sort: 'STARTS_AT', dir: null });
  });

  it('asks for the location before using a distance', async () => {
    create({ filters: 'open' });

    click('.option', '5 km');
    await fixture.whenStable();
    fixture.detectChanges();
    click('.apply');

    expect(location.locate).toHaveBeenCalled();
    expect(lastNavigation()).toMatchObject({ radius: '5' });
  });

  it('disables distance and explains why when the location is refused', async () => {
    create({ filters: 'open' });
    location.locate.mockResolvedValue(null);
    location.state.set('denied');
    fixture.detectChanges();

    expect(root.textContent).toContain('Allow location access to use distance');
    const radius = Array.from(root.querySelectorAll<HTMLButtonElement>('.option')).find(
      (button) => button.textContent?.trim() === '5 km',
    )!;
    expect(radius.disabled).toBe(true);
    const distance = Array.from(root.querySelectorAll<HTMLOptionElement>('#event-sort option')).find(
      (option) => option.value === 'DISTANCE',
    )!;
    expect(distance.disabled).toBe(true);
  });

  it('does not set a distance when the location turns out to be unavailable', async () => {
    create({ filters: 'open' });
    location.locate.mockResolvedValue(null);

    click('.option', '10 km');
    await fixture.whenStable();
    fixture.detectChanges();
    click('.apply');

    expect(lastNavigation()['radius']).toBeNull();
  });

  describe('per page', () => {
    it('hides Past and All on Swipe', () => {
      create({ filters: 'open' }, 'swipe');

      const options = Array.from(root.querySelectorAll('[aria-label="When"] .option')).map((option) =>
        option.textContent?.trim(),
      );
      expect(options).toEqual(['Upcoming', 'Happening now']);
    });

    it('hides Sort by on the map', () => {
      create({ filters: 'open' }, 'map');

      expect(root.querySelector('#event-sort')).toBeNull();
    });

    it('leaves the sort out of the URL when the map filters apply', () => {
      create({ filters: 'open', sort: 'PUBLISHED', categories: 'MUSIC' }, 'map');

      click('.apply');

      expect(lastNavigation()).toMatchObject({ categories: 'MUSIC', sort: null, dir: null });
    });

    it('leaves the sort out of the URL when a map chip is removed', () => {
      create({ categories: 'MUSIC' }, 'map');

      click('.chip', 'Music close');

      expect(lastNavigation()).toMatchObject({ categories: null, sort: null, dir: null });
    });

    it('shows everything on Discover', () => {
      create({ filters: 'open' });

      expect(root.querySelectorAll('[aria-label="When"] .option')).toHaveLength(4);
      expect(root.querySelector('#event-sort')).not.toBeNull();
    });
  });
});
