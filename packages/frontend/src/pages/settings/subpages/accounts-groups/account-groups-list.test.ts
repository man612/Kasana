// @vitest-environment jsdom
import { updateAccountGroup } from '@/api/account-groups';
import { VUE_QUERY_CACHE_KEYS } from '@/common/const';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { afterEach, expect, it, vi } from 'vitest';
import { createI18n } from 'vue-i18n';

import AccountGroupsList from './list.vue';
import { makeGroup } from './test-fixtures';

vi.mock('@/api/account-groups', () => ({ updateAccountGroup: vi.fn() }));
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({ addSuccessNotification: vi.fn(), addErrorNotification: vi.fn() }),
}));
vi.mock('@/composable/data-queries/account-groups', async () => {
  const { ref } = await import('vue');
  return {
    useAccountGroupsQuery: () => ({
      data: ref([
        makeGroup({ id: 'synthetic-a', name: 'Alpha fixture' }),
        makeGroup({ id: 'synthetic-b', name: 'Beta fixture' }),
      ]),
      isPending: ref(false),
      isError: ref(false),
      isFetching: ref(false),
      refetch: vi.fn(),
    }),
  };
});
vi.mock('@/composable/use-base-balance-totals', async () => {
  const { ref } = await import('vue');
  return {
    useBaseBalanceTotals: () => ({
      baseCurrencyCode: ref(null),
      sumBaseBalance: () => ({ total: 0, isApprox: false }),
    }),
  };
});
vi.mock('@/stores/accounts', async () => {
  const { defineStore } = await import('pinia');
  const { ref } = await import('vue');
  return { useAccountsStore: defineStore('synthetic-group-toolbar-accounts', () => ({ accounts: ref([]) })) };
});

const cleanups: (() => void)[] = [];
const textKey = 'settings.accountGroups.organize';
const organize = textKey + '.button';
const save = textKey + '.save';
const cancel = 'common.actions.cancel';
afterEach(() => {
  cleanups.splice(0).forEach((dispose) => dispose());
  vi.unstubAllGlobals();
  vi.resetAllMocks();
});

function setup({ touch }: { touch: boolean }) {
  vi.stubGlobal(
    'matchMedia',
    vi.fn((media: string) =>
      Object.assign(new EventTarget(), {
        matches: media === '(pointer: coarse)' && touch,
        media,
      }),
    ),
  );
  vi.stubGlobal(
    'ResizeObserver',
    class {
      observe() {}
      unobserve() {}
      disconnect() {}
    },
  );
  const queryClient = new QueryClient();
  const invalidate = vi.spyOn(queryClient, 'invalidateQueries');
  const wrapper = mount(AccountGroupsList, {
    attachTo: document.body,
    global: {
      plugins: [
        createPinia(),
        [VueQueryPlugin, { queryClient }],
        createI18n({ legacy: false, locale: 'en', missingWarn: false }),
      ],
      stubs: {
        GroupLogo: true,
        GroupRowMenu: true,
        DesktopOnlyTooltip: { template: '<span><slot /></span>' },
        CreateAccountGroupDialog: true,
        GroupAccountRow: true,
      },
    },
  });
  cleanups.push(() => {
    wrapper.unmount();
    queryClient.clear();
  });
  const byText = (label: string) => {
    const button = wrapper.findAll<HTMLButtonElement>('button').find((candidate) => candidate.text() === label);
    if (!button) throw new Error(`Missing action ${label}`);
    return button;
  };
  return { wrapper, byText, invalidate };
}

it('keeps coarse-pointer users out of organize mode', () => {
  const { wrapper } = setup({ touch: true });
  expect(wrapper.text()).not.toContain(organize);
  expect(wrapper.find('[draggable="true"]').exists()).toBe(false);
  expect(updateAccountGroup).not.toHaveBeenCalled();
});

it('keeps native drop target and row queue, renders the same pending actions, and commits only on save', async () => {
  const pending = Promise.withResolvers<void>();
  vi.mocked(updateAccountGroup).mockReturnValueOnce(pending.promise);
  const { wrapper, byText, invalidate } = setup({ touch: false });
  await byText(organize).trigger('click');
  expect(wrapper.text()).toContain(textKey + '.hint');
  expect(byText(save).element.disabled).toBe(true);

  const [alpha, beta] = wrapper.findAll('[draggable="true"]');
  expect(alpha?.text()).toContain('Alpha fixture');
  expect(beta?.text()).toContain('Beta fixture');
  const dataTransfer = { setData: vi.fn(), effectAllowed: '', dropEffect: '' };
  alpha!.element.dispatchEvent(
    Object.assign(new Event('dragstart', { bubbles: true, cancelable: true }), { dataTransfer }),
  );
  await vi.waitFor(() => expect(wrapper.text()).toContain(textKey + '.dropErrors.alreadyTopLevel'));
  expect(dataTransfer.setData).toHaveBeenCalledExactlyOnceWith('text/plain', 'synthetic-a');

  const over = Object.assign(new Event('dragover', { bubbles: true, cancelable: true }), { dataTransfer });
  beta!.element.dispatchEvent(over);
  expect(over.defaultPrevented).toBe(true);
  beta!.element.dispatchEvent(new Event('drop', { bubbles: true, cancelable: true }));
  await flushPromises();
  expect(
    wrapper
      .findAll('[draggable="true"]')
      .map((row) => row.text())
      .map((value) => value.includes('Alpha fixture')),
  ).toEqual([false, true]);
  expect(updateAccountGroup).not.toHaveBeenCalled();
  const queue = byText(textKey + '.movesCount');
  await queue.trigger('click');
  await vi.waitFor(() => expect(document.body.textContent).toContain('Alpha fixture→ Beta fixture'));
  expect(queue.attributes('aria-expanded')).toBe('true');

  await byText(save).trigger('click');
  await flushPromises();
  expect(updateAccountGroup).toHaveBeenCalledExactlyOnceWith({
    groupId: 'synthetic-a',
    updates: { parentGroupId: 'synthetic-b' },
  });
  expect(byText(cancel).element.disabled).toBe(true);
  expect(byText(save).element.disabled).toBe(true);
  expect(wrapper.find('[draggable="true"]').exists()).toBe(false);
  expect(invalidate).not.toHaveBeenCalled();

  pending.resolve();
  await flushPromises();
  expect(invalidate).toHaveBeenCalledWith({ queryKey: VUE_QUERY_CACHE_KEYS.accountGroups });
  expect(invalidate).toHaveBeenCalledWith({ queryKey: VUE_QUERY_CACHE_KEYS.accountGroupForAccount });
  expect(byText(organize).exists()).toBe(true);
  expect(wrapper.text()).not.toContain(textKey + '.movesCount');
  expect(updateAccountGroup).toHaveBeenCalledTimes(1);
});
