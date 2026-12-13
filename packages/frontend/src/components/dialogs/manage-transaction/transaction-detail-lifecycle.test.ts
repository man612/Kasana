// @vitest-environment jsdom
import { loadTransactionById } from '@/api/transactions';
import type { RecordId, TransactionModel } from '@bt/shared/types';
import { buildSystemExpenseTransaction, buildSystemTransferOppositeTransaction } from '@tests/mocks';
import { mount } from '@vue/test-utils';
import { afterEach, expect, it, vi } from 'vitest';
import { defineComponent, h, nextTick, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import TransactionDetailsModal from '../../transactions-list/transaction-details-modal.vue';

const { captureException } = vi.hoisted(() => ({ captureException: vi.fn() }));
vi.mock('@/api/transactions', () => ({ loadTransactionById: vi.fn() }));
vi.mock('@/lib/sentry', () => ({ captureException }));
vi.mock('@/components/dialogs/manage-transaction/dialog-content.vue', () => ({
  default: { name: 'DeferredEditorChunk', template: '<div/>' },
}));
vi.mock('@/components/lib/ui/dialog', async () => {
  const { defineComponent: mockDefineComponent, h: mockH } = await import('vue');
  const part = () =>
    mockDefineComponent(
      (_, { slots }) =>
        () =>
          mockH('div', {}, slots.default?.()),
    );
  return {
    __v_isRef: false,
    Dialog: mockDefineComponent({
      props: { open: Boolean },
      emits: ['update:open'],
      setup:
        (props, { slots }) =>
        () =>
          props.open ? mockH('div', { role: 'dialog' }, slots.default?.()) : null,
    }),
    DialogContent: part(),
    DialogTitle: part(),
    DialogDescription: part(),
  };
});
vi.mock('vue-router', async (importOriginal) => ({
  ...(await importOriginal<typeof import('vue-router')>()),
  useRoute: () => ({ fullPath: '/synthetic-transactions' }),
}));

type EditorScope = {
  transaction?: TransactionModel;
  oppositeTransaction?: TransactionModel;
  requestClose: () => void;
  committed: () => void;
  finish: () => Promise<void>;
};

const id = (name: string) => `fixture-${name}` as RecordId;
const tx = (name: string, note = name, canEdit?: boolean) =>
  buildSystemExpenseTransaction({ id: id(name), note, canEdit });
const result = vi.mocked(loadTransactionById);
const cleanup: (() => void)[] = [];

afterEach(() => {
  cleanup.splice(0).forEach((dispose) => dispose());
  vi.unstubAllGlobals();
  vi.resetAllMocks();
});

function setup() {
  vi.stubGlobal(
    'matchMedia',
    vi.fn((media: string) => Object.assign(new EventTarget(), { matches: true, media })),
  );
  const selected = ref<TransactionModel>();
  const opposite = ref<TransactionModel>();
  const open = ref(false);
  const dirty = ref(false);
  const saving = ref(false);
  const onHostCommitted = vi.fn();
  const session = { hasUnsavedChanges: () => dirty.value, isSaving: () => saving.value };
  const host = defineComponent(
    () => () =>
      h(
        TransactionDetailsModal,
        {
          open: open.value,
          mobile: false,
          session,
          transaction: selected.value,
          oppositeTransaction: opposite.value,
          'onUpdate:open': (value: boolean) => (open.value = value),
          onCommitted: onHostCommitted,
        },
        {
          default: ({ transaction, oppositeTransaction, requestClose, committed, finish }: EditorScope) =>
            h(
              'section',
              {
                'data-test': 'editor',
                'data-transaction': transaction?.id,
                'data-opposite': oppositeTransaction?.id,
              },
              [
                h('span', { 'data-test': 'edit-note' }, transaction?.note),
                h('button', { 'data-test': 'editor-close', onClick: requestClose }, 'Request close'),
                h('button', { 'data-test': 'editor-finish', onClick: finish }, 'Finish'),
                h(
                  'button',
                  {
                    'data-test': 'editor-commit',
                    onClick: () => {
                      committed();
                      void finish();
                    },
                  },
                  'Commit',
                ),
              ],
            ),
        },
      ),
  );
  const view = mount(host, {
    attachTo: document.body,
    global: {
      plugins: [
        createI18n({ legacy: false, locale: 'en', messages: { en: {} }, missingWarn: false, fallbackWarn: false }),
      ],
      stubs: {
        teleport: true,
        TransactionReadView: defineComponent({
          props: {
            transaction: { type: Object, required: true },
            oppositeTransaction: Object,
            editable: Boolean,
            preparingEditor: Boolean,
          },
          emits: ['edit', 'close'],
          setup(props, { emit }) {
            return () =>
              h('section', { 'data-test': 'read', 'data-attachments': String(props.transaction.hasAttachments) }, [
                h('span', { 'data-test': 'read-note' }, String(props.transaction.note)),
                h('span', { 'data-test': 'read-opposite' }, String(props.oppositeTransaction?.note ?? '')),
                props.editable
                  ? h(
                      'button',
                      { 'data-test': 'edit', 'aria-busy': props.preparingEditor, onClick: () => emit('edit') },
                      'Edit',
                    )
                  : null,
                h('button', { 'data-test': 'read-close', onClick: () => emit('close') }, 'Close'),
              ]);
          },
        }),
        ResponsiveAlertDialog: defineComponent({
          props: { open: Boolean },
          emits: ['confirm'],
          setup(props, { emit }) {
            return () =>
              props.open ? h('button', { 'data-test': 'discard', onClick: () => emit('confirm') }, 'Discard') : null;
          },
        }),
      },
    },
  });
  cleanup.push(() => view.unmount());
  return { view, selected, opposite, open, dirty, saving, committed: onHostCommitted };
}

it('keeps overlapping row sessions isolated even when an older pending edit and response both finish late', async () => {
  const a = tx('A');
  const b = tx('B');
  const aResult = Promise.withResolvers<TransactionModel | null>();
  const bResult = Promise.withResolvers<TransactionModel | null>();
  result.mockImplementation(({ id: current }) => (current === a.id ? aResult.promise : bResult.promise));
  const f = setup();
  f.selected.value = a;
  f.open.value = true;
  await nextTick();
  expect(f.view.get('[data-test=read-note]').text()).toBe('A');
  await f.view.get('[data-test=edit]').trigger('click');
  expect(f.view.get('[data-test=edit]').attributes('aria-busy')).toBe('true');
  expect(f.view.find('[data-test=editor]').exists()).toBe(false);

  f.selected.value = b;
  await nextTick();
  bResult.resolve({ ...b, note: 'fresh B', canEdit: true });
  await vi.waitFor(() => expect(f.view.get('[data-test=read-note]').text()).toBe('fresh B'));
  expect(f.view.get('[data-test=edit]').attributes('aria-busy')).toBe('false');
  aResult.resolve({ ...a, note: 'stale A', canEdit: true });
  await aResult.promise;
  await nextTick();
  expect(f.view.get('[data-test=read-note]').text()).toBe('fresh B');
  expect(f.view.find('[data-test=editor]').exists()).toBe(false);

  await f.view.get('[data-test=edit]').trigger('click');
  await vi.waitFor(() => expect(f.view.get('[data-test=editor]').attributes('data-transaction')).toBe(b.id));
  expect(f.view.get('[data-test=edit-note]').text()).toBe('fresh B');
  expect(result.mock.calls.map(([input]) => input.id)).toEqual([a.id, b.id]);
});

it('keeps a returned read-only selection read-only, ignores a late earlier response after close/reopen and scopes refresh failures', async () => {
  const a = tx('previous');
  const b = tx('denied', 'Denied on read', false);
  const stale = Promise.withResolvers<TransactionModel | null>();
  result.mockImplementation(({ id: current }) => (current === a.id ? stale.promise : Promise.resolve(b)));
  const f = setup();
  f.selected.value = a;
  f.open.value = true;
  await nextTick();
  await f.view.get('[data-test=read-close]').trigger('click');
  expect(f.open.value).toBe(false);
  f.selected.value = b;
  f.open.value = true;
  await vi.waitFor(() => expect(f.view.get('[data-test=read-note]').text()).toBe('Denied on read'));
  expect(f.view.find('[data-test=edit]').exists()).toBe(false);
  stale.reject(new Error('Synthetic old request failure'));
  await vi.waitFor(() =>
    expect(captureException).toHaveBeenCalledWith(
      expect.objectContaining({
        context: { source: 'transaction-read-view', transactionId: a.id },
      }),
    ),
  );
  expect(f.view.get('[data-test=read-note]').text()).toBe('Denied on read');
  expect(f.view.find('[data-test=editor]').exists()).toBe(false);
});

it('keeps the selected transfer and other leg intact through dirty confirmation, blocked close and post-commit refresh', async () => {
  const a = { ...tx('pair', 'old primary', true), hasAttachments: true };
  const b = buildSystemTransferOppositeTransaction({ id: id('opposite'), note: 'old opposite' });
  const refresh = Promise.withResolvers<TransactionModel | null>();
  result
    .mockResolvedValueOnce({ ...a, note: 'hydrated primary', hasAttachments: undefined })
    .mockRejectedValueOnce(new Error('Synthetic second leg delayed'))
    .mockImplementationOnce(() => refresh.promise)
    .mockResolvedValueOnce({ ...b, note: 'fresh opposite' });
  const f = setup();
  f.selected.value = a;
  f.opposite.value = b;
  f.open.value = true;
  await vi.waitFor(() => expect(f.view.get('[data-test=read-note]').text()).toBe('hydrated primary'));
  expect(f.view.get('[data-test=read-opposite]').text()).toBe('old opposite');
  expect(f.view.get('[data-test=read]').attributes('data-attachments')).toBe('true');
  await f.view.get('[data-test=edit]').trigger('click');
  await vi.waitFor(() => expect(f.view.get('[data-test=editor]').attributes('data-opposite')).toBe(b.id));

  f.saving.value = true;
  await f.view.get('[data-test=editor-close]').trigger('click');
  expect(f.view.find('[data-test=editor]').exists()).toBe(true);
  expect(f.view.find('[data-test=discard]').exists()).toBe(false);
  f.saving.value = false;
  f.dirty.value = true;
  await f.view.get('[data-test=editor-close]').trigger('click');
  expect(f.view.find('[data-test=discard]').exists()).toBe(true);
  await f.view.get('[data-test=discard]').trigger('click');
  await vi.waitFor(() => expect(f.view.get('[data-test=read-note]').text()).toBe('hydrated primary'));
  f.dirty.value = false;
  await f.view.get('[data-test=edit]').trigger('click');
  await vi.waitFor(() => expect(f.view.find('[data-test=editor]').exists()).toBe(true));
  await f.view.get('[data-test=editor-commit]').trigger('click');
  expect(f.committed).toHaveBeenCalledTimes(1);
  const panel = f.view.get('[data-test=editor]').element.parentElement!;
  expect(panel.getAttribute('aria-busy')).toBe('true');
  expect(panel.hasAttribute('inert')).toBe(true);
  await f.view.get('[data-test=editor-close]').trigger('click');
  expect(f.open.value).toBe(true);
  refresh.resolve({ ...a, note: 'committed primary', hasAttachments: undefined });
  await vi.waitFor(() => expect(f.view.get('[data-test=read-note]').text()).toBe('committed primary'));
  expect(f.view.get('[data-test=read-opposite]').text()).toBe('fresh opposite');
  expect(f.view.get('[data-test=read]').attributes('data-attachments')).toBe('undefined');
  expect(result.mock.calls.map(([input]) => input.id)).toEqual([a.id, b.id, a.id, b.id]);
});

it('does not let an old post-commit response or busy state leak into the next selected transaction', async () => {
  const a = tx('saved-old', 'Original old row', true);
  const b = tx('at-new', 'New read row', true);
  const afterCommit = Promise.withResolvers<TransactionModel | null>();
  result
    .mockResolvedValueOnce(a)
    .mockImplementationOnce(() => afterCommit.promise)
    .mockResolvedValueOnce({ ...b, note: 'New hydrated row' });
  const f = setup();
  f.selected.value = a;
  f.open.value = true;
  await vi.waitFor(() => expect(result).toHaveBeenCalledWith({ id: a.id }));
  await f.view.get('[data-test=edit]').trigger('click');
  await vi.waitFor(() => expect(f.view.find('[data-test=editor]').exists()).toBe(true));
  await f.view.get('[data-test=editor-commit]').trigger('click');
  expect(f.view.get('[data-test=editor]').element.parentElement!.getAttribute('aria-busy')).toBe('true');

  f.selected.value = b;
  await vi.waitFor(() => expect(f.view.get('[data-test=read-note]').text()).toBe('New hydrated row'));
  afterCommit.resolve({ ...a, note: 'Obsolete committed row' });
  await afterCommit.promise;
  await nextTick();
  expect(f.view.get('[data-test=read-note]').text()).toBe('New hydrated row');
  expect(f.view.find('[data-test=editor]').exists()).toBe(false);
  expect(f.committed).toHaveBeenCalledTimes(1);
  await f.view.get('[data-test=edit]').trigger('click');
  await vi.waitFor(() => expect(f.view.get('[data-test=editor]').attributes('data-transaction')).toBe(b.id));
  expect(f.view.get('[data-test=editor]').element.parentElement!.getAttribute('aria-busy')).toBe('false');
});
