<script setup lang="ts">
import ResponsiveTooltip from '@/components/common/responsive-tooltip.vue';
import InputField from '@/components/fields/input-field.vue';
import UiButton from '@/components/lib/ui/button/Button.vue';
import { Callout } from '@/components/lib/ui/callout';
import { cn } from '@/lib/utils';
import { useCategoriesStore } from '@/stores/categories/categories';
import { useImportExportStore } from '@/stores/import-export';
import { useTagsStore } from '@/stores/tags';
import { useAccountsStore } from '@/stores/accounts';
import type { TagMappingValue } from '@bt/shared/types';
import AccountMappingTable, { type AccountAction } from './account-mapping-table.vue';
import CategoryMappingTable from './category-mapping-table.vue';
import type { QuickAction } from './quick-action-toolbar.vue';
import TagResolutionSection from './tag-resolution-section.vue';
import {
  ChevronLeftIcon,
  ChevronRightIcon,
  CircleHelpIcon,
  RefreshCwIcon,
  LinkIcon,
  PlusIcon,
  SkipForwardIcon,
  SparklesIcon,
} from '@lucide/vue';
import { storeToRefs } from 'pinia';
import { computed, onMounted } from 'vue';
import { useI18n } from 'vue-i18n';

const { t } = useI18n();

const props = defineProps<{
  section: 'accounts' | 'categories';
}>();

// ---- Stores ----

const importStore = useImportExportStore();
const accountsStore = useAccountsStore();
const categoriesStore = useCategoriesStore();
const tagsStore = useTagsStore();

const { importLinkableAccounts } = storeToRefs(accountsStore);
const { formattedCategories } = storeToRefs(categoriesStore);
const { tags } = storeToRefs(tagsStore);

// ---- Account mapping (shared table) emit handlers ----

function onAccountSetAction({ name, action }: { name: string; action: AccountAction }) {
  if (action === 'create-new') {
    // `currentBalance: null` = leave the created account at the imported rows'
    // net sum; the balance input below overwrites it when the user enters a value.
    importStore.accountMapping[name] = { action: 'create-new', currentBalance: null };
  } else if (action === 'skip') {
    importStore.accountMapping[name] = { action: 'skip' };
  } else {
    importStore.accountMapping[name] = { action: 'link-existing', accountId: '' };
  }
}

function onAccountSetTarget({ name, accountId }: { name: string; accountId: string }) {
  importStore.accountMapping[name] = { action: 'link-existing', accountId };
}

// ---- Current-balance input bridge (create-new accounts only) ----

/** Stored decimal current balance for a create-new account, or null when unset. */
function balanceInputValue(name: string): number | null {
  const mapping = importStore.accountMapping[name];
  if (mapping?.action !== 'create-new') return null;
  return mapping.currentBalance ?? null;
}

/**
 * Number InputField emits `number | null` (null = cleared). Pass it straight
 * through: null leaves the created account's balance equal to the sum of
 * imported transactions.
 */
function onBalanceInput({ name, value }: { name: string; value: string | number | null }): void {
  const mapping = importStore.accountMapping[name];
  if (mapping?.action !== 'create-new') return;
  mapping.currentBalance = typeof value === 'number' ? value : null;
}

// ---- Category mapping (shared table) emit handlers ----

function onCategorySetAction({ name, action }: { name: string; action: 'create-new' | 'link-existing' }) {
  if (action === 'create-new') {
    importStore.categoryMapping[name] = { action: 'create-new' };
  } else {
    importStore.categoryMapping[name] = { action: 'link-existing', categoryId: '' };
  }
}

function onCategorySetTarget({ name, categoryId }: { name: string; categoryId: string }) {
  importStore.categoryMapping[name] = { action: 'link-existing', categoryId };
}

// ---- Category items for the shared table (names → { name }) ----

const categoryItems = computed(() => importStore.visibleCategoriesToResolve.map((name) => ({ name })));

// Keep CSV mapping state and persistence with the wizard/store, not the tag view.
function onTagChangeMapping(name: string, mapping: TagMappingValue | null) {
  if (mapping === null) {
    delete importStore.tagMapping[name];
  } else {
    importStore.tagMapping[name] = mapping;
  }
}

// ---- Quick-action toolbars (per entity type) ----

const accountQuickActions = computed<QuickAction[]>(() => [
  {
    icon: LinkIcon,
    label: t('pages.importExport.resolveValues.quickActions.mapExactMatches'),
    tooltip: t('pages.importExport.resolveValues.quickActions.tooltips.mapExactMatchesAccounts'),
    onClick: () => importStore.quickMapExactMatches({ entity: 'accounts' }),
    menu: true,
  },
  {
    icon: PlusIcon,
    label: t('pages.importExport.resolveValues.quickActions.createNewForUnmatched'),
    tooltip: t('pages.importExport.resolveValues.quickActions.tooltips.createNewForUnmatched'),
    onClick: () => importStore.quickCreateNewForUnmatched({ entity: 'accounts' }),
    menu: true,
  },
  {
    icon: RefreshCwIcon,
    label: t('pages.importExport.resolveValues.quickActions.reset'),
    tooltip: t('pages.importExport.resolveValues.quickActions.tooltips.reset'),
    onClick: () => importStore.resetResolveEntity({ entity: 'accounts' }),
  },
]);

