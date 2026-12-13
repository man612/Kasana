import { type PayeeWithStats } from '@/api/payees';
import { ApiErrorResponseError } from '@/js/errors';
import { ROUTES_NAMES } from '@/routes/constants';
import { API_ERROR_CODES, CATEGORIZATION_MODE, type PayeeAliasModel, type RecordId } from '@bt/shared/types';
import { flushPromises, mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { computed, nextTick, reactive, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import PayeeDetail from './detail.vue';

const mocks = vi.hoisted(() => ({
  query: vi.fn(),
  baseCurrency: vi.fn(),
  route: vi.fn(),
  categories: vi.fn(),
  loadTags: vi.fn(),
  update: vi.fn(),
  applyTags: vi.fn(),
  merge: vi.fn(),
  delete: vi.fn(),
  ignore: vi.fn(),
  createAlias: vi.fn(),
  aliasPending: vi.fn(),
  deleteAlias: vi.fn(),
  refetch: vi.fn(),
  push: vi.fn(),
  notifySuccess: vi.fn(),
  notifyError: vi.fn(),
}));

vi.mock('@/composable/data-queries/payees', async () => {
  const { ref: mutationRef } = await import('vue');
  const useMutation = (mutateAsync: typeof mocks.update) => () => ({ mutateAsync, isPending: mutationRef(false) });
  return {
    usePayee: mocks.query,
    useUpdatePayee: useMutation(mocks.update),
    useApplyPayeeTagsToExisting: useMutation(mocks.applyTags),
    useMergePayees: useMutation(mocks.merge),
    useDeletePayee: useMutation(mocks.delete),
    useDeletePayeeAndIgnore: useMutation(mocks.ignore),
    useCreatePayeeAlias: () => {
      const isPending = mocks.aliasPending();
      return {
        // Model TanStack's synchronous transition to pending before awaiting the mutation.
        mutateAsync: async (payload: { payeeId: string; rawName: string }) => {
          isPending.value = true;
          try {
            return await mocks.createAlias(payload);
          } finally {
            isPending.value = false;
          }
        },
        isPending,
      };
    },
    useDeletePayeeAlias: useMutation(mocks.deleteAlias),
  };
});
vi.mock('@/composable/data-queries/currencies', () => ({ useBaseCurrency: mocks.baseCurrency }));
vi.mock('@/stores/categories/categories', () => ({ useCategoriesStore: mocks.categories }));
vi.mock('@/stores/tags', () => ({ useTagsStore: () => ({ loadTags: mocks.loadTags }) }));
vi.mock('vue-router', async (original) => ({
  ...(await original<typeof import('vue-router')>()),
  useRoute: mocks.route,
  useRouter: () => ({ push: mocks.push }),
}));
vi.mock('@/lib/sentry', () => ({ captureException: vi.fn() }));
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({
    addSuccessNotification: mocks.notifySuccess,
    addErrorNotification: mocks.notifyError,
  }),
}));
vi.mock('@/components/common/brand-logo.vue', () => ({
  default: { name: 'SyntheticBrandLogo', props: ['name', 'initials', 'color'], template: '<i />' },
}));
vi.mock('@/components/common/category-circle.vue', () => ({
  default: { name: 'SyntheticCategoryCircle', props: ['categoryId'], template: '<b />' },
}));
vi.mock('@/components/common/hint-icon.vue', () => ({ default: { template: '<i />' } }));
vi.mock('@/components/lib/ui/tooltip', () => ({ DesktopOnlyTooltip: { template: '<span><slot /></span>' } }));
vi.mock('@/components/fields/category-select-field.vue', () => ({
  default: { props: ['modelValue'], template: '<div />' },
}));
vi.mock('@/components/fields/select-field.vue', () => ({ default: { props: ['modelValue'], template: '<div />' } }));
vi.mock('@/components/fields/tag-select-field.vue', () => ({
  default: { name: 'TagControl', props: ['modelValue'], emits: ['update:modelValue'], template: '<div />' },
}));
vi.mock('@/components/fields/payee-select-field.vue', () => ({
  default: { name: 'PayeeSelect', props: ['excludeId'], emits: ['update:modelValue'], template: '<div />' },
}));
vi.mock('./components/payee-actions-dropdown.vue', () => ({
  default: {
    name: 'PayeeActions',
    props: ['disabled'],
    emits: ['rename', 'merge', 'delete', 'deleteAndIgnore'],
    template: '<i />',
  },
}));
vi.mock('./components/payee-form-dialog.vue', () => ({
  default: { name: 'RenameDialog', props: ['open', 'payee'], template: '<i />' },
}));
vi.mock('./components/payee-logo-picker.vue', () => ({
  default: {
    name: 'LogoDialog',
    props: ['open', 'payeeId', 'payeeName', 'currentColor', 'currentInitials', 'currentDomain'],
    template: '<i />',
  },
}));
vi.mock('./components/payee-default-location-field.vue', () => ({ default: { template: '<i />' } }));
vi.mock('./components/payee-transactions-dialog.vue', () => ({
  default: {
    name: 'TransactionDialog',
    props: ['open', 'payeeId', 'payeeName'],
    emits: ['update:open'],
    template: '<i />',
  },
}));
vi.mock('@/components/common/responsive-dialog.vue', () => ({
  default: { props: ['open'], template: '<section v-if="open"><slot name="title" /><slot /></section>' },
}));
vi.mock('@/components/common/responsive-alert-dialog.vue', () => ({
  default: {
    name: 'ConfirmDialog',
    props: ['open', 'confirmLabel'],
    emits: ['confirm'],
    template: '<section v-if="open"><slot name="title" /></section>',
  },
}));

