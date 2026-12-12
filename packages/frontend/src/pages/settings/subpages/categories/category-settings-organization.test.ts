import { type FormattedCategory } from '@/common/types';
import { CATEGORY_ORDER_ROOT_KEY, CATEGORY_TYPES, type CategoryOrder, type RecordId } from '@bt/shared/types';
import { flushPromises, mount } from '@vue/test-utils';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { computed, nextTick, reactive, ref } from 'vue';

import CategorySettings from './index.vue';
import { category, uuid } from './test-fixtures';

const mocks = vi.hoisted(() => ({
  edit: vi.fn<({ categoryId, parentId }: { categoryId: RecordId; parentId: RecordId | null }) => Promise<void>>(),
  patch: vi.fn<({ categoryOrder }: { categoryOrder: CategoryOrder }) => Promise<void>>(),
  reload: vi.fn(),
  transactionCount: vi.fn(),
  delete: vi.fn(),
  readStore: vi.fn(),
  notifyError: vi.fn(),
  notifySuccess: vi.fn(),
  push: vi.fn(),
  coarse: false,
}));

vi.mock('@/api', () => ({
  editCategory: mocks.edit,
  getCategoryTransactionCount: mocks.transactionCount,
  deleteCategory: mocks.delete,
}));
vi.mock('@/js/errors', () => ({ ApiErrorResponseError: class ApiErrorResponseError extends Error {} }));
vi.mock('@/composable/data-queries/user-settings', () => ({ useUserSettings: () => ({ patchAsync: mocks.patch }) }));
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({
    addErrorNotification: mocks.notifyError,
    addSuccessNotification: mocks.notifySuccess,
  }),
}));
vi.mock('@/stores/categories/categories', () => ({ useCategoriesStore: mocks.readStore }));
vi.mock('@/routes', () => ({ ROUTES_NAMES: { transactions: 'transactions', analytics: 'analytics' } }));
vi.mock('vue-router', () => ({ useRouter: () => ({ push: mocks.push }) }));
vi.mock('@vueuse/core', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@vueuse/core')>()),
  useMediaQuery: () => ref(mocks.coarse),
}));
vi.mock('@/components/lib/ui/card', () => ({
  Card: { template: '<article><slot /></article>' },
  CardHeader: { template: '<header><slot /></header>' },
  CardContent: { template: '<main><slot /></main>' },
}));
vi.mock('@/components/lib/ui/tooltip', () => ({ DesktopOnlyTooltip: { template: '<span><slot /></span>' } }));
vi.mock('@/components/lib/ui/popover', () => ({
  Popover: { name: 'QueuePopover', props: ['open'], emits: ['update:open'], template: '<div><slot /></div>' },
  PopoverTrigger: { template: '<div><slot /></div>' },
  PopoverContent: { name: 'QueueContent', emits: ['open-auto-focus'], template: '<div><slot /></div>' },
}));
vi.mock('@/components/lib/ui/alert-dialog', () => ({
  AlertDialog: { name: 'DeleteAlert', props: ['open'], template: '<div v-if="open"><slot /></div>' },
  AlertDialogAction: { template: '<button><slot /></button>' },
  AlertDialogCancel: { template: '<button><slot /></button>' },
  AlertDialogContent: { template: '<div><slot /></div>' },
  AlertDialogDescription: { template: '<div><slot /></div>' },
  AlertDialogFooter: { template: '<footer><slot /></footer>' },
  AlertDialogHeader: { template: '<header><slot /></header>' },
  AlertDialogTitle: { template: '<h3><slot /></h3>' },
}));
vi.mock('@/components/common/docs-link.vue', () => ({ default: { template: '<i />' } }));
vi.mock('@/components/dialogs/category-form-dialog.vue', () => ({
  default: {
    name: 'CategoryForm',
    props: ['open', 'category', 'parentCategory'],
    emits: ['saved', 'update:open'],
    template: '<i />',
  },
}));
vi.mock('./components/move-category-dialog.vue', () => ({
  default: {
    name: 'CategoryMove',
    props: ['open', 'category'],
    emits: ['moved', 'update:open'],
    template: '<i />',
  },
}));
vi.mock('@/components/dialogs/reassign-category-dialog.vue', () => ({
  default: { name: 'Reassign', props: ['open', 'category', 'transactionCount'], template: '<i />' },
}));
vi.mock('@/components/common/accordion/accordion.vue', () => ({
  default: {
    name: 'CategoryTree',
    props: ['categories', 'expandedCategories', 'activeCategoryId', 'draggable', 'draggedCategoryId', 'dropError'],
    emits: ['select', 'toggle', 'edit', 'delete', 'move', 'drop', 'drag-start'],
    template: '<div />',
  },
}));

const translate = (key: string, value?: Record<string, string>) =>
  value && typeof value === 'object' ? `${key} ${Object.values(value).join(' ')}` : key;
