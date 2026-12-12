import commonMessages from '@/i18n/locales/chunks/en/common.json';
import formsMessages from '@/i18n/locales/chunks/en/forms.json';
import portfolioMessages from '@/i18n/locales/chunks/en/pages/portfolio-detail.json';
import { PORTFOLIO_TYPE, type PortfolioModel } from '@bt/shared/types';
import type { PortfolioTransferModel } from '@bt/shared/types/investments';
import { type DOMWrapper, flushPromises, mount } from '@vue/test-utils';
import { computed, nextTick, ref, unref, type MaybeRef } from 'vue';
import { createI18n } from 'vue-i18n';

import PortfolioCashTransactionsList from './portfolio-cash-transactions-list.vue';

const state = {
  mobile: ref(false),
  items: ref<PortfolioTransferModel[]>([]),
  isFetched: ref(false),
  hasNextPage: ref(false),
  isFetchingNextPage: ref(false),
  isPending: ref(false),
  fetchNextPage: vi.fn(),
  mutateAsync: vi.fn(),
  scopes: [] as string[],
};
vi.mock('@/composable/window-breakpoints', () => ({
  CUSTOM_BREAKPOINTS: { uiMobile: 767 },
  useWindowBreakpoints: () => computed(() => state.mobile.value),
}));
vi.mock('@/composable/data-queries/portfolio-transfers', () => ({
  usePortfolioTransfers: (scope: MaybeRef<string>) => {
    state.scopes.push(unref(scope));
    return state;
  },
  useDeletePortfolioTransfer: () => state,
}));
vi.mock('@/composable/formatters', () => ({
  useFormatCurrency: () => ({
    formatAmountByCurrencyCode: (amount: number, code: string) => `${code} ${amount.toFixed(2)}`,
  }),
}));

const at = new Date('2026-06-17T00:30:00.000Z');
const portfolio: PortfolioModel = {
  id: 'synthetic-portfolio',
  name: 'Synthetic only',
  userId: 1,
  portfolioType: PORTFOLIO_TYPE.investment,
  description: null,
  displayCurrencyCode: 'IDR',
  isEnabled: true,
  logoDomain: null,
  logoInitials: null,
  logoColor: null,
  logoIcon: null,
  logoImageId: null,
  createdAt: at,
  updatedAt: at,
  deletedAt: null,
};

const transfer = (id: string, patch: Partial<PortfolioTransferModel>): PortfolioTransferModel => ({
  id,
  userId: 1,
  fromAccountId: null,
  toPortfolioId: null,
  fromPortfolioId: null,
  toAccountId: null,
  amount: '120.47',
  refAmount: '120.47',
  currencyCode: 'IDR',
  toCurrencyCode: null,
  toAmount: null,
  refToAmount: null,
  transactionId: null,
  metaData: null,
  affectsCash: true,
  isAdjustment: false,
  date: at.toISOString(),
  description: id,
  createdAt: at,
  updatedAt: at,
  ...patch,
});

const examples = [
  transfer('Exchange identity', {
    fromPortfolioId: portfolio.id,
    toPortfolioId: portfolio.id,
    amount: '18.50',
    currencyCode: 'USD',
    toCurrencyCode: 'EUR',
    toAmount: '16.75',
  }),
  transfer('Adjustment identity', { toPortfolioId: portfolio.id, isAdjustment: true }),
  transfer('Withdrawal identity', { fromPortfolioId: portfolio.id }),
  transfer('Linked incoming identity', {
    fromAccountId: 'synthetic-account',
    toPortfolioId: portfolio.id,
    transactionId: 'synthetic-linked-transaction',
    affectsCash: false,
  }),
  transfer('Portfolio outgoing identity', {
    fromPortfolioId: portfolio.id,
    toPortfolioId: 'other-synthetic-portfolio',
  }),
];

beforeEach(() => {
  state.mobile.value = false;
  state.items.value = [];
  state.isFetched.value = false;
  state.isPending.value = false;
  state.isFetchingNextPage.value = false;
  state.hasNextPage.value = false;
  state.scopes.length = 0;
  state.fetchNextPage.mockReset();
  state.mutateAsync.mockReset().mockResolvedValue(undefined);
});

function render() {
  const i18n = createI18n({
    legacy: false,
    locale: 'en-US',
    messages: { 'en-US': { ...portfolioMessages, ...formsMessages, ...commonMessages } },
    missingWarn: false,
    fallbackWarn: false,
  });
  const wrapper = mount(PortfolioCashTransactionsList, {
    attachTo: document.body,
    props: { portfolio, portfolioId: portfolio.id },
    global: {
      plugins: [i18n],
      stubs: {
        EditCashTransactionDialog: {
          props: ['open', 'portfolioId', 'transfer'],
          emits: ['update:open'],
          template:
            '<div v-if="open" data-synthetic-edit><span>{{ portfolioId }} / {{ transfer.id }}</span><button @click="$emit(\'update:open\', false)">Close edit</button></div>',
        },
      },
    },
  });
  return {
    wrapper,
    rows: (): DOMWrapper<HTMLDivElement>[] => wrapper.findAll<HTMLDivElement>('.divide-y > div'),
    dispose() {
      wrapper.unmount();
    },
  };
}

