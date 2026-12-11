<template>
  <h3 class="mb-2 text-sm font-semibold">{{ $t('pages.importExport.mapColumns.assignmentsTitle') }}</h3>
  <MappingTable
    :columns="complexColumns"
    :items="complexRows"
    :row-key="(row) => row.id"
    :is-row-expanded="(row) => row.expanded"
    :get-row-class="(row) => (row.status === 'needs-attention' ? 'bg-warning/10' : '')"
  >
    <template #cell:status="{ item }">
      <StatusIndicator :status="item.status" size="sm" />
    </template>

    <template #cell:field="{ item }">
      <span class="font-medium">{{ item.label }}</span>
      <span class="text-destructive-text" aria-hidden="true">&nbsp;*</span>
    </template>

    <template #cell:method="{ item }">
      <SelectField
        :model-value="item.methodOption"
        :values="item.methodOptions"
        required
        class="w-full"
        :placeholder="$t('pages.importExport.common.selectOption')"
        @update:model-value="item.onMethodChange"
      />
    </template>

    <template #cell:decision="{ item }">
      <!-- Category: column-based methods ⇒ CSV column picker -->
      <CellColumnSelect
        v-if="item.id === 'category' && categoryUsesColumn"
        :model-value="columnByField.category ?? null"
        :headers="importStore.csvHeaders"
        :used-by-others="usedByOthers('category')"
        required
        :placeholder="$t('pages.importExport.common.selectColumn')"
        @update:model-value="handleCategoryColumnChange"
      />
      <!-- Category: single existing ⇒ hierarchical category picker -->
      <CategorySelectField
        v-else-if="item.id === 'category' && categoryUsesExisting"
        :model-value="selectedCategory"
        :values="formattedCategories"
        :categories-map="categoriesMap"
        label-key="name"
        :placeholder="$t('pages.importExport.categoryMapping.selectCategory')"
        popover-class-name="min-w-60"
        @update:model-value="handleCategorySelect"
      />

      <!-- Account: from column ⇒ CSV column picker -->
      <CellColumnSelect
        v-else-if="item.id === 'account' && accountUsesColumn"
        :model-value="columnByField.account ?? null"
        :headers="importStore.csvHeaders"
        :used-by-others="usedByOthers('account')"
        required
        :placeholder="$t('pages.importExport.common.selectColumn')"
        @update:model-value="handleAccountColumnChange"
      />
      <!-- Account: single existing ⇒ existing-account picker -->
      <AccountSelectField
        v-else-if="item.id === 'account' && accountUsesExisting"
        :model-value="selectedAccount"
        :accounts="importLinkableAccounts"
        class="w-full"
        required
        :placeholder="$t('pages.importExport.accountMapping.selectAccount')"
        @update:model-value="handleAccountSelect"
      />

      <!-- Currency: from column ⇒ CSV column picker -->
      <CellColumnSelect
        v-else-if="item.id === 'currency' && currencyUsesColumn"
        :model-value="columnByField.currency ?? null"
        :headers="importStore.csvHeaders"
        :used-by-others="usedByOthers('currency')"
        required
        :placeholder="$t('pages.importExport.common.selectColumn')"
        @update:model-value="handleCurrencyColumnChange"
      />
      <!-- Currency: single existing ⇒ currency picker -->
      <SelectField
        v-else-if="item.id === 'currency' && currencyUsesExisting"
        :model-value="selectedCurrency"
        :values="currencies"
        label-key="displayName"
        value-key="code"
        class="w-full"
        required
        with-search
        :search-keys="['code', 'currency']"
        :placeholder="$t('pages.importExport.currencyMapping.selectCurrency')"
        @update:model-value="handleCurrencySelect"
      />

      <!-- Transaction type: amount-sign ⇒ inline note (no decision); from-column lives in the expansion -->
      <span
        v-else-if="item.id === 'transactionType' && transactionTypeUsesAmountSign"
        class="text-muted-foreground text-xs"
      >
        {{ $t('pages.importExport.mapColumns.amountSignNote') }}
      </span>

      <!-- No method chosen yet -->
      <span v-else class="text-muted-foreground">—</span>
    </template>

    <!-- Transaction-type expansion (from-column triple block) -->
    <template #expansion="{ item }">
      <TransactionTypeExpansion
        v-if="item.id === 'transactionType'"
        :used-by-others="usedByOthers('transactionType')"
      />
    </template>
  </MappingTable>
