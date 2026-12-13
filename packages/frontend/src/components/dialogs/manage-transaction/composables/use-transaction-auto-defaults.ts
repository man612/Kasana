import type { FormattedCategory } from '@/common/types';
import { useAutoTagApply } from '@/composable/use-auto-tag-apply';
import { findFormattedCategoryById } from '@/stores/categories/helpers';
import type { TransactionLocation } from '@bt/shared/types';
import { computed, type Ref } from 'vue';

import { FORM_TYPES, type UI_FORM_STRUCT } from '../types';

export function useTransactionAutoDefaults({
  form,
  isLocationFilled,
  getEffectiveCategories,
}: {
  form: Ref<UI_FORM_STRUCT>;
  isLocationFilled: () => boolean;
  getEffectiveCategories: () => FormattedCategory[];
}) {
  // PayeeField → category auto-fill (one-shot) + tag auto-apply.
  // The form is unaware whether the category was set by the user or by Payee
  // auto-fill; mark `categoryUserTouched` whenever the user opens the picker so
  // later Payee selections respect their intent. The Payee's explicit default
  // wins; the top (most-used) category is a fallback so users who never set
  // defaults still get a useful suggestion.
  //
  // Tags use a different model — see `useAutoTagApply`. In edit mode its
  // trackers start empty, so the row's saved tags count as manual: a payee or
  // category change only adds, never removes. Prepopulation sets `payeeId` and
  // `category` without going through the clear path, consistent with that.
  const formTagIds = computed({
    get: () => form.value.tagIds ?? [],
    set: (value: string[]) => {
      form.value.tagIds = value;
    },
  });
  const { apply: applyAutoTags, reset: resetAutoTagTracking } = useAutoTagApply({
    tagIds: formTagIds,
    sources: {
      payee: () => form.value.payeeId,
      category: () => form.value.category?.id,
    },
    // Transfers carry no category.
    suspended: { category: () => form.value.type === FORM_TYPES.transfer },
  });
  const applyCategoryTags = ({ category }: { category: FormattedCategory | null }) => {
    if (!category) return;
    applyAutoTags({ source: 'category', autoTagIds: category.defaultTagIds });
  };
  const handlePayeeSelected = ({
    defaultCategoryId,
    topCategoryId,
    defaultTagIds,
    defaultLocation,
  }: {
    payeeId: string;
    defaultCategoryId: string | null;
    topCategoryId: string | null;
    defaultTagIds: string[];
    defaultLocation: TransactionLocation | null;
  }) => {
    applyAutoTags({ source: 'payee', autoTagIds: defaultTagIds });

    if (defaultLocation && !isLocationFilled()) {
      form.value.latitude = defaultLocation.latitude;
      form.value.longitude = defaultLocation.longitude;
    }

    if (form.value.categoryUserTouched) return;
    const targetId = defaultCategoryId ?? topCategoryId;
    if (!targetId) return;
    const match = findFormattedCategoryById(getEffectiveCategories(), targetId);
    if (!match) return;
    form.value.category = match;
    applyCategoryTags({ category: match });
  };
  const handleCategoryPicked = (category: FormattedCategory | null) => {
    form.value.categoryUserTouched = true;
    applyCategoryTags({ category });
  };

  return { applyCategoryTags, handlePayeeSelected, handleCategoryPicked, resetAutoTagTracking };
}
