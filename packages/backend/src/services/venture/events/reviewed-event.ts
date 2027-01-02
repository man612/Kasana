import { VENTURE_CASH_FLOW_MODE, VENTURE_DEAL_STATUS, VENTURE_EVENT_TYPE } from '@bt/shared/types/venture';
import { Money } from '@common/types/money';
import { calendarDay } from '@common/utils/indonesia-zone';
import { ConflictError, NotFoundError } from '@js/errors';
import type VentureDeals from '@models/venture/venture-deals.model';
import VentureEvents from '@models/venture/venture-events.model';
import { getOrCreateUserSettings } from '@services/user-settings/get-or-create-user-settings';
import { createHash } from 'node:crypto';

import { findVentureDealOrThrow } from '../helpers';
import { createVentureEvent } from './create.service';

export type VentureCommand =
  | { operation: 'ventureInitial'; payload: { deal: string; version: string } }
  | { operation: 'ventureValuation'; payload: { deal: string; version: string; date: string; amount: number } };

export const isVentureCommand = (command: string): command is VentureCommand['operation'] =>
  command === 'ventureInitial' || command === 'ventureValuation';

export function ventureReviewVersion(deal: VentureDeals, events: VentureEvents[]): string {
  const versions = events
    .toSorted((a, b) => a.id.localeCompare(b.id))
    .map((event) => [
      event.id,
      event.updatedAt.toISOString(),
      event.eventDate,
      event.type,
      event.grossAmount?.toDecimalString(10),
      event.lpNetAmount?.toDecimalString(10),
      event.navAfter?.toDecimalString(10),
    ]);
  return createHash('sha256')
    .update(
      JSON.stringify([
        deal.id,
        deal.updatedAt.toISOString(),
        deal.name,
        deal.status,
        deal.platformId,
        deal.principal.toDecimalString(10),
        deal.entryFee.toDecimalString(10),
        deal.investmentDate,
        versions,
      ]),
    )
    .digest('hex');
}

export async function ownedVenture(userId: number, id: string, lock = false) {
  const deal = await findVentureDealOrThrow({ id, userId, lock });
  if (deal.currencyCode !== 'IDR') throw new NotFoundError({ message: 'Investasi IDR tidak tersedia.' });
  return deal;
}

function changed() {
  return new ConflictError({ message: 'Periksa kembali investasi dan riwayatnya.' });
}

// The caller has reserved the command UUID. The deal lock also serializes edits
// from the regular venture endpoints while the reviewed event is written.
export async function applyVentureReview(userId: number, input: VentureCommand) {
  const { deal: id, version } = input.payload;
  const deal = await ownedVenture(userId, id, true);
  const events = await VentureEvents.findAll({
    where: { dealId: id },
    order: [
      ['eventDate', 'ASC'],
      ['createdAt', 'ASC'],
    ],
  });
  if (
    ventureReviewVersion(deal, events) !== version ||
    (deal.status !== VENTURE_DEAL_STATUS.outstanding && deal.status !== VENTURE_DEAL_STATUS.partial_exit)
  )
    throw changed();
  const [settings] = await getOrCreateUserSettings({ userId });
  const today = calendarDay(settings.settings.timezone ?? 'WIB');
  const initial = input.operation === 'ventureInitial';
  const date = initial ? deal.investmentDate : input.payload.date;
  const latest = events.at(-1);
  if (date > today || (initial ? events.length > 0 : !latest || date < latest.eventDate)) throw changed();
  if (
    !initial &&
    latest?.type === VENTURE_EVENT_TYPE.nav_update &&
    latest.eventDate === date &&
    latest.navAfter?.equals(Money.fromDecimal(input.payload.amount))
  )
    throw changed();
  const saved = await createVentureEvent({
    userId,
    dealId: id,
    type: initial ? VENTURE_EVENT_TYPE.initial_investment : VENTURE_EVENT_TYPE.nav_update,
    cashFlowMode: initial ? VENTURE_CASH_FLOW_MODE.out_of_wallet : VENTURE_CASH_FLOW_MODE.none,
    eventDate: date,
    ...(initial ? {} : { navAfter: String(input.payload.amount) }),
  });
  return [id, saved.id];
}
