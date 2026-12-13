/**
 * TagReminders Serializers
 *
 * Handles conversion for the amountThreshold field in reminder settings.
 * amountThreshold is stored as cents in a JSON column (not a @MoneyField column),
 * so explicit conversion is still needed.
 */
import type {
  CreateTagReminderPayload,
  StoredTagReminderSettings,
  TagReminderApiResponse,
  UpdateTagReminderPayload,
} from '@bt/shared/types';
import { Money, centsToApiDecimal } from '@common/types/money';
import type TagReminders from '@models/tag-reminders.model';

/**
 * Serialize settings, converting amountThreshold from cents to decimal.
 * amountThreshold is stored as cents in JSON, so we use Money.fromCents().
 */
function serializeSettings(settings: StoredTagReminderSettings): TagReminderApiResponse['settings'] {
  const settingsObj = settings as { amountThreshold?: number; [key: string]: unknown };

  if (settingsObj.amountThreshold !== undefined) {
    return {
      ...settingsObj,
      amountThreshold: centsToApiDecimal(settingsObj.amountThreshold),
    };
  }

  return settingsObj;
}

/**
 * Serialize a tag reminder from DB format to API response
 */
export function serializeTagReminder(reminder: TagReminders): TagReminderApiResponse<Date> {
  return {
    id: reminder.id,
    userId: reminder.userId,
    tagId: reminder.tagId,
    type: reminder.type,
    frequency: reminder.frequency,
    dayOfMonth: reminder.dayOfMonth,
    settings: serializeSettings(reminder.settings),
    isEnabled: reminder.isEnabled,
    lastCheckedAt: reminder.lastCheckedAt,
    lastTriggeredAt: reminder.lastTriggeredAt,
    createdAt: reminder.createdAt,
    updatedAt: reminder.updatedAt,
  };
}

/**
 * Serialize multiple tag reminders
 */
export function serializeTagReminders(reminders: TagReminders[]): TagReminderApiResponse<Date>[] {
  return reminders.map(serializeTagReminder);
}

// ============================================================================
// Deserializers (API → DB)
// ============================================================================

/**
 * Deserialize settings, converting amountThreshold from decimal to Money
 */
function deserializeSettings(settings?: CreateTagReminderPayload['settings']): StoredTagReminderSettings | undefined {
  if (!settings) return undefined;

  const { amountThreshold, ...rest } = settings;

  if (amountThreshold !== undefined) {
    return {
      ...rest,
      amountThreshold: Money.fromDecimal(amountThreshold).toCents(),
    };
  }

  return settings;
}

/**
 * Deserialize a create tag reminder request from API decimal format to internal cents format
 */
export function deserializeCreateTagReminder(req: CreateTagReminderPayload) {
  return {
    type: req.type,
    frequency: req.frequency,
    dayOfMonth: req.dayOfMonth,
    settings: deserializeSettings(req.settings),
    isEnabled: req.isEnabled,
  };
}

/**
 * Deserialize an update tag reminder request from API decimal format to internal cents format
 */
export function deserializeUpdateTagReminder(req: UpdateTagReminderPayload) {
  return {
    type: req.type,
    frequency: req.frequency,
    dayOfMonth: req.dayOfMonth,
    settings: deserializeSettings(req.settings),
    isEnabled: req.isEnabled,
  };
}
