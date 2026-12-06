import { findOrThrowNotFound } from '@common/utils/find-or-throw-not-found';
import { t } from '@i18n/index';
import { NotFoundError } from '@js/errors';
import Portfolios from '@models/investments/portfolios.model';
import { withTransaction } from '@services/common/with-transaction';

import { getHoldingValues, getHoldingValuesUncached } from './get-holding-values.service';

const getHoldingsImpl = async ({
  userId,
  portfolioId,
  securityId,
  date,
}: {
  userId: number;
  portfolioId?: string;
  securityId?: string;
  date?: Date;
}) => {
  if (!portfolioId) {
    throw new NotFoundError({ message: t({ key: 'investments.portfolioIdRequired' }) });
  }

  await findOrThrowNotFound({
    query: Portfolios.findOne({ where: { id: portfolioId, userId } }),
    message: t({ key: 'investments.portfolioNotFound' }),
  });

  // The live CRUD list must reflect committed mutations on the very next read.
  // Reuse the short-lived calculation cache only for dated snapshots.
  const values = await (date ? getHoldingValues : getHoldingValuesUncached)({ portfolioId, date, userId });
  const holdingValues = values.map(({ baseRate: _baseRate, ...holding }) => holding);

  // Filter by securityId if provided
  if (securityId) {
    return holdingValues.filter((h) => h.securityId === securityId);
  }

  return holdingValues;
};

export const getHoldings = withTransaction(getHoldingsImpl);
