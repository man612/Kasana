<script lang="ts" setup>
import InputField from '@/components/fields/input-field.vue';
import LayoutCollapse from '@/components/common/layout-collapse.vue';
import { Button } from '@/components/lib/ui/button';
import * as Dialog from '@/components/lib/ui/dialog';
import { cn } from '@/lib/utils';
import type { TransactionTemplateModel } from '@bt/shared/types';
import { ChevronDownIcon, LayoutTemplateIcon, LoaderCircleIcon, XIcon } from '@lucide/vue';
import { computed, nextTick, ref, watch } from 'vue';

import TemplatePreview from './template-preview.vue';
import TemplateRowContent from './template-row-content.vue';
import { type TemplateListEmits, type TemplateListProps, useTemplateList } from './use-template-list';

const FILTER_VISIBLE_FROM = 12;

const props = defineProps<TemplateListProps>();

const emit = defineEmits<TemplateListEmits>();

const {
  query,
  isOpen,
  filtered,
  amountLabelOf,
  staleReasonOf,
  footerActions,
  showIncompleteHint,
  chooseFooterAction,
  openEditor,
} = useTemplateList({
  props,
  emit,
});

const heading = ref<HTMLElement | null>(null);
const expandedId = ref<string | null>(null);
let appliedFromDialog = false;

const isFilterVisible = computed(() => props.templates.length > FILTER_VISIBLE_FROM);
// Mobile: one clear primary action. Blank-template authoring still exists on
// desktop; phones save the current transaction fields instead.
const mobileFooterActions = computed(() => footerActions.value.filter((action) => action.key !== 'new'));

watch(
  () => props.open,
  (open) => {
    if (!open) return;
    query.value = '';
    expandedId.value = props.applied?.id ?? null;
  },
);

const rowEls = new Map<string, HTMLElement>();

const toggleRow = async ({ template }: { template: TransactionTemplateModel }) => {
  const expanding = expandedId.value !== template.id;
  expandedId.value = expanding ? template.id : null;
  if (!expanding) return;
  await nextTick();
  rowEls.get(template.id)?.scrollIntoView({ block: 'nearest', behavior: 'smooth' });
};

const applyTemplate = ({ template }: { template: TransactionTemplateModel }) => {
  appliedFromDialog = true;
  isOpen.value = false;
  emit('apply', template);
};

// Fires once the drawer is gone. Returning focus to the trigger here would undo the field
// focus the parent moves to after an apply.
const onCloseAutoFocus = (event: Event) => {
  if (!appliedFromDialog) return;
  appliedFromDialog = false;
  event.preventDefault();
  emit('closed-after-apply');
};
</script>