const uuid = (index: number): RecordId => `00000000-0000-4000-8000-${String(index).padStart(12, '0')}` as RecordId;
const payeeId = uuid(1);
const nextPayeeId = uuid(2);
const categoryId = uuid(3);
const defaultTagId = uuid(4);
const date = new Date('2026-01-02T12:00:00.000Z');

const alias = (i: number, name: string, isCanonical: boolean): PayeeAliasModel => ({
  id: uuid(i),
  payeeId,
  rawName: name,
  normalizedName: name.toLowerCase(),
  isCanonical,
  createdAt: date,
});
const canonical = alias(10, 'Synthetic canonical', true);
const alternate = alias(11, 'Synthetic alternate', false);

const payee: PayeeWithStats = {
  id: payeeId,
  name: 'Synthetic payee',
  normalizedName: 'synthetic payee',
  userId: 1,
  defaultCategoryId: null,
  categorizationMode: CATEGORIZATION_MODE.enforce,
  defaultTagIds: [defaultTagId],
  defaultLocation: null,
  logoSource: null,
  logoDomain: null,
  logoColor: '#102030',
  logoInitials: 'SP',
  logoIcon: null,
  logoImageId: null,
  aliases: [canonical, alternate],
  updatedAt: date,
  createdAt: date,
  stats: {
    payeeId,
    transactionCount: 5,
    netFlowRef: 1234.56,
    topCategoryId: categoryId,
    firstSeenAt: date,
    lastSeenAt: date,
  },
};

const mutations = [
  mocks.update,
  mocks.applyTags,
  mocks.merge,
  mocks.delete,
  mocks.ignore,
  mocks.createAlias,
  mocks.deleteAlias,
];
const cleanups: Array<() => void> = [];
afterEach(() => cleanups.splice(0).forEach((dispose) => dispose()));
beforeEach(() => {
  vi.resetAllMocks();
  for (const mutate of mutations) mutate.mockResolvedValue(undefined);
  mocks.applyTags.mockResolvedValue({ updatedTransactionsCount: 2 });
});

