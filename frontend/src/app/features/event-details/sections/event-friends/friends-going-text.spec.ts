import { friendsGoingText } from './friends-going-text';

describe('friendsGoingText', () => {
  it('is empty when nobody is going', () => {
    expect(friendsGoingText([])).toBe('');
  });

  it('names a single friend', () => {
    expect(friendsGoingText(['Ana Pop'])).toBe('Ana is going');
  });

  it('names two friends', () => {
    expect(friendsGoingText(['Ana Pop', 'Mihai Ionescu'])).toBe('Ana and Mihai are going');
  });

  it('names two friends and counts one other', () => {
    expect(friendsGoingText(['Ana Pop', 'Mihai Ionescu', 'Radu Stan'])).toBe(
      'Ana, Mihai and 1 other friend are going',
    );
  });

  it('names two friends and counts the others', () => {
    expect(friendsGoingText(['Ana Pop', 'Mihai Ionescu', 'Radu Stan', 'Elena Stan'])).toBe(
      'Ana, Mihai and 2 other friends are going',
    );
  });

  it('uses only the first word of each name and ignores extra spaces', () => {
    expect(friendsGoingText(['  Ana   Maria Pop ', 'Mihai'])).toBe('Ana and Mihai are going');
  });
});
