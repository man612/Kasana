import { TRANSACTION_TRANSFER_NATURE, isTwoLegTransfer } from '@bt/shared/types';

type TransferDestinationFields = {
  transferNature?: TRANSACTION_TRANSFER_NATURE;
  destinationTransactionId?: string;
  destinationAccountId?: string;
  destinationAmount?: number;
};

// Loan payments only link via destinationAccountId, never destinationTransactionId.
export const loanDestinationRule = {
  check: (data: TransferDestinationFields) =>
    !(data.transferNature === TRANSACTION_TRANSFER_NATURE.transfer_to_loan && data.destinationTransactionId),
  error: {
    message: `"${TRANSACTION_TRANSFER_NATURE.transfer_to_loan}" cannot be combined with "destinationTransactionId" - loan payments are created via "destinationAccountId" only`,
    path: ['transferNature', 'destinationTransactionId'],
  },
};

export const linkedDestinationRule = {
  check: (data: TransferDestinationFields) => {
    if (isTwoLegTransfer(data.transferNature) && data.destinationTransactionId) {
      return !(data.destinationAccountId || data.destinationAmount);
    }
    return true;
  },
  error: {
    message: `When "destinationTransactionId" is provided for a two-leg transfer (${TRANSACTION_TRANSFER_NATURE.common_transfer} / ${TRANSACTION_TRANSFER_NATURE.transfer_to_loan}), other fields should not be present`,
    path: ['destinationAccountId', 'destinationAmount', 'destinationTransactionId'],
  },
};

export const newDestinationRule = {
  check: (data: TransferDestinationFields) => {
    if (isTwoLegTransfer(data.transferNature) && !data.destinationTransactionId) {
      return !!(data.destinationAccountId && data.destinationAmount);
    }
    return true;
  },
  error: {
    message: `For two-leg transfers (${TRANSACTION_TRANSFER_NATURE.common_transfer} / ${TRANSACTION_TRANSFER_NATURE.transfer_to_loan}) without "destinationTransactionId" - "destinationAccountId" and "destinationAmount" must be provided`,
    path: ['destinationAccountId', 'destinationAmount', 'destinationTransactionId'],
  },
};