const categoryQuickActions = computed<QuickAction[]>(() => [
  {
    icon: LinkIcon,
    label: t('pages.importExport.resolveValues.quickActions.mapExactMatches'),
    tooltip: t('pages.importExport.resolveValues.quickActions.tooltips.mapExactMatchesCategories'),
    onClick: () => importStore.quickMapExactMatches({ entity: 'categories' }),
    menu: true,
  },
  {
    icon: SparklesIcon,
    label: t('importShared.aiMapping.action'),
    tooltip: t('importShared.aiMapping.tooltipCategories'),
    onClick: () => importStore.quickAiMapCategories(),
    disabled: importStore.isAiMappingCategories,
    menu: true,
  },
  {
    icon: PlusIcon,
    label: t('pages.importExport.resolveValues.quickActions.createNewForUnmatched'),
    tooltip: t('pages.importExport.resolveValues.quickActions.tooltips.createNewForUnmatched'),
    onClick: () => importStore.quickCreateNewForUnmatched({ entity: 'categories' }),
    menu: true,
  },
  {
    icon: RefreshCwIcon,
    label: t('pages.importExport.resolveValues.quickActions.reset'),
    tooltip: t('pages.importExport.resolveValues.quickActions.tooltips.reset'),
    onClick: () => importStore.resetResolveEntity({ entity: 'categories' }),
  },
]);

const tagQuickActions = computed<QuickAction[]>(() => [
  {
    icon: LinkIcon,
    label: t('pages.importExport.resolveValues.quickActions.mapExactMatches'),
    tooltip: t('pages.importExport.resolveValues.quickActions.tooltips.mapExactMatchesTags'),
    onClick: () => importStore.quickMapExactMatches({ entity: 'tags' }),
    menu: true,
  },
  {
    icon: PlusIcon,
    label: t('pages.importExport.resolveValues.quickActions.createNewForUnmatched'),
    tooltip: t('pages.importExport.resolveValues.quickActions.tooltips.createNewForUnmatched'),
    onClick: () => importStore.quickCreateNewForUnmatched({ entity: 'tags' }),
    menu: true,
  },
  {
    icon: SkipForwardIcon,
    label: t('pages.importExport.resolveValues.quickActions.skipAll'),
    tooltip: t('pages.importExport.resolveValues.quickActions.tooltips.skipAll'),
    onClick: () => importStore.quickSkipAllTags(),
    menu: true,
  },
  {
    icon: RefreshCwIcon,
    label: t('pages.importExport.resolveValues.quickActions.reset'),
    tooltip: t('pages.importExport.resolveValues.quickActions.tooltips.reset'),
    onClick: () => importStore.resetResolveEntity({ entity: 'tags' }),
  },
]);

// ---- Mount ----

onMounted(() => {
  importStore.prepareResolveStep();
});

// ---- Footer nav ----

/** Only the last resolve step runs duplicate detection; earlier ones just advance. */
const isLastResolveStep = computed(() => props.section === 'categories' || !importStore.needsCategoriesResolveStep);

const isStepValid = computed(() =>
  props.section === 'accounts' ? importStore.isResolveAccountsStepValid : importStore.isResolveCategoriesStepValid,
);

async function handleNext() {
  if (importStore.isDetectingDuplicates) return;
  if (!isLastResolveStep.value) {
    importStore.goNext();
    return;
  }
  try {
    await importStore.detectDuplicates();
  } catch {
    // The current request's error is rendered from the store below.
  }
}
</script>

