import { ACCOUNT_CATEGORIES, TRANSACTION_TYPES, isDedicatedFlowAccountCategory } from '@bt/shared/types';
import { VENTURE_CASH_FLOW_MODE, VENTURE_DEAL_STATUS, VENTURE_EVENT_TYPE } from '@bt/shared/types/venture';
import { Money } from '@common/types/money';
import { calendarDay, type IndonesiaZone } from '@common/utils/indonesia-zone';
import { ConflictError, NotFoundError } from '@js/errors';
import type Accounts from '@models/accounts.model';
import SubscriptionPeriods from '@models/subscription-periods.model';
import SubscriptionTransactions from '@models/subscription-transactions.model';
import TransactionSplits from '@models/transaction-splits.model';
import type Transactions from '@models/transactions.model';
import type VentureDeals from '@models/venture/venture-deals.model';
import VentureEventLinks from '@models/venture/venture-event-links.model';
import VentureEvents from '@models/venture/venture-events.model';
import { isPreBookingRow } from '@services/bank-data-providers/utils/stored-transaction-metadata';
import { getOrCreateUserSettings } from '@services/user-settings/get-or-create-user-settings';
import { createHash } from 'node:crypto';

import { findVentureDealOrThrow } from '../helpers';
import { linkTxsToEvent } from '../linking/link-txs-to-event.service';
import { unlinkTxFromEvent } from '../linking/unlink-tx-from-event.service';
import { createVentureEvent } from './create.service';
import { CARRY_BEARING_EVENT_TYPES, isCashFlowModeAllowed } from './event-helpers';

type Target = { deal: string; version: string };
type Source = { sourceName: string; zone: IndonesiaZone };

export type VentureCommand =
  | { operation: 'ventureInitial'; payload: Target }
  | {
      operation: 'ventureValuation';
      payload: Target & { date: string; amount: number };
    }
  | {
      operation: 'ventureCash';
      payload: Target & {
        date: string;
        kind: 'capital_call' | 'capital_refund' | 'distribution' | 'exit' | 'fee_payment';
        gross: number;
        net: number;
        value?: number;
        source?: Source;
      };
    }
  | { operation: 'ventureLink'; payload: Target & Source & { event: string } }
  | {
      operation: 'ventureUnlink';
      payload: Target & Source & { event: string };
    };

const modes = VENTURE_CASH_FLOW_MODE;
const kinds = VENTURE_EVENT_TYPE;

export const isVentureCommand = (command: string): command is VentureCommand['operation'] =>
  ['ventureInitial', 'ventureValuation', 'ventureCash', 'ventureLink', 'ventureUnlink'].includes(command);

