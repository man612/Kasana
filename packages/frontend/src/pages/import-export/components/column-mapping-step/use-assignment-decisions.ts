import { getAllCurrencies } from '@/api/currencies';
import { type FormattedCategory } from '@/common/types';
import { buildCategoryMapById } from '@/pages/import-export/utils/flatten-categories';
import { useAccountsStore } from '@/stores/accounts';
import { useCategoriesStore } from '@/stores/categories/categories';
import { useImportExportStore } from '@/stores/import-export';
import {
  type AccountModel,
  AccountOptionValue,
  type CategoryOption,
  CategoryOptionValue,
  type CurrencyModel,
  CurrencyOptionValue,
  TransactionTypeOptionValue,
} from '@bt/shared/types';
import { storeToRefs } from 'pinia';
import { computed, onMounted, ref } from 'vue';
import { useI18n } from 'vue-i18n';

export interface MethodOption {
  label: string;
  value: string;
}

/** Resolves a stored option value back to its `MethodOption` (for the method `SelectField`). */
const findMethodOption = ({
  options,
  value,
}: {
  options: MethodOption[];
  value: string | undefined;
}): MethodOption | null => (value ? (options.find((o) => o.value === value) ?? null) : null);

export function useAssignmentDecisions() {
  const { t } = useI18n();

  const importStore = useImportExportStore();
  const accountsStore = useAccountsStore();
  const categoriesStore = useCategoriesStore();
  const { importLinkableAccounts } = storeToRefs(accountsStore);
  const { categories, formattedCategories, categoriesMap } = storeToRefs(categoriesStore);

  interface CurrencyWithDisplay extends CurrencyModel {
    displayName: string;
  }
  const currencies = ref<CurrencyWithDisplay[]>([]);

  onMounted(async () => {
    if (categories.value.length === 0) {
      await categoriesStore.loadCategories();
    }
    const allCurrencies = await getAllCurrencies();
    currencies.value = allCurrencies.map((currency) => ({
      ...currency,
      displayName: `${currency.code} - ${currency.currency}`,
    }));
  });

  const m = computed(() => importStore.columnMapping);

  // --- Category ---

  const categoryMethodOptions = computed<MethodOption[]>(() => [
    {
      label: t('pages.importExport.categoryAssignment.options.mapToExisting'),
      value: CategoryOptionValue.mapDataSourceColumn,
    },
    {
      label: t('pages.importExport.categoryAssignment.options.createNew'),
      value: CategoryOptionValue.createNewCategories,
    },
    {
      label: t('pages.importExport.categoryAssignment.options.assignToSingle'),
      value: CategoryOptionValue.existingCategory,
    },
  ]);

  const categoryMethodOption = computed<MethodOption | null>(() =>
    findMethodOption({ options: categoryMethodOptions.value, value: m.value.category?.option }),
  );

  const categoryUsesColumn = computed(
    () =>
      m.value.category?.option === CategoryOptionValue.mapDataSourceColumn ||
      m.value.category?.option === CategoryOptionValue.createNewCategories,
  );
  const categoryUsesExisting = computed(() => m.value.category?.option === CategoryOptionValue.existingCategory);

  const handleCategoryMethodChange = (option: MethodOption | null) => {
    if (!option) {
      importStore.columnMapping.category = null;
      return;
    }
    const next: Record<string, CategoryOption> = {
      [CategoryOptionValue.mapDataSourceColumn]: { option: CategoryOptionValue.mapDataSourceColumn, columnName: '' },
      [CategoryOptionValue.createNewCategories]: { option: CategoryOptionValue.createNewCategories, columnName: '' },
      [CategoryOptionValue.existingCategory]: { option: CategoryOptionValue.existingCategory, categoryId: '' },
    };
    importStore.columnMapping.category = next[option.value] ?? null;
  };

  const handleCategoryColumnChange = (column: string | null) => {
    const current = m.value.category;
    if (
      current?.option === CategoryOptionValue.mapDataSourceColumn ||
      current?.option === CategoryOptionValue.createNewCategories
    ) {
      importStore.columnMapping.category = { option: current.option, columnName: column ?? '' };
    }
  };

  const flatCategoriesById = computed(() => buildCategoryMapById({ categories: formattedCategories.value }));

  const selectedCategory = computed<FormattedCategory | null>(() => {
    const category = m.value.category;
    if (category?.option === CategoryOptionValue.existingCategory && category.categoryId) {
      return flatCategoriesById.value.get(category.categoryId) ?? null;
    }
    return null;
  });

  const handleCategorySelect = (category: FormattedCategory | null) => {
    importStore.columnMapping.category = {
      option: CategoryOptionValue.existingCategory,
      categoryId: category?.id ?? '',
    };
  };

  // --- Account ---

  const accountMethodOptions = computed<MethodOption[]>(() => [
    {
      label: t('pages.importExport.accountAssignment.options.mapToExisting'),
      value: AccountOptionValue.dataSourceColumn,
    },
    {
      label: t('pages.importExport.accountAssignment.options.assignToSingle'),
      value: AccountOptionValue.existingAccount,
    },
  ]);

  const accountMethodOption = computed<MethodOption | null>(() =>
    findMethodOption({ options: accountMethodOptions.value, value: m.value.account?.option }),
  );

  const accountUsesColumn = computed(() => m.value.account?.option === AccountOptionValue.dataSourceColumn);
  const accountUsesExisting = computed(() => m.value.account?.option === AccountOptionValue.existingAccount);

  const handleAccountMethodChange = (option: MethodOption | null) => {
    if (!option) {
      importStore.columnMapping.account = null;
      return;
    }
    if (option.value === AccountOptionValue.dataSourceColumn) {
      importStore.columnMapping.account = { option: AccountOptionValue.dataSourceColumn, columnName: '' };
    } else {
      importStore.columnMapping.account = { option: AccountOptionValue.existingAccount, accountId: '' };
    }
  };

  const handleAccountColumnChange = (column: string | null) => {
    if (m.value.account?.option === AccountOptionValue.dataSourceColumn) {
      importStore.columnMapping.account = { option: AccountOptionValue.dataSourceColumn, columnName: column ?? '' };
    }
  };

  const selectedAccount = computed<AccountModel | null>(() => {
    const account = m.value.account;
    if (account?.option === AccountOptionValue.existingAccount && account.accountId) {
      return importLinkableAccounts.value.find((a) => a.id === account.accountId) ?? null;
    }
    return null;
  });

  const handleAccountSelect = (account: AccountModel | null) => {
    importStore.columnMapping.account = {
      option: AccountOptionValue.existingAccount,
      accountId: account?.id ?? '',
    };
  };

  // --- Currency ---

  const currencyMethodOptions = computed<MethodOption[]>(() => [
    {
      label: t('pages.importExport.currencyMapping.methodOptions.dataSourceColumn'),
      value: CurrencyOptionValue.dataSourceColumn,
    },
    {
      label: t('pages.importExport.currencyMapping.methodOptions.existingCurrency'),
      value: CurrencyOptionValue.existingCurrency,
    },
  ]);

  const currencyMethodOption = computed<MethodOption | null>(() =>
    findMethodOption({ options: currencyMethodOptions.value, value: m.value.currency?.option }),
  );

  const currencyUsesColumn = computed(() => m.value.currency?.option === CurrencyOptionValue.dataSourceColumn);
  const currencyUsesExisting = computed(() => m.value.currency?.option === CurrencyOptionValue.existingCurrency);

  const handleCurrencyMethodChange = (option: MethodOption | null) => {
    if (!option) {
      importStore.columnMapping.currency = null;
      return;
    }
    if (option.value === CurrencyOptionValue.dataSourceColumn) {
      importStore.columnMapping.currency = { option: CurrencyOptionValue.dataSourceColumn, columnName: '' };
    } else {
      importStore.columnMapping.currency = { option: CurrencyOptionValue.existingCurrency, currencyCode: '' };
    }
  };

  const handleCurrencyColumnChange = (column: string | null) => {
    if (m.value.currency?.option === CurrencyOptionValue.dataSourceColumn) {
      importStore.columnMapping.currency = { option: CurrencyOptionValue.dataSourceColumn, columnName: column ?? '' };
    }
  };

  const selectedCurrency = computed<CurrencyWithDisplay | null>(() => {
    const currency = m.value.currency;
    if (currency?.option === CurrencyOptionValue.existingCurrency && currency.currencyCode) {
      return currencies.value.find((c) => c.code === currency.currencyCode) ?? null;
    }
    return null;
  });

  const handleCurrencySelect = (currency: CurrencyWithDisplay | null) => {
    importStore.columnMapping.currency = {
      option: CurrencyOptionValue.existingCurrency,
      currencyCode: currency?.code ?? '',
    };
  };

  // --- Transaction type ---

  const transactionTypeMethodOptions = computed<MethodOption[]>(() => [
    {
      label: t('pages.importExport.transactionTypeMapping.methodOptions.amountSign'),
      value: TransactionTypeOptionValue.amountSign,
    },
    {
      label: t('pages.importExport.transactionTypeMapping.methodOptions.dataSourceColumn'),
      value: TransactionTypeOptionValue.dataSourceColumn,
    },
  ]);

  const transactionTypeMethodOption = computed<MethodOption | null>(() =>
    findMethodOption({ options: transactionTypeMethodOptions.value, value: m.value.transactionType.option }),
  );

  const transactionTypeUsesAmountSign = computed(
    () => m.value.transactionType.option === TransactionTypeOptionValue.amountSign,
  );
  const transactionTypeUsesColumn = computed(
    () => m.value.transactionType.option === TransactionTypeOptionValue.dataSourceColumn,
  );

  const handleTransactionTypeMethodChange = (option: MethodOption | null) => {
    if (!option) return;
    if (option.value === TransactionTypeOptionValue.amountSign) {
      importStore.columnMapping.transactionType = { option: TransactionTypeOptionValue.amountSign };
    } else {
      importStore.columnMapping.transactionType = {
        option: TransactionTypeOptionValue.dataSourceColumn,
        columnName: '',
        incomeValues: [],
        expenseValues: [],
      };
    }
  };

  return {
    categoryMethodOptions,
    categoryMethodOption,
    categoryUsesColumn,
    categoryUsesExisting,
    handleCategoryMethodChange,
    handleCategoryColumnChange,
    selectedCategory,
    handleCategorySelect,
    formattedCategories,
    categoriesMap,
    accountMethodOptions,
    accountMethodOption,
    accountUsesColumn,
    accountUsesExisting,
    handleAccountMethodChange,
    handleAccountColumnChange,
    selectedAccount,
    handleAccountSelect,
    importLinkableAccounts,
    currencyMethodOptions,
    currencyMethodOption,
    currencyUsesColumn,
    currencyUsesExisting,
    handleCurrencyMethodChange,
    handleCurrencyColumnChange,
    selectedCurrency,
    handleCurrencySelect,
    currencies,
    transactionTypeMethodOptions,
    transactionTypeMethodOption,
    transactionTypeUsesAmountSign,
    transactionTypeUsesColumn,
    handleTransactionTypeMethodChange,
  };
}
