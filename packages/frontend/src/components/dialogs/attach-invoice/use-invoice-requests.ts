import { uploadTransactionAttachment } from '@/api/attachments';
import { matchInvoice, rematchInvoice } from '@/api/invoice-matching';
import { editTransaction } from '@/api/transactions';
import { VUE_QUERY_CACHE_KEYS, VUE_QUERY_GLOBAL_PREFIXES } from '@/common/const';
import { NotificationType, useNotificationCenter } from '@/components/notification-center';
import { useInvalidatingMutation } from '@/composable/data-queries/use-invalidating-mutation';
import { extractApiErrorMessage, isHandledByApiClient } from '@/js/errors';
import { captureException } from '@/lib/sentry';
import { type ExtractedInvoice, type TransactionModel } from '@bt/shared/types';
import { useMutation, useQueryClient } from '@tanstack/vue-query';
import { useI18n } from 'vue-i18n';

import { runInvoiceRead } from './invoice-session';
import { buildInvoiceTransactionPatch } from './invoice-transaction-patch';

export const MATCH_ERROR_TOAST_ID = 'attach-invoice-match-error';

export function useInvoiceRequests() {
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

  return { matchMutation, linkMutation, rematchMutation };
}
