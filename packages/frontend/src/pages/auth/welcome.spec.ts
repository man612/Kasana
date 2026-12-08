// @vitest-environment jsdom
import { loadUserBaseCurrency } from '@/api/currencies';
import { VUE_QUERY_CACHE_KEYS } from '@/common/const';
import { trackAnalyticsEvent } from '@/lib/posthog';
import { queryClient } from '@/lib/query-client';
import { removePersistedQuery } from '@/lib/query-persister';
import { ROUTES_NAMES } from '@/routes/constants';
import { baseCurrencyExists } from '@/routes/guards';
import { useCurrenciesStore } from '@/stores/currencies';
import type { CurrencyModel, RecordId, UserCurrencyModel } from '@bt/shared/types';
import { VueQueryPlugin } from '@tanstack/vue-query';
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent, h } from 'vue';
import { createI18n } from 'vue-i18n';
import { createMemoryHistory, createRouter } from 'vue-router';

import Welcome from './welcome.vue';

const { get, post, session } = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn(), session: { user: { id: 42 } } }));
vi.mock('@/api/_api', () => ({ api: { get, post } }));
vi.mock('@/api/mcp', () => ({ getOAuthAuthorizeUrl: vi.fn() }));
vi.mock('@/stores/auth', () => ({ useAuthStore: vi.fn() }));
vi.mock('@/stores/user', () => ({ useUserStore: () => session }));
vi.mock('@/lib/posthog', () => ({ trackAnalyticsEvent: vi.fn() }));
vi.mock('@/lib/query-persister', () => ({
  persistedQueryFn: undefined,
  persistedImmutableQueryFn: undefined,
  removePersistedQuery: vi.fn().mockResolvedValue(undefined),
}));
vi.mock('@/composable', () => ({
  useCurrencyName: () => ({ formatCurrencyLabel: ({ code }: { code: string }) => code }),
}));
vi.mock('@/composable/actions/logout', () => ({ useLogout: () => vi.fn() }));
vi.mock('@/components/fields/form-wrapper.vue', () => ({ default: { name: 'FormWrapper' } }));
vi.mock('@/components/fields/select-field.vue', () => ({ default: { name: 'SelectField' } }));
vi.mock('@/components/lib/ui/button/Button.vue', () => ({ default: { name: 'Button' } }));

const baseKey = VUE_QUERY_CACHE_KEYS.baseCurrency;
const linkedKey = VUE_QUERY_CACHE_KEYS.userCurrencies;
const unrelatedKey = ['welcome-regression-unrelated'];
const idr: CurrencyModel = { code: 'IDR', currency: 'Rupiah', digits: 2, number: 360, isDisabled: false };
const saved: UserCurrencyModel = {
  id: '11111111-1111-4111-8111-111111111111' as RecordId,
  userId: 42,
  currencyCode: 'IDR',
  exchangeRate: 1,
  liveRateUpdate: true,
  isDefaultCurrency: true,
  currency: idr,
};
const older: UserCurrencyModel = {
  ...saved,
  id: '22222222-2222-4222-8222-222222222222' as RecordId,
  currencyCode: 'USD',
  currency: { code: 'USD', currency: 'US Dollar', digits: 2, number: 840, isDisabled: false },
};

function deferred<T>() {
  let resolve!: (value: T) => void;
  const promise = new Promise<T>((done) => {
    resolve = done;
  });
  return { promise, resolve };
}

const ButtonStub = defineComponent({
  props: { disabled: Boolean },
  setup(props, { slots }) {
    return () => h('button', { disabled: props.disabled }, slots.default?.());
  },
});
const FormStub = defineComponent({
  props: { error: String },
  setup(props, { slots }) {
    return () => h('div', [h('p', { role: 'alert' }, props.error), slots.default?.()]);
  },
});

let wrapper: VueWrapper | undefined;
let pinia: ReturnType<typeof createPinia>;

async function openWelcome() {
  const store = useCurrenciesStore();
  const Empty = defineComponent({ render: () => null });
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/welcome', name: ROUTES_NAMES.welcome, component: Empty },
      { path: '/dashboard', name: ROUTES_NAMES.home, component: Empty, beforeEnter: baseCurrencyExists },
    ],
  });
  await router.push('/welcome');
  await router.isReady();
  const push = vi.spyOn(router, 'push');
  const i18n = createI18n({ legacy: false, locale: 'en', missingWarn: false, fallbackWarn: false });
  wrapper = mount(Welcome, {
    global: {
      plugins: [pinia, router, i18n, [VueQueryPlugin, { queryClient }]],
      stubs: { Button: ButtonStub, FormWrapper: FormStub, SelectField: true },
    },
  });
  const submit = wrapper.get('button.w-full');
  const completedEvents = () =>
    vi.mocked(trackAnalyticsEvent).mock.calls.filter(([event]) => event.event === 'onboarding_completed');
  return { store, router, push, submit, completedEvents, form: wrapper };
}

