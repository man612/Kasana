import {
  NOTIFICATION_PRIORITIES,
  NOTIFICATION_TYPES,
  TAG_REMINDER_FREQUENCIES,
  TAG_REMINDER_TYPES,
} from '@bt/shared/types';
import { Money } from '@common/types/money';
import { afterEach, beforeEach, describe, expect, it, jest } from '@jest/globals';
import { logger } from '@js/utils/logger';
import { connection } from '@models/connection';
import Notifications from '@models/notifications.model';
import TagReminders from '@models/tag-reminders.model';
import Tags from '@models/tags.model';
import * as Transactions from '@models/transactions.model';
import * as UsersCurrencies from '@models/users-currencies.model';
import { DOMAIN_EVENTS, eventBus } from '@services/common/event-bus';
import { Op } from 'sequelize';

import { checkScheduledReminders } from './check-reminders';
import { registerTagReminderListeners, triggerRealTimeRemindersForTags } from './index';

// Keep the real service, checker, event bus, debounce, notification service and
// transaction wrapper. No model, CLS connection, logging transport or i18n backend is loaded.
jest.mock('@models/connection', () => ({
  connection: { sequelize: { transaction: jest.fn() } },
  namespace: { get: jest.fn() },
}));
jest.mock('@models/tag-reminders.model', () => ({
  __esModule: true,
  default: { findAll: jest.fn(), findByPk: jest.fn() },
}));
jest.mock('@models/tags.model', () => ({ __esModule: true, default: {} }));
jest.mock('@models/transactions.model', () => ({ findWithFilters: jest.fn() }));
jest.mock('@models/users-currencies.model', () => ({ getBaseCurrency: jest.fn() }));
jest.mock('@models/notifications.model', () => ({ __esModule: true, default: { create: jest.fn() } }));
jest.mock('@js/utils/logger', () => ({ logger: { info: jest.fn(), error: jest.fn() } }));
jest.mock('@i18n/index', () => ({ t: ({ key }: { key: string }) => key }));

const findReminders = jest.mocked(TagReminders.findAll);
const findByPk = jest.mocked(TagReminders.findByPk);
const findTransactions = jest.mocked(Transactions.findWithFilters);
const createNotification = jest.mocked(Notifications.create);
const transaction = connection.sequelize.transaction as jest.Mock<
  (callback: () => Promise<unknown>, options: object) => Promise<unknown>
>;
const now = new Date('2026-01-12T08:00:00.000Z');
const event = DOMAIN_EVENTS.TRANSACTIONS_TAGGED;

const buildReminder = ({ id, userId, tagId }: { id: string; userId: number; tagId: string }) => ({
  id,
  userId,
  tagId,
  tag: { name: 'Synthetic tag', color: '#123456', icon: null },
  type: TAG_REMINDER_TYPES.amountThreshold,
  frequency: null,
  dayOfMonth: null,
  settings: { amountThreshold: 1000 },
  isEnabled: true,
  lastTriggeredAt: null,
  update: jest.fn<(values: object) => Promise<void>>().mockResolvedValue(undefined),
});

const realtimeQuery = ({ tagIds, userId }: { tagIds: string[]; userId: number }) => ({
  where: { tagId: { [Op.in]: tagIds }, userId, isEnabled: true, frequency: null },
  include: [{ model: Tags, as: 'tag' }],
});

beforeEach(() => {
  jest.useFakeTimers({ now });
  jest.resetAllMocks();
  findReminders.mockResolvedValue([]);
  findTransactions.mockResolvedValue([]);
  jest.mocked(UsersCurrencies.getBaseCurrency).mockResolvedValue({ currency: { code: 'IDR' } } as never);
  transaction.mockImplementation(async (callback) => callback());
});

afterEach(async () => {
  // Flush any pending debounce work before restoring real timers; the database
  // and every other side-effect boundary remain mocked during cleanup.
  await jest.runOnlyPendingTimersAsync();
  eventBus.removeAllListeners(event);
  jest.useRealTimers();
});

