export interface EventPost {
  id: number;
  userId: number;
  eventId: number;
  authorName: string;
  authorAvatar: string | null;
  rating: number;
  text: string | null;
  createdAt: string;
  photoUrls: string[];
  commentCount: number;
}

export interface EventPostsResponse {
  averageRating: number | null;
  count: number;
  posts: EventPost[];
}

export interface CreatePostRequest {
  rating: number;
  text: string | null;
}

export type UpdatePostRequest = CreatePostRequest;

export interface PostComment {
  id: number;
  postId: number;
  userId: number;
  authorName: string;
  authorAvatar: string | null;
  text: string;
  createdAt: string;
}

export interface CreateCommentRequest {
  text: string;
}

// Must match the backend limit (PostPhotoService).
export const MAX_PHOTOS_PER_POST = 3;
export const TOO_MANY_PHOTOS_MESSAGE = `You can add up to ${MAX_PHOTOS_PER_POST} photos`;
