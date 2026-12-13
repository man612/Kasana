import type { RecordId } from './record-id';

/**
 * Tag reminder trigger types
 */
export const TAG_REMINDER_TYPES = {
  amountThreshold: 'amount_threshold',
  existenceCheck: 'existence_check',
} as const;

export type TagReminderType = (typeof TAG_REMINDER_TYPES)[keyof typeof TAG_REMINDER_TYPES];

/**
 * Tag reminder frequency presets
 */
export const TAG_REMINDER_FREQUENCIES = {
  daily: 'daily',
  weekly: 'weekly',
  monthly: 'monthly',
  quarterly: 'quarterly',
  yearly: 'yearly',
} as const;

export type TagReminderFrequency = (typeof TAG_REMINDER_FREQUENCIES)[keyof typeof TAG_REMINDER_FREQUENCIES];

/**
 * Special value for real-time/immediate reminders (no scheduled frequency).
 * Used in frontend forms to represent `null` frequency.
 */
export const TAG_REMINDER_IMMEDIATE = 'immediate' as const;

export type TagReminderFrequencyOrImmediate = TagReminderFrequency | typeof TAG_REMINDER_IMMEDIATE;

export interface TagModel {
  id: RecordId;
  userId: number;
  name: string;
  color: string;
  icon: string | null;
  description: string | null;
  createdAt: Date;
  /** Count of reminders associated with this tag (populated on list fetch) */
  remindersCount?: number;
}

/** Decimal threshold in the user's base currency. Writes are converted to cents before storage. */
type TagReminderDecimalSettings = {
  amountThreshold?: number;
};

export interface CreateTagReminderPayload {
  type: TagReminderType;
  /** Null or omitted on create means a real-time reminder. Null on update clears the schedule. */
  frequency?: TagReminderFrequency | null;
  /** Day of month (1–31) for monthly, quarterly or yearly schedules. */
  dayOfMonth?: number | null;
  settings?: TagReminderDecimalSettings;
  isEnabled?: boolean;
}

export type UpdateTagReminderPayload = Partial<CreateTagReminderPayload>;

/** Reminder response. The serializer retains Date objects until the JSON boundary. */
export interface TagReminderApiResponse<Timestamp extends string | Date = string> {
  id: RecordId;
  userId: number;
  tagId: RecordId;
  type: TagReminderType;
  /** Frequency preset. Null means real-time trigger (immediate when tagged). */
  frequency: TagReminderFrequency | null;
  /** Only used for monthly, quarterly and yearly reminders. Null = 1st. */
  dayOfMonth: number | null;
  /** Existing settings without a threshold are returned unchanged, including extra stored keys. */
  settings: TagReminderDecimalSettings & Record<string, unknown>;
  isEnabled: boolean;
  lastCheckedAt: Timestamp | null;
  lastTriggeredAt: Timestamp | null;
  createdAt: Timestamp;
  updatedAt: Timestamp;
}

/** Stored threshold in integer cents, not the decimal API value. */
export interface StoredAmountThresholdSettings {
  amountThreshold: number;
}

/** The JSON column can also contain additional settings. */
export type StoredTagReminderSettings = StoredAmountThresholdSettings | Record<string, unknown>;

/** @deprecated Use StoredAmountThresholdSettings for database values. */
export type AmountThresholdSettings = StoredAmountThresholdSettings;
/** @deprecated Use StoredTagReminderSettings for database values or a request/response type for API decimals. */
export type TagReminderSettings = StoredTagReminderSettings;
/** @deprecated Use TagReminderApiResponse for a JSON response. */
export interface TagReminderModel extends Omit<TagReminderApiResponse<Date>, 'settings'> {
  settings: TagReminderSettings;
}
