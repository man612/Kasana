import { VUE_QUERY_CACHE_KEYS } from '@/common/const';
import {
  AI_FEATURE,
  ATTACHMENT_MAX_FILE_BYTES,
  ATTACHMENT_MIME_TYPES,
  type ExtractedInvoice,
  type InvoiceMatchCandidate,
  type InvoiceMatchResult,
  type RecordId,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
  type TransactionModel,
} from '@bt/shared/types';
import { QueryClient, VueQueryPlugin, onlineManager } from '@tanstack/vue-query';
import { flushPromises, mount } from '@vue/test-utils';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent, reactive, ref } from 'vue';

import AttachInvoice from './index.vue';

const mocks = vi.hoisted(() => ({
  compressImages: vi.fn<({ files }: { files: File[] }) => Promise<File[]>>(),
  match: vi.fn<({ file }: { file: File; transactionType: TRANSACTION_TYPES }) => Promise<InvoiceMatchResult>>(),
  rematch: vi.fn<({ invoice }: { invoice: ExtractedInvoice }) => Promise<InvoiceMatchResult>>(),
  upload: vi.fn(),
  edit: vi.fn(),
  load: vi.fn(),
  warning: vi.fn(),
  error: vi.fn(),
  capture: vi.fn(),
  analytics: vi.fn(),
  removeNotification: vi.fn(),
  addNotification: vi.fn<({ id }: { id?: string; text: string; action?: { onClick: () => void } }) => string>(),
  isPaused: vi.fn<() => boolean>(),
  loadUser: vi.fn<() => Promise<void>>(),
}));

vi.mock('@/api/attachments', () => ({ uploadTransactionAttachment: mocks.upload }));
vi.mock('@/api/invoice-matching', () => ({ matchInvoice: mocks.match, rematchInvoice: mocks.rematch }));
vi.mock('@/api/transactions', () => ({ editTransaction: mocks.edit, loadTransactionById: mocks.load }));
vi.mock('@/common/utils/compress-image', () => ({ compressImages: mocks.compressImages }));
vi.mock('@/lib/sentry', () => ({ captureException: mocks.capture }));
vi.mock('@/lib/posthog', () => ({ trackAnalyticsEvent: mocks.analytics }));
vi.mock('@/composable/use-ai-allowance', () => ({ useAiAllowance: () => ({ isReached: mocks.isPaused }) }));
vi.mock('@/composable/use-close-dialog-when', () => ({ useIsAiUsageExitPage: () => () => false }));
vi.mock('@/composable/use-date-locale', () => ({
  useDateLocale: () => ({ format: (date: Date) => date.toISOString().slice(0, 10) }),
}));
vi.mock('@/composable/use-account-dropdown-prefs', () => ({
  useAccountDropdownPrefs: () => ({ resolveDefaultAccount: () => null }),
}));
vi.mock('@/composable/data-queries/currencies', () => ({ useExchangeRates: () => ({ convert: () => null }) }));
vi.mock('@/stores/accounts', () => ({
  useAccountsStore: () => reactive({ txTargetableSourceAccountsActiveFirst: ref([]) }),
}));
vi.mock('@/stores/currencies', () => ({ useCurrenciesStore: () => reactive({ systemCurrencies: ref([]) }) }));
const userState = reactive({ id: null as string | null, triesLeft: null as number | null });
vi.mock('@/stores/user', () => ({
  useUserStore: () => ({
    isFeatureGated: () => false,
    featureTriesLeft: () => userState.triesLeft,
    get user() {
      return userState.id === null ? null : { id: userState.id };
    },
    loadUser: mocks.loadUser,
  }),
}));
vi.mock('@/js/helpers', () => ({
  formatUIAmount: (amount: number, { currency }: { currency: string }) => `${currency} ${amount}`,
}));
vi.mock('@/js/errors', () => ({ extractApiErrorMessage: () => '', isHandledByApiClient: () => false }));
vi.mock('@/components/notification-center', () => ({
  NotificationType: { error: 'error', success: 'success' },
  useNotificationCenter: () => ({
    addNotification: mocks.addNotification,
    addErrorNotification: mocks.error,
    addWarningNotification: mocks.warning,
    removeNotification: mocks.removeNotification,
  }),
}));
vi.mock('@/components/common/responsive-dialog.vue', () => ({
  default: {
    name: 'ReceiptDialog',
    props: ['open'],
    emits: ['update:open'],
    template: `<section v-if="open"><slot name="title" /><slot name="description" /><slot /><footer><slot name="footer" /></footer></section>`,
  },
}));
vi.mock('@/components/common/responsive-alert-dialog.vue', () => ({
  default: {
    name: 'ConfirmationDialog',
    props: ['open'],
    emits: ['update:open', 'confirm'],
    template: `<section v-if="open"><slot name="title" /><slot name="description" /></section>`,
  },
}));
vi.mock('@/components/common/dropzone', () => ({
  FileDropzone: {
    name: 'SyntheticDropzone',
    props: ['modelValue', 'disabled', 'accept', 'maxSize'],
    emits: ['update:modelValue', 'error'],
    template: '<div><slot name="hint" /></div>',
  },
}));
vi.mock('./invoice-direction-toggle.vue', () => ({
  default: { name: 'DirectionControl', props: ['modelValue'], emits: ['update:modelValue'], template: '<i />' },
}));
vi.mock('./invoice-details-form.vue', () => ({
  default: {
    name: 'DetailsForm',
    props: ['invoice', 'loading'],
    emits: ['submit', 'cancel'],
    template: '<div />',
  },
}));
vi.mock('@/components/common/ai-usage/ai-usage-badge.vue', () => ({
  default: { name: 'AllowanceBadge', props: ['feature'], template: '<i />' },
}));
vi.mock('@/components/billing/plan-restricted.vue', () => ({ default: { template: '<i />' } }));
vi.mock('@/components/dialogs/pick-transaction-dialog.vue', () => ({
  default: {
    name: 'SyntheticTransactionPicker',
    props: ['open', 'transactionType'],
    emits: ['update:open', 'select'],
    template: '<i />',
  },
}));
vi.mock('@/components/transactions-list/transaction-record.vue', () => ({
  default: { props: ['tx'], template: '<div>{{ tx.id }}</div>' },
}));
vi.mock('@/components/transactions-list/transaction-details-modal.vue', () => ({
  default: {
    name: 'TransactionModal',
    props: ['open', 'transaction', 'creation', 'session', 'mobile'],
    emits: ['update:open'],
    template: '<div v-if="open"><slot :transaction="transaction" /></div>',
  },
}));
vi.mock('@/components/dialogs/manage-transaction/dialog-content.vue', () => ({
  // Vue's async loader must unwrap the module before VTU inspects component flags.
  __esModule: true,
  default: {
    name: 'SyntheticTransactionEditor',
    props: ['transaction', 'prefill', 'initialAttachments'],
    emits: ['request-close', 'committed', 'deleted', 'close-modal', 'created'],
    template: '<i data-synthetic-transaction-editor />',
  },
}));

