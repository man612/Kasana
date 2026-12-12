import PrecisionNumber from '@/components/common/precision-number.vue';
import { ASSET_CLASS, type HoldingModel } from '@bt/shared/types/investments';
import { mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { createI18n } from 'vue-i18n';

import HoldingsTable from './holdings-table.vue';

const mutateDelete = vi.hoisted(() => vi.fn());
vi.mock('@/composable/data-queries/holdings', async () => {
  const { ref } = await import('vue');
  return { useDeleteHolding: () => ({ isPending: ref(false), mutateAsync: mutateDelete }) };
});
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({ addSuccessNotification: vi.fn(), addErrorNotification: vi.fn() }),
}));
vi.mock('@/stores/currencies', async () => {
  const { reactive, ref } = await import('vue');
  return {
    useCurrenciesStore: () =>
      reactive({
        currencies: ref([
          { currencyCode: 'USD', currency: { code: 'USD' } },
          { currencyCode: 'IDR', currency: { code: 'IDR' } },
        ]),
      }),
  };
});
vi.mock('@/composable/formatters', () => ({
  useFormatCurrency: () => ({
    formatAmountByCurrencyCode: (value: number, currency: string) => `${currency} ${value}`,
  }),
}));
vi.mock('@/composable/use-date-locale', async () => {
  const { format } = await import('date-fns');
  return { useDateLocale: () => ({ format }) };
});

const makeHolding = (securityId: string, overrides: Partial<HoldingModel> = {}): HoldingModel => ({
  portfolioId: 'synthetic-portfolio',
  securityId,
  currencyCode: 'USD',
  quantity: '1',
  costBasis: '50',
  refCostBasis: '50',
  excluded: false,
  security: {
    name: `Synthetic ${securityId}`,
    symbol: securityId,
    assetClass: ASSET_CLASS.stocks,
  } as HoldingModel['security'],
  ...overrides,
});

const priceDate = new Date(2026, 4, 20, 12);
const holdings = [
  makeHolding('IDR', {
    quantity: '2.1234567890',
    costBasis: '1500000.00',
    currencyCode: 'IDR',
    priceDate,
    latestPrice: '800000.25',
    marketValue: '1600000.50',
    unrealizedGainValue: '100000.50',
    unrealizedGainPercent: '6.6667',
    realizedGainValue: '-1000.75',
    realizedGainPercent: '-0.125',
    displayCurrencyCode: 'USD',
    displayCostBasis: '90.1234567890',
    displayMarketValue: '100.1234567890',
    displayUnrealizedGainValue: '6.1234567890',
    displayRealizedGainValue: '-0.1234567890',
  }),
  makeHolding('TINY', {
    quantity: '0.0000000001',
    costBasis: '0.0000000001',
    security: { name: 'Synthetic tiny', symbol: 'TINY', assetClass: ASSET_CLASS.crypto } as HoldingModel['security'],
  }),
  makeHolding('NEW', { quantity: '0', costBasis: '0' }),
  makeHolding('CLOSED', { quantity: '0', costBasis: '0', realizedGainValue: '10' }),
];

const mountTable = () =>
  mount(HoldingsTable, {
    attachTo: document.body,
    props: {
      holdings,
      portfolioId: 'synthetic-portfolio',
      justAddedIds: new Set(['NEW']),
    },
    global: {
      plugins: [
        createI18n({
          legacy: false,
          locale: 'en-US',
          messages: {
            'en-US': { portfolioDetail: { holdingsTable: { deleteHolding: { description: 'Delete {symbol}?' } } } },
          },
          missingWarn: false,
          fallbackWarn: false,
        }),
      ],
      stubs: {
        ScrollArea: { template: '<div><slot /></div>' },
        DesktopOnlyTooltip: { props: ['content', 'contentClassName'], template: '<slot />' },
        ResponsiveTooltip: { props: ['content'], template: '<span :data-precision="content"><slot /></span>' },
        SecurityLogo: true,
        ResponsiveDialog: { props: ['open'], template: '<div v-if="open"><slot/><slot name="footer"/></div>' },
        ResponsiveAlertDialog: {
          props: ['open'],
          template: '<div v-if="open" data-confirm><slot name="description"/></div>',
        },
        HoldingTransactionsSection: {
          props: ['portfolioId', 'securityId'],
          emits: ['add-transaction'],
          template:
            '<button :data-transaction-panel="securityId" :data-portfolio="portfolioId" @click="$emit(\'add-transaction\')">Synthetic add</button>',
        },
        InvestmentTransactionForm: {
          props: ['portfolioId', 'securityId', 'securities', 'formId'],
          template: '<div :data-selected-security="securityId" :data-portfolio="portfolioId"/>',
        },
      },
    },
  });

