import {
  isAccountDecided,
  isCategoryDecided,
  isCurrencyDecided,
  isTransactionTypeDecided,
} from '@/pages/import-export/utils/field-decision';
import type { useImportExportStore } from '@/stores/import-export';
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';

import { type MapRowStatus, deriveMapRowStatus } from './map-row-status';

export type AssignmentField = 'category' | 'account' | 'currency' | 'transactionType';

export function useColumnMappingGuidance(importStore: ReturnType<typeof useImportExportStore>) {
  const { t } = useI18n();
  const m = computed(() => importStore.columnMapping);

  /**
   * Status for a complex row. A row "has a value" once its method is chosen AND any
   * required decision is filled (a column for column-methods, an entity id for
   * single-existing, no extra decision for amount-sign).
   */
  const categoryStatus = computed<MapRowStatus>(() =>
    deriveMapRowStatus({
      hasValue: isCategoryDecided({ category: m.value.category }),
      required: true,
      match: importStore.columnMatch?.category ?? null,
    }),
  );

  const accountStatus = computed<MapRowStatus>(() =>
    deriveMapRowStatus({
      hasValue: isAccountDecided({ account: m.value.account }),
      required: true,
      match: importStore.columnMatch?.account ?? null,
    }),
  );

  const currencyStatus = computed<MapRowStatus>(() =>
    deriveMapRowStatus({
      hasValue: isCurrencyDecided({ currency: m.value.currency }),
      required: true,
      match: importStore.columnMatch?.currency ?? null,
    }),
  );

  const transactionTypeStatus = computed<MapRowStatus>(() => {
    // Type-column values not yet assigned to income/expense are a blocking problem
    // the user must resolve here, so flag the row regardless of method-level decidedness.
    if (importStore.uncoveredTransactionTypeValues.length > 0) return 'needs-attention';
    return deriveMapRowStatus({
      hasValue: isTransactionTypeDecided({ transactionType: m.value.transactionType }),
      required: true,
      match: importStore.columnMatch?.transactionType ?? null,
    });
  });

  /** Short list of what still blocks the Next button, surfaced when it's disabled. */
  const missingHint = computed(() => {
    const missing: string[] = [];
    if (!m.value.date) missing.push(t('pages.importExport.mapColumns.fields.date'));
    else if (!m.value.dateFieldOrder) missing.push(t('pages.importExport.mapColumns.dateFormat.label'));
    if (!m.value.amount) missing.push(t('pages.importExport.mapColumns.fields.amount'));
    if (categoryStatus.value === 'needs-attention') missing.push(t('pages.importExport.mapColumns.fields.category'));
    if (accountStatus.value === 'needs-attention') missing.push(t('pages.importExport.mapColumns.fields.account'));
    if (currencyStatus.value === 'needs-attention') missing.push(t('pages.importExport.mapColumns.fields.currency'));
    if (transactionTypeStatus.value === 'needs-attention') {
      missing.push(t('pages.importExport.mapColumns.fields.transactionType'));
    }

    if (missing.length === 0) return '';
    return t('pages.importExport.mapColumns.missingHint', { fields: missing.join(', ') });
  });
  const assignmentStatuses = computed<Record<AssignmentField, MapRowStatus>>(() => ({
    category: categoryStatus.value,
    account: accountStatus.value,
    currency: currencyStatus.value,
    transactionType: transactionTypeStatus.value,
  }));

  return { assignmentStatuses, missingHint };
}
