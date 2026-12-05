import { Injectable } from '@nestjs/common';
import { PrismaService } from '../prisma/prisma.service';
import { StorageService } from '../storage/storage.service';
import { Errors } from '../common/errors';
import { avatarPath } from './avatar';

const MAX_BYTES = 5 * 1024 * 1024;
const TYPES = ['image/jpeg', 'image/png', 'image/webp'];

function looksLikeImage(contentType: string, b: Buffer): boolean {
  if (contentType === 'image/jpeg') return b.length > 3 && b[0] === 0xff && b[1] === 0xd8 && b[2] === 0xff;
  if (contentType === 'image/png') return b.length > 8 && b.subarray(0, 8).equals(Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]));
  if (contentType === 'image/webp') return b.length > 12 && b.subarray(0, 4).toString('ascii') === 'RIFF' && b.subarray(8, 12).toString('ascii') === 'WEBP';
  return false;
}

/** Profile pictures for customers and drivers (stored in S3, served through GET /avatars/:userId). */
@Injectable()
export class AvatarService {
  constructor(
    private readonly prisma: PrismaService,
    private readonly storage: StorageService,
  ) {}

  async set(userId: string, contentTypeHeader: string, body: Buffer) {
    const contentType = contentTypeHeader.split(';')[0].trim().toLowerCase();
    if (!TYPES.includes(contentType)) throw Errors.invalid('avatar_type', 'Choose a JPEG, PNG or WebP picture');
    if (!body?.length) throw Errors.invalid('avatar_empty', 'Choose a picture');
    if (body.length > MAX_BYTES) throw Errors.invalid('avatar_too_large', 'The picture must be 5 MB or smaller');
    if (!looksLikeImage(contentType, body)) throw Errors.invalid('avatar_invalid', 'That file is not a picture');
    const { key } = await this.storage.putObject('avatars', userId, contentType, body);
    const u = await this.prisma.user.update({ where: { id: userId }, data: { avatarKey: key } });
    return { avatarUrl: avatarPath(u) };
  }

  async remove(userId: string) {
    await this.prisma.user.update({ where: { id: userId }, data: { avatarKey: null } });
    return { avatarUrl: null };
  }

  /** Short-lived S3 link for the redirect; null when the user has no picture. */
  async downloadUrl(userId: string): Promise<string | null> {
    const u = await this.prisma.user.findUnique({ where: { id: userId }, select: { avatarKey: true, deletedAt: true } });
    if (!u?.avatarKey || u.deletedAt) return null;
    return this.storage.presignDownload(u.avatarKey, 3600);
  }
}