export function ventureReviewVersion(deal: VentureDeals, events: VentureEvents[]): string {
  const versions = events
    .toSorted((a, b) => a.id.localeCompare(b.id))
    .map((event) => [
      event.id,
      event.updatedAt.toISOString(),
      event.eventDate,
      event.type,
      event.cashFlowMode,
      event.links?.map((link) => link.id).toSorted() ?? [],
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
  return new ConflictError({
    message: 'Periksa kembali investasi dan riwayatnya.',
  });
}

function inflow(type: VENTURE_EVENT_TYPE) {
  return CARRY_BEARING_EVENT_TYPES.includes(type) || type === kinds.capital_refund;
}

async function checkJournal(
  account: Accounts,
  row: Transactions,
  source: Source,
  zone: IndonesiaZone,
  date: string,
  type: VENTURE_EVENT_TYPE,
  amount: Money,
) {
  const where = { transactionId: row.id };
  if (
    source.zone !== zone ||
    source.sourceName !== account.name ||
    isDedicatedFlowAccountCategory(account.accountCategory) ||
    account.accountCategory === ACCOUNT_CATEGORIES.investment ||
    row.transactionType !== (inflow(type) ? TRANSACTION_TYPES.income : TRANSACTION_TYPES.expense) ||
    !row.amount.equals(amount) ||
    row.time.getTime() > Date.now() ||
    calendarDay(zone, row.time) !== date ||
    isPreBookingRow({ tx: row }) ||
    row.refundLinked ||
    row.paymentLinkSnapshot ||
    (row.paymentAmount && !row.paymentAmount.equals(row.amount)) ||
    (await SubscriptionPeriods.findOne({ where })) ||
    (await SubscriptionTransactions.findOne({ where })) ||
    (await TransactionSplits.findOne({ where }))
  )
    throw changed();
}

// The book command owns the deal, account and journal locks and verifies the cash balance.
export async function applyVentureReview(
  userId: number,
  input: VentureCommand,
  account?: Accounts,
  journal?: Transactions,
) {
  const { deal: id, version } = input.payload;
  const deal = await ownedVenture(userId, id);
  const events = await VentureEvents.findAll({
    where: { dealId: id },
    include: [{ model: VentureEventLinks, as: 'links' }],
    order: [
      ['eventDate', 'ASC'],
      ['createdAt', 'ASC'],
      ['id', 'ASC'],
    ],
  });
  if (ventureReviewVersion(deal, events) !== version) throw changed();
  const [settings] = await getOrCreateUserSettings({ userId });
  const zone = settings.settings.timezone ?? 'WIB';

  if (input.operation === 'ventureLink' || input.operation === 'ventureUnlink') {
    const event = events.find((row) => row.id === input.payload.event);
    if (!account || !journal || !event?.lpNetAmount || !isCashFlowModeAllowed({ type: event.type, mode: modes.linked }))
      throw changed();
    const links = event.links ?? [];
    if (input.operation === 'ventureUnlink') {
      const [link] = links;
      if (
        event.cashFlowMode !== modes.linked ||
        links.length !== 1 ||
        link?.transactionId !== journal.id ||
        input.payload.zone !== zone ||
        input.payload.sourceName !== account.name ||
        !link.amount.equals(journal.amount)
      )
        throw changed();
      await unlinkTxFromEvent({ userId, eventId: event.id, linkId: link.id });
      await event.update({ cashFlowMode: modes.out_of_wallet });
    } else {
      if (event.cashFlowMode !== modes.out_of_wallet || links.length) throw changed();
      await checkJournal(account, journal, input.payload, zone, event.eventDate, event.type, event.lpNetAmount);
      await linkTxsToEvent({
        userId,
        eventId: event.id,
        transactionIds: [journal.id],
      });
      await event.update({ cashFlowMode: modes.linked });
    }
    return [id, event.id];
  }

  if (deal.status !== VENTURE_DEAL_STATUS.outstanding && deal.status !== VENTURE_DEAL_STATUS.partial_exit)
    throw changed();
  const params = { userId, dealId: id };
  const today = calendarDay(zone);
  if (input.operation === 'ventureInitial') {
    if (journal || events.length || deal.investmentDate > today) throw changed();
    const saved = await createVentureEvent({
      ...params,
      type: kinds.initial_investment,
      cashFlowMode: modes.out_of_wallet,
      eventDate: deal.investmentDate,
    });
    return [id, saved.id];
  }
  const latest = events.at(-1);
  const { date } = input.payload;
  if (date > today || !latest || date < latest.eventDate) throw changed();
  if (input.operation === 'ventureValuation') {
    const { amount } = input.payload;
    if (
      journal ||
      (latest.type === kinds.nav_update &&
        latest.eventDate === date &&
        latest.navAfter?.equals(Money.fromDecimal(amount)))
    )
      throw changed();
    const saved = await createVentureEvent({
      ...params,
      type: kinds.nav_update,
      cashFlowMode: modes.none,
      eventDate: date,
      navAfter: String(amount),
    });
    return [id, saved.id];
  }

  const { kind, gross, net, source, value } = input.payload;
  const type = kinds[kind];
  const carries = CARRY_BEARING_EVENT_TYPES.includes(type);
  if (
    net > gross ||
    (!carries && net !== gross) ||
    (kind === 'exit' && value === undefined) ||
    (!carries && value !== undefined) ||
    Boolean(journal) !== Boolean(source)
  )
    throw changed();
  const amount = Money.fromDecimal(net);
  if (account && journal && source) await checkJournal(account, journal, source, zone, date, type, amount);
  const saved = await createVentureEvent({
    ...params,
    type,
    eventDate: date,
    cashFlowMode: journal ? modes.linked : modes.out_of_wallet,
    grossAmount: String(gross),
    ...(value === undefined ? {} : { navAfter: String(value) }),
    ...(journal ? { transactionIds: [journal.id] } : {}),
  });
  // The user's net is a reviewed amount. Keep the deal's configured carry calculation.
  if (!saved.lpNetAmount?.equals(amount)) throw changed();
  return [id, saved.id];
}