function fixture() {
  const byId = ref<Partial<Record<RecordId, PayeeWithStats>>>({ [payeeId]: payee });
  const route = reactive({ params: { id: payeeId } });
  const base = ref<{ currencyCode: string }>();
  mocks.route.mockReturnValue(route);
  mocks.baseCurrency.mockReturnValue({ data: base });
  const aliasPending = ref(false);
  mocks.aliasPending.mockReturnValue(aliasPending);
  mocks.query.mockImplementation(({ id }: { id: Readonly<{ value: RecordId }> }) => ({
    data: computed(() => byId.value[id.value]),
    refetch: mocks.refetch,
  }));
  mocks.categories.mockReturnValue(
    reactive({ formattedCategories: ref([]), categoriesMap: ref({ [categoryId]: { name: 'Synthetic category' } }) }),
  );
  const i18n = createI18n({
    legacy: false,
    locale: 'en-US',
    missingWarn: false,
    fallbackWarn: false,
    messages: {
      'en-US': { payees: { detail: { aliasUsedByOtherPayee: 'Already used by {name}' } } },
      'de-DE': {},
    },
  });
  const host = document.createElement('div');
  document.body.append(host);
  const wrapper = mount(PayeeDetail, {
    attachTo: host,
    global: {
      plugins: [i18n],
      stubs: {
        RouterLink: { props: ['to'], template: '<a :data-route="to.name" :data-payee="to.params?.id"><slot /></a>' },
      },
    },
  });
  cleanups.push(() => {
    wrapper.unmount();
    host.remove();
  });
  const button = (key: string) => wrapper.findAll('button').find((entry) => entry.text().includes(key))!;
  const transactionDialog = () => wrapper.findComponent({ name: 'TransactionDialog' });
  const noMutation = () => mutations.forEach((mutate) => expect(mutate).not.toHaveBeenCalled());
  return { byId, route, base, i18n, wrapper, button, transactionDialog, noMutation, aliasPending };
}

const money = (locale: string, currency: string, amount: number) =>
  new Intl.NumberFormat(locale, {
    style: 'currency',
    currency,
    signDisplay: 'always',
    maximumFractionDigits: 0,
  }).format(amount);

