import {
  ACCOUNT_TYPES,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
  type TransactionImportDetails,
} from '@bt/shared/types';
import { Money } from '@common/types/money';
import { ValidationError } from '@js/errors';
import { createTransaction } from '@services/transactions';

import type { startBalanceReconciliation } from './reconcile-account-balances';
import { signedRowContribution } from './signed-row-contribution';

interface ReconciledImportTransfer {
  sourceAccountName: string;
  destinationAccountName: string;
  date: string;
  /** Positive decimal in the source account currency. */
  sourceAmount: number;
  /** Positive decimal in the destination account currency, not an inferred FX result. */
  destinationAmount: number;
  note: string;
  payeeName?: string | null;
}

type ImportBalanceTally = Pick<Awaited<ReturnType<typeof startBalanceReconciliation>>, 'recordRow'>;

/**
 * Persist a normalized two-amount transfer and immediately tally its debit and
 * credit against their separate account boundaries. createTransaction owns the
 * atomic write; there is no import-wide transaction here. Format executors own
 * eligibility, pair error reporting and progress.
 */
export async function writeAndTallyImportTransfer({
  userId,
  transfer,
  accountIdByName,
  importDetails,
  reconciler,
  sourcePayeeIds,
}: {
  userId: number;
  transfer: ReconciledImportTransfer;
  accountIdByName: ReadonlyMap<string, string>;
  importDetails: TransactionImportDetails;
  reconciler: ImportBalanceTally;
  /** Only formats that supply a payee for the source leg provide this map. */
  sourcePayeeIds?: ReadonlyMap<string, string>;
}): Promise<void> {
  const { sourceAccountName, destinationAccountName, date, note, payeeName } = transfer;
  const sourceAccountId = accountIdByName.get(sourceAccountName);
  const destinationAccountId = accountIdByName.get(destinationAccountName);
  if (!sourceAccountId || !destinationAccountId) {
    throw new ValidationError({
      message: `Transfer references unknown account ("${sourceAccountName}" or "${destinationAccountName}").`,
    });
  }

  const payeeFields = sourcePayeeIds
    ? { payeeId: payeeName ? sourcePayeeIds.get(payeeName) : undefined, rawMerchantName: payeeName || null }
    : {};
  const sourceAmount = Money.fromDecimal(transfer.sourceAmount);
  const destinationAmount = Money.fromDecimal(transfer.destinationAmount);

  const [, destinationLeg] = await createTransaction({
    userId,
    accountId: sourceAccountId,
    amount: sourceAmount,
    commissionRate: Money.zero(),
    note,
    time: new Date(date),
    transactionType: TRANSACTION_TYPES.expense,
    accountType: ACCOUNT_TYPES.system,
    transferNature: TRANSACTION_TRANSFER_NATURE.common_transfer,
    destinationAccountId,
    destinationAmount,
    ...payeeFields,
    externalData: { importDetails },
  });

  // A paired write must report the opposite leg before either contribution is
  // recorded. A missing read-back is surfaced, not silently reconciled.
  if (!destinationLeg) {
    throw new ValidationError({
      message: `Transfer destination leg missing for "${sourceAccountName}" → "${destinationAccountName}"; account balances may be incorrect.`,
    });
  }

  reconciler.recordRow({
    accountId: sourceAccountId,
    rowIso: date,
    ...signedRowContribution({ isIncome: false, amount: sourceAmount }),
  });
  reconciler.recordRow({
    accountId: destinationAccountId,
    rowIso: date,
    ...signedRowContribution({ isIncome: true, amount: destinationAmount }),
  });
}
