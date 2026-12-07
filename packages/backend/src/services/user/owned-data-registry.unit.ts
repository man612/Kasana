import { describe, expect, it } from '@jest/globals';
import { connection } from '@models/index';

import { OWNED_DATA_EXCLUDED, OWNED_DATA_TABLES } from './owned-data-registry';

describe('Owned data registry drift guard', () => {
  it('classifies every registered model exactly once', () => {
    const entries = [...OWNED_DATA_TABLES, ...OWNED_DATA_EXCLUDED];
    const models = new Set<unknown>(entries.map((entry) => entry.model));
    const registered = Object.values(connection.sequelize.models) as { name: string }[];
    expect(registered.filter((model) => !models.has(model)).map((model) => model.name)).toEqual([]);
    expect(models.size).toBe(entries.length);
    expect(models.size).toBe(registered.length);
  });

  it('keeps unique ownership identifiers and explicit exclusions', () => {
    expect(new Set(OWNED_DATA_TABLES.map((entry) => entry.name)).size).toBe(OWNED_DATA_TABLES.length);
    expect(OWNED_DATA_EXCLUDED.every((entry) => entry.reason.length > 0)).toBe(true);
  });
});
