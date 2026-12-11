import type { useImportExportStore } from '@/stores/import-export';
import {
  AccountOptionValue,
  CategoryOptionValue,
  CurrencyOptionValue,
  TransactionTypeOptionValue,
} from '@bt/shared/types';
import { computed } from 'vue';

import type { AssignmentField } from './use-column-mapping-guidance';

export type SimpleColumnField = 'date' | 'amount' | 'description' | 'payee';
export type MappingColumnField = SimpleColumnField | AssignmentField;

export function useMappingColumnClaims(importStore: ReturnType<typeof useImportExportStore>) {
  /** Field id → the CSV column it currently consumes (if any). */
  const columnByField = computed<Record<MappingColumnField, string | null>>(() => {
    const mapping = importStore.columnMapping;

    const category = mapping.category;
    const categoryCol =
      category?.option === CategoryOptionValue.mapDataSourceColumn ||
      category?.option === CategoryOptionValue.createNewCategories
        ? category.columnName || null
        : null;

    const account = mapping.account;
    const accountCol = account?.option === AccountOptionValue.dataSourceColumn ? account.columnName || null : null;

    const currency = mapping.currency;
    const currencyCol = currency?.option === CurrencyOptionValue.dataSourceColumn ? currency.columnName || null : null;

    const transactionType = mapping.transactionType;
    const transactionTypeCol =
      transactionType.option === TransactionTypeOptionValue.dataSourceColumn
        ? transactionType.columnName || null
        : null;

    return {
      date: mapping.date,
      amount: mapping.amount,
      description: mapping.description,
      payee: mapping.payee,
      category: categoryCol,
      account: accountCol,
      currency: currencyCol,
      transactionType: transactionTypeCol,
    };
  });

  /** Columns claimed by every field EXCEPT `fieldId` (drives demotion in that field's picker). */
  const usedByOthers = (fieldId: MappingColumnField): string[] => {
    const used: string[] = [];
    for (const [id, column] of Object.entries(columnByField.value)) {
      if (id !== fieldId && column) used.push(column);
    }
    return used;
  };
  return { columnByField, usedByOthers };
}
