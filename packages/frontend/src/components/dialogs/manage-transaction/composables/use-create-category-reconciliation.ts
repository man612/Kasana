import { watch } from 'vue';

export function useCreateCategoryReconciliation<T extends { id: string }>({
  categories,
  isReady,
  isCreating,
  currentCategory,
  containsCategory,
  canDefault,
  replaceInvalidDefault,
  isCategoryExplicit,
  setCategory,
}: {
  categories: () => readonly T[];
  isReady: () => boolean;
  isCreating: () => boolean;
  currentCategory: () => T | null;
  containsCategory: (id: string) => boolean;
  canDefault: () => boolean;
  replaceInvalidDefault: () => boolean;
  isCategoryExplicit: () => boolean;
  setCategory: (category: T | null) => void;
}) {
  watch(
    [categories, isReady, canDefault, replaceInvalidDefault],
    ([available, ready, allowDefault, replaceInvalid]) => {
      if (!isCreating() || !ready) return;

      const current = currentCategory();
      if (current && containsCategory(current.id)) return;

      // A recipient's initial default is not a choice. Once the pre-scoped
      // owner's set arrives, clear/replace it in this same callback: changing
      // the selected category does not trigger a second category-query update.
      // Explicit choices (including template-empty) must never get substituted.
      const next =
        allowDefault && !isCategoryExplicit() && (!current || replaceInvalid) ? (available[0] ?? null) : null;
      if (next !== current) setCategory(next);
    },
  );
}
