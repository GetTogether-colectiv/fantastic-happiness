import { ComponentFixture, TestBed } from '@angular/core/testing';
import { AvatarStackComponent } from './avatar-stack.component';

const USERS = Array.from({ length: 6 }, (_, index) => ({
  id: index + 1,
  displayName: `User ${index + 1}`,
  avatarUrl: null,
}));

describe('AvatarStackComponent', () => {
  let fixture: ComponentFixture<AvatarStackComponent>;
  let stack: HTMLElement;

  beforeEach(() => {
    fixture = TestBed.createComponent(AvatarStackComponent);
    stack = fixture.nativeElement;
  });

  function show(users: typeof USERS, max?: number): void {
    fixture.componentRef.setInput('users', users);
    if (max !== undefined) {
      fixture.componentRef.setInput('max', max);
    }
    fixture.detectChanges();
  }

  it('shows at most four avatars and counts the rest', () => {
    show(USERS);
    expect(stack.querySelectorAll('app-avatar')).toHaveLength(4);
    expect(stack.querySelector('.more')?.textContent?.trim()).toBe('+2');
  });

  it('shows every avatar without a counter when they fit', () => {
    show(USERS.slice(0, 3));
    expect(stack.querySelectorAll('app-avatar')).toHaveLength(3);
    expect(stack.querySelector('.more')).toBeNull();
  });

  it('shows exactly the maximum without a counter', () => {
    show(USERS.slice(0, 4));
    expect(stack.querySelectorAll('app-avatar')).toHaveLength(4);
    expect(stack.querySelector('.more')).toBeNull();
  });

  it('honours a custom maximum', () => {
    show(USERS, 2);
    expect(stack.querySelectorAll('app-avatar')).toHaveLength(2);
    expect(stack.querySelector('.more')?.textContent?.trim()).toBe('+4');
  });

  it('is hidden from assistive technology', () => {
    show(USERS);
    expect(stack.getAttribute('aria-hidden')).toBe('true');
  });
});
