import { formatUIAmount } from '@/js/helpers/formatters';
import type { AccountModel, TransactionTemplateModel } from '@bt/shared/types';

export const EMPTY_FIELD_LABEL = '—';

/** Resolve from the picker's already-scoped accounts, never from the template or global defaults. */
export const resolvePinnedTemplateAccount = ({
  accountId,
  sourceAccounts,
}: {
  accountId: TransactionTemplateModel['accountId'];
  sourceAccounts: readonly AccountModel[];
}): AccountModel | null => (accountId ? (sourceAccounts.find((account) => account.id === accountId) ?? null) : null);

/** A pinned amount is denominated in the account currency, not in the template's original FX currency. */
export const formatPinnedTemplateAmount = ({
  amount,
  account,
}: {
  amount: TransactionTemplateModel['amount'];
  account: Pick<AccountModel, 'currencyCode'> | null;
}): string => {
  const currency = account?.currencyCode;
  if (amount == null || !currency) return EMPTY_FIELD_LABEL;
  return formatUIAmount(amount, { currency });
};
