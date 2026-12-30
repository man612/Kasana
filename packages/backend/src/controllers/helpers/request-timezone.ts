import { indonesiaZones, type IndonesiaZone } from '@common/utils/indonesia-zone';
import { ValidationError } from '@js/errors';
import UserSettings from '@models/user-settings.model';
import { isIdrOnlyBetaEnabled } from '@services/currencies/idr-beta-policy';
import type { Request } from 'express';

export async function requestTimezone({
  req,
  userId,
}: {
  req: Request;
  userId: number;
}): Promise<IndonesiaZone | undefined> {
  const header = req.get('X-Timezone');
  if (!header) {
    const row = await UserSettings.findOne({ where: { userId }, attributes: ['settings'] });
    const saved = row?.settings.timezone;
    if (saved && Object.hasOwn(indonesiaZones, saved)) return saved;
    return isIdrOnlyBetaEnabled() ? 'WIB' : undefined;
  }
  for (const zone of Object.keys(indonesiaZones) as IndonesiaZone[]) {
    if (header === zone || header === indonesiaZones[zone]) return zone;
  }
  throw new ValidationError({ message: 'Pilih WIB, WITA atau WIT.' });
}