beforeEach(() => mutateDelete.mockReset());
afterEach(() => document.body.replaceChildren());

describe('holdings table rendering boundaries', () => {
  it('keeps pinned, active, closed and filtered ordering; keyed native triggers and panel IDs remain authoritative', async () => {
    const view = mountTable();
    const ids = () =>
      view
        .findAll('tbody tr > td:first-child > div > button[aria-expanded]')
        .map((button) => button.attributes('aria-label'));
    try {
      expect(ids()).toEqual(['NEW', 'IDR', 'TINY']);
      expect(view.findAll('[data-transaction-panel]')).toHaveLength(0);
      const opener = view.get<HTMLButtonElement>('button[aria-label="IDR"]');
      expect(opener.element).toBeInstanceOf(HTMLButtonElement);
      opener.element.focus();
      expect(document.activeElement).toBe(opener.element);
      await opener.trigger('click');
      expect(opener.attributes('aria-expanded')).toBe('true');
      expect(document.activeElement).toBe(opener.element);
      const panelId = opener.attributes('aria-controls');
      expect(document.getElementById(panelId!)?.querySelector('[data-transaction-panel="IDR"]')).not.toBeNull();
      expect(view.findAll('[data-transaction-panel]')).toHaveLength(1);
      const originalPanelChild = view.get('[data-transaction-panel="IDR"]').element;
      const transitionRow = document.getElementById(panelId!)?.closest('tr');
      expect(transitionRow?.previousElementSibling).toBe(opener.element.closest('tr'));

      await opener.trigger('click');
      expect(opener.attributes('aria-expanded')).toBe('false');
      expect(opener.attributes('aria-controls')).toBeUndefined();
      expect(document.getElementById(panelId!)).toBeNull();
      expect(transitionRow?.isConnected).toBe(true);
      expect(transitionRow?.querySelector('[data-transaction-panel]')).toBeNull();
      expect(document.activeElement).toBe(opener.element);

      await opener.trigger('click');
      expect(opener.attributes('aria-controls')).toBe(panelId);
      expect(document.getElementById(panelId!)?.closest('tr')).toBe(transitionRow);
      expect(view.get('[data-transaction-panel="IDR"]').element).not.toBe(originalPanelChild);
      expect(view.findAll('[data-transaction-panel]')).toHaveLength(1);

      const closedRow = view.findAll('tbody tr').find((row) => row.text().includes('holdingsTable.closedPositions'))!;
      await closedRow.get('button').trigger('click');
      expect(ids()).toEqual(['NEW', 'IDR', 'TINY', 'CLOSED']);

      const symbolSort = view
        .findAll('thead button')
        .find((button) => button.text().includes('holdingsTable.headers.symbol'))!;
      await symbolSort.trigger('click');
      await view.setProps({ isFiltering: true });
      expect(ids()).toEqual(['CLOSED', 'IDR', 'NEW', 'TINY']);
      expect(view.get('button[aria-label="IDR"]').element).toBe(opener.element);
      expect(view.get('button[aria-label="IDR"]').attributes('aria-controls')).toBe(panelId);
      expect(view.findAll('[data-transaction-panel]')).toHaveLength(1);

      await view.get('button[aria-label="TINY"]').trigger('click');
      expect(opener.attributes('aria-expanded')).toBe('false');
      expect(opener.attributes('aria-controls')).toBeUndefined();
      expect(view.findAll('[data-transaction-panel]').map((node) => node.attributes('data-transaction-panel'))).toEqual(
        ['TINY'],
      );
      expect(mutateDelete).not.toHaveBeenCalled();
    } finally {
      view.unmount();
    }
  });

  it('keeps native price and average cost, display-currency totals and exact compact precision, and routes dialog intent without writing', async () => {
    const view = mountTable();
    const sourceBefore = JSON.stringify(holdings);
    try {
      const row = view.get('button[aria-label="IDR"]').element.closest('tr')!;
      const cells = Array.from(row.children, (cell) => cell.textContent);
      expect(cells).toHaveLength(10);
      expect(cells[3]).toContain('IDR 800000.25');
      expect(cells[4]).toContain(`IDR ${1500000 / 2.123456789}`);
      expect(cells[5]).toContain('USD 90.123456789');
      expect(cells[6]).toContain('USD 100.123456789');
      expect(cells[7]).toContain('USD 6.123456789');
      expect(cells[7]).toContain('6.67%');
      expect(cells[8]).toContain('USD -0.123456789');
      expect(cells[8]).toContain('-0.13%');

      await view.get('button[aria-label="TINY"]').trigger('click');
      const tiny = view.findAllComponents(PrecisionNumber).filter((value) => value.props('value') === '0.0000000001');
      expect(tiny).toHaveLength(2);
      expect(tiny.every((value) => value.props('maxDecimals') === 4)).toBe(true);
      expect(view.findAll('[data-precision="0.0000000001"]')).toHaveLength(2);

      await view.get('[data-transaction-panel="TINY"]').trigger('click');
      expect(view.get('[data-selected-security="TINY"]').attributes('data-portfolio')).toBe('synthetic-portfolio');
      expect(mutateDelete).not.toHaveBeenCalled();

      const deleteButton = row.querySelector<HTMLButtonElement>(
        'button[aria-label="portfolioDetail.holdingsTable.deleteHolding.ariaLabel"]',
      )!;
      deleteButton.click();
      await view.vm.$nextTick();
      expect(view.get('[data-confirm]').get('strong').text()).toBe('IDR');
      expect(mutateDelete).not.toHaveBeenCalled();
      expect(JSON.stringify(holdings)).toBe(sourceBefore);
    } finally {
      view.unmount();
    }
  });

  it('keeps the wide and compact readouts in sync as a mounted position gains and loses a quote', async () => {
    const view = mountTable();
    const original = holdings[0]!;
    const opener = view.get<HTMLButtonElement>('button[aria-label="IDR"]');
    const row = opener.element.closest('tr')!;
    try {
      opener.element.focus();
      await opener.trigger('click');
      const panelId = opener.attributes('aria-controls')!;
      const compactValues = () =>
        Array.from(document.getElementById(panelId)!.querySelectorAll('dl dd'), (value) => value.textContent!.trim());
      const cells = () => Array.from(row.children, (cell) => cell.textContent!.trim());

      expect(compactValues()).toEqual([cells()[2], 'IDR 800000.25', 'USD 90.123456789', 'USD 6.123456789']);
      expect(cells()[3]).toContain(compactValues()[1]);
      expect(cells()[5]).toBe(compactValues()[2]);
      expect(cells()[7]).toContain(compactValues()[3]);

      const withUpdatedQuote: HoldingModel = {
        ...original,
        quantity: '3.1234567890',
        latestPrice: '0',
        costBasis: '1501000.00',
        unrealizedGainValue: '-23.25',
        unrealizedGainPercent: '-1.125',
        displayCostBasis: undefined,
        displayUnrealizedGainValue: '0',
      };
      await view.setProps({ holdings: [withUpdatedQuote, ...holdings.slice(1)] });
      expect(compactValues()).toEqual([cells()[2], 'IDR 0', 'IDR 1501000', 'USD 0']);
      expect(cells()[7]).toContain('-1.13%');

      await view.setProps({ holdings: [{ ...withUpdatedQuote, priceDate: undefined }, ...holdings.slice(1)] });
      expect(compactValues()).toEqual([cells()[2], '—', 'IDR 1501000', '—']);
      expect(cells()[3]).toContain('holdingsTable.noMarketPrice');
      expect(cells()[7]).toBe('—');
      expect(view.get('button[aria-label="IDR"]').element).toBe(opener.element);
      expect(document.activeElement).toBe(opener.element);
      expect(opener.attributes('aria-controls')).toBe(panelId);
      expect(mutateDelete).not.toHaveBeenCalled();
    } finally {
      view.unmount();
    }
  });
});
