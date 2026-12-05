import { TRANSACTION_TYPES } from '@bt/shared/types';
import { buildSystemExpenseTransaction, buildSystemIncomeTransaction } from '@tests/mocks';
import { mount } from '@vue/test-utils';
import { afterEach, describe, expect, it } from 'vitest';
import { defineComponent, h } from 'vue';

import LinkTransactionSection from './link-transaction-section.vue';

const DialogStub = defineComponent({
  props: { open: Boolean },
  emits: ['update:open'],
  setup:
    (_, { slots }) =>
    () =>
      h('section', [slots.trigger?.(), slots.default?.()]),
});
const RecordListStub = defineComponent({
  props: ['transactionType', 'originTransactionId', 'originAmount', 'originAccountId'],
  emits: ['select'],
  setup: () => () => h('div', { 'data-testid': 'record-list' }),
});
const LinkedRowStub = defineComponent({
  props: ['transaction', 'disabled', 'removeLabel'],
  emits: ['remove'],
  setup:
    (props, { emit }) =>
    () =>
      h('button', { disabled: props.disabled, onClick: () => emit('remove') }, 'remove'),
});
const LabelStub = defineComponent({
  setup:
    (_, { slots }) =>
    () =>
      h('div', slots.default?.()),
});
const prefix = 'dialogs.manageTransaction.linkSection.';
const cleanups: (() => void)[] = [];
afterEach(() => cleanups.splice(0).forEach((dispose) => dispose()));

function setup(overrides: Partial<InstanceType<typeof LinkTransactionSection>['$props']> = {}) {
  const wrapper = mount(LinkTransactionSection, {
    props: {
      isTransferTx: true,
      isFormCreation: false,
      transactionType: TRANSACTION_TYPES.expense,
      disabled: false,
      ...overrides,
    },
    global: {
      mocks: { $t: (key: string) => key },
      stubs: {
        ResponsiveDialog: DialogStub,
        TransferRecordsList: RecordListStub,
        LinkedTransactionRow: LinkedRowStub,
        FieldLabel: LabelStub,
      },
    },
  });
  cleanups.push(() => wrapper.unmount());
  const button = (key: string) => wrapper.findAll('button').find((b) => b.text() === prefix + key);
  return { wrapper, button };
}

describe('transaction linking component contract', () => {
  it.each([TRANSACTION_TYPES.expense, TRANSACTION_TYPES.income])(
    'offers the opposite direction and preserves the candidate filter (%s)',
    (transactionType) => {
      const { wrapper, button } = setup({
        transactionType,
        originTransactionId: 'origin',
        originAccountId: 'account',
        originAmount: 123,
      });
      expect(button('linkButton')?.exists()).toBe(true);
      expect(button('unlinkButton')).toBeUndefined();
      expect(wrapper.getComponent(RecordListStub).props()).toMatchObject({
        transactionType:
          transactionType === TRANSACTION_TYPES.expense ? TRANSACTION_TYPES.income : TRANSACTION_TYPES.expense,
        originTransactionId: 'origin',
        originAccountId: 'account',
        originAmount: 123,
      });
    },
  );
  it('selects a candidate, emits the exact model, and displays the chosen row until removed', async () => {
    const { wrapper, button } = setup();
    const candidate = buildSystemIncomeTransaction();
    wrapper.getComponent(RecordListStub).vm.$emit('select', candidate);
    expect(wrapper.emitted('update:linkedTransaction')).toEqual([[candidate]]);
    await wrapper.setProps({ linkedTransaction: candidate });
    expect(button('linkButton')).toBeUndefined();
    expect(button('unlinkButton')).toBeUndefined();
    expect(wrapper.getComponent(LinkedRowStub).props('transaction')).toEqual(candidate);
    await wrapper.getComponent(LinkedRowStub).get('button').trigger('click');
    expect(wrapper.emitted('update:linkedTransaction')?.at(-1)).toEqual([null]);
  });
  it('shows only unlink for a persisted pair and emits unlink on request', async () => {
    const { wrapper, button } = setup({ oppositeTransaction: buildSystemExpenseTransaction() });
    expect(button('linkButton')).toBeUndefined();
    expect(button('unlinkButton')?.exists()).toBe(true);
    await button('unlinkButton')!.trigger('click');
    expect(wrapper.emitted('unlink')).toEqual([[]]);
  });
  it.each([{ isFormCreation: true }, { isTransferTx: false }])(
    'does not expose link or unlink in an ineligible form (%j)',
    (props) => {
      const { button } = setup(props);
      expect(button('linkButton')).toBeUndefined();
      expect(button('unlinkButton')).toBeUndefined();
    },
  );
  it('disables linking and unlinking while the form is blocked', async () => {
    const { wrapper, button } = setup({ disabled: true });
    expect(button('linkButton')?.attributes('disabled')).toBeDefined();
    await wrapper.setProps({ oppositeTransaction: buildSystemIncomeTransaction() });
    expect(button('unlinkButton')?.attributes('disabled')).toBeDefined();
    await button('unlinkButton')!.trigger('click');
    expect(wrapper.emitted('unlink')).toBeUndefined();
  });
});
