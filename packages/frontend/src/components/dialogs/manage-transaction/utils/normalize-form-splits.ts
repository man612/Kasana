import type { SplitInput } from '@bt/shared/types';

import type { FormSplit } from '../types';

/** Normalize valid split rows without deciding whether to omit or clear the API field. */
export const normalizeFormSplits = ({ splits }: { splits: readonly FormSplit[] }): SplitInput[] =>
  splits
    .filter((split) => split.category && split.amount !== null && split.amount > 0)
    .map((split) => ({
      categoryId: split.category!.id,
      amount: split.amount as number,
      note: split.note || undefined,
    }));
