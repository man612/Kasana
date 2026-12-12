import type { FormattedCategory } from '@/common/types';
import { filterCategoriesByName, sortInternalLast } from '@/components/common/combobox-categories.helpers';
import { computed, ref, type Ref } from 'vue';

export interface FlatCategory extends FormattedCategory {
  depth: number;
  rootParentId: string;
  rootParentName: string;
  ancestorIds: string[];
}

interface CategoryOptionTreeProps {
  values: FormattedCategory[];
  unlistedIds?: Set<string>;
}

/** Projects only the caller's categories; the picker owns search input, focus and selection. */
export function useCategoryOptionTree(props: Readonly<CategoryOptionTreeProps>, searchQuery: Readonly<Ref<string>>) {
  const flattenCategories = ({
    categories,
    depth = 0,
    rootParent,
    ancestorIds,
  }: {
    categories: FormattedCategory[];
    depth?: number;
    rootParent?: { id: string; name: string };
    ancestorIds?: string[];
  }): FlatCategory[] => {
    const result: FlatCategory[] = [];

    for (const category of categories) {
      const currentRoot = rootParent ?? { id: category.id, name: category.name };

      result.push({
        ...category,
        depth,
        rootParentId: currentRoot.id,
        rootParentName: currentRoot.name,
        ancestorIds: ancestorIds ?? [],
      });

      if (category.subCategories?.length > 0) {
        result.push(
          ...flattenCategories({
            categories: category.subCategories,
            depth: depth + 1,
            rootParent: currentRoot,
            ancestorIds: [...(ancestorIds ?? []), category.id],
          }),
        );
      }
    }

    return result;
  };

  const allFlatCategories = computed(() =>
    flattenCategories({ categories: sortInternalLast({ roots: props.values }) }),
  );

  const isSearching = computed(() => searchQuery.value.length > 0);
  const collapsedCategoryIds = ref<Set<string>>(new Set());
  const expandableCategoryIds = computed(() =>
    allFlatCategories.value.filter((item) => item.subCategories?.length).map((item) => item.id),
  );
  const allCategoriesExpanded = computed(() =>
    expandableCategoryIds.value.every((id) => !collapsedCategoryIds.value.has(id)),
  );
  const toggleCategory = (id: string) => {
    const set = new Set(collapsedCategoryIds.value);
    if (set.has(id)) set.delete(id);
    else set.add(id);
    collapsedCategoryIds.value = set;
  };
  const toggleAllCategories = () => {
    collapsedCategoryIds.value = allCategoriesExpanded.value ? new Set(expandableCategoryIds.value) : new Set();
  };

  const filteredItems = computed(() => {
    if (!searchQuery.value) {
      return allFlatCategories.value.filter(
        (category) =>
          !props.unlistedIds?.has(category.id) &&
          category.ancestorIds.every((id) => !collapsedCategoryIds.value.has(id)),
      );
    }

    return filterCategoriesByName({ categories: allFlatCategories.value, query: searchQuery.value });
  });

  const hasExpandableCategories = computed(() => expandableCategoryIds.value.length > 0);
  const optionRows = computed(() => {
    const items = filteredItems.value;
    const searching = isSearching.value;
    const expandableIds = searching ? undefined : new Set(expandableCategoryIds.value);

    return items.map((item, index) => ({
      item,
      // Recreate Listbox items when search toggles so their memoized attrs follow the new indent.
      key: `${item.id}:${searching}`,
      separator:
        index === 0 || items[index - 1]!.rootParentId !== item.rootParentId
          ? { label: item.rootParentName, first: index === 0 }
          : undefined,
      indentPx: Math.max(0, (searching ? 0 : item.depth) * 12),
      expansion: expandableIds?.has(item.id) ? { expanded: !collapsedCategoryIds.value.has(item.id) } : undefined,
    }));
  });

  return {
    isSearching,
    hasExpandableCategories,
    allCategoriesExpanded,
    toggleCategory,
    toggleAllCategories,
    optionRows,
  };
}