const t = (key: string, args?: Record<string, unknown>) => (args ? `${key}: ${Object.values(args).join(' ')}` : key);
vi.mock('vue-i18n', () => ({ useI18n: () => ({ t }) }));
vi.mock('@/i18n', () => ({ i18n: { global: { t: (key: string) => t(key) } } }));

const invoice: ExtractedInvoice = {
  transactionType: TRANSACTION_TYPES.income,
  vendorName: 'Synthetic issuer',
  customerName: 'Synthetic billed party',
  totalAmount: 15950,
  currencyCode: 'IDR',
  issueDate: '2026-10-15',
  invoiceNumber: 'SYN-001',
  invoiceUrl: 'https://example.invalid/synthetic-invoice-marker',
};

const firstId = '10000000-0000-4000-8000-000000000101' as RecordId;
const secondId = '10000000-0000-4000-8000-000000000202' as RecordId;

const candidate = ({
  id,
  score,
  gap,
  hasAttachments = false,
}: {
  id: RecordId;
  score: number;
  gap: number;
  hasAttachments?: boolean;
}): InvoiceMatchCandidate => ({
  transaction: {
    id,
    amount: 25,
    currencyCode: 'USD',
    time: new Date('2026-10-15T00:00:00.000Z'),
    transferNature: TRANSACTION_TRANSFER_NATURE.not_transfer,
    externalReference: 'Existing bank ref',
    externalUrl: 'https://example.invalid/existing-bank-link',
    originalAmount: 100,
    hasAttachments,
  } as TransactionModel,
  score,
  signals: { amount: 'close', amountDiff: 25, daysFromInvoice: gap, merchant: 'partial' },
});

const fixture = () => {
  const queryClient = new QueryClient();
  const invalidate = vi.spyOn(queryClient, 'invalidateQueries');
  const wrapper = mount(AttachInvoice, {
    props: { open: true },
    global: {
      plugins: [[VueQueryPlugin, { queryClient }]],
      mocks: { $t: t },
      components: {
        'i18n-t': defineComponent({
          template: '<span><slot name="filename" /><slot name="amount" /><slot name="date" /></span>',
        }),
      },
    },
  });
  return { wrapper, invalidate, queryClient };
};

const file = (name: string) => new File(['private fixture, only synthetic data'], name, { type: 'application/pdf' });

const press = async ({ wrapper, label }: { wrapper: ReturnType<typeof fixture>['wrapper']; label: string }) => {
  const button = wrapper.findAll('button').find((entry) => entry.text() === label);
  expect(button).toBeDefined();
  await button!.trigger('click');
};

const reopen = async ({ wrapper }: { wrapper: ReturnType<typeof fixture>['wrapper'] }) => {
  wrapper.findComponent({ name: 'ReceiptDialog' }).vm.$emit('update:open', false);
  await wrapper.setProps({ open: false });
  await wrapper.setProps({ open: true });
};

beforeEach(() => {
  vi.resetAllMocks();
  mocks.isPaused.mockReturnValue(false);
  userState.id = null;
  userState.triesLeft = null;
  mocks.loadUser.mockResolvedValue(undefined);
  mocks.compressImages.mockImplementation(async ({ files }) => files);
  mocks.addNotification.mockReturnValue('notice');
  mocks.upload.mockResolvedValue(undefined);
  mocks.edit.mockResolvedValue(undefined);
});

