import {
  usesAccountSourceColumn,
  usesCategorySourceColumn,
  usesCurrencySourceColumn,
  usesTransactionTypeSourceColumn,
} from '@/pages/import-export/utils/field-decision';
import type { useImportExportStore } from '@/stores/import-export';
import { computed } from 'vue';

import type { AssignmentField } from './use-column-mapping-guidance';

export type SimpleColumnField = 'date' | 'amount' | 'description' | 'payee';
export type MappingColumnField = SimpleColumnField | AssignmentField;

export function useMappingColumnClaims(importStore: ReturnType<typeof useImportExportStore>) {
  /** Field id → the CSV column it currently consumes (if any). */
  const columnByField = computed<Record<MappingColumnField, string | null>>(() => {
    const mapping = importStore.columnMapping;

    const { category, account, currency, transactionType } = mapping;

    return {
      date: mapping.date,
      amount: mapping.amount,
      description: mapping.description,
      payee: mapping.payee,
      category: usesCategorySourceColumn(category) ? category.columnName || null : null,
      account: usesAccountSourceColumn(account) ? account.columnName || null : null,
      currency: usesCurrencySourceColumn(currency) ? currency.columnName || null : null,
      transactionType: usesTransactionTypeSourceColumn(transactionType) ? transactionType.columnName || null : null,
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
