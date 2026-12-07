import {
  BANK_PROVIDER_TYPE,
  ACCOUNT_TYPES,
  TRANSACTION_TYPES,
  TRANSACTION_TRANSFER_NATURE,
  NOTIFICATION_STATUSES,
  NOTIFICATION_TYPES,
  RecordId,
  type StuckPendingNotificationPayload,
} from '@bt/shared/types';
import { Money } from '@common/types/money';
import { generateRandomRecordId } from '@common/lib/record-id-helpers';
import { createTransaction } from '@services/transactions/create-transaction';
import { t } from '@i18n/index';
import { describe, expect, it } from '@jest/globals';
import * as helpers from '@tests/helpers';
import { useSelfHost } from '@tests/helpers/self-host';
import { seedSyntheticBankAccount, seedSyntheticBankConnection } from '@tests/helpers/synthetic-bank';
import { format, subDays } from 'date-fns';

import { notifyStuckPending } from './notify-stuck-pending';

const daysAgo = ({ days }: { days: number }) => format(subDays(new Date(), days), 'yyyy-MM-dd');

const pending = ({ amount, days }: { amount: string; days: number })=> ({
  amount,
  currency: 'EUR',
  isExpense: true,
  transactionDate: daysAgo({ days }),
  counterpartyIban: null,
  status: 'PDNG',
});

async function addPendingRows({ accountId, transactions }: { accountId: RecordId; transactions: ReturnType<typeof pending>[] }) {
  const owner = await helpers.getUserInfo({ raw: true });
  for (const tx of transactions) {
    await createTransaction({ userId: owner.id, accountId, accountType: ACCOUNT_TYPES.enableBanking, categoryId: owner.defaultCategoryId, amount: Money.fromDecimal(tx.amount), transactionType: TRANSACTION_TYPES.expense, transferNature: TRANSACTION_TRANSFER_NATURE.not_transfer, originalId: generateRandomRecordId(), time: new Date(`${tx.transactionDate}T00:00:00.000Z`), externalData: { rawTransaction: { status: tx.status } } });
  }
}

async function setupStoredPending({ transactions }: { transactions: ReturnType<typeof pending>[] }) {
  const owner = await helpers.getUserInfo({ raw: true });
  await helpers.addUserCurrencies({ currencyCodes: ['EUR'], raw: true });
  const connection = await seedSyntheticBankConnection({ userId: owner.id, providerType: BANK_PROVIDER_TYPE.ENABLE_BANKING });
  const accountId = await seedSyntheticBankAccount({ userId: owner.id, connectionId: connection.id, currencyCode: 'EUR' });
  await addPendingRows({ accountId, transactions });
  return { accountId };
}

const stuckIds = async () =>
  (await helpers.getStuckPending({ raw: true })).map((item) => item.transaction.id).toSorted();

const stuckNotifications = () => helpers.getNotifications({ type: NOTIFICATION_TYPES.stuckPending, raw: true });

const payloadIds = ({ notification }: { notification: { payload: unknown } }) =>
  [...(notification.payload as StuckPendingNotificationPayload).transactionIds].toSorted();

useSelfHost();

describe('notifyStuckPending', () => {
  it('creates one notification listing every stuck row', async () => {
    await setupStoredPending({
      transactions: [
        pending({ amount: '12.00', days: 20 }),
        pending({ amount: '30.00', days: 100 }),
        pending({ amount: '7.00', days: 2 }),
      ],
    });
    const ids = await stuckIds();
    expect(ids).toHaveLength(2);

    expect(await notifyStuckPending()).toEqual({ usersChecked: 1, notified: 1, failed: 0, errors: [] });

    const notifications = await stuckNotifications();
    expect(notifications).toHaveLength(1);
    expect(notifications[0]).toMatchObject({
      type: NOTIFICATION_TYPES.stuckPending,
      status: NOTIFICATION_STATUSES.unread,
      title: t({ key: 'transactions.reconciliation.stuckPendingNotification.title' }),
      message: t({ key: 'transactions.reconciliation.stuckPendingNotification.message', variables: { count: 2 } }),
    });
    expect(payloadIds({ notification: notifications[0]! })).toEqual(ids);
  });

  it('sends nothing when pending rows are younger than a week', async () => {
    await setupStoredPending({ transactions: [pending({ amount: '7.00', days: 2 })] });

    expect(await notifyStuckPending()).toEqual({ usersChecked: 0, notified: 0, failed: 0, errors: [] });
    expect(await stuckNotifications()).toEqual([]);
  });

  it('does not repeat while the previous notification is unread', async () => {
    await setupStoredPending({ transactions: [pending({ amount: '12.00', days: 20 })] });

    await notifyStuckPending();
    expect(await notifyStuckPending()).toEqual({ usersChecked: 1, notified: 0, failed: 0, errors: [] });

    expect(await stuckNotifications()).toHaveLength(1);
  });

  it('does not nag about the same rows after the notification was read', async () => {
    await setupStoredPending({ transactions: [pending({ amount: '12.00', days: 20 })] });
    await notifyStuckPending();
    const [notification] = await stuckNotifications();
    await helpers.markAsRead({ id: notification!.id, raw: true });

    expect(await notifyStuckPending()).toEqual({ usersChecked: 1, notified: 0, failed: 0, errors: [] });

    expect(await stuckNotifications()).toHaveLength(1);
  });

  it('notifies again once a new row is stuck after the previous notification was read', async () => {
    const { accountId } = await setupStoredPending({
      transactions: [pending({ amount: '12.00', days: 20 })],
    });
    await notifyStuckPending();
    const [first] = await stuckNotifications();
    await helpers.markAsRead({ id: first!.id, raw: true });

    await addPendingRows({ accountId, transactions: [pending({ amount: '33.00', days: 10 })] });
    const ids = await stuckIds();
    expect(ids).toHaveLength(2);

    expect(await notifyStuckPending()).toEqual({ usersChecked: 1, notified: 1, failed: 0, errors: [] });

    const notifications = await stuckNotifications();
    expect(notifications).toHaveLength(2);
    const latest = notifications.find((item) => item.id !== first!.id)!;
    expect(latest.status).toBe(NOTIFICATION_STATUSES.unread);
    expect(payloadIds({ notification: latest })).toEqual(ids);
  });

  it('does not notify again when a notified row is resolved after the notification was read', async () => {
    await setupStoredPending({
      transactions: [pending({ amount: '12.00', days: 20 }), pending({ amount: '30.00', days: 30 })],
    });
    const ids = await stuckIds();
    expect(ids).toHaveLength(2);
    await notifyStuckPending();
    const [notification] = await stuckNotifications();
    await helpers.markAsRead({ id: notification!.id, raw: true });

    await helpers.keepAsBooked({ transactionIds: [ids[0] as RecordId], raw: true });
    expect(await stuckIds()).toEqual([ids[1]]);

    expect(await notifyStuckPending()).toEqual({ usersChecked: 1, notified: 0, failed: 0, errors: [] });
    expect(await stuckNotifications()).toHaveLength(1);
  });

  it("does not notify a user about another user's stuck rows", async () => {
    await setupStoredPending({ transactions: [pending({ amount: '12.00', days: 20 })] });
    const userB = await helpers.signUpSecondUser();

    expect(await notifyStuckPending()).toEqual({ usersChecked: 1, notified: 1, failed: 0, errors: [] });

    expect(await stuckNotifications()).toHaveLength(1);
    await helpers.asUser({
      cookies: userB.cookies,
      fn: async () => {
        expect(await stuckNotifications()).toEqual([]);
      },
    });
  });
});
