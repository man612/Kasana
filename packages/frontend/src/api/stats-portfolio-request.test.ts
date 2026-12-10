import { api } from '@/api/_api';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { getInvestmentContributions, getNetWorthDrivers } from './stats';

vi.mock('@/api/_api', () => ({ api: { get: vi.fn() } }));

const get = vi.mocked(api.get);
const period = {
  from: new Date(2024, 1, 29, 23, 30),
  to: new Date(2024, 2, 1, 0, 15),
  granularity: 'monthly' as const,
};
const expected = { from: '2024-02-29', to: '2024-03-01', granularity: 'monthly' };

beforeEach(() => {
  get.mockReset();
});

describe('portfolio report API request inputs', () => {
  it.each([
    { name: 'drivers', request: getNetWorthDrivers, endpoint: '/stats/net-worth-drivers' },
    { name: 'contributions', request: getInvestmentContributions, endpoint: '/stats/investment-contributions' },
  ])('preserves local dates, omitted/empty IDs and ordered selection for $name', async ({ request, endpoint }) => {
    await request(period);
    await request({ ...period, portfolioIds: [] });
    await request({ ...period, portfolioIds: ['portfolio-b', 'portfolio-a', 'portfolio-b'] });

    expect(get.mock.calls).toEqual([
      [endpoint, expected],
      [endpoint, expected],
      [endpoint, { ...expected, portfolioIds: 'portfolio-b,portfolio-a,portfolio-b' }],
    ]);
  });
});
