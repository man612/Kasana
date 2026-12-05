import type { HoldingModel } from '@bt/shared/types/investments';
import { reactive } from 'vue';

import { useHoldingTableRows } from './use-holding-table-rows';

const makeHolding = (securityId: string, overrides: Partial<HoldingModel> = {}): HoldingModel => ({
  portfolioId: 'p1',
  securityId,
  quantity: '1',
  costBasis: '100',
  refCostBasis: '100',
  currencyCode: 'USD',
  excluded: false,
  security: { symbol: securityId, name: securityId } as HoldingModel['security'],
  ...overrides,
});

const setup = () => {
  const holdings = [
    makeHolding('IDR', {
      quantity: '100',
      costBasis: '1500000.0000000000',
      currencyCode: 'IDR',
      displayCurrencyCode: 'USD',
      displayCostBasis: '90.1234567890',
    }),
    makeHolding('TINY', { quantity: '0.0000000001', costBasis: '0.0000000001', latestPrice: '0.0000000001' }),
    makeHolding('CLOSED', { quantity: '0', costBasis: '0', realizedGainValue: '10' }),
    makeHolding('NEW', { quantity: '0', costBasis: '0' }),
  ];
  const props = reactive({ holdings, isFiltering: false, justAddedIds: new Set(['NEW']) });
  const state = useHoldingTableRows({ props });
  const ids = () =>
    state.displayRows.value.map((row) => (row.kind === 'holding' ? row.holding.securityId : `closed:${row.count}`));
  return { props, state, ids };
};

describe('holdings table row ownership', () => {
  it('pins just-added holdings, preserves tiny nonzero positions and keeps closed rows collapsed initially', () => {
    const { state, ids } = setup();
    expect(state.sortKey.value).toBe('totalCost');
    expect(state.sortDir.value).toBe('desc');
    expect(ids()).toEqual(['NEW', 'IDR', 'TINY', 'closed:1']);
    state.closedExpanded.value = true;
    expect(ids()).toEqual(['NEW', 'IDR', 'TINY', 'closed:1', 'CLOSED']);
  });

  it('toggles the current sort direction and starts a new sort ascending', () => {
    const { state, ids } = setup();
    state.toggleSort('totalCost');
    expect(state.sortDir.value).toBe('asc');
    expect(ids()).toEqual(['NEW', 'TINY', 'IDR', 'closed:1']);
    state.toggleSort('quantity');
    expect(state.sortKey.value).toBe('quantity');
    expect(state.sortDir.value).toBe('asc');
    expect(ids()).toEqual(['NEW', 'TINY', 'IDR', 'closed:1']);
    state.toggleSort('quantity');
    expect(ids()).toEqual(['NEW', 'IDR', 'TINY', 'closed:1']);
  });

  it('uses one sorted list during search and restores the previous closed expansion state afterward', () => {
    const { props, state, ids } = setup();
    state.closedExpanded.value = true;
    state.toggleSort('symbol');
    props.isFiltering = true;
    expect(ids()).toEqual(['CLOSED', 'IDR', 'NEW', 'TINY']);
    props.isFiltering = false;
    expect(ids()).toEqual(['NEW', 'IDR', 'TINY', 'closed:1', 'CLOSED']);
    expect(state.closedExpanded.value).toBe(true);
  });

  it('reacts to changed pin membership and holding data without mutating amounts or currency strings', () => {
    const { props, state, ids } = setup();
    const before = JSON.stringify(props.holdings);
    state.toggleSort('symbol');
    expect(JSON.stringify(props.holdings)).toBe(before);
    const tiny = state.displayRows.value.find((row) => row.kind === 'holding' && row.holding.securityId === 'TINY');
    expect(tiny).toMatchObject({ holding: { quantity: '0.0000000001', latestPrice: '0.0000000001' } });
    const idr = state.displayRows.value.find((row) => row.kind === 'holding' && row.holding.securityId === 'IDR');
    expect(idr).toMatchObject({
      holding: {
        currencyCode: 'IDR',
        costBasis: '1500000.0000000000',
        displayCurrencyCode: 'USD',
        displayCostBasis: '90.1234567890',
      },
    });
    props.justAddedIds = new Set(['CLOSED']);
    expect(ids()).toEqual(['CLOSED', 'IDR', 'NEW', 'TINY']);
    props.holdings = [makeHolding('ONLY', { currencyCode: 'IDR' })];
    expect(ids()).toEqual(['ONLY']);
  });
});
