import { ComponentFixture, TestBed } from '@angular/core/testing';
import { EventCategory } from '../../../../core/models/event.model';
import { CategoryBarsComponent } from './category-bars.component';

describe('CategoryBarsComponent', () => {
  let fixture: ComponentFixture<CategoryBarsComponent>;
  let chart: HTMLElement;

  beforeEach(() => {
    fixture = TestBed.createComponent(CategoryBarsComponent);
    chart = fixture.nativeElement;
  });

  function show(counts: Partial<Record<EventCategory, number>>): void {
    fixture.componentRef.setInput('counts', counts);
    fixture.detectChanges();
  }

  function rows(): { label: string | null; width: string }[] {
    return Array.from(chart.querySelectorAll('li'), (row) => ({
      label: row.getAttribute('aria-label'),
      width: row.querySelector<HTMLElement>('.bar')!.style.width,
    }));
  }

  it('sorts categories from most to least attended, sized against the largest', () => {
    show({ SPORTS: 3, MUSIC: 6, ART: 1 });

    expect(chart.querySelector('h3')?.textContent).toBe('Your categories');
    expect(rows()).toEqual([
      { label: 'Music: 6 events', width: '100%' },
      { label: 'Sports: 3 events', width: '50%' },
      { label: 'Art: 1 event', width: `${(1 / 6) * 100}%` },
    ]);
  });

  it('keeps the given order for categories with the same count', () => {
    show({ FOOD: 2, TECH: 2, OUTDOORS: 2 });

    expect(rows().map((row) => row.label)).toEqual([
      'Food: 2 events',
      'Tech: 2 events',
      'Outdoors: 2 events',
    ]);
  });

  it('shows the category name, icon and count in each row', () => {
    show({ OUTDOORS: 4 });

    const row = chart.querySelector('li')!;
    expect(row.querySelector('mat-icon')?.textContent?.trim()).toBe('park');
    expect(row.querySelector('.name')?.textContent).toContain('Outdoors');
    expect(row.querySelector('.count')?.textContent).toBe('4');
  });

  it('shows nothing without categories', () => {
    show({});

    expect(chart.querySelector('h3')).toBeNull();
    expect(chart.querySelector('li')).toBeNull();
  });
});
