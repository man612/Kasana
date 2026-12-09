import type { PortfolioSummaryModel } from '@bt/shared/types/investments/portfolio-summary.model';
import { describe, expect, it } from '@jest/globals';

import type { getPortfolioSummary } from './get-portfolio-summary.service';

type Actual = Awaited<ReturnType<typeof getPortfolioSummary>>;
type Expected = Omit<PortfolioSummaryModel, 'unpricedHoldingsCount'> & { unpricedHoldingsCount: number };
type Assert<T extends true> = T;
type Equal<A, B> = [A] extends [B] ? ([B] extends [A] ? true : false) : false;

// Enforced by backend typecheck, not Jest's isolated transpilation.
const contract: Assert<Equal<Actual, Expected>> = true;
type PublicCount = Pick<PortfolioSummaryModel, 'unpricedHoldingsCount'>;
const publicOptional: Assert<Equal<PublicCount, { unpricedHoldingsCount?: number }>> = true;
const required: Assert<Equal<Pick<Actual, 'unpricedHoldingsCount'>, { unpricedHoldingsCount: number }>> = true;

describe('portfolio summary type contract', () => {
  it('keeps the backend result required and the public model optional (typechecked separately)', () => {
    expect([contract, publicOptional, required]).toEqual([true, true, true]);
  });
});
