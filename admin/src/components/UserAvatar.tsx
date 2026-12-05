import { Avatar } from '@mantine/core';
import { config } from '@/config';

const initials = (name?: string | null) =>
  (name ?? '')
    .trim()
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((p) => p[0]!.toUpperCase())
    .join('') || '?';

/** A customer's or driver's profile picture (from the apps), or their initials when there is none. */
export function UserAvatar({ url, name, size = 40 }: { url?: string | null; name?: string | null; size?: number }) {
  const src = url ? (/^https?:\/\//.test(url) ? url : `${config.apiBaseUrl}${url}`) : null;
  return (
    <Avatar src={src} size={size} radius="xl" color="ocean" alt={name ?? ''}>
      {initials(name)}
    </Avatar>
  );
}
