import { SUBSCRIPTION_PERIOD_STATUSES, type SubscriptionPeriodStatus } from '@bt/shared/types';
import { calendarDay, type IndonesiaZone } from '@common/utils/indonesia-zone';
import UserSettings from '@models/user-settings.model';

// One settings read per batch. Unconfigured books follow the same WIB
// default as the Flutter journal, reports and the settings endpoint.
export async function bookZones(owners: { userId: number }[]) {
  const ids = [...new Set(owners.map(({ userId }) => userId))];
  const zones = new Map<number, IndonesiaZone>();
  if (ids.length) {
    const records = await UserSettings.findAll({ attributes: ['userId', 'settings'], where: { userId: ids } });
    for (const { userId, settings } of records) zones.set(userId, settings.timezone ?? 'WIB');
  }
  return (userId: number): IndonesiaZone => zones.get(userId) ?? 'WIB';
}

// A DATEONLY due day remains open until the following local midnight.
export async function resolveOpenPeriodStatus({
  dueDate,
  userId,
}: {
  dueDate: string;
  userId: number;
}): Promise<SubscriptionPeriodStatus> {
  const zone = await bookZones([{ userId }]);
  return dueDate < calendarDay(zone(userId))
    ? SUBSCRIPTION_PERIOD_STATUSES.overdue
    : SUBSCRIPTION_PERIOD_STATUSES.upcoming;
}
