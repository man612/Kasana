import { TRACKER_LIMIT_KINDS } from '@bt/shared/types';
import { describe, expect, it } from '@jest/globals';

import {
  createTrackerBodySchema,
  createTrackerBodyShape,
  editTrackerBodySchema,
  editTrackerBodyShape,
} from './shared-schemas';

const id = '00000000-0000-4000-8000-000000000001';
const startDate = '2026-01-01T00:00:00Z';
const endDate = '2026-01-02T00:00:00Z';

describe('tracker REST and MCP body schemas', () => {
  it('retains the exported shape order and edit-only field', () => {
    const prefix = ['name', 'categoryIds', 'tagIds', 'rulesEnabled', 'rulesCleanup', 'startDate', 'endDate'];
    const tail = [
      'limitAmount',
      'limitKind',
      'logoDomain',
      'logoInitials',
      'logoColor',
      'logoIcon',
      'logoImage',
      'aiEnabled',
      'aiDescription',
      'aiPreWindowDays',
    ];
    expect(Object.keys(createTrackerBodyShape)).toEqual([...prefix, ...tail]);
    expect(Object.keys(editTrackerBodyShape)).toEqual([...prefix, 'archivePromptDismissed', ...tail]);
    expect(createTrackerBodySchema.safeParse({}).success).toBe(false);
    expect(editTrackerBodySchema.parse({})).toEqual({});
    expect(createTrackerBodySchema.parse({ name: 'Trip', archivePromptDismissed: true })).toEqual({ name: 'Trip' });
    expect(editTrackerBodySchema.parse({ archivePromptDismissed: false })).toEqual({ archivePromptDismissed: false });
  });

  it('retains distinct name errors and trim order', () => {
    const name = 'x'.repeat(201);
    for (const [schema, message] of [
      [createTrackerBodySchema, 'The name must not exceed 200 characters'],
      [editTrackerBodySchema, 'Name must not exceed 200 characters'],
    ] as const) {
      const result = schema.safeParse({ name });
      expect(result.success).toBe(false);
      if (!result.success) expect(result.error.issues[0]).toMatchObject({ path: ['name'], message });
      // Existing order is min/max before trim, not trim before validation.
      expect(schema.parse({ name: ' ' }).name).toBe('');
    }
  });

  it('preserves Money and optional rule/AI fields in both shapes', () => {
    const payload = {
      name: ' Trip ',
      categoryIds: [id, id],
      tagIds: [],
      rulesEnabled: false,
      rulesCleanup: true,
      startDate,
      endDate,
      limitAmount: 12.34,
      limitKind: TRACKER_LIMIT_KINDS.spending,
      aiEnabled: false,
      aiDescription: '  synthetic description  ',
    };
    for (const schema of [createTrackerBodySchema, editTrackerBodySchema]) {
      const parsed = schema.parse(payload);
      expect(parsed.limitAmount?.toDecimalString(2)).toBe('12.34');
      expect(parsed).toMatchObject({
        ...payload,
        name: 'Trip',
        aiDescription: 'synthetic description',
        limitAmount: parsed.limitAmount,
      });
      expect(schema.parse({ name: 'Trip', limitAmount: null }).limitAmount).toBeNull();
      expect(schema.parse({ name: 'Trip', aiDescription: ' ' }).aiDescription).toBeNull();
      for (const limitAmount of [0, -1, '12.34']) {
        expect(schema.safeParse({ name: 'Trip', limitAmount }).success).toBe(false);
      }
    }
  });

  it('preserves UTC datetime validation, nullable bounds and date order', () => {
    for (const schema of [createTrackerBodySchema, editTrackerBodySchema]) {
      expect(schema.safeParse({ name: 'Trip', startDate, endDate: startDate }).success).toBe(true);
      expect(schema.safeParse({ name: 'Trip', startDate: null, endDate }).success).toBe(true);
      expect(schema.safeParse({ name: 'Trip', startDate: '2026-01-01' }).success).toBe(false);
      expect(schema.safeParse({ name: 'Trip', startDate: '2026-01-01T07:00:00+07:00' }).success).toBe(false);
      const reversed = schema.safeParse({ name: 'Trip', startDate: endDate, endDate: startDate });
      expect(reversed.success).toBe(false);
      if (!reversed.success) expect(reversed.error.issues[0]).toMatchObject({ path: ['startDate'] });
    }
  });

  it('retains the separate create and patch logo rules', () => {
    const colorOnly = { name: 'Trip', logoColor: '#AA00FF' };
    expect(createTrackerBodySchema.safeParse(colorOnly).success).toBe(false);
    expect(editTrackerBodySchema.parse(colorOnly).logoColor).toBe('#aa00ff');
    for (const schema of [createTrackerBodySchema, editTrackerBodySchema]) {
      expect(schema.safeParse({ name: 'Trip', logoInitials: 'TR', logoColor: '#aa00ff' }).success).toBe(true);
      expect(schema.safeParse({ name: 'Trip', logoInitials: 'TR', logoDomain: 'example.invalid' }).success).toBe(false);
    }
  });
});
