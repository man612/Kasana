import { type CombinedBalanceHistoryEntity, getCombinedBalanceHistory } from '@/api';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { loadCombinedBalanceTrendData } from './balance-trend';

vi.mock('@/api', () => ({
  getCombinedBalanceHistory: vi.fn(),
}));

const from = new Date(2026, 10, 1);
const to = new Date(2026, 10, 30);

describe('loadCombinedBalanceTrendData', () => {
  beforeEach(() => {
    vi.mocked(getCombinedBalanceHistory).mockReset();
  });

  it('preserves backend totals and forwards the requested date range', async () => {
    const rows: CombinedBalanceHistoryEntity[] = [
      {
        date: '2026-11-01',
        accountsBalance: 200000,
        portfoliosBalance: 50000,
        venturesBalance: 0,
        vehiclesBalance: 0,
        loansBalance: -25000,
        totalBalance: 225000,
      },
      {
        date: '2026-11-02',
        accountsBalance: 0,
        portfoliosBalance: 50000,
        venturesBalance: 0,
        vehiclesBalance: 0,
        loansBalance: -25000,
        totalBalance: 25000,
      },
    ];

    vi.mocked(getCombinedBalanceHistory).mockResolvedValue(rows);

    expect(await loadCombinedBalanceTrendData({ from, to })).toEqual(rows);
    expect(getCombinedBalanceHistory).toHaveBeenCalledExactlyOnceWith({ from, to });
  });

  it('preserves the optional end date and empty result', async () => {
    vi.mocked(getCombinedBalanceHistory).mockResolvedValue([]);

    expect(await loadCombinedBalanceTrendData({ from })).toEqual([]);
    expect(getCombinedBalanceHistory).toHaveBeenCalledExactlyOnceWith({ from, to: undefined });
  });

  it('propagates request failures instead of showing a false zero balance', async () => {
    const error = new Error('balance request failed');
    vi.mocked(getCombinedBalanceHistory).mockRejectedValue(error);

    await expect(loadCombinedBalanceTrendData({ from, to })).rejects.toBe(error);
  });
});
