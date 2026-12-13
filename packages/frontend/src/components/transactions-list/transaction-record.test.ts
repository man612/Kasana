// @vitest-environment jsdom
import { getTransactionPortfolioLink } from '@/api/portfolios';
import { loadTransactionsByTransferId } from '@/api/transactions';
import { getTransactionVentureLink } from '@/api/venture/events';
import { formatUIAmount } from '@/js/helpers';
import { useAccountsStore } from '@/stores/accounts';
import { useCategoriesStore } from '@/stores/categories/categories';
import { useUserStore } from '@/stores/user';
import { TRANSACTION_TRANSFER_NATURE, type RecordId, type TransactionModel } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import {
  ACCOUNTS,
  USER,
  USER_CATEGORIES,
  buildSystemExpenseTransaction,
  buildSystemTransferExpenseTransaction,
  buildSystemTransferOppositeTransaction,
} from '@tests/mocks';
import { mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { afterEach, expect, it, vi } from 'vitest';
import { nextTick } from 'vue';
import { createI18n } from 'vue-i18n';

import TransactionRecord from './transaction-record.vue';

vi.mock('@/api/transactions', () => ({
  loadTransactionsByTransferId: vi.fn(),
}));
vi.mock('@/api/portfolios', () => ({
  getTransactionPortfolioLink: vi.fn(),
}));
vi.mock('@/api/venture/events', () => ({
  getTransactionVentureLink: vi.fn(),
}));
vi.mock('@/stores/accounts', async () => {
  const { defineStore } = await import('pinia');
  const { ref } = await import('vue');
  return { useAccountsStore: defineStore('row-test-accounts', () => ({ accountsRecord: ref({}) })) };
});
vi.mock('@/stores/categories/categories', async () => {
  const { defineStore } = await import('pinia');
  const { ref } = await import('vue');
  return { useCategoriesStore: defineStore('row-test-categories', () => ({ categoriesMap: ref({}) })) };
});
vi.mock('@/stores/user', async () => {
  const { defineStore } = await import('pinia');
  const { ref } = await import('vue');
  return { useUserStore: defineStore('row-test-user', () => ({ user: ref(null) })) };
});

const source = ACCOUNTS[0]!;
const destination = ACCOUNTS[1]!;
const category = USER_CATEGORIES[0]!;
const rowDate = new Date('2026-11-12T09:30:00Z');
const syntheticId = (value: string) => `synthetic-${value}` as RecordId;

const i18n = () =>
  createI18n({
    legacy: false,
    locale: 'en',
    missingWarn: false,
    fallbackWarn: false,
    messages: {
      en: {
        common: {
          outOfWallet: 'External wallet',
          ui: { deletedBadge: 'Deleted', other: 'Other' },
          transactions: {
            record: {
              addedByTooltip: 'Added by {handle}',
              addedByRule: 'Added by rule',
              hiddenAccount: 'Hidden account',
              externalLinkTooltip: 'Open external link',
              locationTooltip: 'Open map',
              matchedByAi: 'Matched by AI',
              selectRow: 'Select transaction',
            },
          },
        },
        dialogs: { manageTransaction: { vehicleLinked: { title: 'Vehicle balance adjustment' } } },
      },
    },
  });

const mounts: (() => void)[] = [];
afterEach(() => {
  mounts.splice(0).forEach((dispose) => dispose());
  vi.unstubAllGlobals();
  vi.resetAllMocks();
});
function setup(
  props: InstanceType<typeof TransactionRecord>['$props'],
  { isTouch = false, hideSource = false }: { isTouch?: boolean; hideSource?: boolean } = {},
) {
  vi.stubGlobal(
    'matchMedia',
    vi.fn((media: string) =>
      Object.assign(new EventTarget(), { matches: media === '(pointer: coarse)' && isTouch, media }),
    ),
  );
  const pinia = createPinia();
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } });
  const accountsStore = useAccountsStore(pinia);
  const userStore = useUserStore(pinia);
  const setVisibleAccounts = (includeSource: boolean) => {
    Object.assign(accountsStore, {
      accountsRecord: { ...(includeSource ? { [source.id]: source } : {}), [destination.id]: destination },
    });
  };
  setVisibleAccounts(!hideSource);
  Object.assign(useCategoriesStore(pinia), { categoriesMap: { [category.id]: category } });
  Object.assign(userStore, { user: USER });

  const view = mount(TransactionRecord, {
    attachTo: document.body,
    props,
    global: {
      plugins: [pinia, [VueQueryPlugin, { queryClient }], i18n()],
      stubs: {
        ResponsiveTooltip: { template: '<span><slot/></span>' },
        AccountLogo: { props: ['account'], template: '<span :data-account-logo="account.name" />' },
        CategoryCircle: true,
        PlannedIndicator: true,
        PaymentIndicator: true,
        AttachmentIndicator: true,
        RefundIndicator: true,
        SplitIndicator: true,
        TagsIndicator: true,
      },
    },
  });
  mounts.push(() => {
    view.unmount();
    queryClient.clear();
  });
  return { view, setVisibleAccounts };
}

