import { TRACKER_STATUSES, type RecordId } from '@bt/shared/types';
import { dateBound } from '@common/lib/zod/custom-types';
import { calendarDay, midnight, type IndonesiaZone } from '@common/utils/indonesia-zone';
import { ConflictError, NotFoundError, ValidationError } from '@js/errors';
import Trackers from '@models/trackers.model';
import { withTransaction } from '@services/common/with-transaction';
import { getOrCreateUserSettings } from '@services/user-settings/get-or-create-user-settings';
import { z } from 'zod';

const prior = z.string().datetime().nullable();
export const trackerPeriodReviewSchema = z.strictObject({
  before: z.strictObject({ startDate: prior, endDate: prior }),
  start: dateBound().nullable(),
  end: dateBound().nullable(),
  zone: z.enum(['WIB', 'WITA', 'WIT']),
});

function boundary(zone: IndonesiaZone, day: string | null, previous: Date | null, end = false) {
  if (!day) return null;
  if (previous && calendarDay(zone, previous) === day) return previous;
  const instant = midnight(zone, day);
  return end ? new Date(instant.getTime() + 86_399_999) : instant;
}

export const updateReviewedTrackerPeriod = withTransaction(
  async (userId: number, id: RecordId, review: z.infer<typeof trackerPeriodReviewSchema>) => {
    const tracker = await Trackers.findOne({ where: { id, userId }, lock: true });
    if (!tracker) throw new NotFoundError({ message: 'Pelacak pengeluaran tidak tersedia.' });
    const [settings] = await getOrCreateUserSettings({ userId });
    const zone = settings.settings.timezone ?? 'WIB';
    const changed = tracker.status !== TRACKER_STATUSES.active || tracker.rulesEnabled || tracker.aiEnabled;
    if (changed || review.zone !== zone)
      throw new ConflictError({ message: 'Periksa kembali periode pelacak manual.' });

    const startDate = boundary(zone, review.start, tracker.startDate);
    const endDate = boundary(zone, review.end, tracker.endDate, true);
    if (startDate && endDate && startDate > endDate) {
      throw new ValidationError({ message: 'Tanggal selesai harus pada atau setelah tanggal mulai.' });
    }
    const start = tracker.startDate?.toISOString() ?? null;
    const end = tracker.endDate?.toISOString() ?? null;
    if (start === (startDate?.toISOString() ?? null) && end === (endDate?.toISOString() ?? null)) {
      return { id, startDate, endDate };
    }
    if (start !== review.before.startDate || end !== review.before.endDate) {
      throw new ConflictError({ message: 'Periksa kembali periode pelacak manual.' });
    }
    await tracker.update({ startDate, endDate });
    return { id, startDate, endDate };
  },
);