async function submitWhenReady(submit: Awaited<ReturnType<typeof openWelcome>>['submit']) {
  await vi.waitFor(() => expect((submit.element as HTMLButtonElement).disabled).toBe(false));
  await submit.trigger('click');
}

beforeEach(() => {
  vi.clearAllMocks();
  session.user.id = 42;
  get.mockReset();
  post.mockReset();
  vi.mocked(removePersistedQuery).mockReset().mockResolvedValue(undefined);
  queryClient.clear();
  queryClient.setDefaultOptions({ queries: { retry: false }, mutations: { retry: false } });
  pinia = createPinia();
  setActivePinia(pinia);
  queryClient.setQueryData(unrelatedKey, 'retained');
});

afterEach(async () => {
  wrapper?.unmount();
  wrapper = undefined;
  useCurrenciesStore().$dispose();
  await queryClient.cancelQueries();
  queryClient.clear();
  vi.restoreAllMocks();
});

describe('first-login base currency confirmation', () => {
  it('publishes the POST result before one guarded navigation, even with a stale GET in flight', async () => {
    const stale = deferred<UserCurrencyModel | null>();
    const linked = deferred<UserCurrencyModel[]>();
    get.mockImplementation((path: string) => {
      if (path === '/models/currencies') return Promise.resolve([idr]);
      if (path === '/user/currencies/base') return stale.promise;
      if (path === '/user/currencies') return linked.promise;
      throw new Error(`Unexpected GET ${path}`);
    });
    post.mockResolvedValue(saved);
    const { store, router, push, submit, completedEvents, form } = await openWelcome();
    await vi.waitFor(() => expect(get).toHaveBeenCalledWith('/user/currencies/base'));
    expect(store.isBaseCurrencyExists).toBe(false);
    const initialCurrencies = store.loadCurrencies();
    await vi.waitFor(() => expect(get).toHaveBeenCalledWith('/user/currencies'));

    try {
      await submitWhenReady(submit);
      await vi.waitFor(() => expect(router.currentRoute.value.path).toBe('/dashboard'));
      expect(store.baseCurrency).toEqual(saved);
      expect(queryClient.getQueryData(baseKey)).toEqual(saved);
      expect(store.getCurrency('IDR')).toEqual(saved);
      expect(push).toHaveBeenCalledTimes(1);
      expect(post).toHaveBeenCalledExactlyOnceWith('/user/currencies/base', { currencyCode: 'IDR' });
      expect(completedEvents()).toEqual([[{ event: 'onboarding_completed', properties: { base_currency: 'IDR' } }]]);
      expect(removePersistedQuery).toHaveBeenCalledWith({ queryKey: baseKey });
      expect(removePersistedQuery).toHaveBeenCalledWith({ queryKey: linkedKey });
      expect(queryClient.getQueryData(unrelatedKey)).toBe('retained');
    } finally {
      stale.resolve(null);
      linked.resolve([]);
      await initialCurrencies;
      await flushPromises();
    }
    expect(store.systemCurrencies).toEqual([idr]);
    expect(store.getCurrency('IDR')).toEqual(saved);
    expect(store.baseCurrency).toEqual(saved);
    expect(queryClient.getQueryData(baseKey)).toEqual(saved);

    // A later GET may fail, but must not turn the committed POST into a failed save.
    get.mockRejectedValue(new Error('revalidation unavailable'));
    await expect(
      queryClient.fetchQuery({ queryKey: baseKey, queryFn: loadUserBaseCurrency, staleTime: 0 }),
    ).rejects.toThrow('revalidation unavailable');
    await flushPromises();
    expect(store.baseCurrency).toEqual(saved);
    expect(queryClient.getQueryData(baseKey)).toEqual(saved);
    expect(router.currentRoute.value.path).toBe('/dashboard');
    expect(push).toHaveBeenCalledTimes(1);
    expect(post).toHaveBeenCalledTimes(1);
    expect(completedEvents()).toHaveLength(1);
    expect(form.get('[role="alert"]').text()).not.toContain('unableToSetCurrency');
  });

  it('does not publish, navigate or track completion after a rejected POST', async () => {
    get.mockImplementation((path: string) => Promise.resolve(path === '/models/currencies' ? [idr] : null));
    post.mockRejectedValue(new Error('save rejected'));
    const { store, router, push, submit, completedEvents, form } = await openWelcome();
    await vi.waitFor(() => expect(queryClient.getQueryData(baseKey)).toBeNull());
    await submitWhenReady(submit);
    await vi.waitFor(() => expect(form.get('[role="alert"]').text()).toBe('auth.welcome.errors.unableToSetCurrency'));
    expect(store.isBaseCurrencyExists).toBe(false);
    expect(queryClient.getQueryData(baseKey)).toBeNull();
    expect(router.currentRoute.value.path).toBe('/welcome');
    expect(push).not.toHaveBeenCalled();
    expect(post).toHaveBeenCalledTimes(1);
    expect(completedEvents()).toHaveLength(0);
    expect(removePersistedQuery).not.toHaveBeenCalled();
    await vi.waitFor(() => expect((submit.element as HTMLButtonElement).disabled).toBe(false));
  });

  it('keeps an existing non-IDR base and navigates without a write or completion event', async () => {
    get.mockImplementation((path: string) => Promise.resolve(path === '/models/currencies' ? [idr] : older));
    const store = useCurrenciesStore();
    queryClient.setQueryData(baseKey, older);
    queryClient.setQueryData(VUE_QUERY_CACHE_KEYS.allCurrencies, [idr]);
    const { router, push, completedEvents } = await openWelcome();
    await vi.waitFor(() => expect(router.currentRoute.value.path).toBe('/dashboard'));
    expect(store.baseCurrency).toEqual(older);
    expect(queryClient.getQueryData(baseKey)).toEqual(older);
    expect(push).toHaveBeenCalledTimes(1);
    expect(post).not.toHaveBeenCalled();
    expect(completedEvents()).toHaveLength(0);
    expect(removePersistedQuery).not.toHaveBeenCalled();
  });

  it('does not report a rejected save when snapshot cleanup fails after commit', async () => {
    get.mockImplementation((path: string) => Promise.resolve(path === '/models/currencies' ? [idr] : null));
    post.mockResolvedValue(saved);
    vi.mocked(removePersistedQuery).mockRejectedValueOnce(new Error('snapshot removal unavailable'));
    const { store, router, push, submit, completedEvents, form } = await openWelcome();
    await submitWhenReady(submit);
    await vi.waitFor(() => expect(router.currentRoute.value.path).toBe('/dashboard'));
    expect(store.baseCurrency).toEqual(saved);
    expect(queryClient.getQueryData(baseKey)).toEqual(saved);
    expect(push).toHaveBeenCalledTimes(1);
    expect(post).toHaveBeenCalledTimes(1);
    expect(completedEvents()).toHaveLength(1);
    expect(form.get('[role="alert"]').text()).not.toContain('unableToSetCurrency');
  });

  it('does not publish an invalid success response or permit another POST', async () => {
    get.mockImplementation((path: string) => Promise.resolve(path === '/models/currencies' ? [idr] : null));
    post.mockResolvedValue({ ...saved, isDefaultCurrency: false });
    const { store, router, submit, completedEvents, form } = await openWelcome();
    await submitWhenReady(submit);
    await vi.waitFor(() =>
      expect(form.get('[role="alert"]').text()).toBe('auth.welcome.errors.unableToLoadCurrencies'),
    );
    expect(store.isBaseCurrencyExists).toBe(false);
    expect(router.currentRoute.value.path).toBe('/welcome');
    expect(completedEvents()).toHaveLength(0);
    await vi.waitFor(() => expect((submit.element as HTMLButtonElement).disabled).toBe(true));
    expect(post).toHaveBeenCalledTimes(1);
  });
  it('does not publish a delayed success for a previous signed-in user', async () => {
    get.mockImplementation((path: string) => Promise.resolve(path === '/models/currencies' ? [idr] : null));
    const previous = deferred<UserCurrencyModel>();
    post.mockReturnValue(previous.promise);
    const { store, router, submit, completedEvents } = await openWelcome();
    await submitWhenReady(submit);
    await vi.waitFor(() => expect(post).toHaveBeenCalledTimes(1));
    session.user.id = 43;
    previous.resolve(saved);
    await flushPromises();

    expect(store.isBaseCurrencyExists).toBe(false);
    expect(queryClient.getQueryData(baseKey)).toBeNull();
    expect(router.currentRoute.value.path).toBe('/welcome');
    expect(post).toHaveBeenCalledTimes(1);
    expect(completedEvents()).toHaveLength(0);
    expect(removePersistedQuery).not.toHaveBeenCalled();
  });
});