<template>
  <Dialog.Dialog v-model:open="isOpen">
    <div class="flex min-w-0 items-center gap-1">
      <Dialog.DialogTrigger as-child>
        <Button
          variant="secondary"
          size="sm"
          :disabled="disabled"
          :aria-label="applied ? applied.name : $t('dialogs.manageTransaction.templates.trigger')"
          @pointerenter="emit('prefetch')"
          @focus="emit('prefetch')"
          :class="
            cn(
              'nx-entry-template-trigger min-w-0 gap-1.5 font-normal',
              applied && 'border-primary/60 bg-primary/20 text-primary-text hover:bg-primary/30 rounded-full border',
            )
          "
        >
          <LayoutTemplateIcon class="size-4 shrink-0" />
          <span :class="applied?'truncate nx-template-name':'sr-only'">
            {{ applied ? applied.name : $t('dialogs.manageTransaction.templates.trigger') }}
          </span>
          <ChevronDownIcon
            class="nx-template-chevron size-3.5 shrink-0 transition-transform duration-200 motion-reduce:transition-none"
            :class="isOpen && 'rotate-180'"
          />
        </Button>
      </Dialog.DialogTrigger>

      <Button
        v-if="applied"
        variant="ghost"
        size="icon-sm"
        class="shrink-0"
        :aria-label="$t('dialogs.manageTransaction.templates.removeAriaLabel')"
        @click="emit('clear')"
      >
        <XIcon class="size-4" />
      </Button>
    </div>

    <Dialog.DialogContent
      blur-overlay
      intrinsic-height-motion
      class="max-h-[min(85dvh,680px)] w-[calc(100vw-2rem)] max-w-md gap-0 overflow-hidden rounded-2xl p-4 duration-200 ease-out motion-reduce:transition-none"
      @open-auto-focus.prevent="heading?.focus({ preventScroll: true })"
      @close-auto-focus="onCloseAutoFocus"
    >
      <Dialog.DialogTitle class="pr-10 text-base font-semibold">
        <span ref="heading" tabindex="-1" class="outline-none">
          {{ $t('dialogs.manageTransaction.templates.trigger') }}
        </span>
      </Dialog.DialogTitle>
      <Dialog.DialogDescription class="text-muted-foreground mt-1 pr-5 text-xs leading-relaxed">
        {{
          $t(
            templates.length || isLoading
              ? 'dialogs.manageTransaction.templates.tapHint'
              : isError
                ? 'dialogs.manageTransaction.templates.loadError'
                : 'dialogs.manageTransaction.templates.emptyMobile',
          )
        }}
        <LoaderCircleIcon v-if="isLoading" class="ms-1 inline size-3 motion-safe:animate-spin" aria-hidden="true" />
      </Dialog.DialogDescription>
      <Button
        v-if="isError && !templates.length"
        variant="outline"
        size="sm"
        class="mt-2 self-start"
        @click="emit('retry')"
      >
        {{ $t('common.actions.retry') }}
      </Button>

      <LayoutCollapse :open="templates.length > 0">
        <div
          v-if="templates.length"
          class="lajur-dialog-scroll mt-2 max-h-[min(39dvh,20rem)] overflow-y-auto overscroll-contain"
        >
          <InputField
            v-if="isFilterVisible"
            v-model="query"
            class="mb-2"
            :placeholder="$t('dialogs.manageTransaction.templates.filterPlaceholder')"
            :aria-label="$t('dialogs.manageTransaction.templates.filterPlaceholder')"
          />
          <p v-if="!filtered.length" class="text-muted-foreground py-2 text-xs leading-relaxed">
            {{ $t('dialogs.manageTransaction.templates.noMatches') }}
          </p>
          <div class="flex flex-col">
            <div
              v-for="template in filtered"
              :key="template.id"
              :ref="(el) => (el ? rowEls.set(template.id, el as HTMLElement) : rowEls.delete(template.id))"
              class="border-border border-b last:border-b-0"
            >
              <div class="flex items-stretch">
                <Button
                  variant="ghost"
                  class="h-auto min-h-12 min-w-0 flex-1 justify-start rounded-none px-0 py-2 text-left font-normal"
                  @click="applyTemplate({ template })"
                >
                  <TemplateRowContent
                    :template="template"
                    :amount-label="amountLabelOf({ template })"
                    :stale-reason="staleReasonOf({ template })"
                  />
                </Button>

                <Button
                  variant="ghost"
                  class="text-muted-foreground -mr-2 h-auto w-14 shrink-0 rounded-none px-0"
                  :aria-expanded="expandedId === template.id"
                  :aria-label="$t('dialogs.manageTransaction.templates.toggleDetails')"
                  @click="toggleRow({ template })"
                >
                  <ChevronDownIcon
                    :class="
                      cn('size-4 transition-transform', expandedId === template.id && 'text-foreground rotate-180')
                    "
                  />
                </Button>
              </div>

              <TemplatePreview
                v-if="expandedId === template.id"
                :template="template"
                :sources="sources"
                :stale-reason="staleReasonOf({ template })"
                class="mb-2.5"
                @edit="openEditor({ template })"
              />
            </div>
          </div>
        </div>
      </LayoutCollapse>

      <div class="border-border mt-3 grid grid-cols-1 gap-2 border-t pt-3">
        <Button
          v-for="action in mobileFooterActions"
          :key="action.key"
          :variant="action.variant"
          class="h-auto min-h-11 w-fit min-w-0 gap-2 justify-self-end px-3 text-left text-sm font-normal whitespace-normal transition-[opacity,color,background-color] data-[incomplete]:opacity-50"
          :data-incomplete="action.disabled ? '' : undefined"
          :aria-description="action.disabled ? $t('dialogs.manageTransaction.templates.incompleteHint') : undefined"
          @click="chooseFooterAction({ action })"
        >
          <component :is="action.icon" v-if="action.icon" class="size-4" />
          {{ action.label }}
        </Button>
      </div>
      <LayoutCollapse :open="showIncompleteHint">
        <p class="text-muted-foreground px-1 pt-2 text-sm" role="status">
          {{ $t('dialogs.manageTransaction.templates.incompleteHint') }}
        </p>
      </LayoutCollapse>
    </Dialog.DialogContent>
  </Dialog.Dialog>
</template>
