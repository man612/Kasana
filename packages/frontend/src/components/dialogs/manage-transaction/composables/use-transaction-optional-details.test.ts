// @vitest-environment jsdom
import { afterEach, expect, it, vi } from 'vitest';
import { effectScope, nextTick, ref } from 'vue';

import { FORM_TYPES, type UI_FORM_STRUCT } from '../types';
import { useTransactionOptionalDetails } from './use-transaction-optional-details';

const { reveal } = vi.hoisted(() => ({ reveal: vi.fn() }));
vi.mock('@/composable/reveal-in-scroll-viewport', () => ({ revealInScrollViewport: reveal }));
afterEach(() => {
  vi.clearAllMocks();
  vi.unstubAllGlobals();
});

it.each([false, true])(
  'keeps deferred registration, scroll anchor and confirmed removal together (mobile=%s)',
  async (mobile) => {
    const scope = effectScope();
    const viewport = document.createElement('div');
    viewport.className = 'lajur-transaction-scroll';
    const header = document.createElement('header');
    header.dataset.transactionStickyHeader = '';
    const field = document.createElement('div');
    field.dataset.optionalField = 'location';
    viewport.append(header, field);
    document.body.append(viewport);
    const form = ref<UI_FORM_STRUCT>({
      amount: 140000,
      account: null,
      category: null,
      time: new Date('2027-01-02T00:00:00Z'),
      paymentType: null,
      type: FORM_TYPES.expense,
      refundedByTxs: undefined,
      refundsTx: undefined,
    });
    const pending = vi.fn<(callback: FrameRequestCallback) => number>().mockReturnValue(1);
    vi.stubGlobal('requestAnimationFrame', pending);
    vi.stubGlobal('cancelAnimationFrame', vi.fn());
    const disabled = ref(false);
    const openRefund = vi.fn();
    const state = scope.run(() =>
      useTransactionOptionalDetails({
        form,
        pendingAttachments: ref([]),
        isMobileView: ref(mobile),
        isFormFieldsDisabled: disabled,
        t: ((key: string) => key) as Parameters<typeof useTransactionOptionalDetails>[0]['t'],
        isSavedTransaction: false,
        isTransferTx: false,
        isLoanDestination: false,
        isAttachmentsAvailable: false,
        isRefundAvailable: true,
        isRefundLinked: false,
        isOptionalFieldEnabled: () => true,
        onLinkRefund: openRefund,
      }),
    )!;
    try {
      state.isAddDetailOpen.value = true;
      state.selectDetail(state.addFieldChips.value.find((x) => x.key === 'location')!.onClick);
      expect(state.isAddDetailOpen.value).toBe(false);
      expect(state.shownFields.value.location).toBe(false);
      const event = new Event('focus', { cancelable: true });
      state.restoreDetailFocus(event);
      expect(event.defaultPrevented).toBe(!mobile);
      expect(state.shownFields.value.location).toBe(false);
      await nextTick();
      expect(state.shownFields.value.location).toBe(true);
      state.revealOptionalField(field);
      expect(pending).toHaveBeenCalledOnce();
      pending.mock.calls[0]![0](0);
      expect(reveal).toHaveBeenCalledExactlyOnceWith({ target: field, viewport, topInset: 0 });
      form.value.latitude = 0; // zero is a real coordinate.
      form.value.longitude = 0;
      disabled.value = true;
      state.requestOptionalRemoval('location');
      expect(state.isOptionalRemovalConfirmOpen.value).toBe(false);
      disabled.value = false;
      state.requestOptionalRemoval('location');
      expect(state.isOptionalRemovalConfirmOpen.value).toBe(true);
      expect(state.pendingOptionalRemoval.value).toBe('location');
      expect(form.value.latitude).toBe(0);
      state.confirmOptionalRemoval();
      expect(form.value.latitude).toBeUndefined();
      expect(form.value.longitude).toBeUndefined();
      expect(state.shownFields.value.location).toBe(false);
      expect(openRefund).not.toHaveBeenCalled();
      expect(form.value.amount).toBe(140000);
    } finally {
      scope.stop();
      viewport.remove();
    }
  },
);
