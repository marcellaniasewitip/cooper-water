import { createHash } from 'crypto';

/**
 * Public path of a user's profile picture, relative to the API host (the apps prepend their base URL), or null
 * when there is none. The `v` part changes with every new photo so caches pick it up.
 */
export function avatarPath(user: { id: string; avatarKey?: string | null } | null | undefined): string | null {
  if (!user?.avatarKey) return null;
  const v = createHash('sha1').update(user.avatarKey).digest('hex').slice(0, 10);
  return `/api/v1/avatars/${user.id}?v=${v}`;
}
