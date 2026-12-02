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

export interface LiveNotification {
  type: NotificationType | FriendRequestAnswer;
  payload: Record<string, unknown>;
}

export function isFriendRequestAnswer(type: LiveNotification['type']): type is FriendRequestAnswer {
  return type === 'FRIEND_REQUEST_ACCEPTED' || type === 'FRIEND_REQUEST_DECLINED';
}
