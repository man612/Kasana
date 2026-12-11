import { useAutoTagApply } from '@/composable/use-auto-tag-apply';
import { effectScope, nextTick, ref } from 'vue';

import { useCreateCategoryReconciliation } from './use-create-category-reconciliation';

const recipient = { id: 'recipient-category' };
const firstOwner = { id: 'owner-category-first' };
const secondOwner = { id: 'owner-category-second' };

function makeDraft(initial: typeof recipient | null, { explicit = false, creating = true, scoped = true } = {}) {
  const categories = ref([recipient]);
  const ready = ref(true);
  const canDefault = ref(true);
  const creatingMode = ref(creating);
  const selected = ref(initial);
  const writes: (typeof recipient | null)[] = [];
  const scope = effectScope();
  scope.run(() =>
    useCreateCategoryReconciliation({
      categories: () => categories.value,
      isReady: () => ready.value,
      isCreating: () => creatingMode.value,
      currentCategory: () => selected.value,
      containsCategory: (id) => categories.value.some((category) => category.id === id),
      canDefault: () => canDefault.value,
      replaceInvalidDefault: () => scoped,
      isCategoryExplicit: () => explicit,
      setCategory: (category) => {
        writes.push(category);
        selected.value = category;
      },
    }),
  );

  return {
    selected,
    writes,
    async loadOwnerCategories(available: (typeof recipient)[], { allowDefault = true } = {}) {
      ready.value = false;
      categories.value = [];
      await nextTick();
      expect(selected.value).toEqual(initial);
      expect(writes).toEqual([]);

      canDefault.value = allowDefault;
      categories.value = available;
      ready.value = true;
      await nextTick();
    },
    stop: () => scope.stop(),
  };
}

describe('creation category reconciliation as the account scope loads', () => {
  it('replaces the untouched recipient default with the first owner category in the same query update', async () => {
    const draft = makeDraft(recipient);
    try {
      await draft.loadOwnerCategories([firstOwner, secondOwner]);
      expect(draft.selected.value).toEqual(firstOwner);
      expect(draft.writes).toEqual([firstOwner]);
    } finally {
      draft.stop();
    }
  });

  it('swaps only the previous automatic category tags when the owner default replaces it', async () => {
    const initial = { ...recipient, defaultTagIds: ['recipient-tag'] };
    const owner = { ...firstOwner, defaultTagIds: ['owner-tag'] };
    const categories = ref([initial]);
    const selected = ref<typeof initial | null>(initial);
    const tagIds = ref(['manual-tag']);
    const scope = effectScope();
    try {
      scope.run(() => {
        const autoTags = useAutoTagApply({ tagIds, sources: { category: () => selected.value?.id } });
        autoTags.apply({ source: 'category', autoTagIds: initial.defaultTagIds });
        useCreateCategoryReconciliation({
          categories: () => categories.value,
          isReady: () => true,
          isCreating: () => true,
          currentCategory: () => selected.value,
          containsCategory: (id) => categories.value.some((value) => value.id === id),
          canDefault: () => true,
          replaceInvalidDefault: () => true,
          isCategoryExplicit: () => false,
          setCategory: (category) => {
            selected.value = category;
            if (category) autoTags.apply({ source: 'category', autoTagIds: category.defaultTagIds });
          },
        });
      });
      expect(tagIds.value).toEqual(['manual-tag', 'recipient-tag']);
      categories.value = [owner];
      await nextTick();
      expect(selected.value).toEqual(owner);
      expect(tagIds.value).toEqual(['manual-tag', 'owner-tag']);
    } finally {
      scope.stop();
    }
  });

  it('preserves an explicit selection when it belongs to the owner set', async () => {
    const draft = makeDraft(secondOwner, { explicit: true });
    try {
      await draft.loadOwnerCategories([firstOwner, secondOwner]);
      expect(draft.selected.value).toEqual(secondOwner);
      expect(draft.writes).toEqual([]);
    } finally {
      draft.stop();
    }
  });

  it('discards an explicit selection from the old owner without auto-substituting it', async () => {
    const draft = makeDraft(recipient, { explicit: true });
    try {
      await draft.loadOwnerCategories([firstOwner]);
      expect(draft.selected.value).toBeNull();
      expect(draft.writes).toEqual([null]);
    } finally {
      draft.stop();
    }
  });

  it('preserves a deliberately empty category such as a template with no matching category', async () => {
    const draft = makeDraft(null, { explicit: true });
    try {
      await draft.loadOwnerCategories([firstOwner]);
      expect(draft.selected.value).toBeNull();
      expect(draft.writes).toEqual([]);
    } finally {
      draft.stop();
    }
  });

  it.each([
    { label: 'empty scoped result', available: [], allowDefault: true },
    { label: 'failed scope or readonly despite cached categories', available: [firstOwner], allowDefault: false },
  ])('does not infer a default from $label', async ({ available, allowDefault }) => {
    const draft = makeDraft(recipient);
    try {
      await draft.loadOwnerCategories(available, { allowDefault });
      expect(draft.selected.value).toBeNull();
      expect(draft.writes).toEqual([null]);
    } finally {
      draft.stop();
    }
  });

  it('does not change the behavior of choosing a new account outside the pre-scoped entry', async () => {
    const draft = makeDraft(recipient, { scoped: false });
    try {
      await draft.loadOwnerCategories([firstOwner]);
      expect(draft.selected.value).toBeNull();
      expect(draft.writes).toEqual([null]);
    } finally {
      draft.stop();
    }
  });

  it('does not rewrite a saved edit when the category list refreshes', async () => {
    const draft = makeDraft(recipient, { creating: false });
    try {
      await draft.loadOwnerCategories([firstOwner]);
      expect(draft.selected.value).toEqual(recipient);
      expect(draft.writes).toEqual([]);
    } finally {
      draft.stop();
    }
  });
});
