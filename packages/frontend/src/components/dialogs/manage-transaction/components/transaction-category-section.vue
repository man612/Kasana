<script setup lang="ts">
import type { FormattedCategory } from '@/common/types';
import CategorySelectField from '@/components/fields/category-select-field.vue';
import { Button } from '@/components/lib/ui/button';
import { formatUIAmount } from '@/js/helpers';
import type { CategoryModel } from '@bt/shared/types';
import { SplitIcon } from '@lucide/vue';
import { ref } from 'vue';

import FormRow from './form-row.vue';
import LabelPill from './label-pill.vue';

defineProps<{
  category: FormattedCategory | null;
  categories: FormattedCategory[];
  unlistedCategoryIds?: Set<string>;
  categoryErrorMessage?: string;
  categoriesMap?: Record<string, CategoryModel>;
  sharedOwnerUsername?: string;
  isFormFieldsDisabled: boolean;
  hasSplits: boolean;
  isMultiAccount: boolean;
  isCategoryDeleted: boolean;
  splitCount: number;
  splitsTotal: number;
  currencyCode?: string;
}>();

const emit = defineEmits<{ 'pick-category': [category: FormattedCategory | null]; 'open-split': [] }>();
const fieldRef = ref<InstanceType<typeof CategorySelectField> | null>(null);
defineExpose({ focus: () => fieldRef.value?.focus() });
</script>

<template>
  <form-row>
    <CategorySelectField
      ref="fieldRef"
      :model-value="category"
      :label="$t('dialogs.manageTransaction.form.categoryLabel')"
      :placeholder="$t('dialogs.manageTransaction.form.selectCategoryPlaceholder')"
      :values="categories"
      :clearable="false"
      :unlisted-ids="unlistedCategoryIds"
      animate-error
      :error-message="categoryErrorMessage"
      :categories-map="categoriesMap"
      :shared-owner-username="sharedOwnerUsername"
      label-key="name"
      :disabled="isFormFieldsDisabled"
      @update:model-value="emit('pick-category', $event)"
    >
      <template #field-right>
        <LabelPill
          data-test="split-toggle"
          variant="addon"
          :active="hasSplits"
          :disabled="isFormFieldsDisabled || isMultiAccount"
          :aria-label="$t('dialogs.manageTransaction.form.splitPillLabel')"
          :title="$t('dialogs.manageTransaction.form.splitPillLabel')"
          :aria-pressed="Boolean(hasSplits)"
          aria-haspopup="dialog"
          class="w-11 shrink-0 justify-center px-0"
          @click="emit('open-split')"
        >
          <SplitIcon class="size-3.5 shrink-0" aria-hidden="true" />
        </LabelPill>
      </template>
    </CategorySelectField>

    <p v-if="isMultiAccount" class="text-muted-foreground mt-1 px-1 text-xs">
      {{ $t('dialogs.manageTransaction.form.paymentLegs.splitUnavailableHint') }}
    </p>

    <p v-if="isCategoryDeleted" class="text-warning-text mt-1 px-1 text-xs">
      {{ $t('dialogs.manageTransaction.templates.categoryDeletedHint') }}
    </p>

    <Button
      v-if="hasSplits"
      type="button"
      variant="ghost"
      class="border-border bg-muted/30 hover:bg-muted/50 mt-2 h-auto w-full justify-between gap-2 rounded-lg border px-2.5 py-1.5 text-xs font-normal transition-colors"
      :disabled="isFormFieldsDisabled"
      @click="emit('open-split')"
    >
      <span class="flex items-center gap-1.5">
        <SplitIcon class="text-muted-foreground size-3.5" />
        <span class="font-medium">
          {{ $t('dialogs.manageTransaction.form.splitInfo', { count: splitCount }) }}
        </span>
      </span>
      <span class="text-muted-foreground flex items-center gap-1.5 tabular-nums">
        {{ formatUIAmount(splitsTotal, { currency: currencyCode }) }}
        <span aria-hidden="true">·</span>
        {{ $t('dialogs.manageTransaction.form.editSplit') }}
      </span>
    </Button>
  </form-row>
</template>
