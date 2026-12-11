import type { BudgetPlanPeriodView, BudgetPlanPeriodViewLine, SetBudgetPlanAssignmentPayload } from '@bt/shared/types';
import { computed, ref } from 'vue';

import { useSetAssignment } from './use-set-assignment';

/** Each popover owns its own state, eligible lines and amount policy. */
export function usePoolAssignment({
  props,
  getLines,
  buildPayload,
}: {
  props: { planId: string; view: BudgetPlanPeriodView };
  getLines: () => BudgetPlanPeriodViewLine[];
  buildPayload: (args: {
    line: BudgetPlanPeriodViewLine;
    amount: number | null;
  }) => SetBudgetPlanAssignmentPayload | null;
}) {
  const isOpen = ref(false);
  const lineId = ref<string | null>(null);
  const amount = ref<number | null>(null);
  const selectedLine = computed(() => getLines().find((line) => line.lineId === lineId.value));
  const payload = computed(() =>
    selectedLine.value ? buildPayload({ line: selectedLine.value, amount: amount.value }) : null,
  );

  const { isPending, mutate } = useSetAssignment({ onSuccess: () => (isOpen.value = false) });

  const submit = () => {
    if (isPending.value || !payload.value || !selectedLine.value) return;
    mutate({
      planId: props.planId,
      periodId: props.view.period.id,
      lineId: selectedLine.value.lineId,
      payload: payload.value,
    });
  };

  return { isOpen, lineId, amount, selectedLine, payload, isPending, submit };
}
