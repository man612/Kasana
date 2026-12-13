// @vitest-environment jsdom
import {
  type BankProvider,
  type AccountSyncStatus,
  SyncStatus,
  getConnectionDetails,
  listProviders,
} from '@/api/bank-data-providers';
import { METAINFO_FROM_TYPE, PROVIDER_DISPLAY_ORDER, isSelectableBankProvider } from '@/common/const/bank-providers';
import { VUE_QUERY_CACHE_KEYS } from '@/common/const/vue-query';
import BankProviderLogo from '@/components/common/bank-providers/bank-provider-logo.vue';
import { BANK_PROVIDER_TYPE } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { flushPromises, shallowMount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import AddIntegrationDialog from './components/add-integration-dialog.vue';
import ConnectionAccountsTable from './components/connection-accounts-table.vue';
import Details from './details.vue';

const http = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn(), patch: vi.fn(), put: vi.fn(), delete: vi.fn() }));
vi.mock('@/api/_api', () => ({ api: http, API_HTTP: 'https://synthetic.invalid' }));
const accountStatuses = ref<AccountSyncStatus[]>([]);
vi.mock('@/composable/use-sync-status', () => ({
  useSyncStatus: () => ({ accountStatuses }),
}));
vi.mock('@/stores/accounts', async () => {
  const { ref: refAccountsRecord } = await import('vue');
  return { useAccountsStore: () => ({ accountsRecord: refAccountsRecord({}) }) };
});
vi.mock('@/composable/use-base-balance-totals', () => ({
  useBaseBalanceTotals: () => ({ sumBaseBalance: vi.fn() }),
}));
vi.mock('@/composable/formatters', () => ({
  useFormatCurrency: () => ({
    formatAmountByCurrencyCode: (amount: number, currency: string) => `${amount} ${currency}`,
    formatBaseCurrency: (amount: number) => String(amount),
  }),
}));
vi.mock('@/composable/use-date-locale', () => ({
  useDateLocale: () => ({ format: () => 'Jan 2026', formatDistanceToNow: () => 'historical' }),
}));
vi.mock('vue-router', async (importOriginal) => ({
  ...(await importOriginal<typeof import('vue-router')>()),
  useRoute: () => ({ params: { connectionId: 'historical-connection' } }),
  useRouter: () => ({ push: vi.fn() }),
}));

const historicalProvider = {
  type: BANK_PROVIDER_TYPE.SIMPLEFIN,
  name: 'Retired synthetic provider',
  description: '',
  features: {
    supportsAccountSync: false,
    supportsTransactionSync: false,
    supportsBalanceUpdates: false,
    supportsWebhooks: false,
    supportsManualSync: false,
    supportsAutoSync: false,
    supportsRealtime: false,
    requiresReauth: false,
    defaultSyncInterval: 0,
    minSyncInterval: 0,
  },
} satisfies BankProvider;

const historical = {
  id: 'historical-connection',
  providerType: historicalProvider.type,
  providerName: 'Historical synthetic connection',
  isActive: false,
  lastSyncAt: null,
  createdAt: '2026-01-01T00:00:00.000Z',
  updatedAt: '2026-01-02T00:00:00.000Z',
  provider: { name: historicalProvider.name, description: '', features: historicalProvider.features },
  accounts: [
    {
      id: 'historical-account',
      name: 'Historical synthetic account',
      externalId: 'synthetic-external-id',
      currentBalance: 125,
      currencyCode: 'IDR',
      type: 'checking',
      currencyFallback: null,
    },
  ],
} satisfies Awaited<ReturnType<typeof getConnectionDetails>>;

const prefix = 'pages.integrations.';
const i18n = () => createI18n({ legacy: false, locale: 'en', missing: (_locale, key) => key });
const passthrough = defineComponent({ template: '<div><slot /></div>' });
const dialog = defineComponent({ template: '<section><slot name="title" /><slot /></section>' });
const expectNoWrites = () => {
  for (const write of [http.post, http.patch, http.put, http.delete]) expect(write).not.toHaveBeenCalled();
};

beforeEach(() => {
  vi.resetAllMocks();
  accountStatuses.value = [];
  http.get.mockImplementation(async (path: string) => {
    if (path === '/bank-data-providers') return { providers: [] };
    if (path === `/bank-data-providers/connections/${historical.id}`) return { connection: historical };
    throw new Error(`Unexpected GET: ${path}`);
  });
});

afterEach(() => vi.clearAllMocks());