describe('tag reminder facade and owner', () => {
  it('registers explicitly, debounces and deduplicates per user, and continues after a failed lookup', async () => {
    expect(eventBus.listenerCount(event)).toBe(0);
    registerTagReminderListeners();
    expect(eventBus.listenerCount(event)).toBe(1);
    expect(logger.info).toHaveBeenCalledWith('Tag reminder event listeners registered');
    const error = new Error('synthetic lookup failure');
    findReminders.mockRejectedValueOnce(error);

    eventBus.emit(event, { userId: 41, tagIds: ['tag-a'] });
    await jest.advanceTimersByTimeAsync(2000);
    eventBus.emit(event, { userId: 41, tagIds: ['tag-a', 'tag-b'] });
    eventBus.emit(event, { userId: 73, tagIds: ['tag-a'] });
    eventBus.emit(event, { userId: 99, tagIds: [] });
    await jest.advanceTimersByTimeAsync(9999);
    expect(findReminders).not.toHaveBeenCalled();
    await jest.advanceTimersByTimeAsync(1);

    expect(findReminders.mock.calls).toEqual([
      [realtimeQuery({ userId: 41, tagIds: ['tag-a', 'tag-b'] })],
      [realtimeQuery({ userId: 73, tagIds: ['tag-a'] })],
    ]);
    expect(logger.error).toHaveBeenCalledWith({ message: 'Failed to trigger real-time reminders', error });
    expect(findTransactions).not.toHaveBeenCalled();
    expect(createNotification).not.toHaveBeenCalled();
    await jest.advanceTimersByTimeAsync(30000);
    expect(findReminders).toHaveBeenCalledTimes(2);
  });

  it('retains the max-wait bound under sustained events', async () => {
    registerTagReminderListeners();
    eventBus.emit(event, { userId: 41, tagIds: ['tag-a'] });
    for (let i = 0; i < 3; i++) {
      await jest.advanceTimersByTimeAsync(9000);
      eventBus.emit(event, { userId: 41, tagIds: [`tag-${i}`] });
    }
    await jest.advanceTimersByTimeAsync(2999);
    expect(findReminders).not.toHaveBeenCalled();
    await jest.advanceTimersByTimeAsync(1);
    expect(findReminders.mock.calls).toEqual([
      [realtimeQuery({ userId: 41, tagIds: ['tag-a', 'tag-0', 'tag-1', 'tag-2'] })],
    ]);
  });

  it('keeps the real-time query, cooldown, complete sum and notification-before-timestamp order', async () => {
    await triggerRealTimeRemindersForTags({ userId: 41, tagIds: [] });
    expect(findReminders).not.toHaveBeenCalled();
    const reminder = buildReminder({ id: 'reminder-a', userId: 41, tagId: 'tag-a' });
    const cooling = { ...buildReminder({ id: 'reminder-b', userId: 41, tagId: 'tag-b' }), lastTriggeredAt: now };
    findReminders.mockResolvedValue([cooling, reminder] as never);
    findTransactions.mockResolvedValue([
      { id: 'tx-a', refAmount: Money.fromCents(625) },
      { id: 'tx-b', refAmount: Money.fromCents(626) },
    ] as never);
    const order: string[] = [];
    transaction.mockImplementation(async (callback) => {
      order.push('begin');
      const result = await callback();
      order.push('commit');
      return result;
    });
    createNotification.mockImplementation(async () => {
      order.push('notification');
      return { toJSON: () => ({}) } as never;
    });
    findByPk.mockImplementation(async () => {
      order.push('read-timestamp-row');
      return reminder as never;
    });
    reminder.update.mockImplementation(async () => {
      order.push('update-timestamps');
    });

    await triggerRealTimeRemindersForTags({ userId: 41, tagIds: ['tag-a', 'tag-b'] });

    expect(findReminders).toHaveBeenCalledWith(realtimeQuery({ userId: 41, tagIds: ['tag-a', 'tag-b'] }));
    expect(findTransactions).toHaveBeenCalledTimes(1);
    expect(findTransactions).toHaveBeenCalledWith({
      access: { creator: 41 },
      startDate: '2026-01-01T00:00:00.000Z',
      endDate: '2026-01-12T23:59:59.999Z',
      tagIds: ['tag-a'],
      planned: 'exclude',
      balanceAdjustments: 'include',
      completeness: 'all',
    });
    expect(createNotification).toHaveBeenCalledTimes(1);
    expect(createNotification).toHaveBeenCalledWith({
      userId: 41,
      type: NOTIFICATION_TYPES.tagReminder,
      title: 'tagReminders.notifications.thresholdExceeded.title',
      message: 'tagReminders.notifications.thresholdExceeded.message',
      priority: NOTIFICATION_PRIORITIES.normal,
      expiresAt: null,
      payload: {
        tagId: 'tag-a',
        tagName: 'Synthetic tag',
        tagColor: '#123456',
        tagIcon: null,
        reminderType: TAG_REMINDER_TYPES.amountThreshold,
        schedule: { frequency: null, dayOfMonth: null },
        thresholdAmount: 10,
        actualAmount: 12.51,
        transactionCount: 2,
        currencyCode: 'IDR',
        transactionIds: ['tx-a', 'tx-b'],
      },
    });
    expect(order).toEqual(['begin', 'notification', 'commit', 'read-timestamp-row', 'update-timestamps']);
    expect(findByPk).toHaveBeenCalledWith('reminder-a');
    expect(reminder.update).toHaveBeenCalledWith({ lastCheckedAt: now, lastTriggeredAt: now });
    expect(cooling.update).not.toHaveBeenCalled();
    expect(logger.info).toHaveBeenCalledWith('Real-time reminders triggered for tags [tag-a, tag-b]', {
      triggered: 1,
      skipped: 1,
    });
  });

  it('keeps notification failure non-blocking and never updates that reminder after failure', async () => {
    const first = buildReminder({ id: 'reminder-a', userId: 41, tagId: 'tag-a' });
    const second = buildReminder({ id: 'reminder-b', userId: 41, tagId: 'tag-b' });
    findReminders.mockResolvedValue([first, second] as never);
    findTransactions.mockResolvedValue([{ id: 'tx-a', refAmount: Money.fromCents(2000) }] as never);
    const error = new Error('synthetic notification failure');
    createNotification.mockRejectedValueOnce(error).mockResolvedValueOnce({ toJSON: () => ({}) } as never);
    findByPk.mockResolvedValue(second as never);

    await expect(triggerRealTimeRemindersForTags({ userId: 41, tagIds: ['tag-a', 'tag-b'] })).resolves.toBeUndefined();
    expect(logger.error).toHaveBeenCalledWith({ message: 'Error checking real-time reminder reminder-a', error });
    expect(transaction).toHaveBeenCalledTimes(2);
    expect(findByPk.mock.calls).toEqual([['reminder-b']]);
    expect(first.update).not.toHaveBeenCalled();
    expect(second.update).toHaveBeenCalledWith({ lastCheckedAt: now, lastTriggeredAt: now });
  });

  it('retains scheduled query and non-trigger timestamp semantics through the facade', async () => {
    const reminder = {
      ...buildReminder({ id: 'reminder-a', userId: 41, tagId: 'tag-a' }),
      frequency: TAG_REMINDER_FREQUENCIES.daily,
    };
    findReminders.mockResolvedValue([reminder] as never);
    findTransactions.mockResolvedValue([{ id: 'tx-a', refAmount: Money.fromCents(1000) }] as never);
    findByPk.mockResolvedValue(reminder as never);

    const result = await checkScheduledReminders();
    expect(findReminders).toHaveBeenCalledWith({
      where: { isEnabled: true, frequency: { [Op.ne]: null } },
      include: [{ model: Tags, as: 'tag' }],
    });
    expect(result).toMatchObject({ totalChecked: 1, triggered: 0, skipped: 0, errors: 0 });
    expect(createNotification).not.toHaveBeenCalled();
    expect(transaction).not.toHaveBeenCalled();
    expect(reminder.update).toHaveBeenCalledWith({ lastCheckedAt: now });
  });
});
