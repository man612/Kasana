import { i18n } from '@/i18n';
import { ApiErrorResponseError } from '@/js/errors';
import { captureException } from '@/lib/sentry';
import type { ColumnMapping } from '@/pages/import-export/utils/build-initial-mapping';
import { toColumnMappingConfig } from '@/pages/import-export/utils/column-mapping-config';
import { useCategoriesStore } from '@/stores/categories/categories';
import { useTagsStore } from '@/stores/tags';
import {
  API_ERROR_CODES,
  type AccountMappingConfig,
  type CategoryMappingConfig,
  type SourceAccount,
  type TagMappingConfig,
} from '@bt/shared/types';
import { computed, ref, type Ref } from 'vue';

/** Prepare source values and link targets independently of the import job lifecycle. */
export function useCsvResolvePreparation({
  columnMapping,
  fileContent,
  detectedDelimiter,
  uniqueAccountsInCSV,
  uniqueCategoriesInCSV,
  uniqueTagsInCSV,
  accountMapping,
  categoryMapping,
  tagMapping,
  needsCategoryResolution,
  needsTagResolution,
  autoMatchResolveValues,
}: {
  columnMapping: Readonly<Ref<ColumnMapping>>;
  fileContent: Readonly<Ref<string | null>>;
  detectedDelimiter: Readonly<Ref<string>>;
  uniqueAccountsInCSV: Ref<SourceAccount[]>;
  uniqueCategoriesInCSV: Ref<string[]>;
  uniqueTagsInCSV: Ref<string[]>;
  accountMapping: Ref<AccountMappingConfig>;
  categoryMapping: Ref<CategoryMappingConfig>;
  tagMapping: Ref<TagMappingConfig>;
  needsCategoryResolution: Readonly<Ref<boolean>>;
  needsTagResolution: Readonly<Ref<boolean>>;
  autoMatchResolveValues: (options: { overwrite: boolean }) => void;
}) {
  // Currency mismatch warning from backend
  const currencyMismatchWarning = ref<string | null>(null);

  // Resolve step: extraction + entity-list loading state.
  const isExtracting = ref<boolean>(false);
  const extractError = ref<string | null>(null);
  // Column choices the unique account/category/tag lists were extracted from.
  // Re-extraction runs only when they change, so both Resolve steps share one fetch.
  const resolveExtractionKey = computed(() =>
    JSON.stringify([
      columnMapping.value.account,
      columnMapping.value.category,
      columnMapping.value.tags,
      columnMapping.value.currency,
    ]),
  );
  const extractedForColumns = ref<string | null>(null);
  // Set when loading the existing tags list fails, so the Resolve step can warn
  // that link-to-existing targets may be missing while still letting create/skip through.
  const tagsLoadFailed = ref<boolean>(false);

  /**
   * Pulls the distinct source/account/tag values out of the CSV via the backend
   * and seeds the unique* lists the Resolve step renders. Prunes any stored
   * per-value mapping whose source value no longer appears, so a re-extraction
   * after the user edits column choices never leaves orphaned entries behind.
   *
   * Resolves on success or handled error; never rejects.
   */
  const extractUniqueValues = async (): Promise<void> => {
    const config = toColumnMappingConfig({ mapping: columnMapping.value });
    if (!config) {
      extractError.value = i18n.global.t('pages.importExport.resolveValues.extractFailed');
      return;
    }

    isExtracting.value = true;
    extractError.value = null;

    try {
      const { extractUniqueValues: extractUniqueValuesApi } = await import('@/api/import-export');

      const result = await extractUniqueValuesApi({
        fileContent: fileContent.value!,
        delimiter: detectedDelimiter.value,
        columnMapping: config,
      });

      uniqueAccountsInCSV.value = result.sourceAccounts;
      uniqueCategoriesInCSV.value = result.sourceCategories;
      currencyMismatchWarning.value = result.currencyMismatchWarning || null;

      // Prune stale category mappings for source values that no longer exist.
      if (needsCategoryResolution.value) {
        const sourceCategorySet = new Set(result.sourceCategories);
        Object.keys(categoryMapping.value).forEach((category) => {
          if (!sourceCategorySet.has(category)) delete categoryMapping.value[category];
        });
      }

      // Prune stale tag mappings.
      uniqueTagsInCSV.value = result.sourceTags;
      const sourceTagSet = new Set(result.sourceTags);
      Object.keys(tagMapping.value).forEach((tag) => {
        if (!sourceTagSet.has(tag)) delete tagMapping.value[tag];
      });

      // Prune stale account mappings.
      const sourceAccountNames = new Set(result.sourceAccounts.map((account) => account.name));
      Object.keys(accountMapping.value).forEach((name) => {
        if (!sourceAccountNames.has(name)) delete accountMapping.value[name];
      });

      extractedForColumns.value = resolveExtractionKey.value;
    } catch (error) {
      if (
        error instanceof ApiErrorResponseError &&
        (error.data.code === API_ERROR_CODES.validationError || error.data.code === API_ERROR_CODES.notFound)
      ) {
        // A validation/not-found response describes a fixable data problem — show
        // its message and don't report it to Sentry (not an unexpected bug).
        extractError.value = error.data.message ?? null;
      } else {
        extractError.value = i18n.global.t('pages.importExport.resolveValues.extractFailed');
        captureException({ error, context: { scope: 'import-csv:extract-unique-values' } });
      }
    } finally {
      isExtracting.value = false;
    }
  };

  /**
   * Readies either Resolve step: re-extracts unique source values when the column
   * choices changed, loads the category/tag lists that link targets need, then
   * auto-matches non-destructively. Each fetch is guarded, so one failure neither
   * aborts the rest nor rejects the caller.
   */
  const prepareResolveStep = async (): Promise<void> => {
    if (extractedForColumns.value !== resolveExtractionKey.value) {
      await extractUniqueValues();
    }

    if (needsCategoryResolution.value && useCategoriesStore().categories.length === 0) {
      try {
        await useCategoriesStore().loadCategories();
      } catch (error) {
        captureException({ error, context: { scope: 'import-csv:load-categories' } });
      }
    }

    if (needsTagResolution.value && useTagsStore().tags.length === 0) {
      try {
        await useTagsStore().loadTags();
      } catch (error) {
        tagsLoadFailed.value = true;
        captureException({ error, context: { scope: 'import-csv:load-tags' } });
      }
    }

    autoMatchResolveValues({ overwrite: false });
  };

  const resetResolvePreparation = () => {
    currencyMismatchWarning.value = null;
    isExtracting.value = false;
    extractError.value = null;
    extractedForColumns.value = null;
    tagsLoadFailed.value = false;
  };

  return {
    currencyMismatchWarning,
    isExtracting,
    extractError,
    tagsLoadFailed,
    extractUniqueValues,
    prepareResolveStep,
    resetResolvePreparation,
  };
}
