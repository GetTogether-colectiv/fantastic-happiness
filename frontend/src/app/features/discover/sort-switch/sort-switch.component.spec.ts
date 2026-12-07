import { ComponentFixture, TestBed } from '@angular/core/testing';
import { EventSort } from '../../../core/models/event.model';
import { SortSwitchComponent } from './sort-switch.component';

describe('SortSwitchComponent', () => {
  let fixture: ComponentFixture<SortSwitchComponent>;
  const sortChange = vi.fn<(sort: EventSort) => void>();

  function render(sort: EventSort): HTMLButtonElement[] {
    fixture = TestBed.createComponent(SortSwitchComponent);
    fixture.componentRef.setInput('sort', sort);
    sortChange.mockReset();
    fixture.componentInstance.sortChange.subscribe(sortChange);
    fixture.detectChanges();
    return Array.from(fixture.nativeElement.querySelectorAll('button'));
  }

  it('offers both sorts, For you first', () => {
    const buttons = render('forYou');

    expect(buttons.map((button) => button.textContent?.trim())).toEqual(['For you', 'Soonest']);
  });

  it('marks the current sort as pressed', () => {
    const forYou = render('forYou');
    expect(forYou.map((button) => button.getAttribute('aria-pressed'))).toEqual(['true', 'false']);

    fixture.componentRef.setInput('sort', 'soonest');
    fixture.detectChanges();
    expect(forYou.map((button) => button.getAttribute('aria-pressed'))).toEqual(['false', 'true']);
  });

  it('reports the other sort when it is clicked', () => {
    const [, soonest] = render('forYou');

    soonest.click();

    expect(sortChange).toHaveBeenCalledExactlyOnceWith('soonest');
  });

  it('stays quiet when the current sort is clicked again', () => {
    const [forYou] = render('forYou');

    forYou.click();

    expect(sortChange).not.toHaveBeenCalled();
  });
});
