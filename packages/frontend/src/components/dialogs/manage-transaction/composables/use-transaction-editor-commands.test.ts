// @vitest-environment jsdom
import { TRANSACTION_TRANSFER_NATURE } from '@bt/shared/types';
import { ACCOUNTS, uah2AccountName, uahAccountName } from '@tests/mocks';
import { mount } from '@vue/test-utils';
import { afterEach, expect, it, vi } from 'vitest';
import { Teleport, defineComponent, h, nextTick, ref } from 'vue';

import { FORM_TYPES, type UI_FORM_STRUCT } from '../types';
import { useTransactionEditorCommands } from './use-transaction-editor-commands';

const { openCreateTransactionDialog } = vi.hoisted(() => ({ openCreateTransactionDialog: vi.fn() }));
vi.mock('@/composable/global-state/create-transaction-dialog', () => ({ openCreateTransactionDialog }));

afterEach(() => {
  vi.useRealTimers();
  vi.clearAllMocks();
  document.body.replaceChildren();
});

const key = (target: EventTarget, init: KeyboardEventInit) => {
  const event = new KeyboardEvent('keydown', { bubbles: true, cancelable: true, ...init });
  target.dispatchEvent(event);
  return event;
};

const setupEditor = () => {
  const sourceAccount = ACCOUNTS.find((account) => account.name === uahAccountName)!;
  const destinationAccount = ACCOUNTS.find((account) => account.name === uah2AccountName)!;
  const form = ref<UI_FORM_STRUCT>({
    account: sourceAccount,
    amount: 12.25,
    time: new Date('2024-01-01T12:00:00Z'),
    category: null,
    paymentType: null,
    note: 'Synthetic duplicate',
    type: FORM_TYPES.expense,
    refundedByTxs: undefined,
    refundsTx: undefined,
    tagIds: ['synthetic-tag'],
  });
  const isFormCreation = ref(false);
  const isMutable = ref(true);
  const hasPrepopulated = ref(true);
  const isFormFieldsDisabled = ref(false);
  const isCreateMoreAvailable = ref(true);
  const hasLockedLeg = ref(false);
  const isSourceEligible = ref(true);
  const getDuplicateCandidate = vi.fn(() => ({
    transferNature:
      form.value.type === FORM_TYPES.transfer
        ? TRANSACTION_TRANSFER_NATURE.common_transfer
        : TRANSACTION_TRANSFER_NATURE.not_transfer,
    form: form.value,
    transferDestinationType: 'account' as const,
    hasLockedLeg: hasLockedLeg.value,
    hasOppositeTransaction: true,
    sourceAccounts: isSourceEligible.value ? [sourceAccount] : [],
    plannedAccounts: [sourceAccount],
    destinationAccounts: [destinationAccount],
  }));
  const order: string[] = [];
  const handOffToNextEntry = vi.fn(() => order.push('handoff'));
  const closeModal = vi.fn(() => order.push('close'));
  openCreateTransactionDialog.mockImplementation(() => order.push('open'));
  const submitCreateMore = vi.fn();
  const onTemplateKeydown = vi.fn();
  let commands!: ReturnType<typeof useTransactionEditorCommands>;
  const host = defineComponent(() => {
    commands = useTransactionEditorCommands({
      form,
      isFormCreation,
      isMutable,
      hasPrepopulated,
      isFormFieldsDisabled,
      isCreateMoreAvailable,
      getDuplicateCandidate,
      handOffToNextEntry,
      closeModal,
      submitCreateMore,
      onTemplateKeydown,
    });
    return () =>
      h('form', { onKeydown: commands.onKeydown }, [
        h('input', { id: 'editor-input' }),
        h(Teleport, { to: document.body }, h('button', { id: 'portaled-picker', type: 'button' })),
        h('button', { id: 'confirm-duplicate', type: 'button', onClick: commands.duplicate }),
      ]);
  });
  const view = mount(host, { attachTo: document.body });
  return {
    view,
    commands,
    form,
    isFormCreation,
    isMutable,
    hasPrepopulated,
    isFormFieldsDisabled,
    isCreateMoreAvailable,
    isSourceEligible,
    hasLockedLeg,
    destinationAccount,
    getDuplicateCandidate,
    onTemplateKeydown,
    submitCreateMore,
    handOffToNextEntry,
    closeModal,
    order,
  };
};

