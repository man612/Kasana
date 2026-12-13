import {
  type CreateTagReminderPayload,
  type Equals,
  type Expect,
  TAG_REMINDER_FREQUENCIES,
  TAG_REMINDER_TYPES,
  type UpdateTagReminderPayload,
} from '@bt/shared/types';
import { z } from 'zod';

/**
 * The tag reminder request fields, shared by the REST controllers and the MCP tools so both
 * paths accept exactly the same values.
 */
export const reminderTypeSchema = z.enum(Object.values(TAG_REMINDER_TYPES));

/** `null` (or omitted) is a real-time reminder: it fires when a tagged transaction is saved. */
export const reminderFrequencySchema = z.enum(Object.values(TAG_REMINDER_FREQUENCIES));

export const reminderDayOfMonthSchema = z.number().int().min(1).max(31);

/** A decimal in the user's base currency; the deserializer converts it to stored cents. */
export const reminderAmountThresholdSchema = z.number().min(0.01);

const reminderSettingsSchema = z.object({
  amountThreshold: reminderAmountThresholdSchema.optional(),
});

export const createReminderBodySchema = z.object({
  type: reminderTypeSchema,
  frequency: reminderFrequencySchema.nullable().optional(),
  dayOfMonth: reminderDayOfMonthSchema.nullable().optional(),
  settings: reminderSettingsSchema.optional(),
  isEnabled: z.boolean().optional(),
});

export const updateReminderBodySchema = createReminderBodySchema.extend({
  type: reminderTypeSchema.optional(),
});

// Catch a schema or caller contract change at typecheck, even when each still builds independently.
export type CreateTagReminderSchemaIsInSync = Expect<
  Equals<z.output<typeof createReminderBodySchema>, CreateTagReminderPayload>
>;
export type UpdateTagReminderSchemaIsInSync = Expect<
  Equals<z.output<typeof updateReminderBodySchema>, UpdateTagReminderPayload>
>;
