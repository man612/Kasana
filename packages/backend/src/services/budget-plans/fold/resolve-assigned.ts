import { BudgetPlanCarryPolicy } from '@bt/shared/types';
import type BudgetAssignments from '@models/budget-assignments.model';

/** Integer cents. */
export interface AssignmentAmounts {
  baselineAmount: number | null;
  overrideAmount: number | null;
  carryPolicy: BudgetPlanCarryPolicy | null;
}

export const assignmentCents = ({
  baselineAmount,
  overrideAmount,
  carryPolicy,
}: Pick<BudgetAssignments, keyof AssignmentAmounts>): AssignmentAmounts => ({
  baselineAmount: baselineAmount?.toCents() ?? null,
  overrideAmount: overrideAmount?.toCents() ?? null,
  carryPolicy,
});

/**
 * One step of the sparse-row walk, in integer cents: a baseline recurs until
 * the next one, an override lasts a single period.
 */
export const resolveAssigned = ({
  row,
  baseline,
}: {
  row?: AssignmentAmounts;
  baseline: number;
}): { baseline: number; override: number | null; assigned: number; baselineSet: boolean } => {
  const next = row?.baselineAmount ?? baseline;
  const override = row?.overrideAmount ?? null;

  return { baseline: next, override, assigned: override ?? next, baselineSet: row?.baselineAmount != null };
};
