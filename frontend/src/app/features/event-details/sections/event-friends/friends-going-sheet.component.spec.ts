import { Component } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_BOTTOM_SHEET_DATA, MatBottomSheetRef } from '@angular/material/bottom-sheet';
import { provideRouter } from '@angular/router';
import { User } from '../../../../core/models/user.model';
import { FriendsGoingSheetComponent } from './friends-going-sheet.component';

@Component({ template: '' })
class BlankComponent {}

const FRIENDS: User[] = [
  { id: 2, displayName: 'Ana Pop', avatarUrl: null, city: 'Cluj-Napoca' },
  { id: 3, displayName: 'Mihai Ionescu', avatarUrl: '/mihai.jpg', city: null },
];

describe('FriendsGoingSheetComponent', () => {
  const dismiss = vi.fn();
  let fixture: ComponentFixture<FriendsGoingSheetComponent>;
  let sheet: HTMLElement;

  beforeEach(() => {
    dismiss.mockClear();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: 'users/:id', component: BlankComponent }]),
        { provide: MAT_BOTTOM_SHEET_DATA, useValue: { friends: FRIENDS } },
        { provide: MatBottomSheetRef, useValue: { dismiss } },
      ],
    });
    fixture = TestBed.createComponent(FriendsGoingSheetComponent);
    sheet = fixture.nativeElement;
    fixture.detectChanges();
  });

  it('lists every friend with a link to their profile', () => {
    const links = Array.from(sheet.querySelectorAll('a'));
    expect(links.map((link) => link.getAttribute('href'))).toEqual(['/users/2', '/users/3']);
    expect(links.map((link) => link.querySelector('.name')?.textContent)).toEqual([
      'Ana Pop',
      'Mihai Ionescu',
    ]);
  });

  it('shows the city only when the friend has one', () => {
    const cities = Array.from(sheet.querySelectorAll('li')).map(
      (item) => item.querySelector('.city')?.textContent ?? null,
    );
    expect(cities).toEqual(['Cluj-Napoca', null]);
  });

  it('is labelled by its heading', () => {
    const heading = sheet.querySelector('h2')!;
    expect(heading.textContent).toBe('Friends going');
    expect(sheet.querySelector('section')?.getAttribute('aria-labelledby')).toBe(heading.id);
  });

  it('closes when a friend is chosen', async () => {
    sheet.querySelector('a')!.click();
    await fixture.whenStable();
    expect(dismiss).toHaveBeenCalledOnce();
  });
});
