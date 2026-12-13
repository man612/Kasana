import {
  type CreateTagReminderPayload,
  type Equals,
  TAG_REMINDER_FREQUENCIES,
  TAG_REMINDER_TYPES,
  type UpdateTagReminderPayload,
} from '@bt/shared/types';
import {
  createReminderBodySchema,
  reminderFrequencySchema,
  updateReminderBodySchema,
} from '@controllers/tag-reminders/shared-schemas';
import type { z } from 'zod';

import {
  deserializeCreateTagReminder,
  deserializeUpdateTagReminder,
  serializeTagReminder,
  serializeTagReminders,
} from './tag-reminders.serializer';

// The real parsed fixture fails to typecheck if its schema and shared wire shape drift, even on optional keys.
type ExactSchemaPayload<Schema extends z.ZodType, Payload> =
  Equals<z.output<Schema>, Payload> extends true ? Payload : never;

const at = new Date('2026-08-31T00:15:00.000Z');

function reminderWith(settings: Parameters<typeof serializeTagReminder>[0]['settings']) {
  return {
    id: '45437e89-9d11-4cda-a864-76fdc69bc3cd',
    userId: 1,
    tagId: '41dc7dd9-3d92-4486-96e7-2990e35e837b',
    type: TAG_REMINDER_TYPES.amountThreshold,
    frequency: null,
    dayOfMonth: null,
    settings,
    isEnabled: false,
    lastCheckedAt: null,
    lastTriggeredAt: at,
    createdAt: at,
    updatedAt: at,
  } as Parameters<typeof serializeTagReminder>[0];
}

describe('tag reminder wire boundary', () => {
  it('rounds an input decimal to stored cents once, then serializes it to a decimal', () => {
    const parsed: ExactSchemaPayload<typeof createReminderBodySchema, CreateTagReminderPayload> =
      createReminderBodySchema.parse({
        type: TAG_REMINDER_TYPES.amountThreshold,
        frequency: null,
        dayOfMonth: null,
        isEnabled: false,
        settings: { amountThreshold: 12.345, ignoredInput: true },
      });
    const input = deserializeCreateTagReminder(parsed);

    expect(input).toEqual({
      type: TAG_REMINDER_TYPES.amountThreshold,
      frequency: null,
      dayOfMonth: null,
      isEnabled: false,
      settings: { amountThreshold: 1235 },
    });
    const output = serializeTagReminder(reminderWith({ ...input.settings, extraStoredValue: 'retained' }));
    expect(output.settings).toEqual({ amountThreshold: 12.35, extraStoredValue: 'retained' });
    expect(output.isEnabled).toBe(false);
    expect(output.lastCheckedAt).toBeNull();
    expect(output.lastTriggeredAt).toBe(at);
    expect(JSON.parse(JSON.stringify(output))).toStrictEqual({
      ...output,
      lastTriggeredAt: at.toISOString(),
      createdAt: at.toISOString(),
      updatedAt: at.toISOString(),
    });
  });

  it('preserves omitted update settings, explicit null schedule and an explicit false enabled flag', () => {
    const parsed: ExactSchemaPayload<typeof updateReminderBodySchema, UpdateTagReminderPayload> =
      updateReminderBodySchema.parse({ frequency: null, dayOfMonth: null, isEnabled: false });
    expect(deserializeUpdateTagReminder(parsed)).toStrictEqual({
      type: undefined,
      frequency: null,
      dayOfMonth: null,
      settings: undefined,
      isEnabled: false,
    });
    expect(deserializeUpdateTagReminder(updateReminderBodySchema.parse({ settings: {} })).settings).toEqual({});
    expect(
      deserializeUpdateTagReminder(updateReminderBodySchema.parse({ settings: { amountThreshold: 0.01 } })).settings,
    ).toEqual({ amountThreshold: 1 });
  });

  it('passes through settings without a threshold and keeps zero on an existing row', () => {
    const existingSettings = { extraStoredValue: 'retained' };
    const [withoutThreshold, withZero] = serializeTagReminders([
      reminderWith(existingSettings),
      reminderWith({ amountThreshold: 0 }),
    ]);
    expect(withoutThreshold!.settings).toBe(existingSettings);
    expect(withZero!.settings).toEqual({ amountThreshold: 0 });
  });

  it('preserves preset order and exact rejection details', () => {
    expect(createReminderBodySchema.shape.type.options).toStrictEqual(['amount_threshold', 'existence_check']);
    expect(createReminderBodySchema.shape.type.enum).toStrictEqual({
      amount_threshold: 'amount_threshold',
      existence_check: 'existence_check',
    });
    expect(reminderFrequencySchema.options).toStrictEqual(['daily', 'weekly', 'monthly', 'quarterly', 'yearly']);
    expect(reminderFrequencySchema.enum).toStrictEqual(TAG_REMINDER_FREQUENCIES);
    const failure = createReminderBodySchema.safeParse({
      type: 'arbitrary',
      frequency: 'immediate',
      dayOfMonth: 32,
      settings: { amountThreshold: 0 },
    });
    expect(failure.success).toBe(false);
    if (failure.success) throw new Error('Expected an invalid request');
    expect(failure.error.issues).toMatchSnapshot();
  });
});
