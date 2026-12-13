// @vitest-environment jsdom
import type { getTransactionPortfolioLink } from '@/api/portfolios';
import commonEn from '@/i18n/locales/chunks/en/common.json';
import dialogsEn from '@/i18n/locales/chunks/en/dialogs.json';
import { ROUTES_NAMES } from '@/routes';
import { type RecordId, type TransactionVentureLink } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { buildSystemExpenseTransaction } from '@tests/mocks';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { DialogContent, DialogDescription, DialogRoot } from 'reka-ui';
import { type Component, defineComponent, h, nextTick, ref, shallowRef } from 'vue';
import { createI18n } from 'vue-i18n';
import { createMemoryHistory, createRouter } from 'vue-router';

import PortfolioLinkedView from './portfolio-linked-view.vue';
import VehicleLinkedView from './vehicle-linked-view.vue';
import VentureLinkedView from './venture-linked-view.vue';

const spies = vi.hoisted(() => ({ vehicles: vi.fn(), unlink: vi.fn(), portfolioRead: vi.fn(), ventureRead: vi.fn() }));
const accountId = 'synthetic-account' as RecordId;
const tx = () => buildSystemExpenseTransaction({ id: 'synthetic-linked-row' as RecordId, accountId });
const logo = { logoDomain: null, logoColor: null, logoInitials: null, logoIcon: null, logoImageId: null };
const portfolioLoading = ref(false);
const portfolioData = shallowRef<Awaited<ReturnType<typeof getTransactionPortfolioLink>>>();
const ventureData = shallowRef<TransactionVentureLink>();
vi.mock('@/api/vehicles', async (original) => ({
  ...(await original<typeof import('@/api/vehicles')>()),
  getVehicles: spies.vehicles,
}));
vi.mock('@/stores/accounts', async (original) => {
  const { defineStore } = await import('pinia');
  return {
    ...(await original<typeof import('@/stores/accounts')>()),
    useAccountsStore: defineStore('synthetic-linked-detail-account', () => ({
      accountsRecord: ref({ [accountId]: { name: 'Synthetic vehicle account' } }),
    })),
  };
});
vi.mock('@/composable/data-queries/portfolio-transfers', () => ({
  useTransactionPortfolioLink: (id: Readonly<{ value: string }>) => {
    spies.portfolioRead(id.value);
    return { data: portfolioData, isLoading: portfolioLoading };
  },
  useUnlinkTransactionFromPortfolio: () => ({ mutate: spies.unlink, isPending: ref(false) }),
}));
vi.mock('@/composable/data-queries/venture/events', () => ({
  useTransactionVentureLink: (lookup: () => { id: string }) => {
    spies.ventureRead(lookup().id);
    return { data: ventureData };
  },
}));

beforeEach(() => {
  vi.clearAllMocks();
  portfolioLoading.value = true;
  portfolioData.value = undefined;
  ventureData.value = undefined;
  spies.vehicles.mockResolvedValue([{ id: 'synthetic-vehicle', accountId }]);
});

async function fixture(View: Component) {
  const transitions: string[] = [];
  const page = defineComponent({ template: '<main />' });
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/', component: page },
      { path: '/accounts', name: ROUTES_NAMES.accounts, component: page },
      { path: '/accounts/vehicles/:id', name: ROUTES_NAMES.accountsVehicleDetails, component: page },
      { path: '/venture', name: ROUTES_NAMES.venture, component: page },
      { path: '/venture/:dealId', name: ROUTES_NAMES.ventureDealDetail, component: page },
      { path: '/portfolio/:portfolioId', name: ROUTES_NAMES.portfolioDetail, component: page },
    ],
  });
  await router.push('/');
  const queryClient = new QueryClient();
  const Host = defineComponent({
    setup: () => () =>
      h(DialogRoot, { defaultOpen: true, 'onUpdate:open': (open) => transitions.push(`open=${open}`) }, () =>
        h(DialogContent, {}, () => [
          h(DialogDescription, {}, () => 'Synthetic linked transaction view'),
          h(View, { transaction: tx(), onCloseModal: () => transitions.push('close') }),
        ]),
      ),
  });
  const view = mount(Host, {
    attachTo: document.body,
    global: {
      plugins: [
        router,
        createPinia(),
        [VueQueryPlugin, { queryClient }],
        createI18n({ legacy: false, locale: 'en', messages: { en: { ...commonEn, ...dialogsEn } } }),
      ],
      stubs: { VentureDealLogo: true },
    },
  });
  return {
    view,
    router,
    transitions,
    cleanup() {
      view.unmount();
      queryClient.clear();
    },
  };
}

