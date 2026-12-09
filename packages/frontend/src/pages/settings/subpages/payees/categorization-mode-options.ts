import { CATEGORIZATION_MODE } from '@bt/shared/types';

export interface CategorizationModeOption {
  value: CATEGORIZATION_MODE;
  label: string;
  hint: string;
}

/** Translate on each call; selection, defaults and mutations belong to the caller. */
export const buildCategorizationModeOptions = (t: (key: string) => string): CategorizationModeOption[] => [
  {
    value: CATEGORIZATION_MODE.enforce,
    label: t('payees.form.categorizationMode.enforce.label'),
    hint: t('payees.form.categorizationMode.enforce.hint'),
  },
  {
    value: CATEGORIZATION_MODE.hint,
    label: t('payees.form.categorizationMode.hint.label'),
    hint: t('payees.form.categorizationMode.hint.hint'),
  },
  {
    value: CATEGORIZATION_MODE.off,
    label: t('payees.form.categorizationMode.off.label'),
    hint: t('payees.form.categorizationMode.off.hint'),
  },
];
