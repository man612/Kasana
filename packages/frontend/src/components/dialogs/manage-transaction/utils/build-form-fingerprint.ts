import type { TransactionModel } from '@bt/shared/types';

import type { TransferDestinationType } from '../composables/transfer-form';
import type { UI_FORM_STRUCT } from '../types';

// Compare the existing tracked form values, not reactive object identity.
export const buildFormFingerprint = ({
  form,
  destinationType,
  linkedTransaction,
  pendingAttachments,
}: {
  form: UI_FORM_STRUCT;
  destinationType: TransferDestinationType;
  linkedTransaction: Pick<TransactionModel, 'id'> | null;
  pendingAttachments: readonly Pick<File, 'name' | 'size'>[];
}) =>
  JSON.stringify({
    amount: form.amount,
    accountId: form.account?.id,
    toAccountId: form.toAccount?.id,
    toPortfolioId: form.toPortfolio?.id,
    portfolioCashAlreadyReflected: form.toPortfolio != null && form.portfolioCashAlreadyReflected === true,
    targetAmount: form.targetAmount,
    categoryId: form.category?.id,
    time: form.time?.getTime(),
    type: form.type,
    paymentType: form.paymentType?.value,
    note: form.note ?? '',
    url: form.externalUrl ?? '',
    reference: form.externalReference ?? '',
    latitude: form.latitude,
    longitude: form.longitude,
    payeeId: form.payeeId,
    isPlanned: form.isPlanned,
    tagIds: [...(form.tagIds ?? [])].sort(),
    originalAmount: form.originalAmount ?? null,
    originalCurrency: form.originalCurrency?.code,
    splits: form.splits?.map((split) => [split.category?.id, split.amount, split.note]) ?? [],
    refunds: [form.refundsTx, form.refundedByTxs].map(
      (links) => links?.map(({ transaction: linked, splitId, amount }) => [linked.id, splitId, amount]) ?? [],
    ),
    destinationType,
    linkedId: linkedTransaction?.id,
    legs:
      form.paymentLegs?.map(({ account, isPaymentAmountEdited: _edited, ...leg }) => ({
        ...leg,
        accountId: account?.id ?? leg.accountId,
      })) ?? null,
    pendingAttachments: pendingAttachments.map((file) => file.name + ':' + file.size),
  });
