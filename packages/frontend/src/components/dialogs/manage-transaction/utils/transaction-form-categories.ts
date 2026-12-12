import type { FormattedCategory } from '@/common/types';
import { buildDescendantMap } from '@/components/common/category-exclusions/helpers';

/**
 * Builds a flat map of category id -> FormattedCategory from the nested structure
 */
export const buildFormattedCategoriesMap = (
  categories: FormattedCategory[],
  map: Record<string, FormattedCategory> = {},
): Record<string, FormattedCategory> => {
  for (const category of categories) {
    map[category.id] = category;
    if (category.subCategories?.length > 0) {
      buildFormattedCategoriesMap(category.subCategories, map);
    }
  }
  return map;
};

/**
 * Categories the picker leaves out of its default list: non-income ones for income, income ones
 * otherwise. Returns undefined when that would leave the list empty or untouched.
 */
export const getUnlistedCategoryIds = ({
  categories,
  incomeCategoryIds,
  isIncome,
}: {
  categories: FormattedCategory[];
  incomeCategoryIds: string[] | undefined;
  isIncome: boolean;
}): Set<string> | undefined => {
  if (!incomeCategoryIds?.length) return undefined;

  const descendants = buildDescendantMap({ categories });
  const allIds = Object.keys(descendants);
  const income = new Set(incomeCategoryIds.flatMap((id) => [id, ...(descendants[id] ?? [])]));
  const unlisted = new Set(allIds.filter((id) => income.has(id) !== isIncome));

  return unlisted.size === 0 || unlisted.size === allIds.length ? undefined : unlisted;
};
