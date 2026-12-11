import type { FormattedCategory } from '@/common/types';
import { CATEGORY_TYPES, type RecordId } from '@bt/shared/types';
import { USER_CATEGORIES } from '@tests/mocks';
import { mount } from '@vue/test-utils';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { computed, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import CategorySelectField from './category-select-field.vue';

const viewport = vi.hoisted(() => ({ mobile: false }));
vi.mock('@/composable/window-breakpoints', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/composable/window-breakpoints')>()),
  useWindowBreakpoints: () => computed(() => viewport.mobile),
}));
vi.mock('@/composable/use-keyboard-viewport', () => ({ useKeyboardViewport: () => ref(undefined) }));
vi.mock('@/components/common/category-circle.vue', () => ({
  default: { props: ['category', 'categoriesMap'], template: '<span data-circle />' },
}));

const category = { id: 'a', name: 'Food', subCategories: [] } as unknown as FormattedCategory;
const cleanup: Array<() => void> = [];
afterEach(() => cleanup.splice(0).forEach((dispose) => dispose()));

function setup(mobile: boolean) {
  viewport.mobile = mobile;
  const i18n = createI18n({
    legacy: false,
    locale: 'en',
    messages: {
      en: {
        fields: { categorySelect: { selectCategoryLabel: 'Select category', clearSelectionLabel: 'Clear category' } },
      },
      id: {
        fields: { categorySelect: { selectCategoryLabel: 'Pilih kategori', clearSelectionLabel: 'Hapus kategori' } },
      },
    },
    missingWarn: false,
    fallbackWarn: false,
  });
  const wrapper = mount(CategorySelectField, {
    props: { values: [category], modelValue: category, clearable: true, placeholder: 'Choose' },
    global: { plugins: [i18n] },
  });
  cleanup.push(() => wrapper.unmount());
  return { wrapper, i18n };
}

describe('category select shared trigger presentation', () => {
  it.each([false, true])('keeps clear outside the trigger and emits only null (mobile=%s)', async (mobile) => {
    const { wrapper, i18n } = setup(mobile);
    const trigger = wrapper.get('button[aria-label="Select category"]');
    const clear = wrapper.get('button[aria-label="Clear category"]');
    expect(trigger.text()).toContain('Food');
    expect(trigger.element.contains(clear.element)).toBe(false);
    expect(trigger.attributes('aria-expanded')).toBe('false');
    i18n.global.locale.value = 'id';
    await vi.waitFor(() => expect(trigger.attributes('aria-label')).toBe('Pilih kategori'));
    await wrapper.get('button[aria-label="Hapus kategori"]').trigger('click');
    expect(wrapper.emitted('update:model-value')).toEqual([[null]]);
    expect(trigger.attributes('aria-expanded')).toBe('false');
    expect(trigger.text()).toContain('Choose');
  });

  it.each([false, true])('keeps native disabled state and hides clear (mobile=%s)', async (mobile) => {
    const { wrapper } = setup(mobile);
    await wrapper.setProps({ disabled: true });
    expect(wrapper.get('button[aria-label="Select category"]').attributes('disabled')).toBeDefined();
    expect(wrapper.find('button[aria-label="Clear category"]').exists()).toBe(false);
    expect(wrapper.emitted('update:model-value')).toBeUndefined();
  });
});

