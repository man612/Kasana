import type { ColumnMapping } from '@/pages/import-export/utils/build-initial-mapping';
import type { CategoryMappingConfig, DuplicateMatch, InvalidRow, ParsedTransactionRow, TagMappingConfig } from '@bt/shared/types';
import { computed, type Ref } from 'vue';

/**
 * The review projection and execution selection share the same duplicate decisions.
 * Keep source row indices intact: the backend re-parses the original CSV.
 */
export function useCsvImportReview({
  totalRows,
  validRows,
  invalidRows,
  duplicates,
  unmarkedDuplicateIndices,
  skippedAccountNames,
  columnMapping,
  categoryMapping,
  tagMapping,
  visibleCategoriesToResolve,
  visibleTagsToResolve,
}: {
  totalRows: Readonly<Ref<number>>;
  validRows: Readonly<Ref<ParsedTransactionRow[]>>;
  invalidRows: Readonly<Ref<InvalidRow[]>>;
  duplicates: Readonly<Ref<DuplicateMatch[]>>;
  unmarkedDuplicateIndices: Readonly<Ref<Set<number>>>;
  skippedAccountNames: Readonly<Ref<string[]>>;
  columnMapping: Readonly<Ref<ColumnMapping>>;
  categoryMapping: Readonly<Ref<CategoryMappingConfig>>;
  tagMapping: Readonly<Ref<TagMappingConfig>>;
  visibleCategoriesToResolve: Readonly<Ref<string[]>>;
  visibleTagsToResolve: Readonly<Ref<string[]>>;
}) {
  const getSkipDuplicateIndices = () =>
    duplicates.value.filter((d) => !unmarkedDuplicateIndices.value.has(d.rowIndex)).map((d) => d.rowIndex);

  const rowsToImport = computed(() => {
    // Get indices of duplicates that user hasn't unmarked (will be skipped)
    const duplicateIndicesToSkip = new Set(getSkipDuplicateIndices());
    const skippedAccounts = new Set(skippedAccountNames.value);

    return validRows.value.filter(
      (row) => !duplicateIndicesToSkip.has(row.rowIndex) && !skippedAccounts.has(row.accountName),
    );
  });

  const importSummary = computed(() => ({
    totalRows: totalRows.value,
    validRows: validRows.value.length,
    invalidRows: invalidRows.value.length,
    duplicates: duplicates.value.length - unmarkedDuplicateIndices.value.size,
    willImport: rowsToImport.value.length,
  }));

  // Read decisions at execution time; do not prune or mutate the working mappings.
  const buildExecutionSelection = () => {
    const skipDuplicateIndices = getSkipDuplicateIndices();

    // Stored decisions for categories and tags hidden by an account skip must not
    // reach the backend: it would create entities no imported row references.
    const visibleCategories = new Set(visibleCategoriesToResolve.value);
    const categoryMappingPayload = Object.fromEntries(
      Object.entries(categoryMapping.value).filter(([name]) => visibleCategories.has(name)),
    );

    // Only send tagMapping when a tags column is actually mapped. When the user
    // deselects the tags column, tagMapping may still hold stale entries; sending
    // them would make the backend create tags the user opted out of. The backend
    // treats an omitted tagMapping as "no tags" (see execute-import service).
    const visibleTags = new Set(visibleTagsToResolve.value);
    const tagMappingPayload = columnMapping.value.tags
      ? Object.fromEntries(Object.entries(tagMapping.value).filter(([name]) => visibleTags.has(name)))
      : undefined;
    return { skipDuplicateIndices, categoryMappingPayload, tagMappingPayload };
  };

  return { importSummary, buildExecutionSelection };
}