describe('attach invoice view and request ownership boundaries', () => {
  it('forwards controlled direction and native-file contract, preserving the selected amount, identity and visible fields', async () => {
    const { wrapper } = fixture();
    const direction = wrapper.findComponent({ name: 'DirectionControl' });
    direction.vm.$emit('update:modelValue', TRANSACTION_TYPES.income);
    await wrapper.vm.$nextTick();
    const chooser = wrapper.findComponent({ name: 'SyntheticDropzone' });
    expect(direction.props('modelValue')).toBe(TRANSACTION_TYPES.income);
    expect(chooser.props('accept')).toBe(ATTACHMENT_MIME_TYPES.join(','));
    expect(chooser.props('maxSize')).toBe(ATTACHMENT_MAX_FILE_BYTES);
    expect(wrapper.findComponent({ name: 'AllowanceBadge' }).props('feature')).toBe(AI_FEATURE.receiptParsing);
    expect(wrapper.text()).toContain('dialogs.attachInvoice.privacyNote');
    chooser.vm.$emit('error', 'Synthetic file rejected');
    expect(mocks.error).toHaveBeenCalledWith('Synthetic file rejected');

    const chosen = file('synthetic.pdf');
    const first = candidate({ id: firstId, score: 80, gap: 3 });
    const second = candidate({ id: secondId, score: 79, gap: -4, hasAttachments: true });
    mocks.match.mockResolvedValue({ invoice, candidates: [first, second] });
    chooser.vm.$emit('update:modelValue', chosen);
    await flushPromises();
    expect(mocks.match).toHaveBeenCalledExactlyOnceWith({ file: chosen, transactionType: TRANSACTION_TYPES.income });
    expect(wrapper.text()).toContain('Synthetic billed party');
    expect(wrapper.text()).toContain('synthetic.pdf');
    expect(wrapper.text()).toContain('IDR 15950');
    expect(wrapper.text()).not.toContain('synthetic-invoice-marker');
    expect(wrapper.text()).not.toContain('existing-bank-link');

    const rows = wrapper.get('[role="radiogroup"]').findAll('[role="radio"]');
    expect(rows[0]?.attributes('aria-checked')).toBe('true');
    expect(rows[0]?.text()).toContain('bestMatch: 80');
    expect(rows[0]?.text()).toContain('daysAfter: 3');
    expect(rows[1]?.text()).toContain('daysBefore: 4');
    expect(rows[1]?.text()).toContain('dialogs.attachInvoice.alreadyHasFile');
    expect(rows[1]?.text()).toContain('dialogs.attachInvoice.signals.customer.partial');
    await rows[1]?.trigger('keydown', { key: ' ' });
    expect(rows[0]?.attributes('aria-checked')).toBe('false');
    expect(rows[1]?.attributes('aria-checked')).toBe('true');
    await rows[0]?.trigger('keydown', { key: 'Enter' });
    expect(rows[0]?.attributes('aria-checked')).toBe('true');
    await rows[1]?.trigger('click');

    await wrapper
      .findAll('button')
      .find((b) => b.text() === 'dialogs.attachInvoice.link')!
      .trigger('click');
    expect(mocks.upload).not.toHaveBeenCalled();
    const confirm = wrapper.findComponent({ name: 'ConfirmationDialog' });
    expect(confirm.props('open')).toBe(true);
    expect(wrapper.text()).toContain('USD 25');
    confirm.vm.$emit('confirm');
    confirm.vm.$emit('confirm');
    await flushPromises();
    expect(mocks.upload).toHaveBeenCalledExactlyOnceWith({ transactionId: secondId, file: chosen });
    expect(mocks.edit).not.toHaveBeenCalled(); // Existing reference, URL, and original amount stay intact.
    const linked = mocks.addNotification.mock.calls.find(([note]) => note.id === 'attach-invoice-linked')?.[0];
    expect(linked?.action).toBeDefined();
    mocks.load.mockResolvedValue(second.transaction);
    linked?.action?.onClick();
    await flushPromises();
    expect(mocks.load).toHaveBeenCalledExactlyOnceWith({ id: secondId });
    expect(wrapper.findComponent({ name: 'TransactionModal' }).props('transaction')).toEqual(second.transaction);
    wrapper.unmount();
  });

  it.each(['empty', 'ranked'] as const)(
    'renders the %s match result with one manual-search/create decision and no mutation before confirmation',
    async (outcome) => {
      const { wrapper } = fixture();
      const hasMatch = outcome === 'ranked';
      const selected = file('synthetic-display.pdf');
      mocks.match.mockResolvedValueOnce({
        invoice,
        candidates: hasMatch ? [candidate({ id: firstId, score: 80, gap: 0 })] : [],
      });
      try {
        wrapper.findComponent({ name: 'SyntheticDropzone' }).vm.$emit('update:modelValue', selected);
        await flushPromises();
        expect(wrapper.text()).toContain('Synthetic billed party');
        expect(wrapper.text()).toContain('IDR 15950');
        expect(wrapper.find('[role="radiogroup"]').exists()).toBe(hasMatch);
        expect(wrapper.text().includes('dialogs.attachInvoice.empty.title')).toBe(!hasMatch);
        expect(wrapper.text().includes('dialogs.attachInvoice.resultsDescription: 1')).toBe(hasMatch);
        const actionLabels = wrapper.findAll('button').map((button) => button.text());
        expect(actionLabels.filter((label) => label === 'dialogs.attachInvoice.searchManually')).toHaveLength(1);
        expect(actionLabels.filter((label) => label === 'dialogs.attachInvoice.createTransaction')).toHaveLength(1);
        expect(actionLabels.includes('dialogs.attachInvoice.link')).toBe(hasMatch);

        const directFooterButtons = () => wrapper.get('footer').findAll(':scope > button');
        const footerLabels = [
          'dialogs.attachInvoice.searchManually',
          'dialogs.attachInvoice.createTransaction',
          'dialogs.attachInvoice.link',
        ];
        const initialButtons = directFooterButtons();
        expect(initialButtons.map((button) => button.text())).toEqual(hasMatch ? footerLabels : []);
        expect(initialButtons.every((button) => button.attributes('type') === 'button')).toBe(true);

        await press({ wrapper, label: 'dialogs.attachInvoice.searchManually' });
        const picker = wrapper.findComponent({ name: 'SyntheticTransactionPicker' });
        expect(picker.props('open')).toBe(true);
        expect(picker.props('transactionType')).toBe(TRANSACTION_TYPES.income);
        picker.vm.$emit('update:open', false);
        await flushPromises();
        const currentButtons = directFooterButtons();
        expect(currentButtons).toHaveLength(initialButtons.length);
        initialButtons.forEach((button, index) => expect(currentButtons[index]?.element).toBe(button.element));

        await press({ wrapper, label: 'dialogs.attachInvoice.createTransaction' });
        expect(wrapper.findComponent({ name: 'TransactionModal' }).props()).toMatchObject({
          open: true,
          creation: true,
          transaction: undefined,
        });
        expect(mocks.match).toHaveBeenCalledTimes(1);
        expect(mocks.upload).not.toHaveBeenCalled();
        expect(mocks.edit).not.toHaveBeenCalled();
        expect(mocks.load).not.toHaveBeenCalled();
      } finally {
        wrapper.unmount();
      }
    },
  );

  it('warns without retrying an accepted upload if filling empty transaction fields fails', async () => {
    const { wrapper } = fixture();
    const match = candidate({ id: firstId, score: 82, gap: 0 });
    match.transaction.externalReference = null;
    match.transaction.externalUrl = null;
    match.transaction.originalAmount = null;
    const chosen = file('capture.pdf');
    mocks.match.mockResolvedValueOnce({ invoice, candidates: [match] });
    const failure = new Error('Synthetic details patch failure');
    mocks.edit.mockRejectedValueOnce(failure);
    wrapper.findComponent({ name: 'SyntheticDropzone' }).vm.$emit('update:modelValue', chosen);
    await flushPromises();
    await wrapper
      .findAll('button')
      .find((b) => b.text() === 'dialogs.attachInvoice.link')!
      .trigger('click');
    expect(mocks.edit).not.toHaveBeenCalled();
    wrapper.findComponent({ name: 'ConfirmationDialog' }).vm.$emit('confirm');
    await flushPromises();

    expect(mocks.upload).toHaveBeenCalledExactlyOnceWith({ transactionId: firstId, file: chosen });
    expect(mocks.edit).toHaveBeenCalledExactlyOnceWith({
      txId: firstId,
      externalReference: invoice.invoiceNumber,
      externalUrl: invoice.invoiceUrl,
      originalAmount: invoice.totalAmount,
      originalCurrencyCode: invoice.currencyCode,
    });
    expect(mocks.upload.mock.invocationCallOrder[0]).toBeLessThan(mocks.edit.mock.invocationCallOrder[0]!);
    expect(mocks.warning).toHaveBeenCalledExactlyOnceWith('dialogs.attachInvoice.errors.detailsNotFilled');
    expect(mocks.addNotification).toHaveBeenCalledWith(expect.objectContaining({ id: 'attach-invoice-linked' }));
    wrapper.unmount();
  });

  it('preserves the AI pause hint and never calls file or transaction transport on mount', () => {
    mocks.isPaused.mockReturnValue(true);
    const { wrapper } = fixture();
    expect(wrapper.findComponent({ name: 'SyntheticDropzone' }).props('disabled')).toBe(true);
    expect(wrapper.text()).toContain('dialogs.attachInvoice.aiPausedHint');
    expect(mocks.compressImages).not.toHaveBeenCalled();
    expect(mocks.match).not.toHaveBeenCalled();
    expect(mocks.upload).not.toHaveBeenCalled();
    wrapper.unmount();
  });

  it('rejects stale dismissed results while retaining exact Usage invalidation and allowing a fresh attempt', async () => {
    const { wrapper, invalidate } = fixture();
    const pending = Promise.withResolvers<InvoiceMatchResult>();
    mocks.match.mockReturnValueOnce(pending.promise);
    const former = file('former.pdf');
    wrapper.findComponent({ name: 'SyntheticDropzone' }).vm.$emit('update:modelValue', former);
    await flushPromises();
    expect(mocks.match).toHaveBeenCalledExactlyOnceWith({ file: former, transactionType: TRANSACTION_TYPES.expense });

    wrapper.findComponent({ name: 'ReceiptDialog' }).vm.$emit('update:open', false);
    await wrapper.setProps({ open: false });
    await wrapper.setProps({ open: true });
    pending.resolve({ invoice: { ...invoice, customerName: 'Old synthetic marker' }, candidates: [] });
    await flushPromises();
    expect(wrapper.text()).not.toContain('Old synthetic marker');
    expect(wrapper.text()).not.toContain('former.pdf');
    expect(invalidate).toHaveBeenCalledWith({ queryKey: VUE_QUERY_CACHE_KEYS.aiFeaturesStatus });

    const latest = file('latest.pdf');
    mocks.compressImages.mockRejectedValueOnce(new Error('synthetic compress failure'));
    mocks.match.mockResolvedValueOnce({ invoice, candidates: [] });
    wrapper.findComponent({ name: 'SyntheticDropzone' }).vm.$emit('update:modelValue', latest);
    await flushPromises();
    expect(mocks.match).toHaveBeenLastCalledWith({ file: latest, transactionType: TRANSACTION_TYPES.expense });
    expect(wrapper.text()).toContain('latest.pdf');
    expect(wrapper.text()).toContain('dialogs.attachInvoice.empty.title');
    expect(wrapper.find('[role="radiogroup"]').exists()).toBe(false);
    wrapper.unmount();
  });

  it('refreshes result presentation after a failed then successful rematch without uploading an attachment', async () => {
    const { wrapper } = fixture();
    mocks.match.mockResolvedValueOnce({ invoice, candidates: [] });
    wrapper.findComponent({ name: 'SyntheticDropzone' }).vm.$emit('update:modelValue', file('source.pdf'));
    await flushPromises();
    await wrapper
      .findAll('button')
      .find((b) => b.text() === 'dialogs.attachInvoice.fixDetails')!
      .trigger('click');

    const corrected = { ...invoice, vendorName: 'Corrected counterparty', transactionType: TRANSACTION_TYPES.expense };
    mocks.rematch.mockRejectedValueOnce(new Error('Synthetic rematch failure'));
    wrapper.findComponent({ name: 'DetailsForm' }).vm.$emit('submit', corrected);
    await flushPromises();
    expect(wrapper.findComponent({ name: 'DetailsForm' }).exists()).toBe(true);
    expect(mocks.addNotification).toHaveBeenCalledWith({
      text: 'dialogs.attachInvoice.errors.rematch',
      type: 'error',
    });

    mocks.rematch.mockResolvedValueOnce({ invoice: corrected, candidates: [] });
    wrapper.findComponent({ name: 'DetailsForm' }).vm.$emit('submit', corrected);
    await flushPromises();
    expect(mocks.rematch).toHaveBeenLastCalledWith({ invoice: corrected });
    expect(wrapper.text()).toContain('Corrected counterparty');
    expect(wrapper.findComponent({ name: 'DetailsForm' }).exists()).toBe(false);
    expect(mocks.upload).not.toHaveBeenCalled();
    wrapper.unmount();
  });

  it('does not dispatch a TanStack-paused read after closing its receipt, and accepts the next selected file', async () => {
    const { wrapper, queryClient } = fixture();
    const wasOnline = onlineManager.isOnline();
    onlineManager.setOnline(false);
    try {
      const former = file('paused-former.pdf');
      const latest = file('paused-current.pdf');
      wrapper.findComponent({ name: 'SyntheticDropzone' }).vm.$emit('update:modelValue', former);
      await flushPromises();
      const oldRead = queryClient.getMutationCache().getAll().at(-1);
      expect(oldRead?.state).toMatchObject({ isPaused: true, status: 'pending' });
      expect(mocks.match).not.toHaveBeenCalled();

      await reopen({ wrapper });
      const currentResult = { invoice: { ...invoice, customerName: 'Current selected file' }, candidates: [] };
      mocks.match.mockResolvedValueOnce(currentResult);
      wrapper.findComponent({ name: 'SyntheticDropzone' }).vm.$emit('update:modelValue', latest);
      await flushPromises();
      expect(
        queryClient
          .getMutationCache()
          .getAll()
          .filter(({ state }) => state.isPaused),
      ).toHaveLength(2);
      expect(mocks.match).not.toHaveBeenCalled();

      onlineManager.setOnline(true);
      await queryClient.resumePausedMutations();
      await flushPromises();
      expect(mocks.match).toHaveBeenCalledExactlyOnceWith({ file: latest, transactionType: TRANSACTION_TYPES.expense });
      expect(wrapper.text()).toContain('Current selected file');
      expect(wrapper.text()).toContain(latest.name);
      expect(wrapper.text()).not.toContain(former.name);
      expect(mocks.upload).not.toHaveBeenCalled();
      expect(mocks.edit).not.toHaveBeenCalled();
    } finally {
      wrapper.unmount();
      onlineManager.setOnline(true);
      await queryClient.resumePausedMutations();
      onlineManager.setOnline(wasOnline);
    }
  });

  it('keeps a rejected older rematch from notifying or replacing the active editor request', async () => {
    const { wrapper } = fixture();
    const former = Promise.withResolvers<InvoiceMatchResult>();
    const latest = Promise.withResolvers<InvoiceMatchResult>();
    const oldEdit = { ...invoice, customerName: 'Obsolete counterparty' };
    const newEdit = { ...invoice, customerName: 'Current counterparty' };
    mocks.match.mockResolvedValue({ invoice, candidates: [] });
    mocks.rematch.mockReturnValueOnce(former.promise).mockReturnValueOnce(latest.promise);
    const submit = async ({ selected, corrected }: { selected: File; corrected: ExtractedInvoice }) => {
      wrapper.findComponent({ name: 'SyntheticDropzone' }).vm.$emit('update:modelValue', selected);
      await flushPromises();
      await press({ wrapper, label: 'dialogs.attachInvoice.fixDetails' });
      const editor = wrapper.findComponent({ name: 'DetailsForm' });
      editor.vm.$emit('submit', corrected);
      editor.vm.$emit('submit', corrected);
      await flushPromises();
      expect(editor.props('loading')).toBe(true);
    };

    try {
      await submit({ selected: file('older-rematch.pdf'), corrected: oldEdit });
      await reopen({ wrapper });
      await submit({ selected: file('current-rematch.pdf'), corrected: newEdit });
      expect(mocks.rematch.mock.calls).toEqual([[{ invoice: oldEdit }], [{ invoice: newEdit }]]);

      former.reject(new Error('synthetic obsolete rematch failure'));
      await flushPromises();
      expect(mocks.addNotification).not.toHaveBeenCalled();
      expect(wrapper.findComponent({ name: 'DetailsForm' }).props('loading')).toBe(true);

      latest.resolve({ invoice: newEdit, candidates: [] });
      await flushPromises();
      expect(wrapper.text()).toContain('Current counterparty');
      expect(wrapper.text()).not.toContain('Obsolete counterparty');
      expect(mocks.upload).not.toHaveBeenCalled();
      expect(mocks.edit).not.toHaveBeenCalled();
    } finally {
      wrapper.unmount();
    }
  });

  it.each(['fulfilled', 'rejected'] as const)(
    'keeps each delayed confirmed write bound to its own invoice and transaction when the former upload is %s',
    async (outcome) => {
      const { wrapper } = fixture();
      const formerUpload = Promise.withResolvers<void>();
      const currentUpload = Promise.withResolvers<void>();
      const former = file('former-confirmed.pdf');
      const latest = file('current-confirmed.pdf');
      const formerInvoice = { ...invoice, invoiceNumber: 'SYN-OLD' };
      const latestInvoice = { ...invoice, invoiceNumber: 'SYN-NEW' };
      const eligibleCandidate = (id: RecordId) => {
        const match = candidate({ id, score: 80, gap: 0 });
        match.transaction.externalReference = null;
        return match;
      };
      mocks.match
        .mockResolvedValueOnce({ invoice: formerInvoice, candidates: [eligibleCandidate(firstId)] })
        .mockResolvedValueOnce({ invoice: latestInvoice, candidates: [eligibleCandidate(secondId)] });
      mocks.upload.mockReturnValueOnce(formerUpload.promise).mockReturnValueOnce(currentUpload.promise);
      const confirm = async ({ selected }: { selected: File }) => {
        wrapper.findComponent({ name: 'SyntheticDropzone' }).vm.$emit('update:modelValue', selected);
        await flushPromises();
        await press({ wrapper, label: 'dialogs.attachInvoice.link' });
        const confirmation = wrapper.findComponent({ name: 'ConfirmationDialog' });
        expect(confirmation.props('open')).toBe(true);
        confirmation.vm.$emit('confirm');
        confirmation.vm.$emit('confirm');
        await flushPromises();
      };

      try {
        await confirm({ selected: former });
        expect(mocks.upload).toHaveBeenCalledExactlyOnceWith({ transactionId: firstId, file: former });
        expect(mocks.edit).not.toHaveBeenCalled();
        await reopen({ wrapper });
        await confirm({ selected: latest });
        expect(mocks.upload.mock.calls).toEqual([
          [{ transactionId: firstId, file: former }],
          [{ transactionId: secondId, file: latest }],
        ]);
        expect(mocks.edit).not.toHaveBeenCalled();

        if (outcome === 'fulfilled') formerUpload.resolve();
        else formerUpload.reject(new Error('synthetic former transport failure'));
        await flushPromises();
        expect(wrapper.text()).toContain('dialogs.attachInvoice.attaching');
        expect(wrapper.emitted('update:open')).toEqual([[false]]); // Only the explicit dismissal.
        const oldEdits = outcome === 'fulfilled' ? [[{ txId: firstId, externalReference: 'SYN-OLD' }]] : [];
        expect(mocks.edit.mock.calls).toEqual(oldEdits);

        currentUpload.resolve();
        await flushPromises();
        expect(mocks.upload).toHaveBeenCalledTimes(2);
        expect(mocks.edit.mock.calls).toEqual([...oldEdits, [{ txId: secondId, externalReference: 'SYN-NEW' }]]);
        expect(wrapper.emitted('update:open')).toEqual([[false], [false]]);
      } finally {
        wrapper.unmount();
      }
    },
  );

  it('resets ranked selection on rematch and consumes only a confirmed manual selection', async () => {
    const { wrapper } = fixture();
    const selected = file('manual-selection.pdf');
    const first = candidate({ id: firstId, score: 80, gap: 0 });
    const second = candidate({ id: secondId, score: 79, gap: 1 });
    const corrected = { ...invoice, transactionType: TRANSACTION_TYPES.expense, vendorName: 'Corrected vendor' };
    mocks.match.mockResolvedValueOnce({ invoice, candidates: [first, second] });
    mocks.rematch.mockResolvedValueOnce({ invoice: corrected, candidates: [first, second] });

    try {
      wrapper.findComponent({ name: 'SyntheticDropzone' }).vm.$emit('update:modelValue', selected);
      await flushPromises();
      await wrapper.get('[role="radiogroup"]').findAll('[role="radio"]')[1]!.trigger('click');
      await press({ wrapper, label: 'dialogs.attachInvoice.fixDetails' });
      wrapper.findComponent({ name: 'DetailsForm' }).vm.$emit('submit', corrected);
      await flushPromises();

      const rows = wrapper.get('[role="radiogroup"]').findAll('[role="radio"]');
      expect(rows.map((row) => row.attributes('aria-checked'))).toEqual(['true', 'false']);
      expect(wrapper.text()).toContain('Corrected vendor');
      expect(wrapper.text()).toContain(selected.name);

      const picker = wrapper.findComponent({ name: 'SyntheticTransactionPicker' });
      const confirmation = wrapper.findComponent({ name: 'ConfirmationDialog' });
      expect(picker.props('transactionType')).toBe(TRANSACTION_TYPES.expense);
      picker.vm.$emit('select', second.transaction);
      await flushPromises();
      expect(confirmation.props('open')).toBe(false);

      await press({ wrapper, label: 'dialogs.attachInvoice.searchManually' });
      expect(picker.props('open')).toBe(true);
      picker.vm.$emit('select', second.transaction);
      picker.vm.$emit('update:open', false);
      await flushPromises();
      expect(confirmation.props('open')).toBe(true);
      expect(mocks.upload).not.toHaveBeenCalled();

      confirmation.vm.$emit('update:open', false);
      confirmation.vm.$emit('confirm');
      await flushPromises();
      expect(confirmation.props('open')).toBe(false);
      expect(mocks.upload).not.toHaveBeenCalled();

      await press({ wrapper, label: 'dialogs.attachInvoice.searchManually' });
      picker.vm.$emit('select', second.transaction);
      picker.vm.$emit('update:open', false);
      await flushPromises();
      confirmation.vm.$emit('confirm');
      confirmation.vm.$emit('confirm');
      await flushPromises();

      expect(mocks.match).toHaveBeenCalledExactlyOnceWith({
        file: selected,
        transactionType: TRANSACTION_TYPES.expense,
      });
      expect(mocks.rematch).toHaveBeenCalledExactlyOnceWith({ invoice: corrected });
      expect(mocks.upload).toHaveBeenCalledExactlyOnceWith({ transactionId: secondId, file: selected });
      expect(mocks.edit).not.toHaveBeenCalled();
      expect(wrapper.emitted('update:open')).toEqual([[false]]);
    } finally {
      wrapper.unmount();
    }
  });

  it('serializes accepted trial refreshes across receipt generations and retains the last free result', async () => {
    userState.id = 'synthetic-trial-user';
    userState.triesLeft = 1;
    const { wrapper, invalidate } = fixture();
    const former = Promise.withResolvers<InvoiceMatchResult>();
    const latest = Promise.withResolvers<InvoiceMatchResult>();
    const refresh = Promise.withResolvers<void>();
    const formerResult = { invoice: { ...invoice, customerName: 'Retired trial result' }, candidates: [] };
    const latestResult = { invoice: { ...invoice, customerName: 'Current trial result' }, candidates: [] };
    const failure = new Error('synthetic trial refresh failure');
    mocks.match.mockReturnValueOnce(former.promise).mockReturnValueOnce(latest.promise);
    mocks.loadUser.mockReturnValueOnce(refresh.promise).mockImplementationOnce(async () => {
      userState.triesLeft = 0;
    });

    try {
      wrapper.findComponent({ name: 'SyntheticDropzone' }).vm.$emit('update:modelValue', file('former-trial.pdf'));
      await flushPromises();
      expect(mocks.match).toHaveBeenCalledTimes(1);
      await reopen({ wrapper });
      wrapper.findComponent({ name: 'SyntheticDropzone' }).vm.$emit('update:modelValue', file('current-trial.pdf'));
      await flushPromises();
      expect(mocks.match).toHaveBeenCalledTimes(2);

      former.resolve(formerResult);
      await flushPromises();
      expect(mocks.loadUser).toHaveBeenCalledTimes(1);
      expect(wrapper.text()).toContain('dialogs.attachInvoice.analyzing');
      expect(wrapper.text()).not.toContain('Retired trial result');

      latest.resolve(latestResult);
      await flushPromises();
      expect(mocks.loadUser).toHaveBeenCalledTimes(1);
      expect(wrapper.text()).toContain('Current trial result');
      expect(wrapper.text()).not.toContain('dialogs.attachInvoice.analyzing');

      refresh.reject(failure);
      await flushPromises();
      expect(mocks.capture).toHaveBeenCalledExactlyOnceWith({
        error: failure,
        context: { scope: 'attach-invoice:tries-refresh' },
      });
      expect(mocks.loadUser).toHaveBeenCalledTimes(2);
      expect(invalidate.mock.calls).toEqual([
        [{ queryKey: VUE_QUERY_CACHE_KEYS.aiFeaturesStatus }],
        [{ queryKey: VUE_QUERY_CACHE_KEYS.aiFeaturesStatus }],
      ]);
      expect(wrapper.text()).toContain('Current trial result');
      expect(wrapper.text()).not.toContain('Retired trial result');

      await reopen({ wrapper });
      expect(wrapper.findComponent({ name: 'SyntheticDropzone' }).exists()).toBe(false);
      expect(wrapper.text()).not.toContain('Current trial result');
      expect(mocks.match).toHaveBeenCalledTimes(2);
      expect(mocks.upload).not.toHaveBeenCalled();
      expect(mocks.edit).not.toHaveBeenCalled();
    } finally {
      wrapper.unmount();
      former.resolve(formerResult);
      latest.resolve(latestResult);
      refresh.resolve();
      await flushPromises();
    }
  });

  it('does not refresh a replacement user for a successful retired trial', async () => {
    userState.id = 'synthetic-former-user';
    userState.triesLeft = 1;
    const { wrapper, invalidate } = fixture();
    const pending = Promise.withResolvers<InvoiceMatchResult>();
    const matched = { invoice: { ...invoice, customerName: 'Retired user receipt' }, candidates: [] };
    mocks.match.mockReturnValueOnce(pending.promise);

    try {
      wrapper.findComponent({ name: 'SyntheticDropzone' }).vm.$emit('update:modelValue', file('retired-user.pdf'));
      await flushPromises();
      expect(mocks.match).toHaveBeenCalledTimes(1);
      await reopen({ wrapper });
      userState.id = 'synthetic-current-user';
      pending.resolve(matched);
      await flushPromises();

      expect(mocks.loadUser).not.toHaveBeenCalled();
      expect(invalidate).toHaveBeenCalledExactlyOnceWith({ queryKey: VUE_QUERY_CACHE_KEYS.aiFeaturesStatus });
      expect(wrapper.text()).not.toContain('Retired user receipt');
      expect(wrapper.findComponent({ name: 'SyntheticDropzone' }).exists()).toBe(true);
      expect(mocks.upload).not.toHaveBeenCalled();
    } finally {
      wrapper.unmount();
      pending.resolve(matched);
      await flushPromises();
    }
  });

  it.each(['missing-row', 'attachment-failed', 'attached'] as const)(
    'settles a nested creation with the %s outcome without issuing another upload',
    async (outcome) => {
      const { wrapper } = fixture();
      const selected = file('create-receipt.pdf');
      const transaction = candidate({ id: firstId, score: 80, gap: 0 }).transaction;
      mocks.match.mockResolvedValueOnce({ invoice, candidates: [] });
      mocks.load.mockResolvedValueOnce(transaction);

      try {
        wrapper.findComponent({ name: 'SyntheticDropzone' }).vm.$emit('update:modelValue', selected);
        await flushPromises();
        await press({ wrapper, label: 'dialogs.attachInvoice.createTransaction' });
        await flushPromises();

        const editor = wrapper.getComponent({ name: 'SyntheticTransactionEditor' });
        expect(wrapper.get('[data-synthetic-transaction-editor]').element).toBe(editor.element);
        expect(editor.props('initialAttachments')).toEqual([selected]);
        expect(editor.props('prefill')).toMatchObject({ note: 'Synthetic billed party', amount: null });
        expect(mocks.upload).not.toHaveBeenCalled();
        editor.vm.$emit('created', {
          transaction: outcome === 'missing-row' ? undefined : transaction,
          attachmentsFailed: outcome === 'attachment-failed',
        });
        await flushPromises();

        const linked = mocks.addNotification.mock.calls.find(([note]) => note.id === 'attach-invoice-linked')?.[0];
        if (outcome === 'attached') {
          expect(wrapper.emitted('update:open')).toEqual([[false]]);
          expect(mocks.warning).not.toHaveBeenCalled();
          expect(mocks.analytics).toHaveBeenCalledWith({ event: 'invoice_attached', properties: { method: 'create' } });
          expect(linked?.text).toBe('dialogs.attachInvoice.created');
          expect(linked?.action).toBeDefined();
          linked?.action?.onClick();
          await flushPromises();
          expect(mocks.load).toHaveBeenCalledExactlyOnceWith({ id: firstId });
          expect(wrapper.findComponent({ name: 'TransactionModal' }).props('transaction')).toEqual(transaction);
        } else {
          expect(wrapper.emitted('update:open')).toBeUndefined();
          expect(mocks.warning).toHaveBeenCalledExactlyOnceWith('dialogs.attachInvoice.errors.createdNotAttached');
          expect(linked).toBeUndefined();
          expect(mocks.analytics).not.toHaveBeenCalledWith(expect.objectContaining({ event: 'invoice_attached' }));
          editor.vm.$emit('close-modal');
          await flushPromises();
          expect(wrapper.findComponent({ name: 'TransactionModal' }).props('open')).toBe(false);
          expect(wrapper.text()).toContain(selected.name);
          expect(mocks.load).not.toHaveBeenCalled();
        }
        expect(mocks.upload).not.toHaveBeenCalled();
        expect(mocks.edit).not.toHaveBeenCalled();
      } finally {
        wrapper.unmount();
      }
    },
  );
});
