import { VUE_QUERY_CACHE_KEYS } from '@/common/const';
import {
  type AccountModel,
  ACCOUNT_CATEGORIES,
  ACCOUNT_STATUSES,
  ACCOUNT_TYPES,
  type RecordId,
} from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { defineComponent, h, ref, watch } from 'vue';
import { createI18n } from 'vue-i18n';

import Accounts from './accounts.vue';

const inventory = vi.hoisted(() => ({ accounts: [] as AccountModel[] }));

vi.mock('@/stores/accounts', async () => {
  const { defineStore } = await import('pinia');
  const { ref: createRef } = await import('vue');
  return {
    useAccountsStore: defineStore('accounts-test', () => ({
      accounts: createRef(inventory.accounts),
      activeAccounts: createRef<AccountModel[]>([]),
      isAccountsFetched: createRef(true),
      isAccountsError: createRef(false),
      isAccountsRefreshing: createRef(false),
      hasRestoredAccounts: createRef(false),
      refetchAccounts: vi.fn(),
    })),
  };
});

vi.mock('@/composable/data-queries/account-groups', () => ({
  useAccountGroupsQuery: () => ({ data: ref([]), isFetched: ref(true) }),
}));
vi.mock('@/composable/use-base-balance-totals', () => ({
  useBaseBalanceTotals: () => ({
    baseCurrencyCode: ref(undefined),
    includeCreditLimit: ref(false),
    sumBaseBalance: vi.fn(),
  }),
}));
vi.mock('@/composable/use-projected-balance', () => ({
  useProjectedBalance: () => ({ aggregateFor: () => ({ refPlannedDelta: 0 }) }),
}));
vi.mock('./use-accounts-sort', () => ({
  useAccountsSort: () => ({
    sortConnectionRows: vi.fn(),
    sortLeafAccounts: vi.fn(),
    sortVehicles: vi.fn(),
    sortManual: () => [],
  }),
}));

const account: AccountModel = {
  id: '11111111-1111-4111-8111-111111111111' as RecordId,
  type: ACCOUNT_TYPES.system,
  accountCategory: ACCOUNT_CATEGORIES.general,
  status: ACCOUNT_STATUSES.active,
  name: 'Rekening uji',
  currencyCode: 'IDR',
  userId: 1,
  defaultPaymentType: null,
  initialBalance: 0,
  refInitialBalance: 0,
  currentBalance: 0,
  refCurrentBalance: 0,
  creditLimit: 0,
  refCreditLimit: 0,
  excludeFromStats: false,
  logoDomain: null,
  logoInitials: null,
  logoColor: null,
  logoIcon: null,
  logoImageId: null,
};

const setup = ({ populated }: { populated: boolean }) => {
  const pinia = createPinia();
  inventory.accounts = populated ? [account] : [];
  const queryClient = new QueryClient({ defaultOptions: { queries: { enabled: false } } });
  queryClient.setQueryData(VUE_QUERY_CACHE_KEYS.bankConnections, []);
  const opened: { kind: 'account' | 'vehicle'; menuExpanded: string | null | undefined }[] = [];
  const host = document.createElement('div');
  document.body.append(host);

  const dialog = (kind: 'account' | 'vehicle') =>
    defineComponent({
      props: { open: Boolean },
      emits: ['update:open'],
      setup(props, { slots, emit }) {
        watch(
          () => props.open,
          (open) => {
            if (open) {
              opened.push({
                kind,
                menuExpanded: host.querySelector('[aria-label="Tindakan rekening"]')?.getAttribute('aria-expanded'),
              });
            }
          },
        );
        return () =>
          props.open
            ? h('button', { 'data-dialog': kind, onClick: () => emit('update:open', false) }, 'Tutup')
            : slots.default?.();
      },
    });

  const wrapper = mount(Accounts, {
    attachTo: host,
    global: {
      plugins: [
        pinia,
        [VueQueryPlugin, { queryClient }],
        createI18n({
          legacy: false,
          locale: 'id',
          missingWarn: false,
          messages: {
            id: {
              accounts: {
                title: 'Rekening',
                actionsMenu: 'Tindakan rekening',
                createAccount: 'Tambah rekening',
                createVehicle: 'Tambah kendaraan',
                empty: { createManual: 'Buat rekening manual' },
              },
            },
          },
        }),
      ],
      stubs: {
        PageWrapper: { template: '<main><slot /></main>' },
        LayoutCollapse: true,
        NavigationSectionTitle: true,
        AccountsSortMenu: { props: ['triggerVariant'], template: '<button :data-sort="triggerVariant" />' },
        CreateAccountDialog: dialog('account'),
        CreateVehicleDialog: dialog('vehicle'),
      },
    },
  });
  return {
    wrapper,
    opened,
    cleanup: () => {
      wrapper.unmount();
      queryClient.clear();
      host.remove();
    },
  };
};

describe('Accounts inventory actions', () => {
  it('displays both responsive sort variants only after inventory exists, retaining the separate empty path', () => {
    const empty = setup({ populated: false });
    try {
      expect(empty.wrapper.find('[data-sort]').exists()).toBe(false);
      expect(empty.wrapper.find('[aria-label="Tindakan rekening"]').exists()).toBe(false);
      expect(empty.wrapper.text()).toContain('Buat rekening manual');
    } finally {
      empty.cleanup();
    }
    const populated = setup({ populated: true });
    try {
      expect(populated.wrapper.findAll('[data-sort]').map((button) => button.attributes('data-sort'))).toEqual([
        'labeled',
        'icon',
      ]);
      expect(populated.wrapper.get('[aria-label="Tindakan rekening"]').attributes('aria-expanded')).toBe('false');
      expect(populated.opened).toEqual([]);
    } finally {
      populated.cleanup();
    }
  });

  it.each([
    ['Tambah rekening', 'account'],
    ['Tambah kendaraan', 'vehicle'],
  ])('closes the action menu before handing off to the requested dialog (%s)', async (label, kind) => {
    const page = setup({ populated: true });
    try {
      const trigger = page.wrapper.get<HTMLButtonElement>('button[aria-label="Tindakan rekening"]');
      await trigger.trigger('click');
      await flushPromises();
      expect(trigger.attributes('aria-expanded')).toBe('true');

      const menu = document.querySelector<HTMLElement>('[role="dialog"][aria-label="Tindakan rekening"]');
      const option = [...(menu?.querySelectorAll('button') ?? [])].find(
        (button) => button.textContent?.trim() === label,
      );
      expect(option).toBeDefined();
      option?.click();
      await flushPromises();

      expect(page.opened).toEqual([{ kind, menuExpanded: 'false' }]);
      expect(trigger.attributes('aria-expanded')).toBe('false');
      await page.wrapper.get(`[data-dialog="${kind}"]`).trigger('click');
      expect(page.wrapper.find('[data-dialog]').exists()).toBe(false);
    } finally {
      page.cleanup();
    }
  });
});