it('routes Ctrl/Cmd+D from a real portaled child, preserving unavailable and creation behavior and removing listener on unmount', async () => {
  const f = setupEditor();
  try {
    await nextTick();
    const picker = document.getElementById('portaled-picker')!;
    expect(f.view.element.contains(picker)).toBe(false);
    expect(f.commands.isDuplicateVisible.value).toBe(true);
    expect(key(picker, { code: 'KeyD', ctrlKey: true }).defaultPrevented).toBe(true);
    expect(f.commands.isDuplicateConfirmOpen.value).toBe(true);
    expect(f.onTemplateKeydown).not.toHaveBeenCalled();
    f.commands.isDuplicateConfirmOpen.value = false;
    expect(key(picker, { code: 'KeyD', metaKey: true, altKey: true }).defaultPrevented).toBe(false);
    expect(key(picker, { code: 'KeyD', ctrlKey: true, shiftKey: true }).defaultPrevented).toBe(false);
    expect(f.commands.isDuplicateConfirmOpen.value).toBe(false);

    f.isMutable.value = false;
    f.getDuplicateCandidate.mockClear();
    expect(key(picker, { code: 'KeyD', metaKey: true }).defaultPrevented).toBe(true);
    expect(f.commands.isDuplicateConfirmOpen.value).toBe(false);
    expect(f.getDuplicateCandidate).not.toHaveBeenCalled();

    f.isMutable.value = true;
    f.isFormCreation.value = true;
    expect(key(picker, { code: 'KeyD', ctrlKey: true }).defaultPrevented).toBe(false);
    expect(f.commands.isDuplicateConfirmOpen.value).toBe(false);
    f.isFormCreation.value = false;
  } finally {
    f.view.unmount();
  }
  expect(key(document, { code: 'KeyD', ctrlKey: true }).defaultPrevented).toBe(false);
  expect(f.commands.isDuplicateConfirmOpen.value).toBe(false);
});

it('keeps eligibility tied to hydration and live account/transfer policy', () => {
  const f = setupEditor();
  try {
    f.hasPrepopulated.value = false;
    expect(f.commands.isDuplicateVisible.value).toBe(false);
    expect(f.getDuplicateCandidate).not.toHaveBeenCalled();
    f.hasPrepopulated.value = true;
    f.isSourceEligible.value = false;
    expect(f.commands.isDuplicateVisible.value).toBe(false);
    f.form.value.isPlanned = true;
    expect(f.commands.isDuplicateVisible.value).toBe(true);

    f.form.value.type = FORM_TYPES.transfer;
    f.form.value.toAccount = f.destinationAccount;
    f.isSourceEligible.value = true;
    expect(f.commands.isDuplicateVisible.value).toBe(true);
    f.hasLockedLeg.value = true;
    expect(f.commands.isDuplicateVisible.value).toBe(false);
  } finally {
    f.view.unmount();
  }
});

it('does no work while disabled and opens Add only after a live-form snapshot, focus handoff and close', async () => {
  const now = new Date('2026-11-10T09:30:00Z');
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(now);
  const f = setupEditor();
  try {
    f.isFormFieldsDisabled.value = true;
    await f.view.get('#confirm-duplicate').trigger('click');
    expect(f.order).toEqual([]);
    expect(openCreateTransactionDialog).not.toHaveBeenCalled();

    f.isFormFieldsDisabled.value = false;
    f.form.value.amount = 0;
    f.form.value.note = 'Changed while editing';
    f.view.get<HTMLButtonElement>('#confirm-duplicate').element.click();
    expect(f.order).toEqual(['handoff', 'close']);
    expect(openCreateTransactionDialog).not.toHaveBeenCalled();
    f.form.value.amount = 999;
    f.form.value.tagIds!.push('future-tag');
    await nextTick();
    expect(f.order).toEqual(['handoff', 'close', 'open']);
    expect(openCreateTransactionDialog).toHaveBeenCalledExactlyOnceWith({
      prefill: expect.objectContaining({
        amount: 0,
        note: 'Changed while editing',
        time: now,
        tagIds: ['synthetic-tag'],
      }),
    });
    expect(f.handOffToNextEntry).toHaveBeenCalledTimes(1);
    expect(f.closeModal).toHaveBeenCalledTimes(1);
    expect(f.submitCreateMore).not.toHaveBeenCalled();
  } finally {
    f.view.unmount();
  }
});

it('arbitrates root shortcuts exactly once while forwarding unhandled events unchanged to the template workflow', () => {
  const f = setupEditor();
  try {
    const input = f.view.get('input').element;
    expect(key(input, { key: 'Enter', shiftKey: true, ctrlKey: true }).defaultPrevented).toBe(true);
    expect(f.submitCreateMore).toHaveBeenCalledTimes(1);
    expect(f.onTemplateKeydown).not.toHaveBeenCalled();
    f.isFormFieldsDisabled.value = true;
    expect(key(input, { key: 'Enter', shiftKey: true, metaKey: true }).defaultPrevented).toBe(true);
    expect(f.submitCreateMore).toHaveBeenCalledTimes(1);
    expect(f.onTemplateKeydown).not.toHaveBeenCalled();

    f.isCreateMoreAvailable.value = false;
    const shifted = key(input, { key: 'Enter', shiftKey: true, ctrlKey: true });
    const alt = key(input, { code: 'KeyT', altKey: true });
    const regular = key(input, { key: 'Enter', metaKey: true });
    expect(f.onTemplateKeydown.mock.calls).toEqual([[shifted], [alt], [regular]]);
    expect(f.submitCreateMore).toHaveBeenCalledTimes(1);
    expect(openCreateTransactionDialog).not.toHaveBeenCalled();
  } finally {
    f.view.unmount();
  }
});
