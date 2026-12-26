import { TestBed } from '@angular/core/testing';
import { ForYouTagComponent } from './for-you-tag.component';

describe('ForYouTagComponent', () => {
  it('says the event was picked for the user', () => {
    const fixture = TestBed.createComponent(ForYouTagComponent);
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).textContent?.trim()).toBe('For you');
  });
});
