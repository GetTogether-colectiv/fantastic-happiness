import { FriendsGoingPipe } from './friends-going.pipe';

describe('FriendsGoingPipe', () => {
  const pipe = new FriendsGoingPipe();

  it('uses the singular for one friend', () => {
    expect(pipe.transform(1)).toBe('1 friend going');
  });

  it('uses the plural for several friends', () => {
    expect(pipe.transform(3)).toBe('3 friends going');
  });
});