describe('payee identity summary and alias projection preserve route authority', () => {
  it('keeps route-bound payee, signed flow and currency, category, and blur-before-transaction-open', async () => {
    const { byId, route, base, i18n, wrapper, button, transactionDialog, noMutation } = fixture();
    expect(mocks.query).toHaveBeenCalledTimes(1);
    expect(mocks.baseCurrency).toHaveBeenCalledTimes(1);
    expect(mocks.loadTags).toHaveBeenCalledTimes(1);
    expect(wrapper.get('a').attributes('data-route')).toBe(ROUTES_NAMES.settingsPayees);
    expect(wrapper.findComponent({ name: 'SyntheticBrandLogo' }).props()).toMatchObject({
      name: 'Synthetic payee',
      initials: 'SP',
      color: '#102030',
    });
    expect(wrapper.findComponent({ name: 'SyntheticCategoryCircle' }).props('categoryId')).toBe(categoryId);
    expect(wrapper.text()).toContain('Synthetic category');
    expect(wrapper.get('.text-app-income-color').text()).toBe(money('en-US', 'USD', 1234.56));

    const openTx = button('payees.columns.transactionCount');
    openTx.element.focus();
    expect(document.activeElement).toBe(openTx.element);
    const beforeOpen = vi.spyOn(openTx.element, 'blur');
    await openTx.trigger('click');
    expect(beforeOpen).toHaveBeenCalledTimes(1);
    expect(document.activeElement).not.toBe(openTx.element);
    expect(transactionDialog().props()).toMatchObject({ open: true, payeeId, payeeName: 'Synthetic payee' });
    transactionDialog().vm.$emit('update:open', false);

    byId.value[nextPayeeId] = {
      ...payee,
      id: nextPayeeId,
      name: 'Synthetic next payee',
      aliases: [],
      stats: { ...payee.stats!, payeeId: nextPayeeId, netFlowRef: -12.75, topCategoryId: null },
    };
    base.value = { currencyCode: 'EUR' };
    i18n.global.locale.value = 'de-DE';
    route.params.id = nextPayeeId;
    await nextTick();
    expect(wrapper.get('h2').text()).toBe('Synthetic next payee');
    expect(wrapper.get('.text-app-expense-color').text()).toBe(money('de-DE', 'EUR', -12.75));
    expect(wrapper.findComponent({ name: 'SyntheticCategoryCircle' }).exists()).toBe(false);
    expect(transactionDialog().props()).toMatchObject({ open: false, payeeId: nextPayeeId });
    expect(mocks.query).toHaveBeenCalledTimes(1);
    noMutation();
  });

  it('suppresses activations with missing records and zero counts while rendering the neutral zero sign', async () => {
    const { byId, wrapper, button, transactionDialog, noMutation } = fixture();
    byId.value[payeeId] = { ...payee, stats: { ...payee.stats!, transactionCount: 0, netFlowRef: 0 } };
    await nextTick();
    const counter = button('payees.columns.transactionCount');
    expect(counter.attributes('disabled')).toBeDefined();
    await counter.trigger('click');
    expect(transactionDialog().props('open')).toBe(false);
    expect(wrapper.text()).toContain(money('en-US', 'USD', 0));
    expect(wrapper.find('.text-app-expense-color,.text-app-income-color').exists()).toBe(false);
    expect(button('payees.detail.applyTagsToExisting')).toBeUndefined();

    byId.value[payeeId] = undefined;
    await nextTick();
    expect(button('payees.columns.transactionCount')).toBeUndefined();
    expect(wrapper.get('[aria-label="payees.logo.change"]').attributes('disabled')).toBeDefined();
    expect(wrapper.findComponent({ name: 'PayeeActions' }).props('disabled')).toBe(true);
    expect(button('payees.detail.addAlias').attributes('disabled')).toBeDefined();
    expect(transactionDialog().props()).toMatchObject({ open: false, payeeId: null });
    noMutation();
  });

  it('retains logo, rename and merge intents, canonical protection, and scoped alias/tag payloads', async () => {
    const { wrapper, button, noMutation } = fixture();
    await wrapper.get('[aria-label="payees.logo.change"]').trigger('click');
    expect(wrapper.findComponent({ name: 'LogoDialog' }).props()).toMatchObject({ open: true, payeeId });
    const menu = wrapper.findComponent({ name: 'PayeeActions' });
    menu.vm.$emit('rename');
    menu.vm.$emit('merge');
    await nextTick();
    expect(wrapper.findComponent({ name: 'RenameDialog' }).props('payee').id).toBe(payeeId);
    expect(wrapper.findComponent({ name: 'PayeeSelect' }).props('excludeId')).toBe(payeeId);
    menu.vm.$emit('delete');
    menu.vm.$emit('deleteAndIgnore');
    await nextTick();
    const confirmations = wrapper.findAllComponents({ name: 'ConfirmDialog' });
    expect(confirmations.map((value) => [value.props('confirmLabel'), value.props('open')])).toEqual([
      ['common.actions.delete', true],
      ['payees.actions.deleteAndIgnore', true],
    ]);
    noMutation();

    const aliases = wrapper.findAll('li');
    expect(aliases.map((entry) => entry.text())).toEqual(['Synthetic canonical', 'Synthetic alternate']);
    expect(aliases[0]?.get('button').attributes('disabled')).toBeDefined();
    await aliases[0]?.get('button').trigger('click');
    expect(mocks.deleteAlias).not.toHaveBeenCalled();
    await aliases[1]?.get('button').trigger('click');
    await flushPromises();
    expect(mocks.deleteAlias).toHaveBeenCalledExactlyOnceWith({ payeeId, aliasId: alternate.id });

    await button('payees.detail.addAlias').trigger('click');
    expect(mocks.createAlias).not.toHaveBeenCalled();
    await wrapper
      .get<HTMLInputElement>('input[placeholder="payees.detail.addAliasPlaceholder"]')
      .setValue(' Synthetic new alias ');
    await button('common.actions.save').trigger('click');
    await flushPromises();
    expect(mocks.createAlias).toHaveBeenCalledExactlyOnceWith({ payeeId, rawName: 'Synthetic new alias' });

    await button('payees.detail.applyTagsToExisting').trigger('click');
    await flushPromises();
    expect(mocks.applyTags).toHaveBeenCalledExactlyOnceWith({ id: payeeId });
    expect(mocks.merge).not.toHaveBeenCalled();
    expect(mocks.delete).not.toHaveBeenCalled();
    expect(mocks.ignore).not.toHaveBeenCalled();
  });

  it('preserves the controlled alias input, native Enter, pending actions, exact conflict link and reset on reopen', async () => {
    const { wrapper, button, noMutation, aliasPending } = fixture();

    await button('payees.detail.addAlias').trigger('click');
    const input = wrapper.get<HTMLInputElement>('input[placeholder="payees.detail.addAliasPlaceholder"]');
    expect(input.element.closest('label')?.textContent).toContain('payees.detail.addAliasInputLabel');
    input.element.focus();
    expect(document.activeElement).toBe(input.element);
    expect(button('common.actions.save').attributes('disabled')).toBeDefined();
    await input.trigger('keydown.enter');
    noMutation();

    await input.setValue('  Synthetic conflicting alias  ');
    expect(button('common.actions.save').attributes('disabled')).toBeUndefined();
    aliasPending.value = true;
    await nextTick();
    expect(button('common.actions.cancel').attributes('disabled')).toBeDefined();
    expect(button('common.actions.save').attributes('disabled')).toBeDefined();
    expect(input.attributes('disabled')).toBeUndefined();
    await input.trigger('keydown.enter');
    noMutation();

    aliasPending.value = false;
    mocks.createAlias.mockRejectedValueOnce(
      new ApiErrorResponseError('conflict', {
        code: API_ERROR_CODES.conflict,
        details: { conflictingPayee: { id: nextPayeeId, name: 'Synthetic conflicting payee' } },
      }),
    );
    await nextTick();
    await input.trigger('keydown.enter');
    await flushPromises();
    expect(mocks.createAlias).toHaveBeenCalledExactlyOnceWith({ payeeId, rawName: 'Synthetic conflicting alias' });
    const link = wrapper.get(`[data-route="${ROUTES_NAMES.settingsPayeeDetail}"]`);
    expect(link.attributes('data-payee')).toBe(nextPayeeId);
    expect(link.text()).toBe('Synthetic conflicting payee');
    expect(link.element.parentElement?.textContent).toContain('Already used by');
    expect(document.activeElement).toBe(input.element);
    expect(mocks.push).not.toHaveBeenCalled();

    await input.setValue('Revised synthetic alias');
    expect(wrapper.find(`[data-route="${ROUTES_NAMES.settingsPayeeDetail}"]`).exists()).toBe(false);
    mocks.createAlias.mockRejectedValueOnce(
      new ApiErrorResponseError('duplicate', { code: API_ERROR_CODES.conflict, message: 'Synthetic duplicate alias' }),
    );
    await button('common.actions.save').trigger('click');
    await flushPromises();
    expect(wrapper.text()).toContain('Synthetic duplicate alias');
    expect(mocks.createAlias.mock.calls).toEqual([
      [{ payeeId, rawName: 'Synthetic conflicting alias' }],
      [{ payeeId, rawName: 'Revised synthetic alias' }],
    ]);

    await button('common.actions.cancel').trigger('click');
    expect(wrapper.find('input[placeholder="payees.detail.addAliasPlaceholder"]').exists()).toBe(false);
    await button('payees.detail.addAlias').trigger('click');
    expect(wrapper.get<HTMLInputElement>('input[placeholder="payees.detail.addAliasPlaceholder"]').element.value).toBe(
      '',
    );
    expect(wrapper.text()).not.toContain('Synthetic duplicate alias');
    expect(mocks.createAlias).toHaveBeenCalledTimes(2);
    for (const mutate of mutations.filter((m) => m !== mocks.createAlias)) expect(mutate).not.toHaveBeenCalled();
  });
});

