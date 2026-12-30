import { ValidationError } from '@js/errors';

// Lajur. keeps multi-currency fixtures for testing internal FX calculations.
export const isIdrOnlyBetaEnabled = (): boolean =>
  process.env.NODE_ENV !== 'test' || ['1', 'true'].includes((process.env.LAJUR_IDR_ONLY_BETA ?? '').toLowerCase());

export const enforceBetaIdrCurrency = (code: string): void => {
  if (!isIdrOnlyBetaEnabled() || code === 'IDR') return;
  throw new ValidationError({
    message: 'The Lajur. private beta currently allows new currency selections in IDR only.',
  });
};
