import type { Money } from '@common/types/money';
import { calculateRefAmountFromParams } from '@services/calculate-ref-amount.service';
import * as userExchangeRateService from '@services/user-exchange-rate';

/** Resolve historical rates for the explicitly chosen target, before it becomes the user's default. */
export const calculateBaseCurrencyChangeRefAmount = async ({
  amount,
  useFloorAbs,
  ...exchangeRateParams
}: {
  userId: number;
  date: string | Date;
  baseCode: string;
  quoteCode: string;
  amount: Money;
  useFloorAbs?: boolean;
}) => {
  const { rate } = await userExchangeRateService.getExchangeRate({
    ...exchangeRateParams,
    date: new Date(exchangeRateParams.date),
  });

  return calculateRefAmountFromParams({ amount, rate, useFloorAbs });
};