it('uses one in-flight alias submission across Enter and Save, without changing inner whitespace or alias case', async () => {
  const { wrapper, button, aliasPending } = fixture();
  let finish!: () => void;
  mocks.createAlias.mockImplementationOnce(() => new Promise<void>((resolve) => (finish = resolve)));

  await button('payees.detail.addAlias').trigger('click');
  const input = wrapper.get<HTMLInputElement>('input[placeholder="payees.detail.addAliasPlaceholder"]');
  await input.setValue('   ');
  expect(button('common.actions.save').attributes('disabled')).toBeDefined();
  await input.trigger('keydown.enter');
  expect(mocks.createAlias).not.toHaveBeenCalled();

  await input.setValue('  Synthetic  Alias É  ');
  await input.trigger('keydown.enter');
  expect(aliasPending.value).toBe(true);
  expect(button('common.actions.save').attributes('disabled')).toBeDefined();
  expect(button('common.actions.cancel').attributes('disabled')).toBeDefined();
  await input.trigger('keydown.enter');
  await button('common.actions.save').trigger('click');
  expect(mocks.createAlias).toHaveBeenCalledExactlyOnceWith({ payeeId, rawName: 'Synthetic  Alias É' });
  expect(wrapper.find('input[placeholder="payees.detail.addAliasPlaceholder"]').exists()).toBe(true);
  expect(mocks.notifySuccess).not.toHaveBeenCalled();

  finish();
  await flushPromises();
  expect(mocks.notifySuccess).toHaveBeenCalledExactlyOnceWith('payees.toasts.aliasAdded');
  expect(wrapper.find('input[placeholder="payees.detail.addAliasPlaceholder"]').exists()).toBe(false);
  expect(mocks.deleteAlias).not.toHaveBeenCalled();
  expect(mocks.update).not.toHaveBeenCalled();
});

