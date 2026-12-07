import { BUDGET_PLAN_MAX_INTERVAL_N } from '@bt/shared/types';
import { t } from '@i18n/index';
import { ValidationError } from '@js/errors';

import {
  PeriodCadenceConfig,
  anchorParts,
  validateSemiMonthlyDays,
} from './periods/period-enumerator';

/** "Last day of the month" is `anchorDate.day = 31`; the enumerator clamps it. */
export const validateCadence = ({ cadence, intervalN, anchorDate, secondAnchorDay }: PeriodCadenceConfig): void => {
  if (intervalN > BUDGET_PLAN_MAX_INTERVAL_N[cadence]) {
    throw new ValidationError({ message: t({ key: 'budgetPlans.intervalOutOfRange' }) });
  }

  if (cadence !== 'semi_monthly') {
    if (secondAnchorDay !== null) {
      throw new ValidationError({ message: t({ key: 'budgetPlans.secondAnchorDayNotAllowed' }) });
    }
    return;
  }

  if (secondAnchorDay === null) {
    throw new ValidationError({ message: t({ key: 'budgetPlans.secondAnchorDayRequired' }) });
  }
  const anchorDay = anchorParts({ plan: { anchorDate } }).day;
  if (!validateSemiMonthlyDays({ anchorDay, secondAnchorDay })) {
    throw new ValidationError({ message: t({ key: 'budgetPlans.semiMonthlyDaysTooClose' }) });
  }
};

