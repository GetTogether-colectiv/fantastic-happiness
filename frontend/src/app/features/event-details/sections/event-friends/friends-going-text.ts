const NAMED_FRIENDS = 2;

export function friendsGoingText(names: string[]): string {
  const firstNames = names.map((name) => name.trim().split(/\s+/)[0]);
  if (firstNames.length === 0) {
    return '';
  }
  if (firstNames.length === 1) {
    return `${firstNames[0]} is going`;
  }
  if (firstNames.length <= NAMED_FRIENDS) {
    return `${firstNames.join(' and ')} are going`;
  }
  const others = firstNames.length - NAMED_FRIENDS;
  const noun = others === 1 ? 'friend' : 'friends';
  return `${firstNames.slice(0, NAMED_FRIENDS).join(', ')} and ${others} other ${noun} are going`;
}
