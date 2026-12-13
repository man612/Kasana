import type { useNotificationCenter } from '@/components/notification-center';
import {
  ACCOUNT_TYPES,
  isDedicatedFlowAccountCategory,
  type AccountModel,
  type TransactionModel,
} from '@bt/shared/types';
import { computed, nextTick, ref, watch, type Ref } from 'vue';
import type { useI18n } from 'vue-i18n';

import { isConnectedAccount } from '../helpers';
import type { UI_FORM_STRUCT } from '../types';
import type { useTransactionValidation } from './use-transaction-validation';

export function useTransactionPlanning({
  form,
  transaction,
  isFormCreation,
  isTransferTx,
  isAccountSharedWithCaller,
  allAccounts,
  resolvedAccount,
  plannedTargetableAccountsActiveFirst,
  txTargetableSourceAccountsActiveFirst,
  hasPrefilledTime,
  isMobileView,
  t,
  addInfoNotification,
  touchField,
}: {
  form: Ref<UI_FORM_STRUCT>;
  transaction: Readonly<Ref<TransactionModel | undefined>>;
  isFormCreation: Readonly<Ref<boolean>>;
  isTransferTx: Readonly<Ref<boolean>>;
  isAccountSharedWithCaller: Readonly<Ref<boolean>>;
  allAccounts: Readonly<Ref<readonly AccountModel[] | undefined>>;
  resolvedAccount: Readonly<Ref<AccountModel | undefined>>;
  plannedTargetableAccountsActiveFirst: Readonly<Ref<AccountModel[]>>;
  txTargetableSourceAccountsActiveFirst: Readonly<Ref<AccountModel[]>>;
  hasPrefilledTime: () => boolean;
  isMobileView: Readonly<Ref<boolean>>;
  t: ReturnType<typeof useI18n>['t'];
  addInfoNotification: ReturnType<typeof useNotificationCenter>['addInfoNotification'];
  touchField: ReturnType<typeof useTransactionValidation>['touchField'];
}) {
  // Only the bank sync confirms a plan on a connected account, so edit mode keeps the
  // toggle interactive solely for manual-account plans: turning it off books the money
  // for real on save. Plans on accounts shared *with* the caller belong to the owner only.
  const isSavedManualPlanTogglable = computed(
    () =>
      !isFormCreation.value &&
      Boolean(transaction.value?.isPlanned) &&
      transaction.value?.accountType === ACCOUNT_TYPES.system &&
      !isAccountSharedWithCaller.value,
  );

  // Loan and vehicle balances are recomputed by replaying transactions, and plans on
  // accounts shared *with* the caller belong to the owner only.
  const isPlannedToggleVisible = computed(() => {
    if (!isFormCreation.value) return isSavedManualPlanTogglable.value;
    if (isTransferTx.value) return false;
    if (isAccountSharedWithCaller.value) return false;
    // The toggle is what unlocks bank-connected accounts in the picker, so an empty picker
    // must not hide it. Only a user with no accounts at all has nothing to plan against.
    if (!allAccounts.value?.length) return false;
    const account = resolvedAccount.value;
    if (!account) return true;
    return !isDedicatedFlowAccountCategory(account.accountCategory);
  });

  const isPlannedBadgeVisible = computed(
    () => !isFormCreation.value && Boolean(form.value.isPlanned) && !isSavedManualPlanTogglable.value,
  );

  // Real transactions on a bank-connected account come from the sync, so the account picker
  // only offers those once the row is a plan.
  const isSelectedAccountConnected = computed(() => {
    const account = resolvedAccount.value;
    if (!account) return false;
    return isConnectedAccount({ account });
  });

  const nonTransferSourceAccounts = computed(() =>
    form.value.isPlanned ? plannedTargetableAccountsActiveFirst.value : txTargetableSourceAccountsActiveFirst.value,
  );

  const hasConnectedAccountsToOffer = computed(() =>
    plannedTargetableAccountsActiveFirst.value.some((account) => account.type !== ACCOUNT_TYPES.system),
  );

  // Turning the mode off strands both fields it had unlocked, so the tooltip warns before
  // the click rather than explaining the empty account afterwards. In edit mode the toggle
  // means "the money actually moved", which deserves its own wording.
  const plannedTooltipOverride = computed(() => {
    if (!isFormCreation.value) return t('dialogs.manageTransaction.form.plannedConfirmTooltip');
    return isSelectedAccountConnected.value
      ? t('dialogs.manageTransaction.form.plannedConnectedAccountTooltip')
      : undefined;
  });

  watch(isPlannedToggleVisible, (isVisible) => {
    // Edit mode: visibility only shifts while shared-account access resolves; the saved
    // flag must survive that, so only creation-mode account switches reset it.
    if (!isFormCreation.value) return;
    if (isVisible || !form.value.isPlanned) return;
    form.value.isPlanned = false;
    addInfoNotification(t('dialogs.manageTransaction.form.plannedUnavailableNotification'));
  });

  // In edit mode `isPlanned` mirrors the saved row, so nothing here may touch it. The accounts
  // store resolves the account after mount, and stamping the flag on an already-saved
  // bank-synced row makes the update fail.
  watch(isSelectedAccountConnected, (isConnected) => {
    if (!isFormCreation.value) return;
    if (!isConnected || !isPlannedToggleVisible.value) return;
    form.value.isPlanned = true;
  });

  // A future date is legitimate on a planned row, and plain rows in the wild already carry
  // them, so only a date the user edits after unchecking gets validated.
  const isDateUserTouched = ref(false);
  const wasPlannedUnchecked = ref(false);
  const usesLiveTransactionTime = computed(
    () => isFormCreation.value && !form.value.isPlanned && !isDateUserTouched.value && !hasPrefilledTime(),
  );

  // Turning the mode off (or losing it to a type switch) strands the two things it had
  // unlocked: a connected account the picker no longer offers, and a future date. Clear both
  // so the user re-picks deliberately instead of submitting a shape the backend rejects.
  watch(
    () => form.value.isPlanned,
    (isPlanned, wasPlanned) => {
      if (isPlanned) return;
      if (wasPlanned) wasPlannedUnchecked.value = true;

      if (isSelectedAccountConnected.value) {
        form.value.account = null;
      }

      if (form.value.time && form.value.time.getTime() > Date.now()) {
        form.value.time = new Date();
      }
    },
  );

  // Keep planned-mode changes out of the numeric field's focus path. Turning a
  // schedule off must never open the Android keyboard unexpectedly.
  const setPlannedMode = (value: boolean) => {
    if (value && usesLiveTransactionTime.value) form.value.time = new Date();
    form.value.isPlanned = value;
    if (!value && isMobileView.value) {
      void nextTick().then(() => {
        requestAnimationFrame(() => {
          const focused = document.activeElement;
          if (focused instanceof HTMLInputElement && focused.inputMode === 'decimal') focused.blur();
        });
      });
    }
  };

  const isPastDateRequired = computed(
    () => wasPlannedUnchecked.value && isDateUserTouched.value && !form.value.isPlanned,
  );

  const onDateUpdate = (value: Date) => {
    isDateUserTouched.value = true;
    if (value.getTime() === form.value.time?.getTime()) return;
    form.value.time = value;
    touchField('form.time');
  };
  return {
    isPlannedToggleVisible,
    isPlannedBadgeVisible,
    nonTransferSourceAccounts,
    hasConnectedAccountsToOffer,
    plannedTooltipOverride,
    usesLiveTransactionTime,
    isPastDateRequired,
    setPlannedMode,
    onDateUpdate,
  };
}
