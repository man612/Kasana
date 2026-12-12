<script setup lang="ts">
import ResponsiveTooltip from '@/components/common/responsive-tooltip.vue';
import ResponsiveAlertDialog from '@/components/common/responsive-alert-dialog.vue';
import { useExchangeRates } from '@/composable/data-queries/currencies';
import FieldLabel from '@/components/fields/components/field-label.vue';
import { Button } from '@/components/lib/ui/button';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import { formatUIAmount } from '@/js/helpers';
import { useAccountsStore } from '@/stores/accounts';
import { type AccountModel, MAX_PAYMENT_LEGS, type TRANSACTION_TYPES, type TransactionModel } from '@bt/shared/types';
import { LinkIcon, LockIcon, PlusIcon, XIcon } from '@lucide/vue';
import { storeToRefs } from 'pinia';
import { computed, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';

import type { FormPaymentLeg } from '../types';
import {
  getPaymentLegAccountId,
  isCrossCurrencyLeg,
  isPaymentLegIncomplete,
  refreshLegPaymentAmount,
  setPaymentLegAmount,
  sumMainWithCreatedLegs,
} from '../utils/payment-legs';
import FormRow from './form-row.vue';
import LinkPaymentTransactionsDialog from './link-payment-transactions-dialog.vue';
import PaymentLegRow from './payment-leg-row.vue';
import PaymentLegAuxiliaryRow from './payment-leg-auxiliary-row.vue';

const props = defineProps<{
  label?: string;
  /** Options for the main row. */
  mainAccounts: AccountModel[];
  /** Options for the other rows. */
  legAccounts: AccountModel[];
  currencyCode?: string;
  transactionType: TRANSACTION_TYPES;
  time: Date;
  mainTransactionId?: string;
  disabled?: boolean;
  /** Bank-synced main: its account and amount stay as the sync left them. */
  isMainLocked?: boolean;
  hint?: string;
  mainAmountError?: string;
  showLegErrors?: boolean;
}>();

const account = defineModel<AccountModel | null>('account', { required: true });
const amount = defineModel<number | null>('amount', { required: true });
const legs = defineModel<FormPaymentLeg[]>('legs', { required: true });

const emit = defineEmits<{ 'main-amount-blur': [] }>();

const { t } = useI18n();
const { accountsRecord } = storeToRefs(useAccountsStore());
const { convert, ratesMap } = useExchangeRates();

const mainCurrencyCode = computed(() => account.value?.currencyCode);

const legAccountIds = computed(() => new Set(legs.value.map((leg) => getPaymentLegAccountId({ leg }))));
const createdLegAccountIds = computed(
  () => new Set(legs.value.filter((leg) => !leg.isLinked).map((leg) => getPaymentLegAccountId({ leg }))),
);

const mainOptions = computed(() =>
  props.mainAccounts.filter((item) => item.id === account.value?.id || !legAccountIds.value.has(item.id)),
);

const legOptions = ({ leg }: { leg: FormPaymentLeg }) =>
  props.legAccounts.filter(
    (item) =>
      item.id === leg.account?.id || (item.id !== account.value?.id && !createdLegAccountIds.value.has(item.id)),
  );

const refreshAll = ({ resetEdited = false }: { resetEdited?: boolean } = {}) => {
  const next = legs.value.map((leg) =>
    refreshLegPaymentAmount({
      leg: resetEdited ? { ...leg, isPaymentAmountEdited: false } : leg,
      mainCurrencyCode: mainCurrencyCode.value,
      convert,
    }),
  );
  if (next.some((leg, i) => leg !== legs.value[i])) legs.value = next;
};

// Shares typed in the old main currency mean nothing in the new one.
watch(mainCurrencyCode, (_, prev) => refreshAll({ resetEdited: Boolean(prev) }));
watch(ratesMap, () => refreshAll());

const canAddRow = computed(() => legs.value.length < MAX_PAYMENT_LEGS);
// Index keys are reused after deleting an earlier row, so Vue cannot animate the
// outgoing element. Stable UI-only keys survive immutable payment-leg updates.
let nextRowKey = 0;
const rowKeys = ref<string[]>([]);
watch(
  () => legs.value.length,
  (length) => {
    if (length < rowKeys.value.length) rowKeys.value = rowKeys.value.slice(0, length);
    if (length > rowKeys.value.length) {
      rowKeys.value = [
        ...rowKeys.value,
        ...Array.from({ length: length - rowKeys.value.length }, () => 'payment-leg-' + ++nextRowKey),
      ];
    }
  },
  { immediate: true },
);

const replaceLeg = ({ index, leg }: { index: number; leg: FormPaymentLeg }) => {
  legs.value = legs.value.map((item, i) => (i === index ? leg : item));
};

const updateLeg = ({ index, patch }: { index: number; patch: Partial<FormPaymentLeg> }) =>
  replaceLeg({
    index,
    leg: refreshLegPaymentAmount({
      leg: { ...legs.value[index]!, ...patch },
      mainCurrencyCode: mainCurrencyCode.value,
      convert,
    }),
  });

const setLegAmount = ({ index, value }: { index: number; value: string | number | null }) =>
  replaceLeg({
    index,
    leg: setPaymentLegAmount({
      leg: legs.value[index]!,
      amount: toAmount({ value }),
      mainCurrencyCode: mainCurrencyCode.value,
      convert,
    }),
  });

// A saved part can't move to another account, so a new account means a new row.
const setLegAccount = ({ index, value }: { index: number; value: AccountModel | null }) =>
  updateLeg({
    index,
    patch: {
      account: value,
      accountId: undefined,
      transactionId: undefined,
      currencyCode: value?.currencyCode,
      ...(value?.currencyCode !== legs.value[index]?.currencyCode && {
        paymentAmount: undefined,
        isPaymentAmountEdited: false,
      }),
    },
  });

const addRow = () => {
  legs.value = [...legs.value, { account: null, amount: null }];
};

const linkTransactions = (transactions: TransactionModel[]) => {
  legs.value = [
    ...legs.value,
    ...transactions.map((tx) =>
      refreshLegPaymentAmount({
        leg: {
          transactionId: tx.id,
          account: accountsRecord.value[tx.accountId] ?? null,
          accountId: tx.accountId,
          amount: tx.amount,
          currencyCode: tx.currencyCode,
          isLinked: true,
        },
        mainCurrencyCode: mainCurrencyCode.value,
        convert,
      }),
    ),
  ];
};

const excludedLinkIds = computed(() =>
  [props.mainTransactionId, ...legs.value.map((leg) => leg.transactionId)].filter((id): id is string => !!id),
);

const toAmount = ({ value }: { value: string | number | null }) =>
  value === null || value === '' ? null : Number(value);

const confirmRemoveOpen = ref(false);
const pendingRemoval = ref<{ type: 'main' | 'leg'; index?: number } | null>(null);
const requestRemove = (pending: { type: 'main' | 'leg'; index?: number }) => {
  const value = pending.type === 'main' ? amount.value : legs.value[pending.index!]?.amount;
  if (value !== null && value !== undefined && value !== 0) {
    pendingRemoval.value = pending;
    confirmRemoveOpen.value = true;
    return;
  }
  if (pending.type === 'main') removeMain();
  else removeLeg({ index: pending.index! });
};
const confirmRemove = () => {
  if (!pendingRemoval.value) return;
  if (pendingRemoval.value.type === 'main') removeMain();
  else removeLeg({ index: pendingRemoval.value.index! });
  pendingRemoval.value = null;
};
const removeLeg = ({ index }: { index: number }) => {
  // A locked main's amount is never sent, so a merged total would show but not save.
  if (legs.value.length === 1 && !props.isMainLocked) {
    amount.value = sumMainWithCreatedLegs({
      mainAmount: amount.value,
      legs: legs.value,
      mainCurrencyCode: mainCurrencyCode.value,
    });
  }
  rowKeys.value = rowKeys.value.filter((_, i) => i !== index);
  legs.value = legs.value.filter((_, i) => i !== index);
};

// The first created row takes over as the main; a linked row can't, its account and amount are fixed.
const firstCreatedIndex = computed(() => legs.value.findIndex((leg) => !leg.isLinked));
const removeMain = () => {
  const next = legs.value[firstCreatedIndex.value];
  if (!next) return;
  account.value = next.account;
  amount.value = next.amount;
  rowKeys.value = rowKeys.value.filter((_, i) => i !== firstCreatedIndex.value);
  legs.value = legs.value.filter((_, i) => i !== firstCreatedIndex.value);
};

const legError = ({ leg }: { leg: FormPaymentLeg }) =>
  props.showLegErrors && isPaymentLegIncomplete({ leg, mainCurrencyCode: mainCurrencyCode.value })
    ? t('dialogs.manageTransaction.form.validation.required')
    : undefined;

const RATE_DIGITS = 4;
const formatRate = ({ rate, from, to }: { rate: number; from: string; to: string }) =>
  t('dialogs.manageTransaction.form.paymentLegs.rateValue', {
    from,
    to,
    rate: rate.toFixed(RATE_DIGITS),
  });

const rateInfo = ({ leg }: { leg: FormPaymentLeg }) => {
  const main = mainCurrencyCode.value!;
  const own = leg.currencyCode!;
  const legAmount = Number(leg.amount);
  const share = Number(leg.paymentAmount);
  const mainRate = ratesMap.value[main]?.rate;
  const ownRate = ratesMap.value[own]?.rate;
  return {
    hasMarketRate: convert({ amount: 1, from: own, to: main }) !== null,
    conversion:
      legAmount > 0 && share > 0
        ? {
            text: `${formatUIAmount(legAmount, { currency: own })} → ${formatUIAmount(share, { currency: main })}`,
            rate: formatRate({ rate: legAmount / share, from: main, to: own }),
          }
        : undefined,
    market: mainRate && ownRate ? formatRate({ rate: mainRate / ownRate, from: main, to: own }) : undefined,
  };
};

const legRateInfos = computed(() =>
  legs.value.map((leg) =>
    isCrossCurrencyLeg({ leg, mainCurrencyCode: mainCurrencyCode.value }) ? rateInfo({ leg }) : undefined,
  ),
);

const legRemoveLabel = ({ leg }: { leg: FormPaymentLeg }) =>
  leg.isLinked
    ? t('dialogs.manageTransaction.form.paymentLegs.unlink')
    : t('dialogs.manageTransaction.form.paymentLegs.removeRow');

const legAccountPlaceholder = ({ leg }: { leg: FormPaymentLeg }) =>
  leg.account || !leg.accountId
    ? t('dialogs.manageTransaction.form.selectAccountPlaceholder')
    : t('common.transactions.record.hiddenAccount');

const mainRowRef = ref<InstanceType<typeof PaymentLegRow> | null>(null);

defineExpose({
  focus: () => mainRowRef.value?.focus(),
  select: () => mainRowRef.value?.select(),
});
</script>

<template>
  <FormRow>
    <FieldLabel :label="label" only-template>
      <template #label-right>
        <slot name="label-right" />
      </template>

      <div class="grid">
        <PaymentLegRow
          class="mb-2"
          ref="mainRowRef"
          :account="account"
          :accounts="mainOptions"
          :account-placeholder="$t('dialogs.manageTransaction.form.selectAccountPlaceholder')"
          :amount="amount"
          :currency-code="currencyCode"
          :locked="isMainLocked"
          :disabled="disabled"
          :error-message="mainAmountError"
          @update:account="account = $event"
          @update:amount="amount = toAmount({ value: $event })"
          @amount-blur="emit('main-amount-blur')"
        >
          <template #actions>
            <ResponsiveTooltip
              v-if="isMainLocked"
              :content="$t('dialogs.manageTransaction.form.paymentLegs.syncedLock')"
            >
              <Button
                type="button"
                variant="ghost"
                size="icon-sm"
                class="text-muted-foreground size-6"
                :aria-label="$t('dialogs.manageTransaction.form.paymentLegs.syncedLock')"
              >
                <LockIcon class="size-3.5" />
              </Button>
            </ResponsiveTooltip>
            <DesktopOnlyTooltip v-else :content="$t('dialogs.manageTransaction.form.paymentLegs.removeRow')">
              <Button
                type="button"
                variant="soft-destructive"
                size="icon-sm"
                class="size-6"
                :disabled="disabled || firstCreatedIndex === -1"
                :aria-label="$t('dialogs.manageTransaction.form.paymentLegs.removeRow')"
                @click="requestRemove({ type: 'main' })"
              >
                <XIcon class="size-3.5" />
              </Button>
            </DesktopOnlyTooltip>
          </template>
        </PaymentLegRow>

        <TransitionGroup name="lajur-flow-row" tag="div">
          <div v-for="(leg, index) in legs" :key="rowKeys[index]" class="lajur-flow-row">
            <div>
              <PaymentLegAuxiliaryRow
                :leg="leg"
                :accounts="leg.isLinked ? (leg.account ? [leg.account] : []) : legOptions({ leg })"
                :account-placeholder="legAccountPlaceholder({ leg })"
                :remove-label="legRemoveLabel({ leg })"
                :currency-code="currencyCode"
                :error-message="legError({ leg })"
                :disabled="disabled"
                :rate-info="legRateInfos[index]"
                @update:account="setLegAccount({ index, value: $event })"
                @update:amount="setLegAmount({ index, value: $event })"
                @update:payment-amount="
                  updateLeg({
                    index,
                    patch: {
                      paymentAmount: toAmount({ value: $event }),
                      isPaymentAmountEdited: true,
                    },
                  })
                "
                @remove="requestRemove({ type: 'leg', index })"
              />
            </div>
          </div>
        </TransitionGroup>
        <div v-if="canAddRow" class="grid grid-cols-2 gap-2">
          <Button
            type="button"
            variant="ghost"
            class="text-muted-foreground hover:text-foreground w-full border border-dashed"
            :disabled="disabled"
            @click="addRow"
          >
            <PlusIcon class="size-4" />
            {{ $t('dialogs.manageTransaction.form.paymentLegs.addAccount') }}
          </Button>
          <LinkPaymentTransactionsDialog
            :transaction-type="transactionType"
            :time="time"
            :exclude-ids="excludedLinkIds"
            :max-count="MAX_PAYMENT_LEGS - legs.length"
            @link="linkTransactions"
          >
            <Button
              type="button"
              variant="ghost"
              class="text-muted-foreground hover:text-foreground w-full border border-dashed"
              :disabled="disabled"
            >
              <LinkIcon class="size-4" />
              {{ $t('dialogs.manageTransaction.form.paymentLegs.linkExisting') }}
            </Button>
          </LinkPaymentTransactionsDialog>
        </div>

        <p v-if="hint" class="text-muted-foreground mt-2 px-1 text-xs">{{ hint }}</p>
      </div>
    </FieldLabel>
  </FormRow>
  <ResponsiveAlertDialog
    v-model:open="confirmRemoveOpen"
    :confirm-label="$t('dialogs.manageTransaction.form.paymentLegs.confirmRemoveAction')"
    confirm-variant="destructive"
    @confirm="confirmRemove"
    @cancel="pendingRemoval = null"
  >
    <template #title>{{ $t('dialogs.manageTransaction.form.paymentLegs.confirmRemoveTitle') }}</template>
    <template #description>{{ $t('dialogs.manageTransaction.form.paymentLegs.confirmRemoveDescription') }}</template>
  </ResponsiveAlertDialog>
</template>
