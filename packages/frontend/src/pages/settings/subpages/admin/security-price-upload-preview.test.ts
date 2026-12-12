// @vitest-environment jsdom
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { flushPromises, shallowMount } from '@vue/test-utils';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import SecurityPriceUpload from './security-price-upload.vue';

const mocks = vi.hoisted(() => ({
  admin: true,
  upload: vi.fn(),
  range: vi.fn(),
  search: vi.fn(),
  notice: vi.fn(),
}));

vi.mock('@/api/securities', () => ({
  bulkUploadPrices: mocks.upload,
  getPriceUploadInfo: mocks.range,
  searchSecurities: mocks.search,
}));
vi.mock('@/components/notification-center', () => ({
  NotificationType: { error: 'error', success: 'success' },
  useNotificationCenter: () => ({ addNotification: mocks.notice }),
}));
vi.mock('@/composable', () => ({ useIsAdmin: () => ({ isAdmin: ref(mocks.admin) }) }));

const Dialog = defineComponent({
  name: 'ResponsiveDialog',
  emits: ['update:open'],
  template: '<section><slot /></section>',
});
const Input = defineComponent({
  name: 'InputField',
  props: { modelValue: String },
  emits: ['update:modelValue'],
  template: '<input :value="modelValue" @input="$emit(\'update:modelValue\', $event.target.value)" />',
});
const Button = defineComponent({ name: 'Button', template: '<button><slot /></button>' });
const Preview = defineComponent({
  name: 'DataPreviewTable',
  props: { data: Array, existingPrices: Array },
  template: '<div data-testid="read-only-price-table" />',
});

const prefix = 'settings.admin.priceUpload.';
const security = { symbol: 'PRICE-SYNTH', currencyCode: 'USD', name: 'Synthetic price fixture' };
const priceRange = { currencyCode: 'USD', oldestDate: '2024-01-01T00:00:00Z', newestDate: '2027-01-01T00:00:00Z' };

const fixture = () => {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const wrapper = shallowMount(SecurityPriceUpload, {
    global: {
      plugins: [
        createI18n({
          legacy: false,
          locale: 'en',
          messages: {
            en: {
              settings: {
                admin: {
                  priceUpload: {
                    fieldMapper: { records: '{count} fixture rows' },
                    notifications: { uploadFailed: 'Upload refused: {error}' },
                  },
                },
              },
            },
          },
          missing: (_locale, key) => key,
        }),
        [VueQueryPlugin, { queryClient }],
      ],
      stubs: {
        ResponsiveDialog: Dialog,
        InputField: Input,
        Button,
        DataPreviewTable: Preview,
        SecurityPriceUploadPreview: false,
        SecurityPriceUploadFinalization: false,
        SecurityPriceUploadFileSummary: false,
      },
    },
  });

  const click = async (label: string) => {
    const button = wrapper.findAll('button').find((entry) => entry.text() === prefix + label);
    expect(button).toBeDefined();
    await button!.trigger('click');
  };

  const select = async () => {
    await wrapper.get('input').setValue('PRICE-SYNTH');
    await vi.waitFor(() => expect(wrapper.get('li').text()).toContain(security.symbol));
    await wrapper.get('li').trigger('click');
    await flushPromises();
  };

  const map = async ({ content, fileName }: { content: { price: string; date: string }[]; fileName: string }) => {
    wrapper.getComponent({ name: 'FileUpload' }).vm.$emit('fileLoaded', { content, fileName, fileType: 'csv' });
    await flushPromises();
    wrapper
      .getComponent({ name: 'FieldMapper' })
      .vm.$emit('mappingComplete', { price: 'price', date: 'date' }, 'yyyy-MM-dd');
    await flushPromises();
  };

  return { wrapper, queryClient, click, select, map };
};

beforeEach(() => {
  vi.resetAllMocks();
  mocks.admin = true;
  mocks.search.mockResolvedValue([security]);
  mocks.range.mockResolvedValue(priceRange);
});

