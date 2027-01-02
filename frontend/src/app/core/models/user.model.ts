import { EventCategory } from './event.model'

export type UserRole = 'USER' | 'ADMIN';

export interface User {
  id: number;
  displayName: string;
  avatarUrl: string | null;
  city: string | null;
  /** Missing in sessions saved before roles existed; those are normal users until they sign in again. */
  role?: UserRole;
}

export interface UserProfile extends User {
  preferredCategories: EventCategory[];
}

export interface ProfileUpdate {
  displayName: string;
  city: string | null;
  avatarUrl: string | null;
}
