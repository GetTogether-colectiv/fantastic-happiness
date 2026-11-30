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
