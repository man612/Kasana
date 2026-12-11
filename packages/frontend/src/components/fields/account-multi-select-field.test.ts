import type { GroupedAccountsGroup } from '@/composable/use-grouped-accounts';
import type { AccountModel } from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { computed, defineComponent, h, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import AccountMultiSelectField from './account-multi-select-field.vue';

const state = vi.hoisted(() => ({ load: vi.fn() }));
vi.mock('@/composable/use-grouped-accounts', () => ({ useGroupedAccounts: state.load }));
vi.mock('@/components/common/account-logo.vue', () => ({ default: { template: '<span />' } }));

const account = (id: string, name: string, currencyCode: string): AccountModel =>
  ({ id, name, currencyCode }) as AccountModel;
const idr = account('a', 'Wallet', 'IDR');
const usd = account('b', 'Travel', 'USD');
const excluded = account('c', 'Not offered', 'EUR');
const cleanup: Array<() => void> = [];
afterEach(() => cleanup.splice(0).forEach((dispose) => dispose()));

// Render the real row template in both section shapes without a teleported popover.
// Listbox and popover keyboard integration remain covered at the browser boundary.
const SlotShell = defineComponent({
  setup:
    (_, { slots }) =>
    () =>
      h('div', slots.default?.()),
});
const Row = defineComponent({
  props: { value: { type: String, required: true } },
  emits: ['toggle'],
  setup:
    (props, { slots, emit }) =>
    () =>
      h('button', { type: 'button', 'data-row': props.value, onClick: () => emit('toggle') }, slots.default?.()),
});

function setup(grouped: boolean) {
  const groups = ref<GroupedAccountsGroup[]>(grouped ? [{ id: 'g', name: 'Bank', accounts: [idr, usd] }] : []);
  const ungroupedAccounts = ref(grouped ? [excluded] : [idr, usd, excluded]);
  state.load.mockReturnValue({ groups, ungroupedAccounts, isLoading: computed(() => false) });
  const wrapper = mount(AccountMultiSelectField, {
    props: { modelValue: ['a'], filterAccounts: (a) => a.id !== 'c' },
    global: {
      plugins: [
        createI18n({ legacy: false, locale: 'en', missingWarn: false, fallbackWarn: false, messages: { en: {} } }),
      ],
      stubs: {
        MultiSelectField: SlotShell,
        ScrollArea: SlotShell,
        ListboxContent: SlotShell,
        Collapsible: SlotShell,
        CollapsibleContent: SlotShell,
        MultiSelectItem: Row,
        Checkbox: true,
      },
    },
  });
  cleanup.push(() => wrapper.unmount());
  return wrapper;
}

describe('account multi-select shared row', () => {
  it.each([false, true])('keeps eligibility, currency and toggle payload in grouped=%s', async (grouped) => {
    const wrapper = setup(grouped);
    const a = wrapper.get('[data-row="a"]');
    const b = wrapper.get('[data-row="b"]');
    expect(wrapper.find('[data-row="c"]').exists()).toBe(false);
    expect(a.text()).toBe('Wallet');
    expect(b.text()).toContain('USD');
    expect(a.classes()).toContain(grouped ? 'pl-8' : 'px-2');
    await b.trigger('click');
    expect(wrapper.emitted('update:model-value')).toEqual([[['a', 'b']]]);
    await wrapper.setProps({ modelValue: ['a', 'b'] });
    await a.trigger('click');
    expect(wrapper.emitted('update:model-value')?.at(-1)).toEqual([['b']]);
  });
});