it('keeps the native row selectable and the touch-only indicators, checkbox and external actions separate', async () => {
  const tx = buildSystemExpenseTransaction({
    id: syntheticId('row'),
    amount: 12.25,
    currencyCode: 'USD',
    time: rowDate,
    categoryId: category.id,
    accountId: source.id,
    note: 'Synthetic memo',
    externalUrl: 'https://example.invalid/receipt',
    location: { latitude: 0, longitude: 12 },
    addedBy: { id: USER.id + 1, username: 'shared-viewer', avatar: null },
  });
  const { view } = setup(
    { tx, showTime: true, showAccount: true, aiMatchReason: 'Synthetic match', showCheckbox: true, index: 3 },
    { isTouch: true },
  );
  const row = view.get('[data-transaction-row]');
  expect(row.attributes('tabindex')).toBe('0');
  expect(row.attributes('aria-haspopup')).toBe('dialog');
  expect(row.text()).toContain(category.name);
  expect(row.text()).toContain('Synthetic memo');
  expect(row.get('.text-amount').classes()).toContain('text-app-expense-color');
  expect(row.get('.text-amount').attributes('title')).toBe(row.get('.text-amount').text());
  expect(row.get('time').attributes('datetime')).toBe(rowDate.toISOString());
  expect(row.find('[aria-label="Added by @shared-viewer"]').exists()).toBe(true);

  const external = row.get<HTMLAnchorElement>('a[aria-label="Open external link"]');
  const map = row.get<HTMLAnchorElement>('a[aria-label="Open map"]');
  expect(external.attributes('href')).toBe('https://example.invalid/receipt');
  expect(external.attributes('rel')).toBe('noopener noreferrer');
  expect(map.attributes('href')).toContain('mlat=0&mlon=12');
  for (const link of [external, map]) {
    link.element.addEventListener('click', (event) => event.preventDefault(), { once: true });
    await link.trigger('click');
  }
  await row.get('[data-testid="transaction-account-badge"]').trigger('click');
  await row.get('[aria-label="Matched by AI"]').trigger('click');
  await row.get('[role="checkbox"]').trigger('click');
  expect(view.emitted('record-click')).toBeUndefined();
  expect(view.emitted('selection-change')).toEqual([[{ value: true, id: tx.id, index: 3 }]]);
  await row.trigger('keydown', { key: 'Enter' });
  await row.trigger('keydown', { key: ' ' });
  expect(view.emitted('record-click')).toEqual([[[tx, undefined]], [[tx, undefined]]]);

  await view.setProps({
    tx: { ...tx, addedBy: { id: USER.id, username: 'self', avatar: null }, externalUrl: 'javascript:void(0)' },
    asButton: false,
    isSelectable: false,
    unselectableHint: 'Sharing policy',
  });
  expect(row.find('[aria-label="Added by @self"]').exists()).toBe(false);
  expect(row.find('a[aria-label="Open external link"]').exists()).toBe(false);
  expect(row.find('[role="checkbox"]').exists()).toBe(false);
  expect(row.attributes('tabindex')).toBeUndefined();
  await row.trigger('click');
  expect(view.emitted('record-click')).toHaveLength(2);
});

