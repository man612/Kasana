import { t } from '@i18n/index';
import { ValidationError } from '@js/errors';
import * as UsersCurrencies from '@models/users-currencies.model';

/** Resolve the user's current base currency; incomplete onboarding is a validation error. */
export async function getUserBaseCurrencyCode({ userId }: { userId: number }): Promise<string> {
  const result = await UsersCurrencies.getCurrency({ userId, isDefaultCurrency: true });
  if (!result) {
    throw new ValidationError({ message: t({ key: 'currencies.cannotFindForRefAmount' }) });
  }
  return result.currency.code;
}
