// @vitest-environment jsdom
import { flushPromises, mount } from '@vue/test-utils';
import { describe, expect, it, vi } from 'vitest';
import { defineComponent, nextTick } from 'vue';
import { createI18n } from 'vue-i18n';

import FileUpload from './file-upload.vue';

const Dropzone = defineComponent({
  name: 'FileDropzone',
  props: ['modelValue'],
  emits: ['update:modelValue'],
  template: '<div />',
});

function setup() {
  const view = mount(FileUpload, {
    global: {
      plugins: [createI18n({ legacy: false, locale: 'en', missing: (_locale, key) => key })],
      stubs: { FileDropzone: Dropzone },
    },
  });
  const dropzone = view.getComponent(Dropzone);
  const select = (file: File | null) => dropzone.vm.$emit('update:modelValue', file);
  return { view, dropzone, select };
}

function pendingFile(name: string) {
  const file = new File([], name);
  let resolve!: (text: string) => void;
  let reject!: (error: Error) => void;
  const reading = new Promise<string>((ok, fail) => {
    resolve = ok;
    reject = fail;
  });
  Object.defineProperty(file, 'text', { value: vi.fn(() => reading) });
  return { file, resolve, reject };
}

describe('securities price file ownership', () => {
  it.each(['resolves', 'rejects'] as const)('keeps a replacement selected when the old read %s', async (outcome) => {
    const { view, dropzone, select } = setup();
    const original = pendingFile('original.csv');
    const replacement = pendingFile('replacement.csv');
    select(original.file);
    await nextTick();
    expect(original.file.text).toHaveBeenCalledOnce();
    select(replacement.file);
    await nextTick();
    expect(replacement.file.text).toHaveBeenCalledOnce();
    if (outcome === 'resolves') original.resolve('date,price\n2026-01-01,4');
    else original.reject(new Error('old read failed'));
    await flushPromises();
    expect(dropzone.props('modelValue')).toBe(replacement.file);
    expect(view.emitted('fileLoaded')).toBeUndefined();
    expect(view.emitted('error')).toBeUndefined();

    replacement.resolve('date,price\n2026-01-02,9');
    await flushPromises();
    expect(view.emitted('fileLoaded')).toEqual([
      [{ content: [{ date: '2026-01-02', price: '9' }], fileName: 'replacement.csv', fileType: 'csv' }],
    ]);
    expect(dropzone.props('modelValue')).toBeNull();
    view.unmount();
  });

  it('suppresses a removed read and lets the current unreadable file report then reset', async () => {
    const { view, dropzone, select } = setup();
    const removed = pendingFile('removed.json');
    select(removed.file);
    await nextTick();
    expect(removed.file.text).toHaveBeenCalledOnce();
    select(null);
    await nextTick();
    removed.resolve('[{"price":1}]');
    await flushPromises();
    expect(view.emitted('fileLoaded')).toBeUndefined();

    const unreadable = pendingFile('unreadable.json');
    select(unreadable.file);
    await nextTick();
    expect(unreadable.file.text).toHaveBeenCalledOnce();
    unreadable.reject(new Error('cannot read'));
    await flushPromises();
    expect(view.emitted('error')).toEqual([['settings.admin.priceUpload.fileUpload.errors.parseFailed']]);
    expect(dropzone.props('modelValue')).toBeNull();
    view.unmount();
  });
});
