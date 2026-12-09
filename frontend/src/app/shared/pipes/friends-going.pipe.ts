import { Pipe, PipeTransform } from '@angular/core';

@Pipe({ name: 'friendsGoing' })
export class FriendsGoingPipe implements PipeTransform {
  transform(count: number): string {
    return `${count} ${count === 1 ? 'friend' : 'friends'} going`;
  }
}
