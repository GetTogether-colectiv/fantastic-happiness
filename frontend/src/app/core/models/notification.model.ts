export type NotificationType = 'NEW_EVENT' | 'RATE_EVENT' | 'FRIEND_REQUEST';

export interface AppNotification {
  id: number;
  type: NotificationType;
  payload: Record<string, unknown>;
  createdAt: string;
  readAt: string | null;
}

export interface UnreadCount {
  count: number;
}

export type FriendRequestAnswer = 'FRIEND_REQUEST_ACCEPTED' | 'FRIEND_REQUEST_DECLINED';

export const FRIEND_REQUEST_CANCELLED = 'FRIEND_REQUEST_CANCELLED';

export interface LiveNotification {
  type: NotificationType | FriendRequestAnswer | typeof FRIEND_REQUEST_CANCELLED;
  payload: Record<string, unknown>;
}

export function isFriendRequestAnswer(type: LiveNotification['type']): type is FriendRequestAnswer {
  return type === 'FRIEND_REQUEST_ACCEPTED' || type === 'FRIEND_REQUEST_DECLINED';
}