describe('security price upload preview authority', () => {
  it('displays unchanged mapped rows, delegates file replacement, and submits only the reviewed target/payload', async () => {
    const { wrapper, click, select, map, queryClient } = fixture();
    try {
      await select();
      const firstFile = [
        { price: '99.50', date: '2026-01-02' },
        { price: '88.25', date: '2026-01-03' },
      ];
      await map({ content: firstFile, fileName: 'old-preview.csv' });
      expect(wrapper.text()).toContain('old-preview.csv');
      expect(wrapper.text()).toContain('2 fixture rows');

      await click('fieldMapper.continueButton');
      expect(wrapper.text()).toContain('old-preview.csv');
      expect(wrapper.text()).toContain('2 fixture rows');
      expect(wrapper.getComponent(Preview).props('data')).toEqual([
        { price: 99.5, date: '2026-01-02', currency: 'USD' },
        { price: 88.25, date: '2026-01-03', currency: 'USD' },
      ]);
      expect(wrapper.getComponent(Preview).props('existingPrices')).toEqual([]);
      expect(mocks.upload).not.toHaveBeenCalled();

      await click('preview.backButton');
      expect(wrapper.findComponent(Preview).exists()).toBe(false);
      expect(wrapper.text()).toContain('old-preview.csv');
      await click('fieldMapper.continueButton');
      await click('fieldMapper.changeFileButton');
      expect(wrapper.findComponent(Preview).exists()).toBe(false);
      expect(wrapper.findComponent({ name: 'FileUpload' }).exists()).toBe(true);

      const currentFile = [
        { price: '0.000000004', date: '2026-01-04' },
        { price: '12.650000015', date: '2026-01-05' },
      ];
      const expectedRows = [
        { price: 0.000000004, date: '2026-01-04', currency: 'USD' },
        { price: 12.650000015, date: '2026-01-05', currency: 'USD' },
      ];
      await map({ content: currentFile, fileName: 'current-preview.csv' });
      await click('fieldMapper.continueButton');
      expect(wrapper.text()).toContain('current-preview.csv');
      expect(wrapper.text()).not.toContain('old-preview.csv');
      expect(wrapper.getComponent(Preview).props('data')).toEqual(expectedRows);
      expect(mocks.upload).not.toHaveBeenCalled();

      await click('preview.continueButton');
      const options = wrapper.findAll<HTMLInputElement>('input[type="checkbox"]');
      expect(options).toHaveLength(2);
      await options[1]!.setValue(true);
      mocks.upload.mockRejectedValueOnce(new Error('Synthetic nonrepresentable price rejection'));
      await click('options.uploadButton');
      await flushPromises();

      expect(mocks.upload).toHaveBeenCalledExactlyOnceWith({
        searchResult: security,
        prices: expectedRows,
        autoFilter: true,
        override: true,
      });
      expect(mocks.notice).toHaveBeenCalledExactlyOnceWith({
        text: 'Upload refused: Synthetic nonrepresentable price rejection',
        type: 'error',
      });
      expect(wrapper.text()).toContain(prefix + 'options.title');
      expect(wrapper.text()).not.toContain(prefix + 'result.inserted');
      expect(queryClient.getQueryData(['security-price-upload-info', 'USD'])).toEqual(priceRange);
      expect(mocks.search).toHaveBeenCalledExactlyOnceWith({ query: 'PRICE-SYNTH' });
      expect(mocks.range).toHaveBeenCalledExactlyOnceWith('USD');
    } finally {
      wrapper.unmount();
      queryClient.clear();
    }
  });

  it('leaves invalid dates in the mapping step without dispatching upload', async () => {
    const { wrapper, click, select, map, queryClient } = fixture();
    try {
      await select();
      await map({
        content: [{ price: '10.00', date: 'not-a-date' }],
        fileName: 'invalid-date.csv',
      });
      await click('fieldMapper.continueButton');
      expect(wrapper.findComponent(Preview).exists()).toBe(false);
      expect(wrapper.text()).toContain('invalid-date.csv');
      expect(wrapper.text()).toContain('1 fixture rows');
      expect(mocks.notice).toHaveBeenCalledExactlyOnceWith({
        text: 'Invalid date "not-a-date" at row 1. Please check your date format selection.',
        type: 'error',
      });
      expect(mocks.upload).not.toHaveBeenCalled();
    } finally {
      wrapper.unmount();
      queryClient.clear();
    }
  });

  it('does not mount any upload or read controls for a non-admin', async () => {
    mocks.admin = false;
    const { wrapper, queryClient } = fixture();
    try {
      await flushPromises();
      expect(wrapper.findComponent(Dialog).exists()).toBe(false);
      expect(wrapper.findComponent(Preview).exists()).toBe(false);
      expect(mocks.search).not.toHaveBeenCalled();
      expect(mocks.range).not.toHaveBeenCalled();
      expect(mocks.upload).not.toHaveBeenCalled();
    } finally {
      wrapper.unmount();
      queryClient.clear();
    }
  });
});