it.each([
  { View: PortfolioLinkedView, title: 'Portfolio-linked transaction' },
  { View: VentureLinkedView, title: 'Venture-linked transaction' },
  { View: VehicleLinkedView, title: 'Vehicle adjustment' },
])('uses the same native dialog-title and close behavior for $title', async ({ View, title }) => {
  const { view, transitions, cleanup } = await fixture(View);
  try {
    const dialog = view.get('[role="dialog"]');
    const heading = dialog.get('h2');
    expect(heading.text()).toBe(title);
    expect(dialog.attributes('aria-labelledby')).toBe(heading.attributes('id'));
    expect(dialog.get('.rounded-t-xl').element.firstElementChild?.className).toBe(
      'bg-app-transfer-color h-3 rounded-t-lg',
    );
    expect(dialog.get('.rounded-t-xl').element.children).toHaveLength(3);
    const action = dialog
      .findAll<HTMLButtonElement>('button')
      .filter((button) => button.element.firstElementChild === null);
    const close = action.find((button) => button.text() === 'Close')!;
    close.element.focus();
    expect(document.activeElement).toBe(close.element);
    await close.trigger('click');
    expect(transitions).toEqual(['close', 'open=false']);
    expect(view.find('[role="dialog"]').exists()).toBe(false);
    expect(spies.unlink).not.toHaveBeenCalled();
  } finally {
    cleanup();
  }
});

it('keeps portfolio read states and link destination without issuing an unlink', async () => {
  const { view, transitions, router, cleanup } = await fixture(PortfolioLinkedView);
  try {
    expect(view.text()).toContain('Loading...');
    expect(spies.portfolioRead).toHaveBeenCalledExactlyOnceWith('synthetic-linked-row');
    const linked = {
      ...logo,
      transferId: 'synthetic-transfer',
      portfolioId: 'synthetic-portfolio',
      portfolioName: 'Synthetic investments',
      isPortfolioDeleted: true,
      transferType: 'deposit' as const,
      amount: '41.50',
      currencyCode: 'USD',
      date: '2026-10-12',
      affectsCash: false,
    };
    portfolioLoading.value = false;
    portfolioData.value = linked;
    await nextTick();
    expect(view.get('.line-through').text()).toBe('Synthetic investments');
    expect(view.text()).toContain('No cash impact');
    expect(view.text()).toContain('2026-10-12');
    expect(view.find('a').exists()).toBe(false);
    portfolioData.value = { ...linked, isPortfolioDeleted: false };
    await nextTick();
    const link = view.get('a');
    expect(link.attributes('href')).toBe('/portfolio/synthetic-portfolio');
    await link.trigger('click');
    await flushPromises();
    expect(router.currentRoute.value.name).toBe(ROUTES_NAMES.portfolioDetail);
    expect(transitions).toEqual(['close']);
    expect(spies.unlink).not.toHaveBeenCalled();
  } finally {
    cleanup();
  }
});

it('keeps venture and vehicle fallback/detail destinations under their own data owners', async () => {
  const venture = await fixture(VentureLinkedView);
  try {
    expect(spies.ventureRead).toHaveBeenCalledExactlyOnceWith('synthetic-linked-row');
    expect(venture.view.get('a').attributes('href')).toBe('/venture');
    const deal = { ...logo, dealId: 'synthetic-deal', dealName: 'Synthetic deal', isDealDeleted: true };
    ventureData.value = deal;
    await nextTick();
    expect(venture.view.text()).toContain('Synthetic deal');
    expect(venture.view.get('a').attributes('href')).toBe('/venture');
    ventureData.value = { ...deal, isDealDeleted: false };
    await nextTick();
    expect(venture.view.get('a').attributes('href')).toBe('/venture/synthetic-deal');
  } finally {
    venture.cleanup();
  }

  const vehicle = await fixture(VehicleLinkedView);
  try {
    await flushPromises();
    expect(vehicle.view.get('a').attributes('href')).toBe('/accounts/vehicles/synthetic-vehicle');
    expect(vehicle.view.get('a').text()).toBe('Open Synthetic vehicle account');
    expect(spies.vehicles).toHaveBeenCalledOnce();
    expect(vehicle.transitions).toEqual([]);
  } finally {
    vehicle.cleanup();
  }
});
