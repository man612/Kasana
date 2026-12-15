<script setup lang="ts">
import { ACCOUNT_TYPES, type AccountModel, TRANSACTION_TYPES, type TransactionModel } from '@bt/shared/types';
import { computed } from 'vue';
import { ArrowDownLeftIcon, ArrowLeftRightIcon, ArrowUpRightIcon } from '@lucide/vue';
import { useI18n } from 'vue-i18n';

import { FORM_TYPES } from '@/components/dialogs/manage-transaction/types';

const { t } = useI18n();
const txOptions = [
  {
    type: FORM_TYPES.expense,
    icon: ArrowUpRightIcon,
    label: 'dialogs.manageTransaction.typeSelector.expense',
    aria: 'dialogs.manageTransaction.typeSelector.selectExpense',
  },
  {
    type: FORM_TYPES.income,
    icon: ArrowDownLeftIcon,
    label: 'dialogs.manageTransaction.typeSelector.income',
    aria: 'dialogs.manageTransaction.typeSelector.selectIncome',
  },
  {
    type: FORM_TYPES.transfer,
    icon: ArrowLeftRightIcon,
    label: 'dialogs.manageTransaction.typeSelector.transfer',
    aria: 'dialogs.manageTransaction.typeSelector.selectTransfer',
  },
] as const;

const props = defineProps<{
  selectedTransactionType: FORM_TYPES;
  transaction?: TransactionModel;
  account?: AccountModel;
  disabled?: boolean;
  /** Planned rows must stay standalone, so transfer is off the table while the mode is on. */
  isTransferDisabled?: boolean;
  transferDisabledReason?: string;
  /** Only the selected type stays enabled. */
  isTypeLocked?: boolean;
}>();

const isLockedOut = ({ type }: { type: FORM_TYPES }) =>
  Boolean(props.isTypeLocked) && props.selectedTransactionType !== type;

const emit = defineEmits<{
  'change-tx-type': [value: FORM_TYPES];
}>();

// Check the account type, not the transaction type
// A system transaction in a monobank account should not be editable
const isExpenseDisabled = computed(
  () => props.account?.type !== ACCOUNT_TYPES.system && props.transaction?.transactionType === TRANSACTION_TYPES.income,
);
const isIncomeDisabled = computed(
  () =>
    props.account?.type !== ACCOUNT_TYPES.system && props.transaction?.transactionType === TRANSACTION_TYPES.expense,
);

const selectTransactionType = (type: FORM_TYPES) => {
  emit('change-tx-type', type);
};
</script>
<template>
 <div class="entry-types" data-testid="transaction-type-switcher" role="group" :aria-label="t('dialogs.manageTransaction.title')">
  <button v-for="option in txOptions" :key="option.type" type="button" :data-kind="option.type" :aria-label="t(option.aria)" :aria-pressed="selectedTransactionType===option.type" :title="option.type===FORM_TYPES.transfer&&isTransferDisabled?transferDisabledReason:undefined" :disabled="disabled||(option.type===FORM_TYPES.expense&&isExpenseDisabled)||(option.type===FORM_TYPES.income&&isIncomeDisabled)||(option.type===FORM_TYPES.transfer&&isTransferDisabled)||isLockedOut({type:option.type})" @click="selectTransactionType(option.type)">
   <component :is="option.icon" :size="16" :stroke-width="1.2" aria-hidden="true"/><span>{{t(option.label)}}</span>
  </button>
 </div>
</template>
<style scoped>
.entry-types{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));padding:3px;gap:3px;border-radius:999px;background:var(--muted)}
button{display:flex;align-items:center;justify-content:center;min-width:0;min-height:44px;gap:4px;padding:5px 2px;border:0;border-radius:999px;background:transparent;color:var(--muted-foreground);font:500 var(--nx-type-caption)/1.2 var(--font-sans);cursor:pointer}
button[aria-pressed=true]{background:var(--foreground);color:var(--background)}
button:disabled{opacity:.45;cursor:not-allowed}
button:focus-visible{outline:2px solid var(--ring);outline-offset:2px}
button svg{flex:none}
@media(max-width:359px){button{font-size:11px;gap:2px}button svg{width:13px}}
@media(prefers-reduced-motion:no-preference){button{transition:background-color var(--kasana-motion-fast),color var(--kasana-motion-fast),scale var(--kasana-motion-fast) var(--kasana-motion-ease)}button:not(:disabled):active{scale:.96}button[aria-pressed=true] svg{animation:entry-type-in var(--kasana-motion-normal) var(--kasana-motion-ease) both}@keyframes entry-type-in{0%{opacity:.5;transform:translate(-3px,3px) scale(.82)}100%{opacity:1;transform:none}}}
</style>
