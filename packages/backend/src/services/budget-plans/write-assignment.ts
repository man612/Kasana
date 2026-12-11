import type { RecordId } from '@bt/shared/types';
import BudgetAssignments from '@models/budget-assignments.model';

type AssignmentValues = Pick<BudgetAssignments, 'baselineAmount' | 'overrideAmount' | 'carryPolicy'>;

/** Under the caller's plan lock, store the final state without ever writing an all-null row (DB CHECK). */
export const writeAssignment = async ({
  lineId,
  periodId,
  existing,
  values,
}: {
  lineId: RecordId;
  periodId: string;
  existing: BudgetAssignments | null | undefined;
  values: AssignmentValues | null;
}): Promise<BudgetAssignments | null> => {
  if (
    values === null ||
    (values.baselineAmount === null && values.overrideAmount === null && values.carryPolicy === null)
  ) {
    if (existing) await existing.destroy();
    return null;
  }

  return existing ? existing.update(values) : BudgetAssignments.create({ periodId, lineId, ...values });
};