const alert = () => document.querySelector<HTMLElement>('[role="alertdialog"][data-state="open"]');
const clickNative = (root: HTMLElement, label: string) => {
  const button = [...root.querySelectorAll('button')].find((node) => node.textContent?.trim() === label);
  if (!button) throw new Error(`Expected native button: ${label}`);
  button.click();
};

describe('portfolio cash transaction row contract', () => {
  it('preserves loading, order, direction/FX/badges and linked delete protocol with the original row action identity', async () => {
    const f = render();
    try {
      expect(f.wrapper.findAll('.animate-pulse')).toHaveLength(9);
      state.isFetched.value = true;
      await nextTick();
      expect(f.wrapper.text()).toContain('No cash transactions yet');
      state.items.value = examples;
      await nextTick();
      const rows = f.rows();
      expect(rows).toHaveLength(5);
      expect(rows.map((row, index) => row.text().includes(examples[index]!.id))).toEqual(Array(5).fill(true));
      expect(rows[0]?.text()).toContain('Currency exchange');
      expect(rows[0]?.text()).toContain('-USD 18.50');
      expect(rows[0]?.text()).toContain('+EUR 16.75');
      expect(rows[1]?.text()).toContain('Deposit');
      expect(rows[1]?.text()).toContain('Adjustment');
      expect(rows[1]?.text()).toContain('+IDR 120.47');
      expect(rows[2]?.text()).toContain('Withdrawal');
      expect(rows[2]?.text()).toContain('-IDR 120.47');
      expect(rows[3]?.text()).toContain('Transfer in');
      expect(rows[3]?.text()).toContain('No cash impact');
      expect(rows[4]?.text()).toContain('Transfer out');
      const date = new Intl.DateTimeFormat('en-US', { month: 'short', day: 'numeric', year: 'numeric' }).format(at);
      expect(rows[0]?.text()).toContain(date);

      const edit = rows[0]!.get<HTMLButtonElement>('button[aria-label="Edit"]');
      edit.element.focus();
      state.isPending.value = true;
      await nextTick();
      expect(document.activeElement).toBe(edit.element);
      expect(rows.map((row) => row.get<HTMLButtonElement>('button[aria-label="Delete"]').element.disabled)).toEqual(
        Array(5).fill(true),
      );
      await edit.trigger('click');
      expect(f.wrapper.get('[data-synthetic-edit]').text()).toContain(`${portfolio.id} / ${examples[0]!.id}`);
      await f.wrapper.get('[data-synthetic-edit] button').trigger('click');
      expect(f.wrapper.find('[data-synthetic-edit]').exists()).toBe(false);

      state.isPending.value = false;
      await nextTick();
      const openJob = async () => {
        await rows[3]!.get('button[aria-label="Delete"]').trigger('click');
        await vi.waitFor(() => expect(alert()).not.toBeNull());
      };
      await openJob();
      expect(alert()?.textContent).toContain('This transfer has a linked account transaction.');
      const choice = () =>
        alert()?.querySelector<HTMLElement>('[role="radio"][value="delete"], [role="radio"][id="delete"]');
      expect(alert()?.querySelector('#keep')?.getAttribute('aria-checked')).toBe('true');
      choice()?.click();
      await nextTick();
      expect(choice()?.getAttribute('aria-checked')).toBe('true');
      clickNative(alert()!, 'Cancel');
      await vi.waitFor(() => expect(alert()).toBeNull());
      expect(state.mutateAsync).not.toHaveBeenCalled();

      await openJob();
      expect(alert()?.querySelector('#keep')?.getAttribute('aria-checked')).toBe('true');
      choice()?.click();
      await nextTick();
      clickNative(alert()!, 'Delete');
      await flushPromises();
      expect(state.mutateAsync).toHaveBeenCalledExactlyOnceWith({
        portfolioId: portfolio.id,
        transferId: examples[3]!.id,
        deleteLinkedTransaction: true,
      });
      expect(state.scopes).toEqual([portfolio.id]);
    } finally {
      f.dispose();
    }
  });

  it('uses the native mobile menu and routes Edit to the same original transfer without querying or deleting again', async () => {
    state.mobile.value = true;
    state.isFetched.value = true;
    state.items.value = examples;
    const f = render();
    try {
      const row = f.rows()[4]!;
      expect(row.find('button[aria-label="Edit"]').exists()).toBe(false);
      const menuButton = row.get<HTMLButtonElement>('button[aria-label="Transaction actions"]');
      await menuButton.trigger('keydown', { key: 'ArrowDown' });
      const menu = () => document.querySelector<HTMLElement>('[role="menu"][data-state="open"]');
      await vi.waitFor(() => expect(menu()).not.toBeNull());
      const leaf = [...menu()!.querySelectorAll<HTMLElement>('[role="menuitem"]')].find(
        (item) => item.textContent?.trim() === 'Edit',
      );
      expect(leaf).toBeDefined();
      leaf!.click();
      await vi.waitFor(() => expect(f.wrapper.find('[data-synthetic-edit]').exists()).toBe(true));
      expect(f.wrapper.get('[data-synthetic-edit]').text()).toContain(`${portfolio.id} / ${examples[4]!.id}`);
      expect(state.mutateAsync).not.toHaveBeenCalled();
      expect(state.scopes).toEqual([portfolio.id]);
    } finally {
      f.dispose();
    }
  });
});
