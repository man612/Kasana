import { extractUniqueValues as extractUniqueValuesApi } from '@/api/import-export';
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
import { computed, ref, type Ref, watch } from 'vue';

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
  // Track the actual wire mapping, including nested edits, but never stringify
  // the potentially large CSV. Both Resolve steps reuse the same owned result.
  const resolveExtractionKey = computed(() => JSON.stringify(toColumnMappingConfig({ mapping: columnMapping.value })));
  let inputGeneration = 0;
  let hasExtracted = false;
  let pendingExtraction: Promise<void> | null = null;
  let pendingPreparation: Promise<void> | null = null;
  // Set when loading the existing tags list fails, so the Resolve step can warn
  // that link-to-existing targets may be missing while still letting create/skip through.
  const tagsLoadFailed = ref<boolean>(false);

  const resetResolvePreparation = () => {
    ++inputGeneration;
    hasExtracted = false;
    pendingExtraction = null;
    pendingPreparation = null;
    currencyMismatchWarning.value = null;
    isExtracting.value = false;
    extractError.value = null;
    tagsLoadFailed.value = false;
  };

  // A change followed by a revert still revokes the old async work.
  watch([fileContent, detectedDelimiter, resolveExtractionKey], resetResolvePreparation, { flush: 'sync' });

  /**
   * Pulls the distinct source/account/tag values out of the CSV via the backend
   * and seeds the unique* lists the Resolve step renders. Prunes any stored
   * per-value mapping whose source value no longer appears, so a re-extraction
   * after the user edits column choices never leaves orphaned entries behind.
   *
   * Resolves on success or handled error; never rejects.
   */
  const extractUniqueValues = (): Promise<void> => {
    if (pendingExtraction) return pendingExtraction;
    const generation = inputGeneration;
    const ownsInput = () => generation === inputGeneration;
    const content = fileContent.value;
    const delimiter = detectedDelimiter.value;
    const config = JSON.parse(resolveExtractionKey.value) as ReturnType<typeof toColumnMappingConfig>;
    const resolveCategories = needsCategoryResolution.value;
    hasExtracted = false;
    if (!config || content === null) {
      extractError.value = i18n.global.t('pages.importExport.resolveValues.extractFailed');
      return Promise.resolve();
    }

    isExtracting.value = true;
    extractError.value = null;

    // Defer the send until the shared promise is installed. A synchronous
    // input change can revoke ownership before any request is sent.
    pendingExtraction = Promise.resolve().then(async () => {
      try {
        if (!ownsInput()) return;

        const result = await extractUniqueValuesApi({
          fileContent: content,
          delimiter,
          columnMapping: config,
        });
        if (!ownsInput()) return;

        uniqueAccountsInCSV.value = result.sourceAccounts;
        uniqueCategoriesInCSV.value = result.sourceCategories;
        currencyMismatchWarning.value = result.currencyMismatchWarning || null;

        // Prune stale category mappings for source values that no longer exist.
        if (resolveCategories) {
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

        hasExtracted = true;
      } catch (error) {
        if (!ownsInput()) return;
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
        if (ownsInput()) {
          isExtracting.value = false;
          pendingExtraction = null;
        }
      }
    });
    return pendingExtraction;
  };

  /**
   * Readies either Resolve step: share work for the same effective input, load
   * link targets, then auto-match only the current successfully extracted lists.
   */
  const prepareResolveStep = (): Promise<void> => {
    if (pendingPreparation) return pendingPreparation;
    const generation = inputGeneration;
    const ownsInput = () => generation === inputGeneration;
    const resolveCategories = needsCategoryResolution.value;
    const resolveTags = needsTagResolution.value;

    const extraction = hasExtracted ? Promise.resolve() : extractUniqueValues();
    pendingPreparation = (async () => {
      try {
        await extraction;
        if (!ownsInput()) return;

        if (resolveCategories && useCategoriesStore().categories.length === 0) {
          try {
            await useCategoriesStore().loadCategories();
          } catch (error) {
            if (!ownsInput()) return;
            captureException({ error, context: { scope: 'import-csv:load-categories' } });
          }
          if (!ownsInput()) return;
        }

        if (resolveTags && useTagsStore().tags.length === 0) {
          try {
            await useTagsStore().loadTags();
          } catch (error) {
            if (!ownsInput()) return;
            tagsLoadFailed.value = true;
            captureException({ error, context: { scope: 'import-csv:load-tags' } });
          }
          if (!ownsInput()) return;
        }

        if (hasExtracted) autoMatchResolveValues({ overwrite: false });
      } finally {
        if (ownsInput()) pendingPreparation = null;
      }
    })();
    return pendingPreparation;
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