describe('category select option tree, without changing caller ownership', () => {
  it.each([false, true])(
    'projects tree, hidden search and exact selected payload through the real picker (mobile=%s)',
    async (mobile) => {
      viewport.mobile = mobile;
      const scroll = Object.getOwnPropertyDescriptor(HTMLElement.prototype, 'scrollIntoView');
      Object.defineProperty(HTMLElement.prototype, 'scrollIntoView', { configurable: true, value: vi.fn() });
      const make = (id: string, name: string, subCategories: FormattedCategory[] = []): FormattedCategory => ({
        ...USER_CATEGORIES[0]!,
        id: `synthetic-${id}` as RecordId,
        name,
        subCategories,
      });
      const grandchild = make('grandchild', 'Secret Child');
      const branch = make('branch', 'Visible Branch', [grandchild]);
      const root = make('root', 'Top Root', [branch]);
      const internal = { ...make('intern', 'Internal Accounting'), type: CATEGORY_TYPES.internal };
      const foreign = make('removed-by-caller', 'Legacy Old Choice');
      const i18n = createI18n({
        legacy: false,
        locale: 'en',
        messages: {
          en: {
            fields: {
              categorySelect: {
                selectCategoryLabel: 'Select category',
                searchCategoryLabel: 'Search category',
                clearSearchLabel: 'Clear search',
                collapseAll: 'Collapse all',
                expandAll: 'Expand all',
                collapseGroup: 'Collapse {name}',
                expandGroup: 'Expand {name}',
                sharedOwnerNotice: 'Showing {owner}',
                noCategoriesFound: 'No options',
              },
            },
          },
        },
        missingWarn: false,
        fallbackWarn: false,
      });
      const wrapper = mount(CategorySelectField, {
        attachTo: document.body,
        props: {
          values: [internal, root, foreign],
          unlistedIds: new Set([grandchild.id]),
          sharedOwnerUsername: 'fixture-owner',
        },
        global: { plugins: [i18n] },
      });
      cleanup.push(() => {
        wrapper.unmount();
        if (scroll) Object.defineProperty(HTMLElement.prototype, 'scrollIntoView', scroll);
        else Reflect.deleteProperty(HTMLElement.prototype, 'scrollIntoView');
      });
      const trigger = wrapper.get<HTMLButtonElement>('button[aria-label="Select category"]');
      const getDialog = () => document.querySelector<HTMLElement>('[role="dialog"]');
      const labels = () =>
        [...(getDialog()?.querySelectorAll('[role="option"]') ?? [])].map((el) => el.textContent?.trim());
      const click = (label: string) => {
        const button = getDialog()!.querySelector<HTMLButtonElement>(`button[aria-label="${label}"]`);
        expect(button).not.toBeNull();
        button!.click();
      };
      await trigger.trigger('click');
      await vi.waitFor(() =>
        expect(labels()).toEqual(['Top Root', 'Visible Branch', 'Legacy Old Choice', 'Internal Accounting']),
      );
      expect(getDialog()!.querySelector('[role="note"]')?.textContent).toContain('@fixture-owne…');
      click('Collapse Top Root');
      await vi.waitFor(() => expect(labels()).toEqual(['Top Root', 'Legacy Old Choice', 'Internal Accounting']));
      click('Expand all');
      await vi.waitFor(() => expect(labels()).toContain('Visible Branch'));

      // Parent replaces the visible set, e.g. a scoped account switch. Search must never recover old subtree choices.
      await wrapper.setProps({ values: [internal, root] });
      expect(labels()).not.toContain('Legacy Old Choice');
      const search = getDialog()!.querySelector<HTMLInputElement>('input[aria-label="Search category"]')!;
      search.focus();
      search.value = 'sEcReT';
      search.dispatchEvent(new Event('input', { bubbles: true }));
      await vi.waitFor(() => expect(labels()).toEqual(['Secret Child']));
      expect(getDialog()!.textContent).toContain('Top Root');
      expect(getDialog()!.querySelector('button[aria-label="Collapse all"]')).toBeNull();
      const option = getDialog()!.querySelector<HTMLElement>('[role="option"]')!;
      expect(option.parentElement?.style.paddingLeft).toBe('0px');
      option.click();
      await vi.waitFor(() =>
        expect(wrapper.emitted('update:model-value')).toEqual([
          [
            {
              ...grandchild,
              depth: 2,
              rootParentId: root.id,
              rootParentName: root.name,
              ancestorIds: [root.id, branch.id],
            },
          ],
        ]),
      );
      await vi.waitFor(() => expect(trigger.text()).toContain('Secret Child'));
      expect(wrapper.emitted('update:model-value')).toHaveLength(1);
      await vi.waitFor(() => expect(trigger.attributes('aria-expanded')).toBe('false'));
      if (!mobile) await vi.waitFor(() => expect(document.activeElement).toBe(trigger.element));
    },
  );
});
