import type { ResolveSource } from '@/pages/import-export/utils/resolve-mapping';
import { expect, it, vi } from 'vitest';
import { ref } from 'vue';

import { useResolveMapping } from './use-resolve-mapping';

vi.mock('@tanstack/vue-query', () => ({ useQueryClient: () => ({ invalidateQueries: vi.fn() }) }));
vi.mock('@/api/import-export', () => ({ aiMapImportCategories: vi.fn() }));
vi.mock('@/i18n', () => ({ i18n: { global: { t: (key: string) => key } } }));
vi.mock('@/lib/sentry', () => ({ captureException: vi.fn() }));

type Account = { action: 'create-new'; currencyCode: string } | { action: 'link-existing'; accountId?: string };
type Category = { action: 'create-new' } | { action: 'link-existing'; categoryId: string };
type Tag = { action: 'create-new' } | { action: 'link-existing'; tagId: string } | { action: 'skip' };

it('projects authoritative counts and short-circuit readiness without normalizing source or entity mapping choices', () => {
  const accountActive = ref(false);
  const categoryActive = ref(true);
  const tagActive = ref(false);
  const accountSources = ref<ResolveSource[]>([
    { name: 'Checking', currencyCode: 'IDR' },
    { name: 'Crowded', currencyCode: 'USD' },
    { name: 'Checking', currencyCode: 'IDR' },
  ]);
  const accountMapping = ref<Record<string, Account>>({
    Checking: { action: 'link-existing', accountId: 'a' },
    Crowded: { action: 'link-existing' },
    'Stale ignored account': { action: 'create-new', currencyCode: 'EUR' },
  });
  const categoryMapping = ref<Record<string, Category>>({ Groceries: { action: 'link-existing', categoryId: '' } });
  const tagMapping = ref<Record<string, Tag>>({ 'Read tag': { action: 'skip' } });
  const accountResolved = vi.fn(
    (entry: Account | undefined) =>
      entry?.action === 'create-new' || (entry?.action === 'link-existing' && entry.accountId !== undefined),
  );
  const categoryResolved = vi.fn(
    (entry: Category | undefined) =>
      entry?.action === 'create-new' || (entry?.action === 'link-existing' && !!entry.categoryId),
  );
  const tagResolved = vi.fn(
    (entry: Tag | undefined) =>
      entry?.action === 'create-new' ||
      entry?.action === 'skip' ||
      (entry?.action === 'link-existing' && !!entry.tagId),
  );
  const ignoredDuplicates = ref(new Set([7]));
  const engine = useResolveMapping<Account, Category, Tag>({
    accounts: {
      isActive: () => accountActive.value,
      getSources: () => accountSources.value,
      getTargets: () => [],
      mapping: accountMapping,
      toLink: (accountId) => ({ action: 'link-existing', accountId }),
      toCreate: () => ({ action: 'create-new', currencyCode: 'IDR' }),
      isResolved: accountResolved,
    },
    categories: {
      isActive: () => categoryActive.value,
      getSources: () => [{ name: 'Groceries' }],
      getTargets: () => [],
      mapping: categoryMapping,
      toCreate: () => ({ action: 'create-new' }),
      toLink: (categoryId) => ({ action: 'link-existing', categoryId }),
      isResolved: categoryResolved,
    },
    tags: {
      isActive: () => tagActive.value,
      getSources: () => [{ name: 'Read tag' }, { name: 'Unresolved tag' }],
      getTargets: () => [],
      mapping: tagMapping,
      toCreate: () => ({ action: 'create-new' }),
      toLink: (tagId) => ({ action: 'link-existing', tagId }),
      toSkip: () => ({ action: 'skip' }),
      isResolved: tagResolved,
    },
    unmarkedDuplicateIndices: ignoredDuplicates,
  });

  expect(engine.isResolveStepValid.value).toBe(false);
  expect(accountResolved).not.toHaveBeenCalled();
  expect(categoryResolved).toHaveBeenCalledExactlyOnceWith({ action: 'link-existing', categoryId: '' });
  expect(tagResolved).not.toHaveBeenCalled();
  expect(engine.accountResolvedCount.value).toBe(2); // Exact source rows, not the number of keys.
  expect(engine.categoryResolvedCount.value).toBe(0);
  expect(engine.tagResolvedCount.value).toBe(1); // Counts remain visible for inactive entities.
  expect(ignoredDuplicates.value).toEqual(new Set([7]));

  categoryMapping.value.Groceries = { action: 'create-new' };
  expect(engine.isResolveStepValid.value).toBe(true);
  accountActive.value = true;
  tagActive.value = true;
  accountResolved.mockClear();
  categoryResolved.mockClear();
  tagResolved.mockClear();
  expect(engine.isResolveStepValid.value).toBe(false);
  expect(accountResolved.mock.calls.map(([entry]) => entry)).toEqual([
    { action: 'link-existing', accountId: 'a' },
    { action: 'link-existing' },
  ]);
  expect(categoryResolved).not.toHaveBeenCalled();
  expect(tagResolved).not.toHaveBeenCalled();

  // This format's account sentinel is undefined; category and tag semantics are not interchangeable.
  accountMapping.value.Crowded = { action: 'link-existing', accountId: '' };
  expect(engine.accountResolvedCount.value).toBe(3);
  expect(engine.isResolveStepValid.value).toBe(false);
  tagMapping.value['Unresolved tag'] = { action: 'create-new' };
  expect(engine.isResolveStepValid.value).toBe(true);

  accountSources.value = [{ name: 'New source' }];
  expect(engine.accountResolvedCount.value).toBe(0);
  expect(engine.isResolveStepValid.value).toBe(false);
  expect(accountMapping.value['Stale ignored account']).toEqual({ action: 'create-new', currencyCode: 'EUR' });
  expect(categoryMapping.value.Groceries).toEqual({ action: 'create-new' });
  expect(ignoredDuplicates.value).toEqual(new Set([7]));
});
