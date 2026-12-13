import type {
  accountToPortfolioTransfer,
  createPortfolioTransfer,
  linkTransactionToPortfolio,
  portfolioToAccountTransfer,
} from '@/api/portfolios';
import type { TransferType } from '@/composable/data-queries/portfolio-transfers';
import { formatUIAmount } from '@/js/helpers';
import type { RecordId, TransactionModel } from '@bt/shared/types';

import type { PortfolioTransferDraft } from './portfolio-transfer-destinations';

type TransferDraftForConfirmation = Readonly<Omit<PortfolioTransferDraft, 'transferTypeOption'>>;
type LinkedTransaction = Pick<TransactionModel, 'id' | 'accountId' | 'amount' | 'currencyCode'>;
export interface PortfolioTransferConfirmationDetails {
  from: string;
  to: string;
  amount: string;
  currency: string;
  action: string;
}

/** Localized preview of current intent; none of these display strings authorizes or shapes a write. */
export function buildPortfolioTransferPreview({
  form,
  transferType,
  linkedTransaction,
  accountName,
  t,
}: {
  form: TransferDraftForConfirmation;
  transferType: TransferType;
  linkedTransaction: LinkedTransaction | null;
  accountName: (accountId: RecordId) => string | undefined;
  t: (key: string) => string;
}): PortfolioTransferConfirmationDetails {
  let from = '';
  let to = '';
  let amount: string;
  let currency: string;

  if (linkedTransaction) {
    const tx = linkedTransaction;
    amount = formatUIAmount(tx.amount, { currency: tx.currencyCode });
    currency = tx.currencyCode;

    if (transferType === 'portfolio-to-account') {
      from = form.fromPortfolio?.name || '';
      to = accountName(tx.accountId) || t('forms.portfolioTransfer.linkedTransactionLabel');
    } else {
      from = accountName(tx.accountId) || t('forms.portfolioTransfer.linkedTransactionLabel');
      to = form.toPortfolio?.name || '';
    }
  } else {
    if (transferType === 'portfolio-to-portfolio') {
      from = form.fromPortfolio?.name || '';
      to = form.toPortfolio?.name || '';
    } else if (transferType === 'portfolio-to-account') {
      from = form.fromPortfolio?.name || '';
      to = form.toAccount?.name || '';
    } else if (transferType === 'account-to-portfolio') {
      from = form.fromAccount?.name || '';
      to = form.toPortfolio?.name || '';
    }

    amount = formatUIAmount(Number(form.amount), { currency: form.selectedCurrency?.currency!.code ?? 'IDR' });
    currency = form.selectedCurrency?.currency!.code || '';
  }

  const action =
    transferType === 'portfolio-to-portfolio'
      ? t('forms.portfolioTransfer.confirmDialog.actionTransfer')
      : transferType === 'portfolio-to-account'
        ? t('forms.portfolioTransfer.confirmDialog.actionWithdrawal')
        : t('forms.portfolioTransfer.confirmDialog.actionDeposit');

  return { from, to, amount, currency, action };
}

type PortfolioTransferRequest =
  | { kind: 'linked'; payload: Parameters<typeof linkTransactionToPortfolio>[0] }
  | { kind: 'portfolio-to-portfolio'; payload: Parameters<typeof createPortfolioTransfer>[0] }
  | { kind: 'portfolio-to-account'; payload: Parameters<typeof portfolioToAccountTransfer>[0] }
  | { kind: 'account-to-portfolio'; payload: Parameters<typeof accountToPortfolioTransfer>[0] };

/** Captures only the existing endpoint's exact payload at the moment the form confirms. */
export function buildPortfolioTransferRequest({
  form,
  transferType,
  linkedTransaction,
}: {
  form: TransferDraftForConfirmation;
  transferType: TransferType;
  linkedTransaction: Pick<TransactionModel, 'id'> | null;
}): PortfolioTransferRequest {
  if (linkedTransaction) {
    const portfolioId = transferType === 'portfolio-to-account' ? form.fromPortfolio!.id : form.toPortfolio!.id;
    return { kind: 'linked', payload: { transactionId: linkedTransaction.id, portfolioId } };
  }

  const date = form.date.toISOString().split('T')[0]!;
  const amount = String(form.amount);
  if (transferType === 'portfolio-to-portfolio') {
    return {
      kind: transferType,
      payload: {
        fromPortfolioId: form.fromPortfolio!.id,
        toPortfolioId: form.toPortfolio!.id,
        currencyCode: form.selectedCurrency!.currencyCode,
        amount,
        date,
        description: form.description || undefined,
      },
    };
  }

  if (transferType === 'portfolio-to-account') {
    return {
      kind: transferType,
      payload: {
        portfolioId: form.fromPortfolio!.id,
        accountId: form.toAccount!.id,
        amount,
        currencyCode: form.selectedCurrency!.currencyCode,
        date,
        description: form.description || undefined,
      },
    };
  }

  return {
    kind: 'account-to-portfolio',
    payload: {
      portfolioId: form.toPortfolio!.id,
      accountId: form.fromAccount!.id,
      amount,
      date,
      description: form.description || undefined,
    },
  };
}
