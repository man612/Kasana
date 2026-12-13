<script setup lang="ts">
import ResponsiveTooltip from '@/components/common/responsive-tooltip.vue';
import InputField from '@/components/fields/input-field.vue';
import { Callout } from '@/components/lib/ui/callout';
import type { AccountMappingConfig, AccountModel, SourceAccount } from '@bt/shared/types';
import { CircleHelpIcon } from '@lucide/vue';
import { useI18n } from 'vue-i18n';

import AccountMappingTable, { type AccountAction } from './account-mapping-table.vue';
import type { QuickAction } from './quick-action-toolbar.vue';

const { t } = useI18n();

const props = defineProps<{
  items: SourceAccount[];
  mapping: Readonly<AccountMappingConfig>;
  availableAccounts: AccountModel[];
  quickActions: QuickAction[];
  skippedCount: number;
}>();

const emit = defineEmits<{
  'set-action': [payload: { name: string; action: AccountAction }];
  'set-target': [payload: { name: string; accountId: string }];
  'set-balance': [payload: { name: string; value: string | number | null }];
}>();

function balanceInputValue(name: string): number | null {
  const mapping = props.mapping[name];
  if (mapping?.action !== 'create-new') return null;
  return mapping.currentBalance ?? null;
}
</script>

<template>
  <AccountMappingTable
    v-if="items.length > 0"
    :items="items"
    :mapping="mapping"
    :available-accounts="availableAccounts"
    :title="t('pages.importExport.resolveValues.accounts.sectionTitle')"
    :resolved-label="t('importShared.resolvedCounterWord')"
    :quick-actions="quickActions"
    allow-skip
    @set-action="emit('set-action', $event)"
    @set-target="emit('set-target', $event)"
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
        @update:model-value="(value) => emit('set-balance', { name: item.name, value })"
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

  <Callout v-if="skippedCount > 0" variant="warning">
    <p>
      {{
        $t('pages.importExport.resolveValues.accounts.skippedNote', {
          count: skippedCount,
        })
      }}
    </p>
  </Callout>
</template>
