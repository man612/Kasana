// @vitest-environment jsdom
import { deleteAttachment, loadTransactionAttachments, uploadTransactionAttachment } from '@/api/attachments';
import { compressImages } from '@/common/utils/compress-image';
import { MultiFileDropzone } from '@/components/common/dropzone';
import { type TransactionAttachmentModel } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { flushPromises, mount } from '@vue/test-utils';
import { afterEach, expect, it, vi } from 'vitest';
import { createI18n } from 'vue-i18n';

import AttachmentViewerDialog from './attachment-viewer-dialog.vue';
import AttachmentsSection from './attachments-section.vue';

vi.mock('@/api/attachments', () => ({
  deleteAttachment: vi.fn(),
  loadTransactionAttachments: vi.fn(),
  uploadTransactionAttachment: vi.fn(),
}));
vi.mock('@/common/utils/compress-image', () => ({ compressImages: vi.fn() }));
vi.mock('@/stores/user', () => ({ useUserStore: () => ({ isDemo: false, isFeatureGated: () => false }) }));
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({
    addErrorNotification: vi.fn(),
    addNotification: vi.fn(),
    addSuccessNotification: vi.fn(),
  }),
}));

const attachment: TransactionAttachmentModel = {
  id: '00000000-0000-0000-0000-000000000014' as TransactionAttachmentModel['id'],
  transactionId: '00000000-0000-0000-0000-000000000013' as TransactionAttachmentModel['transactionId'],
  userId: 1,
  filename: 'synthetic.pdf',
  mimeType: 'application/pdf',
  size: 2048,
  createdAt: '2026-12-01T00:00:00.000Z',
};
const cleanups: (() => void)[] = [];
afterEach(() => {
  cleanups.splice(0).forEach((dispose) => dispose());
  vi.resetAllMocks();
});

function render(props: InstanceType<typeof AttachmentsSection>['$props']) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } });
  const wrapper = mount(AttachmentsSection, {
    props,
    attachTo: document.body,
    global: {
      plugins: [[VueQueryPlugin, { queryClient }], createI18n({ legacy: false, locale: 'en', missingWarn: false })],
      stubs: {
        FieldLabel: { template: '<div><slot /></div>' },
        DemoRestricted: { template: '<div><slot /></div>' },
        PlanRestricted: { template: '<div><slot /></div>' },
        ResponsiveDialog: {
          props: ['open'],
          template:
            '<section v-if="open"><slot name="title" /><slot /><slot name="footer" :close="() => {}" /></section>',
        },
        ResponsiveAlertDialog: {
          props: ['open'],
          emits: ['confirm'],
          template:
            '<div v-if="open"><slot name="title" /><button data-confirm @click="$emit(\'confirm\')">Confirm</button></div>',
        },
        AttachmentViewerDialog: {
          props: ['open', 'attachment'],
          emits: ['update:open', 'close-auto-focus'],
          template: '<div />',
        },
        MultiFileDropzone: { template: '<div />' },
        DesktopOnlyTooltip: { template: '<div><slot /></div>' },
      },
    },
  });
  cleanups.push(() => {
    wrapper.unmount();
    queryClient.clear();
  });
  return wrapper;
}

it('keeps stored rows keyed and hands the native keyboard invoker back for viewer focus restoration', async () => {
  vi.mocked(loadTransactionAttachments).mockResolvedValue([attachment]);
  const view = render({ transactionId: attachment.transactionId });
  await flushPromises();
  await view.get('button').trigger('click');
  const item = view.get('.lajur-flow-row');
  const button = item.get<HTMLButtonElement>('button:not([aria-label])');
  const viewer = view.getComponent(AttachmentViewerDialog);
  expect(button.text()).toBe(attachment.filename);
  expect(item.text()).toContain('2.0 KB');
  expect(item.find('.lucide-file-text').exists()).toBe(true);

  button.element.focus();
  button.element.dispatchEvent(new MouseEvent('click', { detail: 0, bubbles: true }));
  await flushPromises();
  expect(viewer.props('attachment')).toEqual(attachment);
  expect(viewer.props('open')).toBe(true);
  view.get('button').element.focus();
  expect(document.activeElement).not.toBe(button.element);
  viewer.vm.$emit('update:open', false);
  await flushPromises();
  const closeFocus = new Event('close-auto-focus', { cancelable: true });
  viewer.vm.$emit('close-auto-focus', closeFocus);
  expect(closeFocus.defaultPrevented).toBe(true);
  expect(document.activeElement).toBe(button.element);
  expect(view.get('.lajur-flow-row').element).toBe(item.element);
  expect(uploadTransactionAttachment).not.toHaveBeenCalled();

  await view.setProps({ disabled: true });
  expect(item.get('button[aria-label="common.actions.delete"]').attributes('disabled')).toBeDefined();
  await view.setProps({ disabled: false });
  await item.get('button[aria-label="common.actions.delete"]').trigger('click');
  expect(deleteAttachment).not.toHaveBeenCalled();
  await view.get('button[data-confirm]').trigger('click');
  await flushPromises();
  expect(deleteAttachment).toHaveBeenCalledExactlyOnceWith({ id: attachment.id });
});

it('separates pending and uploading rows with the same filename without mutating a stored transaction', async () => {
  const pendingFile = new File(['old'], 'same.png', { type: 'image/png' });
  const added = new File(['new'], 'same.png', { type: 'image/png' });
  const prepared = Promise.withResolvers<File[]>();
  vi.mocked(compressImages).mockReturnValueOnce(prepared.promise);
  const view = render({ pending: [pendingFile] });
  await view.get('button').trigger('click');
  const initial = view.get('.lajur-flow-row');
  expect(initial.find('button:not([aria-label])').exists()).toBe(false);
  expect(initial.find('.lucide-image').exists()).toBe(true);

  const dropzone = view.getComponent(MultiFileDropzone);
  dropzone.vm.$emit('update:modelValue', [added]);
  await flushPromises();
  expect(view.findAll('.lajur-flow-row')).toHaveLength(2);
  const [pending, uploading] = view.findAll('.lajur-flow-row');
  expect(pending?.element).toBe(initial.element);
  expect(uploading?.text()).toBe('same.png');
  expect(uploading?.find('button').exists()).toBe(false);
  prepared.resolve([added]);
  await flushPromises();
  expect(view.emitted('update:pending')).toEqual([[[pendingFile, added]]]);
  const completed = view.findAll('.lajur-flow-row');
  expect(completed).toHaveLength(2);
  expect(completed[0]?.element).toBe(initial.element);
  expect(completed[1]?.element).not.toBe(uploading?.element);
  expect(completed[1]?.find('button[aria-label="common.actions.delete"]').exists()).toBe(true);

  await initial.get('button[aria-label="common.actions.delete"]').trigger('click');
  expect(view.emitted('update:pending')).toEqual([[[pendingFile, added]], [[added]]]);
  expect(loadTransactionAttachments).not.toHaveBeenCalled();
  expect(uploadTransactionAttachment).not.toHaveBeenCalled();
  expect(deleteAttachment).not.toHaveBeenCalled();
});