describe('inactive bank integrations', () => {
  it('keeps the discovery catalog empty and does not offer setup even with a stale provider prop', async () => {
    expect(await listProviders()).toEqual([]);
    expect(PROVIDER_DISPLAY_ORDER).toEqual([]);
    expect(isSelectableBankProvider(historicalProvider.type)).toBe(false);
    expect(isSelectableBankProvider('synthetic-unknown')).toBe(false);

    const view = shallowMount(AddIntegrationDialog, {
      props: { open: true, providers: [historicalProvider] },
      global: { plugins: [i18n()], stubs: { ResponsiveDialog: dialog } },
    });
    try {
      await flushPromises();
      expect(view.text()).toContain(`${prefix}addDialog.indonesiaNoticeTitle`);
      expect(view.text()).toContain(`${prefix}addDialog.indonesiaNotice`);
      expect(view.text()).not.toContain(historicalProvider.name);
      expect(view.findAll('input, select, textarea, button, a, [role="button"]')).toHaveLength(0);
      expect(view.emitted('integration-added')).toBeUndefined();
      expect(http.get.mock.calls).toEqual([['/bank-data-providers']]);
      expectNoWrites();
    } finally {
      view.unmount();
    }
  });

  it('renders a disconnected stored connection with its original name, provider identity and accounts using only its lookup', async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    const view = shallowMount(Details, {
      global: {
        plugins: [i18n(), [VueQueryPlugin, { queryClient: client }]],
        renderStubDefaultSlot: true,
        stubs: {
          PageWrapper: passthrough,
          Card: passthrough,
          StatusBadge: passthrough,
          BankProviderLogo: false,
          IntegrationConnectionSummary: false,
        },
      },
    });
    try {
      await vi.waitFor(() => expect(view.get('h1').text()).toBe(historical.providerName));
      await flushPromises();
      expect(view.text()).toContain(`${prefix}details.connectionDetails.statusInactive`);
      expect(view.text()).not.toContain(`${prefix}details.connectionDetails.statusActive`);
      expect(view.text()).toContain(`${prefix}details.summary.autoSyncOff`);
      expect(view.text()).toContain(METAINFO_FROM_TYPE[historical.providerType]!.nameKey);
      expect(view.getComponent(BankProviderLogo).get('img').attributes('src')).toBe('/img/logos/simplefin.webp');
      expect(view.getComponent(ConnectionAccountsTable).props('accounts')).toEqual(historical.accounts);
      expect(http.get.mock.calls).toEqual([[`/bank-data-providers/connections/${historical.id}`]]);
      expectNoWrites();
    } finally {
      view.unmount();
      client.clear();
    }
  });

  it('renders exact historical balance fallback and scoped sync/consent readouts without enabling an integration', async () => {
    type Detail = Awaited<ReturnType<typeof getConnectionDetails>>;
    const until = '2026-01-04T00:00:00.000Z';
    const expiring: Detail = {
      ...historical,
      lastSyncAt: '2026-01-03T00:00:00.000Z',
      consent: {
        validFrom: null,
        validUntil: until,
        daysRemaining: 1,
        isExpired: false,
        isExpiringSoon: true,
      },
    };
    const sync = (accountId: string, status: SyncStatus): AccountSyncStatus => ({
      accountId,
      accountName: 'Synthetic account',
      providerType: historical.providerType,
      status,
      startedAt: null,
      completedAt: null,
      error: null,
    });
    accountStatuses.value = [
      sync(historical.accounts[0]!.id, SyncStatus.FAILED),
      sync('unrelated-synthetic-account', SyncStatus.FAILED),
    ];
    http.get.mockResolvedValueOnce({ connection: expiring });

    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    const translations = createI18n({
      legacy: false,
      locale: 'en',
      missing: (_locale, key) => key,
      messages: {
        en: {
          pages: {
            integrations: {
              details: {
                summary: { accountsCount: '{count} linked', accountsFailed: '{count} sync failures' },
                consentStrip: { expiring: 'Expiring in {days}: {date}', expired: 'Consent expired' },
                connectionValidity: { daysCount: '{count} days', statusExpired: 'Expired' },
              },
            },
          },
        },
      },
    });
    const view = shallowMount(Details, {
      global: {
        plugins: [translations, [VueQueryPlugin, { queryClient: client }]],
        renderStubDefaultSlot: true,
        stubs: { PageWrapper: passthrough, Card: passthrough, IntegrationConnectionSummary: false },
      },
    });
    try {
      await vi.waitFor(() => expect(view.text()).toContain('125 IDR'));
      expect(view.text()).toContain('1 linked');
      expect(view.text()).toContain('1 sync failures');
      expect(view.text()).not.toContain('2 sync failures');
      expect(view.text()).toContain('historical');
      expect(view.text()).toContain('1 days');
      expect(view.text()).toContain('Expiring in 1: Jan 2026');
      expect(view.findAll('.text-warning-text').some((row) => row.text() === '1 days')).toBe(true);
      expect(view.getComponent(ConnectionAccountsTable).props()).toMatchObject({
        accounts: expiring.accounts,
        totalLabel: '125 IDR',
        needsAttentionCount: 1,
      });

      const other = { ...historical.accounts[0]!, id: 'another-fixture', currencyCode: 'EUR', currentBalance: 4.25 };
      const expired: Detail = {
        ...expiring,
        accounts: [...expiring.accounts, other],
        consent: { validFrom: null, validUntil: until, daysRemaining: 0, isExpired: true, isExpiringSoon: false },
      };
      client.setQueryData([...VUE_QUERY_CACHE_KEYS.bankConnectionDetails, historical.id], expired);
      await vi.waitFor(() => expect(view.text()).toContain('Consent expired'));
      expect(view.text()).toContain('IDR, EUR · 2 linked');
      expect(view.text()).not.toContain('125 IDR');
      expect(view.findAll('.text-destructive-text').some((row) => row.text() === 'Expired')).toBe(true);
      expect(view.getComponent(ConnectionAccountsTable).props()).toMatchObject({
        accounts: expired.accounts,
        totalLabel: null,
        needsAttentionCount: 1,
      });
      expect(http.get.mock.calls).toEqual([[`/bank-data-providers/connections/${historical.id}`]]);
      expectNoWrites();
    } finally {
      view.unmount();
      client.clear();
    }
  });
});