<template>
  <div class="flex flex-col gap-6">
    <!-- Loading skeleton while extracting -->
    <div v-if="importStore.isExtracting" class="space-y-4">
      <div class="bg-muted h-6 w-48 animate-pulse rounded" />
      <div class="bg-muted h-40 animate-pulse rounded-lg" />
    </div>

    <template v-else>
      <!-- Extraction error -->
      <Callout v-if="importStore.extractError" variant="destructive" role="alert">
        <p>{{ importStore.extractError }}</p>
        <UiButton variant="outline" size="sm" class="mt-3" @click="importStore.extractUniqueValues()">
          {{ t('pages.importExport.resolveValues.retry') }}
        </UiButton>
      </Callout>

      <!-- Currency mismatch warning -->
      <Callout v-if="importStore.currencyMismatchWarning" variant="warning">
        <p>{{ importStore.currencyMismatchWarning }}</p>
      </Callout>

      <!-- ==================== ACCOUNTS SECTION ==================== -->
      <AccountMappingTable
        v-if="section === 'accounts' && importStore.uniqueAccountsInCSV.length > 0"
        :items="importStore.uniqueAccountsInCSV"
        :mapping="importStore.accountMapping"
        :available-accounts="importLinkableAccounts"
        :title="t('pages.importExport.resolveValues.accounts.sectionTitle')"
        :resolved-label="t('importShared.resolvedCounterWord')"
        :quick-actions="accountQuickActions"
        allow-skip
        @set-action="onAccountSetAction"
        @set-target="onAccountSetTarget"
      >
        <!-- Optional current balance for create-new accounts: the balance the account
             holds right now — the import forces it as the final value (blank = sum of
             imported transactions). -->
        <template #create-new-cell="{ item }">
          <!-- non-label-wrapper: a `label` would bind to the hint button (its first labelable
               descendant) instead of the input, so the input is named via aria-label. -->
          <InputField
            type="number"
            class="w-full"
            non-label-wrapper
            :aria-label="$t('pages.importExport.resolveValues.accounts.currentBalanceLabel')"
            :model-value="balanceInputValue(item.name)"
            :label="$t('pages.importExport.resolveValues.accounts.currentBalanceLabel')"
            :placeholder="$t('pages.importExport.resolveValues.accounts.currentBalancePlaceholder')"
            @update:model-value="(value) => onBalanceInput({ name: item.name, value })"
          >
            <template #label-after>
              <ResponsiveTooltip
                :content="$t('pages.importExport.resolveValues.accounts.currentBalanceHint')"
                content-class-name="max-w-64"
              >
                <button
                  type="button"
                  class="inline-flex cursor-help"
                  :aria-label="$t('pages.importExport.resolveValues.accounts.currentBalanceHint')"
                >
                  <CircleHelpIcon class="size-3.5" />
                </button>
              </ResponsiveTooltip>
            </template>
          </InputField>
        </template>
      </AccountMappingTable>

      <Callout v-if="section === 'accounts' && importStore.skippedAccountNames.length > 0" variant="warning">
        <p>
          {{
            $t('pages.importExport.resolveValues.accounts.skippedNote', {
              count: importStore.skippedAccountNames.length,
            })
          }}
        </p>
      </Callout>

      <!-- ==================== CATEGORIES SECTION ==================== -->
      <CategoryMappingTable
        v-if="section === 'categories' && importStore.needsCategoryResolution && categoryItems.length > 0"
        :loading="importStore.isAiMappingCategories"
        :items="categoryItems"
        :mapping="importStore.categoryMapping"
        :available-categories="formattedCategories"
        :title="t('pages.importExport.resolveValues.categories.sectionTitle')"
        :resolved-label="t('importShared.resolvedCounterWord')"
        :quick-actions="categoryQuickActions"
        :matching-preset="importStore.matchingCategoryPreset"
        :named-presets="importStore.namedCategoryPresets"
        @set-action="onCategorySetAction"
        @set-target="onCategorySetTarget"
        @apply-preset="importStore.applyCategoryPreset"
        @rename-preset="importStore.renameCategoryPreset"
        @delete-preset="importStore.deleteCategoryPreset"
      />

      <Callout
        v-if="section === 'categories' && importStore.aiMappingCategoriesError"
        variant="destructive"
        role="alert"
      >
        <p>{{ importStore.aiMappingCategoriesError }}</p>
      </Callout>

      <TagResolutionSection
        v-if="section === 'categories' && importStore.needsTagResolution && importStore.visibleTagsToResolve.length > 0"
        :items="importStore.visibleTagsToResolve"
        :mapping="importStore.tagMapping"
        :tags="tags"
        :load-failed="importStore.tagsLoadFailed"
        :quick-actions="tagQuickActions"
        @change-mapping="onTagChangeMapping"
      />

      <!-- Detect error from store (e.g. network failure during detectDuplicates) -->
      <Callout v-if="importStore.detectError" variant="destructive" role="alert">
        <p>{{ importStore.detectError }}</p>
      </Callout>
    </template>

    <!-- ==================== FOOTER ==================== -->
    <div
      :class="
        cn('flex items-center justify-between pt-2', importStore.isExtracting && 'pointer-events-none opacity-50')
      "
    >
      <UiButton variant="ghost" @click="importStore.goBack()">
        <ChevronLeftIcon class="mr-1.5 size-4" />
        {{ t('pages.importExport.resolveValues.footer.back') }}
      </UiButton>

      <UiButton
        :disabled="
          !isStepValid ||
          importStore.isDetectingDuplicates ||
          importStore.isExtracting ||
          importStore.isAiMappingCategories
        "
        @click="handleNext"
      >
        {{ t('pages.importExport.resolveValues.footer.next') }}
        <ChevronRightIcon class="ml-1.5 size-4" />
      </UiButton>
    </div>
  </div>
</template>
