import { type LoanApi } from '@/api/loans';
import { NotificationType, useNotificationCenter } from '@/components/notification-center';
import { useLinkLoanPayments } from '@/composable/data-queries/loans';
import { isApiErrorWithCode } from '@/js/errors';
import { captureException } from '@/lib/sentry';
import { API_ERROR_CODES, type LoanPaymentOverpayDetails } from '@bt/shared/types';
import { computed, onScopeDispose, ref, shallowRef, watch } from 'vue';
import { useI18n } from 'vue-i18n';

type LinkIntent = Readonly<{
  loanId: string;
  currencyCode: string;
  visit: number;
  selectionVersion: number;
  transactionIds: readonly string[];
}>;

type OverpayConfirmation = Readonly<{
  key: number;
  intent: LinkIntent;
  details: Readonly<LoanPaymentOverpayDetails>;
  confirm: () => Promise<void>;
  setOpen: (open: boolean) => void;
  cancel: () => void;
}>;

// Never offer an override if the server did not disclose a usable amount.
const getOverpayDetails = (details: Record<string, unknown> | undefined): LoanPaymentOverpayDetails | null => {
  const { projectedBalance, maxLinkable, overpayBy } = details ?? {};
  if (
    typeof projectedBalance !== 'number' ||
    !Number.isFinite(projectedBalance) ||
    typeof maxLinkable !== 'number' ||
    !Number.isFinite(maxLinkable) ||
    typeof overpayBy !== 'number' ||
    !Number.isFinite(overpayBy) ||
    overpayBy <= 0
  ) {
    return null;
  }
  return { projectedBalance, maxLinkable, overpayBy };
};

/** Own each submitted batch and its one-use overpay disclosure, not the record filters or money policy. */
export const useLoanLinkPayments = ({
  props,
  pickedTransactionsIds,
  resetSelection,
  close,
}: {
  props: Readonly<{ open: boolean; loan: Pick<LoanApi, 'id' | 'currencyCode'>; visit: number }>;
  pickedTransactionsIds: Set<string>;
  resetSelection: () => void;
  close: () => void;
}) => {
  const { t } = useI18n();
  const { addNotification } = useNotificationCenter();
  const linkMutation = useLinkLoanPayments();
  const overpayConfirmation = shallowRef<OverpayConfirmation | null>(null);
  const submitting = ref(false);
  const isLinkPending = computed(() => submitting.value || linkMutation.isPending.value);
  let visit = 0;
  let selectionVersion = 0;
  const overpayDialogKey = ref(0);
  let disposed = false;
  let closing = false;

  const revokeVisit = () => {
    visit++;
    overpayConfirmation.value = null;
  };
  watch(
    () => [props.open, props.loan.id, props.loan.currencyCode, props.visit] as const,
    () => {
      closing = false;
      revokeVisit();
      resetSelection();
    },
    { flush: 'sync' },
  );
  watch(
    // Every real Set add/delete/clear changes size, including a remove-then-add.
    () => pickedTransactionsIds.size,
    () => {
      selectionVersion++;
      overpayConfirmation.value = null;
    },
    { flush: 'sync' },
  );
  onScopeDispose(() => {
    disposed = true;
    revokeVisit();
  });

  const isActive = () => !disposed && !closing && props.open;
  const ownsIntent = (intent: LinkIntent) =>
    isActive() &&
    intent.visit === visit &&
    intent.selectionVersion === selectionVersion &&
    intent.loanId === props.loan.id &&
    intent.currencyCode === props.loan.currencyCode;

  const setOpen = (open: boolean) => {
    if (open || !isActive()) return;
    // Revoke immediately, before the parent's v-model update reaches props.
    closing = true;
    revokeVisit();
    resetSelection();
    close();
  };

  const dialogSetOpen = computed(() => {
    const renderedVisit = props.visit;
    const loanId = props.loan.id;
    return (open: boolean) => {
      if (props.visit === renderedVisit && props.loan.id === loanId) setOpen(open);
    };
  });

  const reportError = (error: unknown) => {
    if (
      (isApiErrorWithCode(error, API_ERROR_CODES.validationError) ||
        isApiErrorWithCode(error, API_ERROR_CODES.loanPaymentOverpayConfirmationRequired)) &&
      error.data.message
    ) {
      addNotification({ text: error.data.message, type: NotificationType.error });
    } else {
      addNotification({ text: t('loans.linkPayments.error'), type: NotificationType.error });
      captureException({ error, context: { source: 'loanLinkPayments' } });
    }
  };

  const submit = async (intent: LinkIntent, confirmation?: OverpayConfirmation) => {
    if (!ownsIntent(intent) || isLinkPending.value) return;
    if (confirmation ? overpayConfirmation.value !== confirmation : overpayConfirmation.value !== null) return;
    // Acquire synchronously; the mutation's reactive pending flag may lag a click.
    submitting.value = true;
    overpayConfirmation.value = null;
    try {
      const { linkedCount } = await linkMutation.mutateAsync({
        id: intent.loanId,
        transactionIds: [...intent.transactionIds],
        confirmOverpay: confirmation !== undefined,
      });
      // The real mutation owns global cache invalidation, even after this visit ends.
      addNotification({
        text: t('loans.linkPayments.success', { count: linkedCount }, linkedCount),
        type: NotificationType.success,
      });
      if (ownsIntent(intent)) setOpen(false);
    } catch (error) {
      if (!confirmation && isApiErrorWithCode(error, API_ERROR_CODES.loanPaymentOverpayConfirmationRequired)) {
        // An obsolete preflight rejection must not create an actionable disclosure.
        if (!ownsIntent(intent)) return;
        const details = getOverpayDetails(error.data.details);
        if (details) {
          const disclosure: OverpayConfirmation = Object.freeze({
            key: ++overpayDialogKey.value,
            intent,
            details: Object.freeze(details),
            confirm: () => submit(intent, disclosure),
            cancel: () => disclosure.setOpen(false),
            setOpen: (open: boolean) => {
              if (!open && overpayConfirmation.value === disclosure) overpayConfirmation.value = null;
            },
          });
          overpayConfirmation.value = disclosure;
          return;
        }
      }
      // Actual mutation errors still report their outcome, but never dismiss a newer visit.
      reportError(error);
    } finally {
      submitting.value = false;
    }
  };

  const performLink = async () => {
    if (!isActive() || !pickedTransactionsIds.size || isLinkPending.value || overpayConfirmation.value) return;
    const intent: LinkIntent = Object.freeze({
      loanId: props.loan.id,
      currencyCode: props.loan.currencyCode,
      visit,
      selectionVersion,
      transactionIds: Object.freeze([...pickedTransactionsIds]),
    });
    await submit(intent);
  };

  return { isLinkPending, overpayConfirmation, overpayDialogKey, performLink, dialogSetOpen };
};