vi.mock('vue-i18n', () => ({ useI18n: () => ({ t: translate }) }));

function fixture() {
  const own = ref([
    category({ id: 1 }),
    category({ id: 2 }),
    category({ id: 3, parentId: 1 }),
    category({ id: 4 }),
    category({ id: 5 }),
    category({ id: 6 }),
    category({ id: 7, type: CATEGORY_TYPES.internal }),
  ]);
  const categoryOrder = ref<CategoryOrder>({});
  const { value: original } = own;
  const persisted = new Map<RecordId, RecordId | null>();
  mocks.edit.mockImplementation(async ({ categoryId, parentId }) => {
    persisted.set(categoryId, parentId);
  });
  mocks.reload.mockImplementation(async () => {
    own.value = own.value.map((entry) =>
      persisted.has(entry.id) ? { ...entry, parentId: persisted.get(entry.id) ?? null } : entry,
    );
  });
  mocks.readStore.mockReturnValue(
    reactive({
      ownCategories: own,
      categoriesMap: computed(() =>
        Object.fromEntries([...own.value, { ...category({ id: 99 }), userId: 2 }].map((entry) => [entry.id, entry])),
      ),
      categoryOrder,
      loadCategories: mocks.reload,
    }),
  );
  const wrapper = mount(CategorySettings, { global: { mocks: { $t: translate } } });
  const tree = wrapper.findComponent({ name: 'CategoryTree' });
  const button = (key: string) => wrapper.findAll('button').find((entry) => entry.text() === key)!;
  const find = (n: number): FormattedCategory => {
    const search = (items: FormattedCategory[]): FormattedCategory | undefined => {
      for (const item of items) {
        if (item.id === uuid(n)) return item;
        const child = search(item.subCategories);
        if (child) return child;
      }
    };
    const found = search(tree.props('categories'));
    if (!found) throw new Error(`Synthetic category missing: ${n}`);
    return found;
  };
  const attach = async (drag: number, target: number, position: 'inside' | 'before' = 'inside') => {
    tree.vm.$emit('drag-start', find(drag));
    await nextTick();
    const check = tree.props('dropError');
    expect(check({ target: find(target), depth: find(target).parentId === null ? 1 : 2, position })).toBeNull();
    tree.vm.$emit('drop', { target: find(target), position });
    await nextTick();
  };
  return { wrapper, tree, find, button, attach, own, original, persisted };
}

beforeEach(() => {
  vi.resetAllMocks();
  mocks.coarse = false;
  mocks.transactionCount.mockResolvedValue({ transactionCount: 0 });
  mocks.patch.mockResolvedValue(undefined);
});

