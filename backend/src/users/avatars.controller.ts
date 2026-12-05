import { Controller, Get, Param, ParseUUIDPipe, Res } from '@nestjs/common';
import { ApiTags } from '@nestjs/swagger';
import { Response } from 'express';
import { Public } from '../auth/decorators';
import { Errors } from '../common/errors';
import { AvatarService } from './avatar.service';

/**
 * Profile pictures, linked from `avatarUrl` fields (the apps load them as plain images, so no sign-in).
 * The id is a random UUID and the link redirects to a short-lived S3 URL.
 */
@ApiTags('avatars')
@Controller('avatars')
export class AvatarsController {
  constructor(private readonly avatars: AvatarService) {}

  @Public()
  @Get(':userId')
  async get(@Param('userId', ParseUUIDPipe) userId: string, @Res() res: Response) {
    const url = await this.avatars.downloadUrl(userId);
    if (!url) throw Errors.notFound('Picture');
    res.setHeader('Cache-Control', 'private, max-age=1800');
    res.redirect(302, url);
  }
}
