import type { TagMappingConfig } from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { type PropType, defineComponent, h, nextTick, reactive, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import ResolveValuesStep from './index.vue';

const stores = vi.hoisted(() => ({
  importStore: vi.fn(),
  tags: vi.fn(),
}));
vi.mock('@/stores/import-export', () => ({ useImportExportStore: stores.importStore }));
vi.mock('@/stores/tags', () => ({ useTagsStore: stores.tags }));
vi.mock('@/stores/categories/categories', async () => {
  const { reactive: makeReactive } = await import('vue');
  return { useCategoriesStore: () => makeReactive({ formattedCategories: [] }) };
});
vi.mock('@/stores/accounts', async () => {
  const { reactive: makeReactive } = await import('vue');
  return { useAccountsStore: () => makeReactive({ importLinkableAccounts: [] }) };
});

const personalId = '00000000-0000-4000-8000-000000000021';
const workId = '00000000-0000-4000-8000-000000000004';
const missingId = '00000000-0000-4000-8000-000000000099';

const prefix = 'pages.importExport.resolveValues.';
const label = (key: string) => prefix + key;
const i18n = createI18n({
  legacy: false,
  locale: 'en',
  missingWarn: false,
  fallbackWarn: false,
  messages: {
    en: { pages: { importExport: { resolveValues: { tags: { resolvedCount: '{resolved} of {total} resolved' } } } } },
  },
});

const MappingTable = defineComponent({
  props: ['items', 'rowKey', 'getRowClass'],
  setup(props, { slots }) {
    return () =>
      h(
        'div',
        (props.items as string[]).map((item) =>
          h(
            'article',
            { key: props.rowKey(item), class: props.getRowClass(item) },
            ['status', 'name', 'action', 'target'].flatMap((cell) => slots[`cell:${cell}`]?.({ item }) ?? []),
          ),
        ),
      );
  },
});

type Option = { value: string; label: string };

const SelectField = defineComponent({
  props: {
    placeholder: String,
    modelValue: Object,
    values: { type: Array as PropType<Option[]>, required: true },
    clearable: Boolean,
  },
  emits: ['update:modelValue'],
  setup(props, { emit }) {
    return () =>
      h(
        'select',
        {
          'aria-label': props.placeholder,
          'data-clearable': Boolean(props.clearable),
          value: props.modelValue?.value ?? '',
          onChange: (event: Event) => {
            const element = event.target as HTMLSelectElement;
            emit(
              'update:modelValue',
              props.values.find((option: { value: string }) => option.value === element.value) ?? null,
            );
          },
        },
        [
          h('option', { value: '' }),
          ...props.values.map((option: { value: string; label: string }) =>
            h('option', { value: option.value }, option.label),
          ),
        ],
      );
  },
});

function mountStep(section: 'accounts' | 'categories' = 'categories') {
  const state = reactive({
    isExtracting: false,
    extractError: '',
    currencyMismatchWarning: '',
    uniqueAccountsInCSV: [],
    skippedAccountNames: [],
    needsCategoryResolution: false,
    needsTagResolution: true,
    visibleCategoriesToResolve: [],
    visibleTagsToResolve: ['Avocado', 'Blueberry'],
    tagMapping: {} as TagMappingConfig,
    tagsLoadFailed: false,
    isResolveAccountsStepValid: true,
    isResolveCategoriesStepValid: false,
    isDetectingDuplicates: false,
    needsCategoriesResolveStep: true,
    isAiMappingCategories: false,
    detectError: '',
    prepareResolveStep: vi.fn(),
    quickMapExactMatches: vi.fn(),
    quickCreateNewForUnmatched: vi.fn(),
    quickSkipAllTags: vi.fn(),
    resetResolveEntity: vi.fn(),
    detectDuplicates: vi.fn(),
    goNext: vi.fn(),
  });
  const tagStore = reactive({
    tags: ref([
      { id: personalId, name: 'Personal' },
      { id: workId, name: 'Work' },
    ]),
  });
  stores.importStore.mockReturnValue(state);
  stores.tags.mockReturnValue(tagStore);
  const wrapper = mount(ResolveValuesStep, {
    props: { section },
    global: {
      plugins: [i18n],
      stubs: {
        MappingTable,
        SelectField,
        StatusIndicator: defineComponent({
          props: ['status'],
          template: '<span :data-status="status" />',
        }),
        QuickActionsToolbar: defineComponent({
          props: ['actions'],
          template:
            '<div><button v-for="action in actions" :key="action.label" @click="action.onClick">{{ action.label }}</button></div>',
        }),
        Callout: defineComponent({ template: '<div><slot /></div>' }),
      },
    },
  });
  return { wrapper, state, tagStore };
}

describe('CSV resolve values tag boundary', () => {
  it('keeps exact row identities and ordered target choices through select, clear, skip and create', async () => {
    const { wrapper, state } = mountStep();
    const [avocado, blueberry] = wrapper.findAll('article');
    expect(state.prepareResolveStep).toHaveBeenCalledTimes(1);
    expect(avocado!.text()).toContain('Avocado');
    expect(blueberry!.text()).toContain('Blueberry');
    expect(wrapper.text()).toContain('0 of 2 resolved');
    expect(avocado!.get('[data-status]').attributes('data-status')).toBe('needs-attention');
    const action = () => avocado!.get(`select[aria-label="${label('selectAction')}"]`);
    const target = () => avocado!.get(`select[aria-label="${label('tags.selectTarget')}"]`);

    await action().setValue('link-existing');
    expect(state.tagMapping).toEqual({ Avocado: { action: 'link-existing', tagId: '' } });
    expect(target().attributes('data-clearable')).toBe('true');
    expect(
      target()
        .findAll('option')
        .map((option) => option.attributes('value')),
    ).toEqual(['', personalId, workId]);
    await target().setValue(personalId);
    expect(state.tagMapping).toEqual({ Avocado: { action: 'link-existing', tagId: personalId } });
    expect(avocado!.get('[data-status]').attributes('data-status')).toBe('auto-matched');
    expect(wrapper.text()).toContain('1 of 2 resolved');

    // Multiple source values can intentionally link to the same opaque target.
    const secondAction = blueberry!.get(`select[aria-label="${label('selectAction')}"]`);
    await secondAction.setValue('link-existing');
    await blueberry!.get(`select[aria-label="${label('tags.selectTarget')}"]`).setValue(personalId);
    expect(state.tagMapping).toEqual({
      Avocado: { action: 'link-existing', tagId: personalId },
      Blueberry: { action: 'link-existing', tagId: personalId },
    });
    expect(wrapper.text()).toContain('2 of 2 resolved');
    await secondAction.setValue('');

    await target().setValue('');
    expect(state.tagMapping).toEqual({ Avocado: { action: 'link-existing', tagId: '' } });
    expect(wrapper.text()).toContain('0 of 2 resolved');
    await action().setValue('skip');
    expect(state.tagMapping).toEqual({ Avocado: { action: 'skip' } });
    expect(avocado!.get('[data-status]').attributes('data-status')).toBe('skipped');
    await action().setValue('create-new');
    expect(state.tagMapping).toEqual({ Avocado: { action: 'create-new' } });
    expect(avocado!.get('[data-status]').attributes('data-status')).toBe('will-create');
    await action().setValue('');
    expect(state.tagMapping).toEqual({});
    expect(wrapper.text()).toContain('0 of 2 resolved');
    expect(state.detectDuplicates).not.toHaveBeenCalled();
    expect(state.goNext).not.toHaveBeenCalled();

    wrapper.unmount();
  });

  it('keeps empty and failed targets distinct, scopes each quick action to tags, and removes controls in accounts', async () => {
    const { wrapper, state, tagStore } = mountStep();
    state.tagMapping.Avocado = { action: 'link-existing', tagId: missingId };
    await nextTick();
    const row = wrapper.get('article');
    expect(row.get(`select[aria-label="${label('tags.selectTarget')}"]`).element).toHaveProperty('value', '');

    tagStore.tags = [];
    await nextTick();
    expect(row.text()).toContain(label('tags.noExistingTags'));
    state.tagsLoadFailed = true;
    await nextTick();
    expect(row.text()).toContain(label('tags.loadFailed'));
    expect(row.text()).not.toContain(label('tags.noExistingTags'));

    const expectedActions = ['mapExactMatches', 'createNewForUnmatched', 'skipAll', 'reset'].map((key) =>
      label(`quickActions.${key}`),
    );
    expect(
      wrapper
        .get('section')
        .findAll('button')
        .map((button) => button.text()),
    ).toEqual(expectedActions);
    for (const actionLabel of expectedActions) {
      const button = wrapper.findAll('button').find((candidate) => candidate.text() === actionLabel);
      expect(button).toBeDefined();
      await button!.trigger('click');
    }
    expect(state.quickMapExactMatches).toHaveBeenCalledExactlyOnceWith({ entity: 'tags' });
    expect(state.quickCreateNewForUnmatched).toHaveBeenCalledExactlyOnceWith({ entity: 'tags' });
    expect(state.quickSkipAllTags).toHaveBeenCalledTimes(1);
    expect(state.resetResolveEntity).toHaveBeenCalledExactlyOnceWith({ entity: 'tags' });

    await wrapper.setProps({ section: 'accounts' });
    expect(wrapper.findAll('article')).toHaveLength(0);
    expect(state.prepareResolveStep).toHaveBeenCalledTimes(1);
    expect(state.detectDuplicates).not.toHaveBeenCalled();
    wrapper.unmount();
  });
});
