import { type CombinedBalanceHistoryEntity, getCombinedBalanceHistory } from '@/api';

export const loadCombinedBalanceTrendData = async ({
  from,
  to,
}: {
  from: Date;
  to?: Date;
}): Promise<CombinedBalanceHistoryEntity[]> => {
  const result = await getCombinedBalanceHistory({ from, to });

  if (!result?.length) return [];

  return result;
};