</template>

<script setup lang="ts">
import AccountSelectField from '@/components/fields/account-select-field.vue';
import CategorySelectField from '@/components/fields/category-select-field.vue';
import SelectField from '@/components/fields/select-field.vue';
import { MappingTable, type MappingTableColumn } from '@/components/lib/ui/mapping-table';
import { StatusIndicator } from '@/components/lib/ui/status-indicator';
import { useImportExportStore } from '@/stores/import-export';
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';

import CellColumnSelect from './cell-column-select.vue';
import type { MapRowStatus } from './map-row-status';
import TransactionTypeExpansion from './transaction-type-expansion.vue';
import { type MethodOption, useAssignmentDecisions } from './use-assignment-decisions';
import type { AssignmentField } from './use-column-mapping-guidance';
import type { MappingColumnField } from './use-mapping-column-claims';

const props = defineProps<{
  assignmentStatuses: Record<AssignmentField, MapRowStatus>;
  columnByField: Record<MappingColumnField, string | null>;
  usedByOthers: (field: AssignmentField) => string[];
}>();

const { t } = useI18n();
const importStore = useImportExportStore();

const {
  categoryMethodOptions,
  categoryMethodOption,
  categoryUsesColumn,
  categoryUsesExisting,
  handleCategoryMethodChange,
  handleCategoryColumnChange,
  selectedCategory,
  handleCategorySelect,
  formattedCategories,
  categoriesMap,
  accountMethodOptions,
  accountMethodOption,
  accountUsesColumn,
  accountUsesExisting,
  handleAccountMethodChange,
  handleAccountColumnChange,
  selectedAccount,
  handleAccountSelect,
  importLinkableAccounts,
  currencyMethodOptions,
  currencyMethodOption,
  currencyUsesColumn,
  currencyUsesExisting,
  handleCurrencyMethodChange,
  handleCurrencyColumnChange,
  selectedCurrency,
  handleCurrencySelect,
  currencies,
  transactionTypeMethodOptions,
  transactionTypeMethodOption,
  transactionTypeUsesAmountSign,
  transactionTypeUsesColumn,
  handleTransactionTypeMethodChange,
} = useAssignmentDecisions();

const complexColumns: MappingTableColumn[] = [
  { key: 'status', label: '', width: '36px', hideLabelInCard: true, cardHeader: true },
  { key: 'field', label: t('pages.importExport.mapColumns.fieldHeader'), width: '160px', cardHeader: true },
  { key: 'method', label: t('pages.importExport.mapColumns.howToAssignHeader'), width: 'minmax(0,1fr)' },
  { key: 'decision', label: t('pages.importExport.mapColumns.usingHeader'), width: 'minmax(0,1fr)' },
];

interface ComplexRow {
  id: AssignmentField;
  label: string;
  status: MapRowStatus;
  methodOption: MethodOption | null;
  methodOptions: MethodOption[];
  expanded: boolean;
  onMethodChange: (option: MethodOption | null) => void;
}

const complexRows = computed<ComplexRow[]>(() => [
  {
    id: 'category',
    label: t('pages.importExport.mapColumns.fields.category'),
    status: props.assignmentStatuses.category,
    methodOption: categoryMethodOption.value,
    methodOptions: categoryMethodOptions.value,
    expanded: false,
    onMethodChange: handleCategoryMethodChange,
  },
  {
    id: 'account',
    label: t('pages.importExport.mapColumns.fields.account'),
    status: props.assignmentStatuses.account,
    methodOption: accountMethodOption.value,
    methodOptions: accountMethodOptions.value,
    expanded: false,
    onMethodChange: handleAccountMethodChange,
  },
  {
    id: 'currency',
    label: t('pages.importExport.mapColumns.fields.currency'),
    status: props.assignmentStatuses.currency,
    methodOption: currencyMethodOption.value,
    methodOptions: currencyMethodOptions.value,
    expanded: false,
    onMethodChange: handleCurrencyMethodChange,
  },
  {
    id: 'transactionType',
    label: t('pages.importExport.mapColumns.fields.transactionType'),
    status: props.assignmentStatuses.transactionType,
    methodOption: transactionTypeMethodOption.value,
    methodOptions: transactionTypeMethodOptions.value,
    expanded: transactionTypeUsesColumn.value,
    onMethodChange: handleTransactionTypeMethodChange,
  },
]);
</script>