it('keeps one row identity across live query changes; rejects a late opposite leg and preserves unknown-account labels', async () => {
  const oldTx = buildSystemTransferExpenseTransaction({
    id: syntheticId('same-row'),
    transferId: syntheticId('old-transfer'),
    accountId: destination.id,
    amount: 25,
  });
  const late = Promise.withResolvers<TransactionModel[]>();
  vi.mocked(loadTransactionsByTransferId).mockImplementation((id) =>
    id === oldTx.transferId ? late.promise : Promise.resolve([latestTx, rightOpposite]),
  );
  const latestTx = buildSystemTransferOppositeTransaction({
    id: oldTx.id,
    transferId: syntheticId('new-transfer'),
    accountId: destination.id,
    amount: 7.5,
    currencyCode: 'USD',
  });
  const rightOpposite = buildSystemTransferExpenseTransaction({
    id: syntheticId('real-source-leg'),
    transferId: latestTx.transferId,
    accountId: source.id,
    amount: 6,
    currencyCode: 'EUR',
  });
  const { view, setVisibleAccounts } = setup({ tx: oldTx }, { hideSource: true });
  const row = view.get('[data-transaction-row]');
  const rootElement = row.element;
  await vi.waitFor(() => expect(loadTransactionsByTransferId).toHaveBeenCalledWith(oldTx.transferId));
  expect(row.find('.animate-pulse').exists()).toBe(true);

  await view.setProps({ tx: latestTx });
  await vi.waitFor(() => expect(row.text()).toContain('Hidden account'));
  expect(row.element).toBe(rootElement);
  expect(row.text()).toContain(destination.name);
  expect(row.find('.animate-pulse').exists()).toBe(false);
  expect(row.get('.text-amount').classes()).not.toContain('text-app-income-color');
  expect(row.get('span[title]').text()).toBe(formatUIAmount(-6, { currency: 'EUR' }));
  expect(row.get('.text-amount').text()).toBe(formatUIAmount(7.5, { currency: 'USD' }));

  late.resolve([oldTx, { ...rightOpposite, id: syntheticId('stale') }]);
  await late.promise;
  await nextTick();
  await row.trigger('click');
  expect(view.emitted('record-click')).toEqual([[[latestTx, rightOpposite]]]);
  setVisibleAccounts(true);
  await nextTick();
  expect(row.text()).toContain(source.name);
  expect(row.text()).not.toContain('Hidden account');

  await view.setProps({ oppositeTx: null });
  expect(row.find('span[title]').exists()).toBe(false);
  await row.trigger('click');
  expect(view.emitted('record-click')).toEqual([[[latestTx, rightOpposite]], [[latestTx, undefined]]]);
  expect(loadTransactionsByTransferId).toHaveBeenCalledTimes(2);
});

it('keeps a supplied opposite leg authoritative and compact rows free of external actions', async () => {
  const tx = buildSystemTransferExpenseTransaction({
    accountId: source.id,
    id: syntheticId('provided-row'),
    amount: 9,
    externalUrl: 'https://example.invalid/compact',
  });
  const opposite = buildSystemTransferOppositeTransaction({
    accountId: destination.id,
    id: syntheticId('provided-opposite'),
    amount: 9,
    transferId: tx.transferId,
  });
  const { view } = setup({ tx, oppositeTx: opposite, compact: true, hideDate: true });
  const row = view.get('[data-transaction-row]');
  expect(row.text()).toContain(source.name);
  expect(row.text()).toContain(destination.name);
  expect(row.find('time').exists()).toBe(false);
  expect(row.find('a').exists()).toBe(false);
  await row.trigger('click');
  expect(view.emitted('record-click')).toEqual([[[tx, opposite]]]);
  expect(loadTransactionsByTransferId).not.toHaveBeenCalled();
  expect(getTransactionPortfolioLink).not.toHaveBeenCalled();
  expect(getTransactionVentureLink).not.toHaveBeenCalled();
});

it('projects mutually exclusive linked entities from the current row, not its late retired projection', async () => {
  const portfolioTx = buildSystemExpenseTransaction({
    id: syntheticId('portfolio-row'),
    accountId: source.id,
    transferNature: TRANSACTION_TRANSFER_NATURE.transfer_to_portfolio,
  });
  const ventureTx = buildSystemTransferOppositeTransaction({
    id: syntheticId('venture-row'),
    accountId: source.id,
    transferNature: TRANSACTION_TRANSFER_NATURE.transfer_to_venture,
  });
  const logo = { logoDomain: null, logoInitials: null, logoColor: null, logoIcon: null, logoImageId: null };
  const late = Promise.withResolvers<Awaited<ReturnType<typeof getTransactionPortfolioLink>>>();
  vi.mocked(getTransactionPortfolioLink).mockReturnValue(late.promise);
  vi.mocked(getTransactionVentureLink).mockResolvedValue({
    dealId: 'synthetic-venture',
    dealName: 'Synthetic retired deal',
    isDealDeleted: true,
    ...logo,
  });

  const { view } = setup({ tx: portfolioTx });
  const row = view.get('[data-transaction-row]');
  await vi.waitFor(() => expect(getTransactionPortfolioLink).toHaveBeenCalledWith({ transactionId: portfolioTx.id }));
  expect(row.find('.animate-pulse').exists()).toBe(true);
  expect(getTransactionVentureLink).not.toHaveBeenCalled();
  await view.setProps({ tx: ventureTx });
  await vi.waitFor(() => expect(row.text()).toContain('Synthetic retired deal'));
  expect(getTransactionVentureLink).toHaveBeenCalledExactlyOnceWith({ transactionId: ventureTx.id });
  expect(row.text()).toContain('Deleted');
  expect(row.get('.lucide-arrow-right').classes()).toContain('rotate-180');
  expect(row.get('.text-amount').classes()).not.toContain('text-app-income-color');
  expect(loadTransactionsByTransferId).not.toHaveBeenCalled();

  late.resolve({
    transferId: 'synthetic-transfer',
    portfolioId: 'synthetic-portfolio',
    portfolioName: 'Old Synthetic Portfolio',
    isPortfolioDeleted: false,
    transferType: 'deposit',
    amount: '10',
    currencyCode: 'EUR',
    date: '2026-11-12',
    affectsCash: false,
    ...logo,
  });
  await late.promise;
  await nextTick();
  expect(row.text()).toContain('Synthetic retired deal');
  expect(row.text()).not.toContain('Old Synthetic Portfolio');
});