it('keeps a stale canonical deletion rejection distinct from a generic alias-delete failure', async () => {
  const { wrapper } = fixture();
  const deleteAlternate = wrapper.findAll('li')[1]!.get('button');

  mocks.deleteAlias.mockRejectedValueOnce(
    new ApiErrorResponseError('validation error', { code: API_ERROR_CODES.validationError }),
  );
  await deleteAlternate.trigger('click');
  await flushPromises();
  expect(mocks.notifyError).toHaveBeenCalledExactlyOnceWith('payees.detail.cannotDeleteCanonicalAlias');
  expect(wrapper.findAll('li').map((row) => row.text())).toEqual(['Synthetic canonical', 'Synthetic alternate']);

  mocks.deleteAlias.mockRejectedValueOnce(new Error('Synthetic connection failure'));
  await deleteAlternate.trigger('click');
  await flushPromises();
  expect(mocks.notifyError.mock.calls).toEqual([
    ['payees.detail.cannotDeleteCanonicalAlias'],
    ['payees.errors.generic'],
  ]);
  expect(mocks.deleteAlias.mock.calls).toEqual([
    [{ payeeId, aliasId: alternate.id }],
    [{ payeeId, aliasId: alternate.id }],
  ]);
  expect(mocks.notifySuccess).not.toHaveBeenCalled();
  expect(mocks.delete).not.toHaveBeenCalled();
  expect(mocks.push).not.toHaveBeenCalled();
});
