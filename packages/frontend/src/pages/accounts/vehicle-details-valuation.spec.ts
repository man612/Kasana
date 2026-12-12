import { type VehicleModel } from '@/api/vehicles';
import { VUE_QUERY_CACHE_KEYS } from '@/common/const';
import {
  ACCESS_SOURCES,
  ACCOUNT_CATEGORIES,
  ACCOUNT_STATUSES,
  ACCOUNT_TYPES,
  DEPRECIATION_PRESET,
  SHARE_PERMISSIONS,
  VEHICLE_CLASS,
  type AccountModel,
  type RecordId,
} from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { reactive, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import VehicleDetails from './vehicle-details.vue';

const mocks = vi.hoisted(() => ({
  fetch: vi.fn<({ id }: { id: string }) => Promise<VehicleModel>>(),
  delete: vi.fn(),
  currency: vi.fn(),
  accountStore: vi.fn(),
  notify: vi.fn(),
  push: vi.fn(),
}));
vi.mock('@/api/vehicles', () => ({ getVehicleById: mocks.fetch, deleteVehicle: mocks.delete }));
vi.mock('@/stores/accounts', () => ({ useAccountsStore: mocks.accountStore }));
vi.mock('@/stores/currencies', () => ({ useCurrenciesStore: mocks.currency }));
vi.mock('@/components/notification-center', () => ({
  NotificationType: { success: 'success', error: 'error' },
  useNotificationCenter: () => ({ addNotification: mocks.notify }),
}));
vi.mock('@/lib/sentry', () => ({ captureException: vi.fn() }));
vi.mock('@/composable', () => ({
  useFormatCurrency: () => ({ formatAmountByCurrencyCode: (value: number, code: string) => `${code}:${value}` }),
}));
vi.mock('@/composable/use-date-locale', () => ({
  useDateLocale: () => ({
    format: (day: Date) => `${day.getFullYear()}-${day.getMonth() + 1}-${day.getDate()}`,
  }),
}));
vi.mock('vue-router', async (original) => ({
  ...(await original<typeof import('vue-router')>()),
  useRouter: () => ({ push: mocks.push }),
}));
vi.mock('@/components/common/page-wrapper.vue', () => ({ default: { template: '<main><slot /></main>' } }));
vi.mock('@/components/common/hint-icon.vue', () => ({ default: { template: '<i />' } }));
vi.mock('@/components/common/account-logo.vue', () => ({
  default: { name: 'ReadLogo', props: ['account'], template: '<i />' },
}));
vi.mock('@/pages/account/components/account-logo-picker.vue', () => ({
  default: { name: 'EditLogo', props: ['accountId'], template: '<i />' },
}));
vi.mock('@/components/dialogs/edit-vehicle-dialog.vue', () => ({
  default: { name: 'EditVehicle', props: ['open', 'vehicle'], template: '<i />' },
}));
vi.mock('@/pages/account/components/balance-adjustment-dialog.vue', () => ({
  default: { name: 'OverrideVehicle', props: ['account'], emits: ['close'], template: '<i />' },
}));
vi.mock('@/components/common/responsive-alert-dialog.vue', () => ({
  default: { name: 'DeleteVehicle', props: ['open'], emits: ['confirm'], template: '<i />' },
}));
vi.mock('@/components/lib/ui/tooltip', () => ({ DesktopOnlyTooltip: { template: '<span><slot /></span>' } }));
vi.mock('@/components/common/detail-tabs.vue', () => ({
  default: {
    name: 'DetailTabHost',
    props: ['modelValue', 'values'],
    emits: ['update:modelValue'],
    template: '<section><slot name="tabs" /><slot /></section>',
  },
}));
vi.mock('@/components/lib/ui/tabs', () => ({
  TabsContent: { props: ['value'], template: '<section :data-synthetic-panel="value"><slot /></section>' },
  TabsList: { template: '<div><slot /></div>' },
  TabsTrigger: { props: ['value'], template: '<button><slot /></button>' },
}));
vi.mock('@/pages/accounts/components/vehicle-details/override-history-card.vue', () => ({
  default: { name: 'History', props: ['accountId', 'currencyCode', 'readonly'], template: '<i />' },
}));
vi.mock('@/pages/accounts/components/vehicle-details/depreciation-chart.vue', () => ({
  default: {
    name: 'DepreciationProjection',
    props: ['timeline', 'purchaseDate', 'override', 'todayDate', 'salvageFloor', 'currencyCode'],
    template: '<div data-synthetic-projection />',
  },
}));
vi.mock('@/pages/accounts/components/vehicle-details/vehicle-amount.vue', () => ({
  default: { props: ['formatted'], template: '<span>{{ formatted }}</span>' },
}));

const uid = (id: number) => `00000000-0000-4000-8000-${String(id).padStart(12, '0')}` as RecordId;
const iso = '2026-01-02T12:00:00.000Z';
const today = new Date(iso);
const ownerId = uid(1);
const readId = uid(2);
const observedVehicle = uid(3);
const ownerAccount: AccountModel = {
  id: uid(4),
  name: 'Synthetic asset',
  userId: 1,
  accountCategory: ACCOUNT_CATEGORIES.vehicle,
  currencyCode: 'EUR',
  type: ACCOUNT_TYPES.system,
  initialBalance: 10000,
  refInitialBalance: 20000,
  currentBalance: 8000,
  refCurrentBalance: 16000,
  creditLimit: 0,
  refCreditLimit: 0,
  defaultPaymentType: null,
  status: ACCOUNT_STATUSES.active,
  excludeFromStats: false,
  logoDomain: null,
  logoInitials: null,
  logoColor: null,
  logoIcon: null,
  logoImageId: null,
};
const readerAccount: AccountModel = {
  ...ownerAccount,
  id: uid(5),
  name: 'Synthetic shared asset',
  currentBalance: 0,
  refCurrentBalance: 717,
  share: {
    isOwner: false,
    owner: { id: 1, username: 'synthetic owner', avatar: null },
    permission: SHARE_PERMISSIONS.read,
    policy: null,
    accessSource: ACCESS_SOURCES.share,
  },
};
const segments = [
  {
    date: '2024-01-02',
    value: 10000,
    vehicleClass: VEHICLE_CLASS.sedan,
    preset: DEPRECIATION_PRESET.straightLine,
    customAnnualRatePct: 10,
    salvageFloorPct: 20,
  },
  {
    date: '2025-01-02',
    value: 9000,
    vehicleClass: VEHICLE_CLASS.sedan,
    preset: DEPRECIATION_PRESET.straightLine,
    customAnnualRatePct: 10,
    salvageFloorPct: 20,
  },
];
const stock: VehicleModel = {
  id: ownerId,
  accountId: ownerAccount.id,
  userId: 1,
  make: 'Synthetic make',
  model: 'Synthetic model',
  trim: 'Synthetic trim',
  year: 2023,
  vehicleClass: VEHICLE_CLASS.sedan,
  purchasePrice: 10000,
  purchaseDate: '2024-01-02',
  valueAnchor: 9000,
  valueAnchorDate: '2025-01-02',
  depreciationPreset: DEPRECIATION_PRESET.straightLine,
  customAnnualRatePct: 10,
  salvageFloorPct: 20,
  currentMileage: 8123,
  licensePlate: 'SYNTHETIC PLATE',
  valueLastComputedAt: null,
  valuationSegments: segments,
  createdAt: iso,
  updatedAt: iso,
  account: ownerAccount,
};
const shared: VehicleModel = {
  ...stock,
  id: readId,
  accountId: readerAccount.id,
  account: readerAccount,
  valueAnchor: null,
  valueAnchorDate: null,
  valuationSegments: undefined,
  depreciationPreset: DEPRECIATION_PRESET.manual,
};
const manualHistory: VehicleModel = { ...shared, id: observedVehicle, valuationSegments: segments };

const cleanup: Array<() => void> = [];
afterEach(() => {
  cleanup.splice(0).forEach((dispose) => dispose());
  vi.useRealTimers();
});
beforeEach(() => {
  vi.resetAllMocks();
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(today);
  mocks.fetch.mockImplementation(async ({ id }) => {
    const matches = [stock, shared, manualHistory].find((vehicle) => vehicle.id === id);
    if (!matches) throw new Error('Missing synthetic vehicle');
    return matches;
  });
  mocks.delete.mockResolvedValue(undefined);
});

function fixture() {
  const accountIndex = ref<Partial<Record<RecordId, AccountModel>>>({});
  mocks.accountStore.mockReturnValue(reactive({ accountsRecord: accountIndex }));
  mocks.currency.mockReturnValue(reactive({ baseCurrency: ref({ currency: { code: 'USD' } }) }));
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const wrapper = mount(VehicleDetails, {
    props: { id: ownerId },
    global: {
      plugins: [
        [VueQueryPlugin, { queryClient }],
        createI18n({ legacy: false, locale: 'en', missingWarn: false, fallbackWarn: false, messages: {} }),
      ],
      stubs: { RouterLink: { template: '<a><slot /></a>' } },
    },
  });
  cleanup.push(() => {
    wrapper.unmount();
    queryClient.clear();
  });
  const kpis = () => wrapper.findAll('[data-testid="vehicle-kpi-money"]').map((node) => node.text());
  const chart = () => wrapper.findComponent({ name: 'DepreciationProjection' });
  const tabs = () => wrapper.findComponent({ name: 'DetailTabHost' });
  const history = () => wrapper.findComponent({ name: 'History' });
  const ownerButton = (name: string) => wrapper.findAll('button').find((node) => node.text().includes(name));
  return { wrapper, queryClient, accountIndex, kpis, chart, tabs, history, ownerButton };
}

describe('vehicle summary valuation preserves route and privacy boundaries', () => {
  it('uses exact linked assets and authoritative currency/valuation segments without exposing owner controls on initial load', async () => {
    const { wrapper, accountIndex, queryClient, kpis, chart, tabs, history, ownerButton } = fixture();
    await vi.waitFor(() => expect(chart().exists()).toBe(true));
    expect(mocks.fetch).toHaveBeenCalledExactlyOnceWith({ id: ownerId });
    expect(queryClient.getQueryData([...VUE_QUERY_CACHE_KEYS.vehicleDetail, ownerId])).toEqual(stock);
    expect(wrapper.get('[data-testid="vehicle-estimated-amount"]').text()).toBe('EUR:8000');
    expect(kpis()).toEqual(['EUR:10000', 'EUR:2000', expect.stringMatching(/^EUR:\d+/)]);
    expect(wrapper.get('[data-testid="vehicle-kpi-percentage"]').text()).toBe('20.0%');
    expect(wrapper.text()).toContain('USD:16000');
    expect(wrapper.text()).toContain('USD:20000');
    expect(wrapper.text()).toContain('USD:4000');
    expect(chart().props()).toMatchObject({
      currencyCode: 'USD',
      salvageFloor: 3600, // Last 9,000 EUR segment at 20%, converted from 8,000/16,000 pair.
      override: { value: 18000 },
      todayDate: today,
    });
    expect(chart().props('timeline')[0].value).toBe(20000);
    expect(wrapper.find('[data-no-nav-swipe]').exists()).toBe(true);
    expect(ownerButton('vehicleDetails.editButton')).toBeUndefined();
    expect(history().props()).toMatchObject({ accountId: ownerAccount.id, currencyCode: 'EUR', readonly: true });
    expect(wrapper.text()).not.toContain('SYNTHETIC PLATE');

    accountIndex.value[ownerAccount.id] = ownerAccount;
    await vi.waitFor(() => expect(wrapper.findComponent({ name: 'EditLogo' }).exists()).toBe(true));
    expect(wrapper.findComponent({ name: 'EditLogo' }).props('accountId')).toBe(ownerAccount.id);
    expect(wrapper.text()).toContain('SYNTHETIC PLATE');
    expect(history().props('readonly')).toBe(false);
    expect(tabs().props()).toMatchObject({ modelValue: 'summary', values: ['summary', 'activity', 'information'] });
    tabs().vm.$emit('update:modelValue', 'activity');
    await wrapper.vm.$nextTick();
    expect(tabs().props('modelValue')).toBe('activity');

    queryClient.setQueryData([...VUE_QUERY_CACHE_KEYS.vehicleDetail, ownerId], {
      ...stock,
      account: { ...ownerAccount, currentBalance: 12000, refCurrentBalance: 24000 },
    });
    await vi.waitFor(() => expect(wrapper.get('[data-testid="vehicle-estimated-amount"]').text()).toBe('EUR:12000'));
    expect(wrapper.get('.text-app-income-color').text()).toContain('EUR:2000');
    expect(wrapper.get('[data-testid="vehicle-kpi-percentage"]').text()).toBe('20.0%');
    expect(mocks.fetch).toHaveBeenCalledTimes(1);

    await ownerButton('vehicleDetails.overrideValueButton')!.trigger('click');
    expect(wrapper.findComponent({ name: 'OverrideVehicle' }).props('account').id).toBe(ownerAccount.id);
    expect(mocks.delete).not.toHaveBeenCalled();
  });

  it('preserves shared-owner privacy, manual chart gating, zero-value FX fallback and exact sibling vehicle readback', async () => {
    const { wrapper, accountIndex, queryClient, chart, kpis, history, ownerButton } = fixture();
    accountIndex.value[readerAccount.id] = readerAccount;
    await vi.waitFor(() => expect(wrapper.get('h1').text()).toBe(ownerAccount.name));
    await wrapper.setProps({ id: readId });
    await vi.waitFor(() => expect(wrapper.get('h1').text()).toBe(readerAccount.name));
    expect(mocks.fetch.mock.calls).toEqual([[{ id: ownerId }], [{ id: readId }]]);
    expect(queryClient.getQueryData([...VUE_QUERY_CACHE_KEYS.vehicleDetail, readId])).toEqual(shared);
    expect(wrapper.findComponent({ name: 'ReadLogo' }).props('account').id).toBe(readerAccount.id);
    expect(wrapper.findComponent({ name: 'EditLogo' }).exists()).toBe(false);
    expect(history().props()).toMatchObject({ accountId: readerAccount.id, currencyCode: 'EUR', readonly: true });
    expect(wrapper.text()).not.toContain('SYNTHETIC PLATE');
    expect(wrapper.text()).not.toContain('USD:717');
    expect(ownerButton('vehicleDetails.editButton')).toBeUndefined();
    expect(wrapper.get('[data-testid="vehicle-estimated-amount"]').text()).toBe('EUR:0');
    expect(kpis()).toEqual(['EUR:10000', 'EUR:10000']);
    expect(wrapper.get('[data-testid="vehicle-kpi-percentage"]').text()).toBe('100.0%');
    expect(chart().exists()).toBe(false);

    await wrapper.setProps({ id: observedVehicle });
    await vi.waitFor(() => expect(chart().exists()).toBe(true));
    expect(chart().props('currencyCode')).toBe('EUR');
    expect(chart().props('salvageFloor')).toBe(1800);
    expect(chart().props('timeline')[0].value).toBe(10000);
    expect(kpis()).toHaveLength(2); // Retained manual history shows chart but not the forecast KPI.
    expect(mocks.fetch).toHaveBeenLastCalledWith({ id: observedVehicle });
    expect(mocks.delete).not.toHaveBeenCalled();
  });
});
