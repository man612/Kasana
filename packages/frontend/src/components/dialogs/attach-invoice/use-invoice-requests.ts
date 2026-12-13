import { uploadTransactionAttachment } from '@/api/attachments';
import { matchInvoice, rematchInvoice } from '@/api/invoice-matching';
import { editTransaction } from '@/api/transactions';
import { VUE_QUERY_CACHE_KEYS, VUE_QUERY_GLOBAL_PREFIXES } from '@/common/const';
import { NotificationType, useNotificationCenter } from '@/components/notification-center';
import { useInvalidatingMutation } from '@/composable/data-queries/use-invalidating-mutation';
import { extractApiErrorMessage, isHandledByApiClient } from '@/js/errors';
import { trackAnalyticsEvent } from '@/lib/posthog';
import { captureException } from '@/lib/sentry';
import { type ExtractedInvoice, type TransactionModel } from '@bt/shared/types';
import { useMutation, useQueryClient } from '@tanstack/vue-query';
import { useI18n } from 'vue-i18n';

import { type createInvoiceSession, runInvoiceRead } from './invoice-session';
import { buildInvoiceTransactionPatch } from './invoice-transaction-patch';

export const MATCH_ERROR_TOAST_ID = 'attach-invoice-match-error';

const LINKED_TOAST_ID = 'attach-invoice-linked';

export function useInvoiceRequests({
  session,
  notifications,
  t: translateSettlement,
  closeReceipt,
  reviewTransaction,
}: {
  session: Pick<ReturnType<typeof createInvoiceSession>, 'link'>;
  notifications: Pick<ReturnType<typeof useNotificationCenter>, 'addNotification' | 'addWarningNotification'>;
  t: (
    key:
      | 'dialogs.attachInvoice.linked'
      | 'dialogs.attachInvoice.created'
      | 'dialogs.attachInvoice.openTransaction'
      | 'dialogs.attachInvoice.errors.createdNotAttached',
  ) => string;
  closeReceipt: () => void;
  reviewTransaction: (event: { transaction: TransactionModel }) => void;
}) {
  const { t } = useI18n();
  const queryClient = useQueryClient();
  const { addNotification, addWarningNotification } = useNotificationCenter();

  // Read failures belong to the initiating receipt. Keep the same API message,
  // localized fallback and persistent match toast as useInvalidatingMutation.
  const notifyReadError = ({
    error,
    errorKey,
    persistentId,
  }: {
    error: unknown;
    errorKey: string;
    persistentId?: string;
  }) => {
    if (isHandledByApiClient({ error })) return;
    const text = extractApiErrorMessage(error) || t(errorKey);
    if (persistentId) addNotification({ id: persistentId, text, type: NotificationType.error, persistent: true });
    else addNotification({ text, type: NotificationType.error });
  };

  const matchMutation = useMutation({
    mutationFn: ({
      file: submittedFile,
      transactionType: direction,
      current,
    }: Parameters<typeof matchInvoice>[0] & { current: () => boolean }) =>
      runInvoiceRead({
        current,
        request: () => matchInvoice({ file: submittedFile, transactionType: direction }),
        failure: (error) =>
          notifyReadError({
            error,
            errorKey: 'dialogs.attachInvoice.errors.match',
            persistentId: MATCH_ERROR_TOAST_ID,
          }),
      }),
    // A dispatched attempt can consume AI usage even if its receipt is no longer open.
    onSettled: () => queryClient.invalidateQueries({ queryKey: VUE_QUERY_CACHE_KEYS.aiFeaturesStatus }),
  });

  const linkMutation = useInvalidatingMutation({
    mutationFn: async ({
      file: submittedFile,
      invoice,
      transaction,
    }: {
      file: File;
      invoice: ExtractedInvoice;
      transaction: TransactionModel;
    }) => {
      // Use the accepted confirmation payload, never mutable refs after mutation scheduling.
      await uploadTransactionAttachment({
        transactionId: transaction.id,
        file: submittedFile,
      });

      const patch = buildInvoiceTransactionPatch({ invoice, transaction });
      // The file is already attached, so a failed patch must not send the user into a retry that
      // uploads it a second time.
      if (Object.keys(patch).length)
        await editTransaction({ txId: transaction.id, ...patch }).catch((error) => {
          captureException({ error, context: { scope: 'attach-invoice:patch-details' } });
          addWarningNotification(t('dialogs.attachInvoice.errors.detailsNotFilled'));
        });
    },
    invalidateKeys: [VUE_QUERY_CACHE_KEYS.transactionAttachments, [VUE_QUERY_GLOBAL_PREFIXES.transactionChange]],
    errorKey: 'dialogs.attachInvoice.errors.link',
  });

  const rematchMutation = useMutation({
    mutationFn: ({ invoice, current }: Parameters<typeof rematchInvoice>[0] & { current: () => boolean }) =>
      runInvoiceRead({
        current,
        request: () => rematchInvoice({ invoice }),
        failure: (error) => notifyReadError({ error, errorKey: 'dialogs.attachInvoice.errors.rematch' }),
      }),
  });

  const { addNotification: notifySettlement, addWarningNotification: warnSettlement } = notifications;
  const notifyLinked = ({
    transaction,
    text,
    shouldClose,
  }: {
    transaction: TransactionModel;
    text: string;
    shouldClose: boolean;
  }) => {
    if (shouldClose) closeReceipt();
    notifySettlement({
      id: LINKED_TOAST_ID,
      text,
      type: NotificationType.success,
      persistent: true,
      action: {
        label: translateSettlement('dialogs.attachInvoice.openTransaction'),
        onClick: () => reviewTransaction({ transaction }),
      },
    });
  };

  const linkInvoice = ({
    file,
    invoice,
    transaction,
  }: {
    file: File;
    invoice: ExtractedInvoice;
    transaction: TransactionModel;
  }) =>
    session.link({
      intent: { file, invoice: { ...invoice }, transaction: { ...transaction } },
      commit: (intent) => linkMutation.mutateAsync(intent),
      success: (current, intent) => {
        trackAnalyticsEvent({ event: 'invoice_attached', properties: { method: 'link' } });
        notifyLinked({
          transaction: intent.transaction,
          text: translateSettlement('dialogs.attachInvoice.linked'),
          shouldClose: current(),
        });
      },
    });

  const onTransactionCreated = ({
    transaction,
    attachmentsFailed,
    closeReceipt: shouldClose,
  }: {
    transaction: TransactionModel | undefined;
    attachmentsFailed: boolean;
    closeReceipt: boolean;
  }) => {
    // A transfer answers with no row and a failed upload leaves the row bare; either way the dialog
    // stays open for the user to pick the transaction and attach it.
    if (!transaction || attachmentsFailed) {
      return warnSettlement(translateSettlement('dialogs.attachInvoice.errors.createdNotAttached'));
    }
    trackAnalyticsEvent({ event: 'invoice_attached', properties: { method: 'create' } });
    notifyLinked({ transaction, text: translateSettlement('dialogs.attachInvoice.created'), shouldClose });
  };

  return { matchMutation, rematchMutation, linkInvoice, onTransactionCreated };
}
