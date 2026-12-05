import type { ColumnMapping } from '@/pages/import-export/utils/build-initial-mapping';
import {
  isAccountDecided,
  isCategoryDecided,
  isCurrencyDecided,
  isTransactionTypeDecided,
} from '@/pages/import-export/utils/field-decision';
import { distinctColumnValues, findUncoveredValues } from '@/pages/import-export/utils/transaction-type-coverage';
import {
  AccountOptionValue,
  CategoryOptionValue,
  TagOptionValue,
  TransactionTypeOptionValue,
  type AccountMappingValue,
  type AccountMappingConfig,
  type CategoryMappingValue,
  type TagMappingValue,
} from '@bt/shared/types';
import { computed, type Ref } from 'vue';

export function useCsvMappingDecisions({
  columnMapping,
  csvDataRowHeaders,
  csvDataRows,
  accountMapping,
  uniqueCategoriesInCSV,
  uniqueTagsInCSV,
}: {
  columnMapping: Readonly<Ref<ColumnMapping>>;
  csvDataRowHeaders: Readonly<Ref<string[]>>;
  csvDataRows: Readonly<Ref<string[][]>>;
  accountMapping: Readonly<Ref<AccountMappingConfig>>;
  uniqueCategoriesInCSV: Readonly<Ref<string[]>>;
  uniqueTagsInCSV: Readonly<Ref<string[]>>;
}) {
  /**
   * Distinct values of the transaction-type column across the full data set, or
   * empty when the type isn't read from a column. Reads every row (not just the
   * 50-row preview) so values that first appear in later rows still count.
   */
  const transactionTypeColumnValues = computed<string[]>(() => {
    const transactionType = columnMapping.value.transactionType;
    if (transactionType.option !== TransactionTypeOptionValue.dataSourceColumn || !transactionType.columnName) {
      return [];
    }
    return distinctColumnValues({
      headers: csvDataRowHeaders.value,
      dataRows: csvDataRows.value,
      columnName: transactionType.columnName,
    });
  });

  /**
   * Type-column values not yet assigned to the income or expense list. Non-empty
   * here blocks the Map step (and is shown to the user) so the import never reaches
   * the backend with type values it can't classify.
   */
  const uncoveredTransactionTypeValues = computed<string[]>(() => {
    const transactionType = columnMapping.value.transactionType;
    if (transactionType.option !== TransactionTypeOptionValue.dataSourceColumn) return [];
    return findUncoveredValues({
      values: transactionTypeColumnValues.value,
      incomeValues: transactionType.incomeValues,
      expenseValues: transactionType.expenseValues,
    });
  });

  /**
   * Map step is valid once date + amount columns are chosen, the date column's
   * day/month order is explicitly confirmed, and each of
   * category / account / currency / transaction-type has BOTH a method and the
   * decision that method requires — a CSV column for column-based methods, an
   * entity id for single-existing, both value lists for transaction-type
   * from-column. A chosen method alone is not enough (e.g. "Create new
   * categories" with no column selected must still block Next). When a tags
   * column is mapped, its column name must be set too. Every value in a
   * type-from-column must also be assigned to income or expense.
   */
  const isMapStepValid = computed(() => {
    const m = columnMapping.value;

    if (!m.date || !m.amount) return false;
    // The day/month order is a forced, explicit user choice (auto-detection
    // only pre-suggests), so an unconfirmed order blocks Next.
    if (!m.dateFieldOrder) return false;
    if (!isCategoryDecided({ category: m.category })) return false;
    if (!isAccountDecided({ account: m.account })) return false;
    if (!isCurrencyDecided({ currency: m.currency })) return false;
    if (!isTransactionTypeDecided({ transactionType: m.transactionType })) return false;
    if (uncoveredTransactionTypeValues.value.length > 0) return false;

    if (m.tags?.option === TagOptionValue.mapDataSourceColumn && !m.tags.columnName) {
      return false;
    }

    return true;
  });

  /**
   * Per-entity "is this row fully decided" predicates, shared by the resolve
   * engine's validity check and resolved-count derivations. 'create-new'/'skip'
   * are complete as-is; 'link-existing' additionally needs a non-empty target id
   * so the backend receives a valid reference rather than an empty string.
   */
  const isAccountResolved = (mapping: AccountMappingValue | undefined): boolean =>
    mapping?.action === 'create-new' ||
    mapping?.action === 'skip' ||
    (mapping?.action === 'link-existing' && !!mapping.accountId);
  const isCategoryResolved = (mapping: CategoryMappingValue | undefined): boolean =>
    mapping?.action === 'create-new' || (mapping?.action === 'link-existing' && !!mapping.categoryId);
  const isTagResolved = (mapping: TagMappingValue | undefined): boolean =>
    mapping?.action === 'create-new' ||
    mapping?.action === 'skip' ||
    (mapping?.action === 'link-existing' && !!mapping.tagId);

  const skippedAccountNames = computed<string[]>(() =>
    Object.entries(accountMapping.value)
      .filter(([, value]) => value.action === 'skip')
      .map(([name]) => name),
  );

  /**
   * Values of `columnName` on rows whose account is not skipped. Returns null when
   * the caller must keep its full list: nothing is skipped, the account is not read
   * from a column, or a column is absent from the data rows.
   */
  const valuesInKeptRows = ({
    columnName,
    splitCell,
  }: {
    columnName: string;
    splitCell: (cell: string | undefined) => string[];
  }): Set<string> | null => {
    const account = columnMapping.value.account;
    if (skippedAccountNames.value.length === 0 || account?.option !== AccountOptionValue.dataSourceColumn) return null;

    const accountIndex = csvDataRowHeaders.value.indexOf(account.columnName);
    const valueIndex = csvDataRowHeaders.value.indexOf(columnName);
    if (accountIndex === -1 || valueIndex === -1) return null;

    const skipped = new Set(skippedAccountNames.value);
    const referenced = new Set<string>();
    for (const row of csvDataRows.value) {
      const accountName = row[accountIndex]?.trim();
      if (accountName && skipped.has(accountName)) continue;
      for (const value of splitCell(row[valueIndex])) referenced.add(value);
    }
    return referenced;
  };

  /** Must match the backend's `extract-categories` split: one trimmed name per cell. */
  const categoryNameInCell = (cell: string | undefined): string[] => {
    const name = cell?.trim();
    return name ? [name] : [];
  };

  /** Must match the backend's `splitTagCell`: comma- or semicolon-separated names in one cell. */
  const tagNamesInCell = (cell: string | undefined): string[] =>
    (cell ?? '')
      .split(/[,;]/)
      .map((segment) => segment.trim())
      .filter((segment) => segment.length > 0);

  /**
   * Categories used by at least one row of a non-skipped account. Falls back to
   * the full `uniqueCategoriesInCSV` when the account or category column is not
   * a data-source column.
   */
  const visibleCategoriesToResolve = computed<string[]>(() => {
    const category = columnMapping.value.category;
    const columnName =
      category?.option === CategoryOptionValue.mapDataSourceColumn ||
      category?.option === CategoryOptionValue.createNewCategories
        ? category.columnName
        : null;
    if (!columnName) return uniqueCategoriesInCSV.value;

    const referenced = valuesInKeptRows({ columnName, splitCell: categoryNameInCell });
    if (!referenced) return uniqueCategoriesInCSV.value;
    return uniqueCategoriesInCSV.value.filter((name) => referenced.has(name));
  });

  /** Same rule for tags, whose cell holds several comma-separated names. */
  const visibleTagsToResolve = computed<string[]>(() => {
    const tags = columnMapping.value.tags;
    const columnName = tags?.option === TagOptionValue.mapDataSourceColumn ? tags.columnName : null;
    if (!columnName) return uniqueTagsInCSV.value;

    const referenced = valuesInKeptRows({ columnName, splitCell: tagNamesInCell });
    if (!referenced) return uniqueTagsInCSV.value;
    return uniqueTagsInCSV.value.filter((name) => referenced.has(name));
  });

  return {
    transactionTypeColumnValues,
    uncoveredTransactionTypeValues,
    isMapStepValid,
    isAccountResolved,
    isCategoryResolved,
    isTagResolved,
    skippedAccountNames,
    visibleCategoriesToResolve,
    visibleTagsToResolve,
  };
}
