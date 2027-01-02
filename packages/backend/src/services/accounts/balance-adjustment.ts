import {
  ACCOUNT_CATEGORIES,
  ACCOUNT_STATUSES,
  ACCOUNT_TYPES,
  PAYMENT_TYPES,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
} from '@bt/shared/types';
import { Money } from '@common/types/money';
import { t } from '@i18n/index';
import { ConflictError, NotFoundError, ValidationError } from '@js/errors';
import { getAccountById } from '@models/accounts.model';
import Accounts from '@models/accounts.model';
import type Transactions from '@models/transactions.model';
import { getUserDefaultCategory } from '@models/users.model';
import Vehicles from '@models/vehicles.model';
import { withTransaction } from '@services/common/with-transaction';
import { createTransaction } from '@services/transactions/create-transaction';
import { getVehicleValuationAnchor } from '@services/vehicles/reconstruct-vehicle-anchor';
import { refreshVehicleValueIfStale } from '@services/vehicles/refresh-vehicle-value.service';
import { computeFromAnchor } from '@services/vehicles/valuation-timeline';
import { format } from 'date-fns';

interface AdjustAccountBalanceParams {
  userId: number;
  accountId: string;
  targetBalance: Money;
  note?: string;
  /** Effective date of the adjustment. Defaults to now when omitted — pass a past date to backdate. */
  time?: Date;
  review?: { balance: Money; version: string };
}

interface AdjustAccountBalanceResult {
  transaction: Transactions | null;
  previousBalance: Money;
  newBalance: Money;
}

/** Creates the row that shifts an account's balance by a signed, non-zero `amountDelta`. */
export const createBalanceAdjustmentTransaction = async ({
  userId,
  accountId,
  amountDelta,
  time,
  note,
}: {
  userId: number;
  accountId: string;
  amountDelta: Money;
  time: Date;
  note?: string;
}): Promise<Transactions> => {
  const defaultCategoryId = await getUserDefaultCategory({ id: userId });

  const [transaction] = await createTransaction({
    userId,
    accountId,
    amount: amountDelta.abs(),
    transactionType: amountDelta.isPositive() ? TRANSACTION_TYPES.income : TRANSACTION_TYPES.expense,
    transferNature: TRANSACTION_TRANSFER_NATURE.transfer_out_wallet,
    accountType: ACCOUNT_TYPES.system,
    paymentType: PAYMENT_TYPES.bankTransfer,
    note: note ?? t({ key: 'balanceAdjustment.defaultNote' }),
    categoryId: defaultCategoryId,
    time,
    // `transfer_out_wallet` alone can't identify adjustments — imports and
    // cross-user transfer conversions produce it too, so mark explicitly.
    externalData: { balanceAdjustment: true },
  });

  return transaction;
};

export const adjustAccountBalance = withTransaction(
  async ({
    userId,
    accountId,
    targetBalance,
    note,
    time,
    review,
  }: AdjustAccountBalanceParams): Promise<AdjustAccountBalanceResult> => {
    const account = await getAccountById({ id: accountId, userId });

    if (!account) {
      throw new NotFoundError({
        message: t({ key: 'balanceAdjustment.accountNotFound', variables: { accountId } }),
      });
    }

    if (account.type !== ACCOUNT_TYPES.system) {
      throw new ValidationError({ message: t({ key: 'transactions.manualOnConnectedAccount' }) });
    }

    // Negative value for the car is impossible
    if (account.accountCategory === ACCOUNT_CATEGORIES.vehicle && targetBalance.isNegative()) {
      throw new ValidationError({
        message: t({ key: 'balanceAdjustment.vehicleNegativeValue' }),
      });
    }

    const vehicleAccount =
      account.accountCategory === ACCOUNT_CATEGORIES.vehicle
        ? await Accounts.findByPk(accountId, { lock: true })
        : null;
    const previousBalance = vehicleAccount?.currentBalance ?? account.currentBalance;
    const vehicle =
      account.accountCategory === ACCOUNT_CATEGORIES.vehicle ? await Vehicles.findOne({ where: { accountId } }) : null;
    const effectiveTime = time ?? new Date();
    if (review) {
      if (
        !vehicle ||
        !vehicleAccount ||
        time ||
        vehicle.userId !== userId ||
        vehicleAccount.userId !== userId ||
        vehicleAccount.status !== ACCOUNT_STATUSES.active ||
        vehicleAccount.currencyCode !== 'IDR' ||
        targetBalance.toNumber() > 1e13 ||
        !targetBalance.equals(Money.fromCents(targetBalance.toCents()))
      ) {
        throw new ConflictError({ message: 'Vehicle is unavailable for the reviewed valuation.' });
      }
      if (vehicle.updatedAt.toISOString() !== review.version || !previousBalance.equals(review.balance)) {
        throw new ConflictError({ message: 'Vehicle value changed. Review the current value again.' });
      }
    }
    const effectiveBalance =
      vehicle && (review || vehicle.valuationRevisions?.length)
        ? computeFromAnchor(await getVehicleValuationAnchor({ vehicle, asOf: effectiveTime }), effectiveTime)
        : previousBalance;
    if (review && !effectiveBalance.equals(review.balance)) {
      throw new ConflictError({ message: 'Vehicle value changed. Review the current value again.' });
    }
    const diff = targetBalance.subtract(effectiveBalance);

    if (diff.isZero()) {
      return {
        transaction: null,
        previousBalance,
        newBalance: previousBalance,
      };
    }

    const transaction = await createBalanceAdjustmentTransaction({
      userId,
      accountId,
      amountDelta: diff,
      time: effectiveTime,
      note,
    });

    // Vehicles aren't real accounts in the usual sense — they're an asset whose
    // value drifts down a depreciation curve. When a user manually adjusts the
    // balance, that IS an override of the model's projection, so we re-anchor
    // the depreciation curve to (targetBalance, effectiveTime). Without this,
    // the next stale-cache refresh would recompute from the original purchase
    // and silently overwrite the user's adjustment.
    let newBalance = targetBalance;
    if (vehicle) {
      await vehicle.update({
        valueAnchor: targetBalance,
        valueAnchorDate: format(effectiveTime, 'yyyy-MM-dd'),
        // Null out the cache so the refresh below recomputes from the new
        // (anchor, anchorDate) instead of returning a stale cached balance.
        valueLastComputedAt: null,
      });

      // If the override is backdated, today's depreciated value is BELOW the
      // target the user typed (which was the value at `effectiveTime`).
      // Force-refresh so Account.currentBalance reflects the depreciated
      // value as of now — otherwise the page header reads stale.
      const refreshed = await refreshVehicleValueIfStale({
        vehicleId: vehicle.id,
        force: true,
      });
      newBalance = refreshed.value;
    }

    return {
      transaction,
      previousBalance,
      newBalance,
    };
  },
);
