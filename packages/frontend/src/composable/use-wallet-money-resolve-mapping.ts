import { useCategoryMappingPresets } from '@/composable/use-category-mapping-presets';
import { useResolveMapping } from '@/composable/use-resolve-mapping';
import {
  type WalletMoneyAccountFormMapping,
  type WalletMoneyAccountFormValue,
  useWalletMoneyRowMapping,
} from '@/composable/use-wallet-money-row-mapping';
import { flattenCategories } from '@/pages/import-export/utils/flatten-categories';
import { useAccountsStore } from '@/stores/accounts';
import { useCategoriesStore } from '@/stores/categories/categories';
import type { CategoryMappingConfig, CategoryMappingPreset, CategoryMappingValue } from '@bt/shared/types';
import { type Ref, computed, ref } from 'vue';

/**
 * Binds the shared account and category resolution used by Wallet and MS Money.
 * The importer supplies its exact category keys and owns its parse, execute and
 * wire lifecycles. In particular, Wallet prunes categories of skipped accounts;
 * MS Money maps full category paths regardless of the skipped-account list.
 */
export function useWalletMoneyResolveMapping({
  accountMapping,
  categoryMapping,
  getSourceAccounts,
  getCategoryNames,
  presetFingerprint,
  unmarkedDuplicateIndices,
}: {
  accountMapping: Ref<WalletMoneyAccountFormMapping>;
  categoryMapping: Ref<CategoryMappingConfig>;
  getSourceAccounts: () => readonly { originalName: string; currency: string }[];
  getCategoryNames: (getSkippedAccountNames: () => readonly string[]) => string[];
  presetFingerprint: string;
  unmarkedDuplicateIndices: Ref<Set<number>>;
}) {
  const accountCurrencyByName = computed(() => {
    const byName = new Map<string, string>();
    for (const account of getSourceAccounts()) {
      byName.set(account.originalName, account.currency);
    }
    return byName;
  });
  const toCreateAccount = (name: string): WalletMoneyAccountFormValue => ({
    action: 'create-new',
    currencyCode: accountCurrencyByName.value.get(name) ?? '',
    currentBalance: null,
  });
  const rows = useWalletMoneyRowMapping({ accountMapping, categoryMapping, toCreateAccount });
  const resolvableCategoryNames = computed(() => getCategoryNames(() => rows.skippedAccountNames.value));
  const resolve = useResolveMapping<WalletMoneyAccountFormValue, CategoryMappingValue>({
    accounts: {
      isActive: () => true,
      getSources: () =>
        getSourceAccounts().map((account) => ({
          name: account.originalName,
          currencyCode: account.currency || undefined,
        })),
      getTargets: () =>
        useAccountsStore().importLinkableAccounts.map((account) => ({
          id: String(account.id),
          name: account.name,
          currencyCode: account.currencyCode,
        })),
      mapping: accountMapping,
      toLink: (accountId) => ({ action: 'link-existing', accountId }),
      toCreate: toCreateAccount,
      isResolved: (mapping) =>
        mapping?.action === 'create-new' ||
        mapping?.action === 'skip' ||
        (mapping?.action === 'link-existing' && mapping.accountId !== undefined),
    },
    categories: {
      isActive: () => true,
      getSources: () => resolvableCategoryNames.value.map((name) => ({ name })),
      getTargets: () =>
        flattenCategories({ categories: useCategoriesStore().formattedCategories }).map((category) => ({
          id: category.id,
          name: category.name,
        })),
      mapping: categoryMapping,
      toLink: (categoryId) => ({ action: 'link-existing', categoryId }),
      toCreate: () => ({ action: 'create-new' }),
      isResolved: (mapping) =>
        mapping?.action === 'create-new' || (mapping?.action === 'link-existing' && !!mapping.categoryId),
    },
    unmarkedDuplicateIndices,
  });
  const { applyPreset, ...presets } = useCategoryMappingPresets({ fingerprint: ref(presetFingerprint) });
  const applyCategoryPreset = ({ preset }: { preset: CategoryMappingPreset }) =>
    applyPreset({ preset, categoryMapping, validSourceNames: resolvableCategoryNames.value });
  const hasAnyLinkExisting = computed(() =>
    Object.values(accountMapping.value).some((mapping) => mapping.action === 'link-existing'),
  );

  return { ...rows, ...resolve, ...presets, resolvableCategoryNames, applyCategoryPreset, hasAnyLinkExisting };
}
