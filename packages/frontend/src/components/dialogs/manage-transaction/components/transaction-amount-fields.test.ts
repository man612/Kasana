// @vitest-environment jsdom
import { SYSTEM_CURRENCIES } from '@tests/mocks';
import { mount } from '@vue/test-utils';
import { afterEach, expect, it, vi } from 'vitest';
import { defineComponent, h, nextTick, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import FormRow from './form-row.vue';
import TransactionDestinationAmount from './transaction-destination-amount.vue';
import TransactionOriginalAmount from './transaction-original-amount.vue';
import TransactionSourceAmount from './transaction-source-amount.vue';

const i18n = () =>
  createI18n({
    legacy: false,
    locale: 'en',
    messages: {
      en: {
        kasana: { optionalFields: { removeNamed: 'Remove {name}', originalAmount: 'Original amount' } },
        dialogs: {
          manageTransaction: {
            form: {
              amountLabel: 'Amount',
              originalAmountLabel: 'Original amount',
              targetAmountLabel: 'Destination amount',
              targetAmountHelp: 'Destination currency',
              paymentLegs: { amountLockedHint: 'Total across accounts' },
            },
          },
          loanPayment: { preAnchorHint: 'Pre-anchor payment', overdrawWarning: 'Overdraw: {account}' },
        },
      },
    },
  });

afterEach(() => {
  document.body.replaceChildren();
});

it('retains the native source autofocus, date label slot, decimal input/caret, and exact blur/selection entrypoints', async () => {
  const dayClick = vi.fn();
  const touched = vi.fn();
  const amount = ref<number | null>(null);
  const sourceRef = ref<InstanceType<typeof TransactionSourceAmount> | null>(null);
  const host = defineComponent(
    () => () =>
      h(
        TransactionSourceAmount,
        {
          ref: sourceRef,
          amount: amount.value,
          'onUpdate:amount': (value) => (amount.value = value),
          onBlur: touched,
          disabled: false,
          currencyCode: 'IDR',
          isMultiAccount: false,
          autofocus: true,
          isPreAnchorLoanPayment: false,
          wouldOverdrawLoanSource: false,
          accountName: '',
        },
        { date: () => h('button', { type: 'button', onClick: dayClick }, 'Fixture date') },
      ),
  );
  const view = mount(host, { attachTo: document.body, global: { plugins: [i18n()] } });
  try {
    const stack = view.get('[data-testid="transaction-amount-date-stack"]');
    const input = stack.get('input').element;
    expect(document.activeElement).toBe(input);
    expect(input.inputMode).toBe('decimal');
    expect(stack.get('.field-label').element.tagName).toBe('DIV');
    expect(stack.text()).toContain('Rp');
    expect(stack.get('button').text()).toBe('Fixture date');
    await stack.get('button').trigger('click');
    expect(dayClick).toHaveBeenCalledTimes(1);

    input.value = '1234,50';
    input.setSelectionRange(7, 7);
    input.dispatchEvent(new Event('input', { bubbles: true }));
    // Immediate formatting is part of the native input's edit contract.
    expect(input.value).toBe('1.234,50');
    expect(amount.value).toBe(1234.5);
    await nextTick();
    expect(input.selectionStart).toBe(8);
    expect(input.value).toBe('1.234,50');
    input.blur();
    expect(touched).toHaveBeenCalledTimes(1);
    sourceRef.value?.focus();
    sourceRef.value?.select();
    expect(document.activeElement).toBe(input);
    expect(input.selectionStart).toBe(0);
    expect(input.selectionEnd).toBe(8);
  } finally {
    view.unmount();
  }
});

it('updates total, error, currency and loan notices without remounting or silently assigning the source amount', async () => {
  const view = mount(TransactionSourceAmount, {
    attachTo: document.body,
    props: {
      amount: 0,
      disabled: false,
      currencyCode: 'USD',
      isMultiAccount: false,
      autofocus: false,
      errorMessage: 'Bad amount',
      isPreAnchorLoanPayment: true,
      wouldOverdrawLoanSource: true,
      accountName: 'Synthetic loan',
    },
    global: { plugins: [i18n()] },
  });
  try {
    const input = view.get('input').element;
    expect(input.value).toBe('0');
    expect(document.activeElement).not.toBe(input);
    expect(view.text()).toContain('USD');
    expect(view.text()).toContain('Bad amount');
    expect(view.text()).toContain('Pre-anchor payment');
    expect(view.text()).toContain('Overdraw: Synthetic loan');
    await view.setProps({
      amount: 12.25,
      currencyCode: 'IDR',
      isMultiAccount: true,
      isPreAnchorLoanPayment: false,
      wouldOverdrawLoanSource: false,
    });
    expect(view.get('input').element).toBe(input);
    expect(input.disabled).toBe(true);
    expect(input.title).toBe('Total across accounts');
    expect(input.value).toBe('12,25');
    expect(view.text()).toContain('Rp');
    expect(view.text()).not.toMatch(/Pre-anchor|Overdraw|USD/);
    // Animated errors keep their previous text hidden until their collapse settles.
    expect(view.find('[role=alert]').exists()).toBe(false);
    expect(view.get('p[aria-hidden=true]').text()).toBe('Bad amount');
    expect(view.emitted('update:amount')).toBeUndefined();
    expect(view.emitted('blur')).toBeUndefined();

    await view.setProps({ isMultiAccount: false, amount: null });
    expect(input.disabled).toBe(false);
    expect(input.value).toBe('');
    expect(input.title).toBe('');
    expect(view.text()).toContain('Bad amount');
  } finally {
    view.unmount();
  }
});

it('uses the same native destination amount/control in both slot structures, preserving amount on replacement', async () => {
  const target = ref<number | null | undefined>(undefined);
  const destination = ref<'account' | 'loan' | 'portfolio'>('account');
  const visible = ref(true);
  const code = ref<string | undefined>('USD');
  const disabled = ref(false);
  const touchTarget = vi.fn();
  const targetRef = ref<InstanceType<typeof TransactionDestinationAmount> | null>(null);
  const control = () =>
    h(TransactionDestinationAmount, {
      ref: targetRef,
      amount: target.value,
      currencyCode: code.value,
      disabled: disabled.value,
      errorMessage: 'Insufficient amount',
      'onUpdate:amount': (value) => (target.value = value),
      onBlur: touchTarget,
    });
  const host = defineComponent(
    () => () =>
      h('section', [
        h('div', { id: 'account-grid' }, [
          h('button', { type: 'button' }, 'Fixture account'),
          visible.value && destination.value === 'account' ? h('div', [h('div', [control()])]) : null,
        ]),
        h('div', { id: 'destination-bottom' }, [
          visible.value && destination.value === 'loan' ? h(FormRow, {}, { default: () => control() }) : null,
        ]),
      ]),
  );
  const view = mount(host, { attachTo: document.body, global: { plugins: [i18n()], stubs: ['HintIcon'] } });
  try {
    const accountField = view.get<HTMLInputElement>('#account-grid input');
    expect(view.get('#account-grid').element.children).toHaveLength(2);
    expect(view.find('#destination-bottom input').exists()).toBe(false);
    expect(accountField.element.inputMode).toBe('decimal');
    expect(accountField.element.value).toBe('');
    expect(view.text()).toContain('Destination amount');
    expect(view.text()).toContain('USD');
    expect(view.text()).toContain('Insufficient amount');
    targetRef.value?.focus();
    expect(document.activeElement).toBe(accountField.element);
    await accountField.setValue('0');
    expect(target.value).toBe(0);
    accountField.element.blur();
    expect(touchTarget).toHaveBeenCalledTimes(1);

    destination.value = 'loan';
    code.value = 'IDR';
    await nextTick();
    const otherField = view.get<HTMLInputElement>('#destination-bottom input');
    expect(accountField.element.isConnected).toBe(false);
    expect(view.find('#account-grid input').exists()).toBe(false);
    expect(view.get('#destination-bottom .mb-3\\.5').element.children).toHaveLength(2);
    expect(otherField.element.value).toBe('0');
    expect(view.text()).toContain('Rp');
    expect(view.text()).not.toContain('USD');
    expect(document.activeElement).not.toBe(otherField.element);
    targetRef.value?.focus();
    expect(document.activeElement).toBe(otherField.element);

    code.value = undefined;
    disabled.value = true;
    await nextTick();
    expect(view.get<HTMLInputElement>('#destination-bottom input').element).toBe(otherField.element);
    expect(otherField.element.disabled).toBe(true);
    expect(view.text()).not.toContain('Rp');
    destination.value = 'portfolio';
    await nextTick();
    expect(view.find('input').exists()).toBe(false);
    expect(targetRef.value).toBeNull();
    expect(target.value).toBe(0);

    visible.value = false;
    destination.value = 'account';
    await nextTick();
    expect(view.find('input').exists()).toBe(false);
  } finally {
    view.unmount();
  }
});

it('keeps the optional original amount pair and reveal/removal/suggestion requests in the host', async () => {
  const currencies = SYSTEM_CURRENCIES.slice(0, 2);
  const date = new Date('2026-07-10T12:00:00Z');
  const optionLabel = vi.fn(() => 'Fixture currency');
  const capture = vi.fn();
  const AmountWithCurrencyField = defineComponent({
    props: ['amount', 'currency', 'currencies', 'optionLabel', 'suggestVisible', 'suggestedAmount', 'suggestedDate'],
    emits: ['update:amount', 'update:currency', 'apply-suggestion'],
    setup(props, { slots, emit }) {
      return () => {
        capture({ ...props });
        return h('section', [
          h('button', { onClick: () => emit('update:amount', 0) }, 'Set zero'),
          h('button', { onClick: () => emit('update:currency', currencies[1]) }, 'Change currency'),
          h('button', { onClick: () => emit('apply-suggestion') }, 'Apply suggestion'),
          slots['label-right']?.(),
        ]);
      };
    },
  });
  const view = mount(TransactionOriginalAmount, {
    props: {
      amount: undefined,
      currency: currencies[0],
      visible: false,
      disabled: false,
      currencies,
      optionLabel,
      suggestVisible: true,
      suggestedAmount: 14.25,
      suggestedDate: date,
      removeLabelKey: 'kasana.optionalFields.originalAmount',
    },
    global: {
      plugins: [i18n()],
      stubs: {
        AmountWithCurrencyField,
        transition: false,
      },
    },
  });
  try {
    expect(view.find('[data-optional-field="originalAmount"]').exists()).toBe(false);
    await view.setProps({ visible: true });
    const field = view.get('[data-optional-field="originalAmount"]');
    await vi.waitFor(() =>
      expect(view.emitted('after-enter')?.[0]?.[0]).toBe(field.element.closest('.lajur-flow-row')),
    );
    expect(capture).toHaveBeenCalledWith({
      amount: undefined,
      currency: currencies[0],
      currencies,
      optionLabel,
      suggestVisible: true,
      suggestedAmount: 14.25,
      suggestedDate: date,
    });
    await view.findAll('button')[0]!.trigger('click');
    await view.findAll('button')[1]!.trigger('click');
    await view.findAll('button')[2]!.trigger('click');
    await view.get('[aria-label="Remove Original amount"]').trigger('click');
    expect(view.emitted('update:amount')).toEqual([[0]]);
    expect(view.emitted('update:currency')).toEqual([[currencies[1]]]);
    expect(view.emitted('apply-suggestion')).toEqual([[]]);
    expect(view.emitted('remove')).toEqual([[]]);
    await view.setProps({ disabled: true });
    expect(view.get('[aria-label="Remove Original amount"]').attributes('disabled')).toBeDefined();
    await view.get('[aria-label="Remove Original amount"]').trigger('click');
    expect(view.emitted('remove')).toHaveLength(1);
    await view.setProps({ visible: false });
    await vi.waitFor(() => expect(view.find('[data-optional-field="originalAmount"]').exists()).toBe(false));
    expect(view.emitted('update:amount')).toHaveLength(1);
    expect(view.emitted('update:currency')).toHaveLength(1);
  } finally {
    view.unmount();
  }
});
