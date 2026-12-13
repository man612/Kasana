import { type PayeeWithStats, loadPayeeLookup, loadPayees, loadPayeesByAccount } from '@/api/payees';
import { VUE_QUERY_CACHE_KEYS } from '@/common/const';
import { CATEGORIZATION_MODE, type RecordId } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { mount } from '@vue/test-utils';
import { expect, it, vi } from 'vitest';
import { computed, nextTick } from 'vue';
import { createI18n } from 'vue-i18n';

import PayeeSelectField from './payee-select-field.vue';

vi.mock('@/api/payees', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/api/payees')>()),
  loadPayees: vi.fn(),
  loadPayeesByAccount: vi.fn().mockResolvedValue([]),
  loadPayeeLookup: vi.fn(),
}));
vi.mock('@/composable/window-breakpoints', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/composable/window-breakpoints')>()),
  useWindowBreakpoints: () => computed(() => false),
}));
vi.mock('@/components/common/brand-logo.vue', () => ({ default: { template: '<span />' } }));
vi.mock('@/pages/settings/subpages/payees/components/payee-form-dialog.vue', () => ({
  default: { template: '<div />' },
}));

const id = (number: number) => `00000000-0000-4000-8000-${String(number).padStart(12, '0')}` as RecordId;

const payee = (index: number, name: string): PayeeWithStats => ({
  id: id(index),
  userId: 1,
  name,
  normalizedName: name.toLowerCase(),
  defaultCategoryId: id(105),
  categorizationMode: CATEGORIZATION_MODE.hint,
  defaultTagIds: [id(106)],
  defaultLocation: { latitude: 1, longitude: 2 },
  logoDomain: null,
  logoInitials: null,
  logoColor: null,
  logoIcon: null,
  logoImageId: null,
  logoSource: null,
  createdAt: new Date('2026-11-20T00:00:00Z'),
  updatedAt: new Date('2026-11-20T00:00:00Z'),
  stats: {
    payeeId: id(index),
    transactionCount: 1,
    netFlowRef: 2500,
    firstSeenAt: null,
    lastSeenAt: null,
    topCategoryId: id(107),
  },
});

it('keeps the latest deferred search visible, emits one keyboard selection, and reopens with cleared search', async () => {
  const ordinary = payee(1, 'Default synthetic payee');
  const alpha = payee(2, 'Alpha synthetic payee');
  const beta = payee(3, 'Beta synthetic payee');
  const prior = Promise.withResolvers<PayeeWithStats[]>();
  const latest = Promise.withResolvers<PayeeWithStats[]>();
  vi.mocked(loadPayees).mockImplementation(({ q } = {}) => {
    if (q === 'alpha') return prior.promise;
    if (q === 'beta') return latest.promise;
    expect(q).toBeUndefined();
    return Promise.resolve([ordinary]);
  });
  vi.mocked(loadPayeeLookup).mockResolvedValue([ordinary, alpha, beta]);

  const previousScroll = Object.getOwnPropertyDescriptor(HTMLElement.prototype, 'scrollIntoView');
  Object.defineProperty(HTMLElement.prototype, 'scrollIntoView', { configurable: true, value: vi.fn() });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const i18n = createI18n({
    legacy: false,
    locale: 'en',
    messages: {
      en: { fields: { payeeSelect: { placeholder: 'Select recipient', searchPlaceholder: 'Search recipients' } } },
    },
    missingWarn: false,
    fallbackWarn: false,
  });
  const view = mount(PayeeSelectField, {
    attachTo: document.body,
    props: { modelValue: null },
    global: { plugins: [i18n, [VueQueryPlugin, { queryClient: client }]] },
  });

  const trigger = () => view.get<HTMLButtonElement>('button[data-test="payee-select-field"]').element;
  const search = () => document.querySelector<HTMLInputElement>('input[data-test="payee-select-search"]');
  const options = () => [...document.querySelectorAll<HTMLElement>('[role="option"]')];
  const names = () => options().map((option) => option.textContent);
  const input = (value: string) => {
    const field = search();
    if (!field) throw new Error('Payee search input is not mounted');
    field.value = value;
    field.dispatchEvent(new Event('input', { bubbles: true }));
  };
  const press = (key: string) => {
    const field = search();
    if (!field) throw new Error('Payee search input is not mounted');
    field.dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true, cancelable: true }));
  };
  try {
    trigger().focus();
    trigger().click();
    await vi.waitFor(() => expect(names()).toEqual([ordinary.name]));
    search()?.focus();
    expect(document.activeElement).toBe(search());
    press('ArrowDown');
    await vi.waitFor(() => expect(search()?.getAttribute('aria-activedescendant')).toBe(options()[0]!.id));

    // Reka still highlights the default result before the new debounce fires.
    // Enter here must not select that stale result.
    input('alpha');
    await nextTick();
    expect(names()).toEqual([ordinary.name]);
    press('Enter');
    expect(view.emitted('update:modelValue')).toBeUndefined();
    expect(view.emitted('payee-selected')).toBeUndefined();
    await vi.waitFor(() =>
      expect(loadPayees).toHaveBeenCalledWith({ q: 'alpha', sortBy: 'lastSeen', sortDir: 'desc' }),
    );

    input(' beta ');
    await vi.waitFor(() => expect(loadPayees).toHaveBeenCalledWith({ q: 'beta', sortBy: 'lastSeen', sortDir: 'desc' }));
    latest.resolve([beta]);
    await vi.waitFor(() => expect(names()).toEqual([beta.name]));

    prior.resolve([alpha]);
    await vi.waitFor(() =>
      expect(client.getQueryData([...VUE_QUERY_CACHE_KEYS.payeesList, 'alpha', 'lastSeen', 'desc'])).toEqual([alpha]),
    );
    expect(names()).toEqual([beta.name]);
    expect(view.emitted('payee-selected')).toBeUndefined();
    press('ArrowDown');
    await vi.waitFor(() => expect(search()?.getAttribute('aria-activedescendant')).toBe(options()[0]!.id));
    press('Enter');

    expect(view.emitted('update:modelValue')).toEqual([[beta.id]]);
    expect(view.emitted('payee-selected')).toEqual([
      [
        {
          payeeId: beta.id,
          defaultCategoryId: beta.defaultCategoryId,
          topCategoryId: beta.stats?.topCategoryId,
          defaultTagIds: beta.defaultTagIds,
          defaultLocation: beta.defaultLocation,
        },
      ],
    ]);
    await view.setProps({ modelValue: beta.id });
    await vi.waitFor(() => expect(search()).toBeNull());
    await vi.waitFor(() => expect(document.activeElement).toBe(trigger()));
    expect(trigger().textContent).toContain(beta.name);

    trigger().click();
    await vi.waitFor(() => expect(search()?.value).toBe(''));
    await vi.waitFor(() => expect(names()).toEqual([ordinary.name]));
    expect(view.emitted('update:modelValue')).toHaveLength(1);
    expect(view.emitted('payee-selected')).toHaveLength(1);
    expect(vi.mocked(loadPayees).mock.calls.map(([query]) => query?.q)).toEqual([undefined, 'alpha', 'beta']);
    expect(loadPayeesByAccount).not.toHaveBeenCalled();
  } finally {
    view.unmount();
    prior.resolve([]);
    latest.resolve([]);
    client.clear();
    if (previousScroll) Object.defineProperty(HTMLElement.prototype, 'scrollIntoView', previousScroll);
    else Reflect.deleteProperty(HTMLElement.prototype, 'scrollIntoView');
  }
});