it('keeps the account-scoped part amount separate from the collapsed payment and its original-currency caption', async () => {
  const part = buildSystemExpenseTransaction({
    id: syntheticId('part'),
    accountId: source.id,
    amount: 6,
    currencyCode: 'EUR',
    note: 'Synthetic payment note',
    paymentParentId: syntheticId('payment'),
  });
  const tx = {
    ...part,
    paymentParts: [
      {
        transactionId: part.paymentParentId!,
        accountId: destination.id,
        amount: 12,
        currencyCode: 'USD',
        paymentAmount: 12,
        isLinked: false,
      },
      {
        transactionId: part.id,
        accountId: source.id,
        amount: 6,
        currencyCode: 'EUR',
        paymentAmount: 6.75,
        isLinked: false,
      },
    ],
  };
  const { view } = setup({ tx });
  const row = view.get('[data-transaction-row]');
  expect(row.get('.text-amount').text()).toBe(formatUIAmount(-6, { currency: 'EUR' }));
  expect(row.get('span[title]').text()).toBe(`≈ ${formatUIAmount(6.75, { currency: 'USD' })}`);

  await view.setProps({ tx: { ...tx, paymentTotal: 18.75, currencyCode: 'USD' } });
  expect(row.get('.text-amount').text()).toBe(formatUIAmount(-18.75, { currency: 'USD' }));
  expect(row.get('span[title]').text()).toBe('Synthetic payment note');
});

it('keeps the trailing summary in the same grid cell across row layouts and time visibility changes', async () => {
  const tx = buildSystemExpenseTransaction({ amount: 12.25, currencyCode: 'USD', time: rowDate });
  const { view } = setup({ tx, asButton: false });
  const row = view.get('[data-transaction-row]');
  const amount = row.get('.text-amount');
  const cell = amount.element.parentElement;
  const dateOnly = row.get('time');
  expect(cell?.parentElement).toBe(row.element);
  expect(cell?.classList.contains('col-start-3')).toBe(true);
  expect(dateOnly.text()).toContain('12 Nov 2026');
  expect(dateOnly.attributes('datetime')).toBeUndefined();
  expect(dateOnly.find('.lajur-flow-row').exists()).toBe(false);

  await view.setProps({ showTime: true, showDateWithTime: true });
  const standard = row.get('time');
  expect(standard.attributes('datetime')).toBe(rowDate.toISOString());
  expect(standard.text()).toContain('12 Nov 2026');
  const clock = standard.get('.lajur-flow-row > span').text();
  expect(clock).not.toBe('');

  await view.setProps({ compact: true, showDateWithTime: false });
  const compact = row.get('time');
  expect(compact.attributes('datetime')).toBe(rowDate.toISOString());
  expect(compact.text()).toBe(clock);
  expect(compact.get('.whitespace-nowrap').text()).toBe(clock);
  expect(compact.find('.lajur-flow-row').exists()).toBe(false);
  expect(row.get('.text-amount').element).toBe(amount.element);
  expect(amount.text()).toBe(formatUIAmount(-12.25, { currency: 'USD' }));
  expect(amount.classes()).toContain('text-app-expense-color');
  await amount.trigger('click');
  expect(view.emitted('record-click')).toBeUndefined();

  await view.setProps({ hideDate: true });
  expect(row.find('time').exists()).toBe(false);
  expect(amount.element.parentElement).toBe(cell);
});
