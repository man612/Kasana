import { loadAttachmentFile } from '@/api/attachments';
import ResponsiveDialog from '@/components/common/responsive-dialog.vue';
import type { TransactionAttachmentModel } from '@bt/shared/types';
import { flushPromises, mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { createAttachmentPreviewFocus } from './attachment-preview-lifecycle';
import AttachmentViewerDialog from './attachment-viewer-dialog.vue';

vi.mock('@/api/attachments', () => ({ loadAttachmentFile: vi.fn() }));
vi.mock('@/components/common/responsive-dialog.vue', async () => {
  const { defineComponent, h } = await import('vue');
  return {
    default: defineComponent({
      props: { open: Boolean },
      emits: ['update:open', 'close-auto-focus'],
      setup:
        (_, { slots }) =>
        () =>
          h('section', slots.default?.()),
    }),
  };
});

const attachment = (
  id: string,
  mimeType: TransactionAttachmentModel['mimeType'] = 'image/png',
): TransactionAttachmentModel => ({
  id: id as TransactionAttachmentModel['id'],
  transactionId: '00000000-0000-0000-0000-000000000001' as TransactionAttachmentModel['transactionId'],
  userId: 1,
  filename: mimeType === 'application/pdf' ? 'tiny.pdf' : `${id}.png`,
  mimeType,
  size: 68,
  createdAt: '2026-01-01T00:00:00.000Z',
});
const a = attachment('00000000-0000-0000-0000-000000000002');
const b = attachment('00000000-0000-0000-0000-000000000003', 'application/pdf');
const png = () =>
  new Blob(
    [
      Uint8Array.from(
        atob('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jWQAAAABJRU5ErkJggg=='),
        (char) => char.charCodeAt(0),
      ),
    ],
    { type: 'image/png' },
  );
// The iframe contract is tested without decoding a PDF in jsdom.
const pdf = () => new Blob(['%PDF-1.4\n%%EOF'], { type: 'application/pdf' });
const deferred = () => {
  let resolve!: (blob: Blob) => void;
  let reject!: (error: Error) => void;
  const promise = new Promise<Blob>((res, rej) => {
    resolve = res;
    reject = rej;
  });
  return { promise, resolve, reject };
};
const load = vi.mocked(loadAttachmentFile);
const createObjectURL = vi.fn<(blob: Blob) => string>();
const revokeObjectURL = vi.fn<(url: string) => void>();
const cleanups: (() => void)[] = [];

beforeEach(() => {
  load.mockReset();
  createObjectURL.mockReset().mockReturnValue('blob:preview');
  revokeObjectURL.mockReset();
  vi.stubGlobal('URL', Object.assign(class extends URL {}, { createObjectURL, revokeObjectURL }));
});
afterEach(() => {
  cleanups.splice(0).forEach((dispose) => dispose());
  vi.unstubAllGlobals();
});

const setup = (open = true) => {
  const wrapper = mount(AttachmentViewerDialog, {
    props: { attachment: a, open },
    global: { mocks: { $t: (key: string) => key }, stubs: { Button: { template: '<div><slot /></div>' } } },
  });
  let mounted = true;
  const unmount = () => {
    if (mounted) wrapper.unmount();
    mounted = false;
  };
  cleanups.push(unmount);
  return { wrapper, unmount };
};

describe('attachment viewer component lifecycle', () => {
  it('loads only when open, ignores a delayed close, and preserves image/open/download on reopen', async () => {
    const pending = deferred();
    load.mockReturnValueOnce(pending.promise);
    const { wrapper, unmount } = setup(false);
    expect(load).not.toHaveBeenCalled();
    await wrapper.setProps({ open: true });
    expect(load).toHaveBeenCalledWith({ id: a.id, mimeType: a.mimeType });
    await wrapper.setProps({ open: false });
    pending.resolve(png());
    await flushPromises();
    expect(createObjectURL).not.toHaveBeenCalled();
    expect(wrapper.find('a').exists()).toBe(false);
    load.mockResolvedValueOnce(png());
    await wrapper.setProps({ open: true });
    await flushPromises();
    expect(wrapper.get('img').attributes('src')).toBe('blob:preview');
    expect(wrapper.get('a[target="_blank"]').attributes('href')).toBe('blob:preview');
    expect(wrapper.get('a[download]').attributes()).toMatchObject({ href: 'blob:preview', download: a.filename });
    await wrapper.setProps({ open: false });
    expect(revokeObjectURL).toHaveBeenCalledTimes(1);
    expect(revokeObjectURL).toHaveBeenCalledWith('blob:preview');
    unmount();
    expect(revokeObjectURL).toHaveBeenCalledTimes(1);
  });

  it('invalidates on the dialog close signal before the controlled prop is rendered', async () => {
    const pending = deferred();
    load.mockReturnValueOnce(pending.promise);
    const wrapper = mount(AttachmentViewerDialog, {
      props: { attachment: a, open: true, 'onUpdate:open': () => {} },
      global: { mocks: { $t: (key: string) => key } },
    });
    cleanups.push(() => wrapper.unmount());
    wrapper.getComponent(ResponsiveDialog).vm.$emit('update:open', false);
    pending.resolve(png());
    await flushPromises();
    expect(wrapper.props('open')).toBe(true);
    expect(wrapper.emitted('update:open')).toEqual([[false]]);
    expect(createObjectURL).not.toHaveBeenCalled();
  });

  it('ignores stale success after switch failure and recovers the PDF preview on reopen', async () => {
    const first = deferred();
    const second = deferred();
    load.mockReturnValueOnce(first.promise).mockReturnValueOnce(second.promise);
    const { wrapper, unmount } = setup();
    await wrapper.setProps({ attachment: b });
    expect(load).toHaveBeenLastCalledWith({ id: b.id, mimeType: b.mimeType });
    second.reject(new Error('synthetic failure'));
    await flushPromises();
    first.resolve(png());
    await flushPromises();
    expect(createObjectURL).not.toHaveBeenCalled();
    expect(wrapper.text()).toContain('dialogs.manageTransaction.form.attachments.viewer.loadFailed');
    expect(wrapper.find('a').exists()).toBe(false);
    await wrapper.setProps({ open: false });
    load.mockResolvedValueOnce(pdf());
    await wrapper.setProps({ open: true });
    await flushPromises();
    expect(wrapper.get('iframe').attributes('src')).toBe('blob:preview#navpanes=0&pagemode=none');
    expect(wrapper.get('a[download]').attributes('download')).toBe(b.filename);
    unmount();
    expect(revokeObjectURL).toHaveBeenCalledTimes(1);
    expect(revokeObjectURL).toHaveBeenCalledWith('blob:preview');
  });

  it.each([true, false])('ignores delayed settlement after unmount (success=%s)', async (success) => {
    const pending = deferred();
    load.mockReturnValueOnce(pending.promise);
    const { unmount } = setup();
    unmount();
    if (success) pending.resolve(png());
    else pending.reject(new Error('synthetic late failure'));
    await flushPromises();
    expect(createObjectURL).not.toHaveBeenCalled();
    expect(revokeObjectURL).not.toHaveBeenCalled();
  });

  it('forwards close autofocus only for a closed preview, not an open surface replacement', async () => {
    load.mockResolvedValueOnce(png());
    const { wrapper } = setup();
    const event = new Event('close-auto-focus', { cancelable: true });
    wrapper.getComponent(ResponsiveDialog).vm.$emit('close-auto-focus', event);
    expect(wrapper.emitted('close-auto-focus')).toBeUndefined();
    await wrapper.setProps({ open: false });
    wrapper.getComponent(ResponsiveDialog).vm.$emit('close-auto-focus', event);
    expect(wrapper.emitted('close-auto-focus')).toEqual([[event]]);
  });
});

describe('attachment preview keyboard invoker', () => {
  it('returns focus only to the exact connected keyboard invoker and consumes it', () => {
    const parent = document.createElement('div');
    const firstButton = document.createElement('button');
    const secondButton = document.createElement('button');
    const close = document.createElement('button');
    parent.append(firstButton, secondButton, close);
    document.body.append(parent);
    cleanups.push(() => parent.remove());
    const focus = createAttachmentPreviewFocus();
    const remember = (target: HTMLElement, detail: number) => {
      target.addEventListener('click', focus.remember, { once: true });
      target.dispatchEvent(new MouseEvent('click', { detail }));
      close.focus();
    };
    const restore = (parentOpen = true) => {
      const event = new Event('close-auto-focus', { cancelable: true });
      focus.restore(event, parentOpen);
      return event.defaultPrevented;
    };
    remember(secondButton, 0);
    expect(restore()).toBe(true);
    expect(document.activeElement).toBe(secondButton);
    close.focus();
    expect(restore()).toBe(false);
    remember(firstButton, 1);
    expect(restore()).toBe(false);
    remember(firstButton, 0);
    expect(restore(false)).toBe(false);
    remember(firstButton, 0);
    firstButton.disabled = true;
    expect(restore()).toBe(false);
    firstButton.disabled = false;
    remember(firstButton, 0);
    firstButton.setAttribute('inert', '');
    expect(restore()).toBe(false);
    firstButton.removeAttribute('inert');
    remember(firstButton, 0);
    firstButton.remove();
    expect(restore()).toBe(false);
    expect(document.activeElement).toBe(close);
  });
});