describe('category settings organizer and route boundaries', () => {
  it('keeps focus prevention, staged top-level identity, and immediate form saves outside the queued API', async () => {
    const { wrapper, tree, find, button, attach, original } = fixture();
    await button('settings.categories.organizeButton').trigger('click');
    expect(tree.props('draggable')).toBe(true);
    // The global map may include merged/read-visible categories; the organizer tree is own-only.
    expect(() => find(99)).toThrow('Synthetic category missing');
    expect(button('settings.categories.saveChanges').attributes('disabled')).toBeDefined();

    tree.vm.$emit('select', find(3));
    tree.vm.$emit('drag-start', find(3));
    await nextTick();
    const desktopBar = wrapper.get('.sticky');
    const over = new Event('dragover', { bubbles: true, cancelable: true });
    desktopBar.element.dispatchEvent(over);
    expect(over.defaultPrevented).toBe(true);
    await nextTick();
    expect(desktopBar.classes()).toContain('ring-inset');
    await desktopBar.trigger('dragleave');
    expect(desktopBar.classes()).not.toContain('ring-inset');
    await desktopBar.trigger('drop');
    expect(find(3).parentId).toBeNull();
    expect(original[2]?.parentId).toBe(uuid(1));
    expect(tree.props('activeCategoryId')).toBe(uuid(3));
    expect(wrapper.text()).toContain('settings.categories.topLevel');
    expect(mocks.edit).not.toHaveBeenCalled();

    const queue = wrapper.findComponent({ name: 'QueuePopover' });
    queue.vm.$emit('update:open', true);
    await nextTick();
    expect(queue.props('open')).toBe(true);
    const focus = new Event('open-auto-focus', { cancelable: true });
    wrapper.findComponent({ name: 'QueueContent' }).vm.$emit('open-auto-focus', focus);
    expect(focus.defaultPrevented).toBe(true);

    tree.vm.$emit('edit', find(3));
    await nextTick();
    expect(wrapper.findComponent({ name: 'CategoryForm' }).props('category').id).toBe(uuid(3));
    wrapper.findComponent({ name: 'CategoryForm' }).vm.$emit('saved', find(3));
    await nextTick();
    expect(find(3).parentId).toBe(uuid(1));
    expect(wrapper.findComponent({ name: 'QueuePopover' }).exists()).toBe(false);
    expect(button('settings.categories.saveChanges').attributes('disabled')).toBeDefined();

    // A stale owner/store refresh removes a now-impossible queued target rather than persisting it.
    await attach(4, 2);
    const refreshed = mocks.readStore().ownCategories as FormattedCategory[];
    mocks.readStore().ownCategories = refreshed.filter((entry) => entry.id !== uuid(2));
    await nextTick();
    expect(button('settings.categories.saveChanges').attributes('disabled')).toBeDefined();
    expect(mocks.notifyError).toHaveBeenCalledWith('settings.categories.notifications.staleMovesRemoved');
    expect(mocks.edit).not.toHaveBeenCalled();
    wrapper.unmount();
  });

  it('persists an ordered prefix on error, leaves later moves and sibling order staged, and retries only pending work', async () => {
    const { wrapper, tree, button, attach, find, persisted } = fixture();
    await button('settings.categories.organizeButton').trigger('click');
    await attach(3, 2);
    await attach(6, 3);
    await attach(4, 1);
    await attach(5, 1, 'before');
    expect(
      tree
        .props('categories')
        .slice(0, 2)
        .map((entry: FormattedCategory) => entry.id),
    ).toEqual([uuid(5), uuid(1)]);
    expect(tree.props('expandedCategories')).toEqual([uuid(2), uuid(3), uuid(1)]);

    const accepted = Promise.withResolvers<void>();
    mocks.edit.mockImplementationOnce(async ({ categoryId, parentId }) => {
      await accepted.promise;
      persisted.set(categoryId, parentId);
    });
    mocks.edit.mockRejectedValueOnce(new Error('synthetic second move failure'));
    await button('settings.categories.saveChanges').trigger('click');
    expect(mocks.edit).toHaveBeenCalledExactlyOnceWith({ categoryId: uuid(3), parentId: uuid(2) });
    expect(button('common.actions.cancel').attributes('disabled')).toBeDefined();
    expect(mocks.patch).not.toHaveBeenCalled();

    accepted.resolve();
    await flushPromises();
    expect(mocks.edit.mock.calls.map(([value]) => value)).toEqual([
      { categoryId: uuid(3), parentId: uuid(2) },
      { categoryId: uuid(6), parentId: uuid(3) },
    ]);
    expect(mocks.patch).not.toHaveBeenCalled();
    expect(mocks.reload).toHaveBeenCalledExactlyOnceWith({ force: true });
    expect(mocks.notifyError).toHaveBeenCalledExactlyOnceWith('settings.categories.notifications.moveFailed');
    expect(find(3).parentId).toBe(uuid(2));
    expect(find(4).parentId).toBe(uuid(1));
    expect(find(6).parentId).toBeNull();

    await button('settings.categories.saveChanges').trigger('click');
    await flushPromises();
    expect(mocks.edit).toHaveBeenCalledTimes(3);
    expect(mocks.edit).toHaveBeenLastCalledWith({ categoryId: uuid(4), parentId: uuid(1) });
    // Persist the sibling snapshot from the original scoped drag; the failed move leaves id 6 unranked.
    expect(mocks.patch).toHaveBeenCalledExactlyOnceWith({
      categoryOrder: { [CATEGORY_ORDER_ROOT_KEY]: [uuid(5), uuid(1), uuid(2), uuid(7)] },
    });
    expect(mocks.edit.mock.invocationCallOrder[2]).toBeLessThan(mocks.patch.mock.invocationCallOrder[0]!);
    expect(mocks.reload.mock.invocationCallOrder[1]).toBeGreaterThan(mocks.patch.mock.invocationCallOrder[0]!);
    expect(tree.props('draggable')).toBe(false);
    expect(mocks.notifySuccess).toHaveBeenCalledExactlyOnceWith('settings.categories.notifications.saveSuccess');
    wrapper.unmount();
  });

  it('keeps the coarse-pointer move and edit routes available without enabling desktop drag', async () => {
    mocks.coarse = true;
    const { wrapper, tree, button, find } = fixture();
    expect(wrapper.find('.sticky').exists()).toBe(false);
    expect(tree.props('draggable')).toBe(false);
    expect(button('settings.categories.organizeButton')).toBeUndefined();

    tree.vm.$emit('move', find(3));
    await nextTick();
    expect(wrapper.findComponent({ name: 'CategoryMove' }).props()).toMatchObject({
      open: true,
      category: { id: uuid(3) },
    });
    tree.vm.$emit('edit', find(4));
    await nextTick();
    expect(wrapper.findComponent({ name: 'CategoryForm' }).props('category').id).toBe(uuid(4));
    expect(mocks.edit).not.toHaveBeenCalled();
    wrapper.unmount();
  });
});
