// Must match the backend limits (PhotoStorage and spring.servlet.multipart.max-file-size).
export const MAX_PHOTO_SIZE_MB = 5;
export const MAX_PHOTO_SIZE_BYTES = MAX_PHOTO_SIZE_MB * 1024 * 1024;
export const ALLOWED_PHOTO_TYPES = ['image/jpeg', 'image/png', 'image/webp'];
export const INVALID_PHOTO_MESSAGE = `Only JPG, PNG or WebP up to ${MAX_PHOTO_SIZE_MB} MB`;

export function isValidPhoto(file: File): boolean {
  return ALLOWED_PHOTO_TYPES.includes(file.type) && file.size > 0 && file.size <= MAX_PHOTO_SIZE_BYTES;
}
