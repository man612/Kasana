import type {
  BudgetAssignmentScope,
  BudgetPlanPeriodViewLine,
  BudgetPlanCarryPolicy,
  SetBudgetPlanAssignmentPayload,
} from '@bt/shared/types';

export const defaultAssignmentScope = ({
  line,
}: {
  line: Pick<BudgetPlanPeriodViewLine, 'assignedSource'>;
}): BudgetAssignmentScope => (line.assignedSource === 'override' ? 'this_period' : 'from_here');

/** `null` when nothing would change. */
export const buildAssignmentPayload = ({
  line,
  amount,
  scope,
  carryPolicy,
}: {
  line: Pick<BudgetPlanPeriodViewLine, 'assigned' | 'assignedSource' | 'carryPolicy'>;
  amount: number | null;
  scope: BudgetAssignmentScope;
  carryPolicy: BudgetPlanCarryPolicy;
}): SetBudgetPlanAssignmentPayload | null => {
  // null would clear the column rather than assign 0.
  const nextAmount = amount ?? 0;
  // Sending the amount with from_here rewrites the baseline, so an unchanged amount goes out only to promote an override.
  const sendAmount = nextAmount !== line.assigned || (line.assignedSource === 'override' && scope === 'from_here');
  const carryChanged = carryPolicy !== line.carryPolicy;
  if (!sendAmount && !carryChanged) return null;
  return {
    scope,
    ...(sendAmount && { amount: nextAmount }),
    ...(carryChanged && { carryPolicy }),
  };
};

/** Adds `amount` on top of the line's assigned for this period only; `null` for a non-positive amount. */
export const buildPoolAssignPayload = ({
  line,
  amount,
}: {
  line: Pick<BudgetPlanPeriodViewLine, 'assigned' | 'assignedSource' | 'carryPolicy'>;
  amount: number | null;
}): SetBudgetPlanAssignmentPayload | null => {
  if (!amount || amount <= 0) return null;
  return buildAssignmentPayload({
    line,
    amount: Math.round((line.assigned + amount) * 100) / 100,
    scope: 'this_period',
    carryPolicy: line.carryPolicy,
  });
};

/** Takes `amount` off the line's assigned for this period only; `null` unless 0 < amount <= poolAssigned. */
export const buildPoolTakeBackPayload = ({
  line,
  amount,
}: {
  line: Pick<BudgetPlanPeriodViewLine, 'assigned' | 'poolAssigned' | 'assignedSource' | 'carryPolicy'>;
  amount: number | null;
}): SetBudgetPlanAssignmentPayload | null => {
  if (!amount || amount <= 0 || amount > line.poolAssigned) return null;
  return buildAssignmentPayload({
    line,
    amount: Math.round((line.assigned - amount) * 100) / 100,
    scope: 'this_period',
    carryPolicy: line.carryPolicy,
  });
};

/** Lines holding money Ready to Assign counts, so taking it back raises Ready to Assign by the amount. */
export const takeBackCandidates = <T extends Pick<BudgetPlanPeriodViewLine, 'poolAssigned'>>({
  lines,
}: {
  lines: T[];
}): T[] => lines.filter((line) => line.poolAssigned > 0);

const takeBackRoom = ({ line }: { line: Pick<BudgetPlanPeriodViewLine, 'available' | 'poolAssigned'> }) =>
  Math.min(line.poolAssigned, Math.max(line.available, 0));

/** The line that can give back the most without going overspent, the first one on a tie. */
export const pickTakeBackLine = <T extends Pick<BudgetPlanPeriodViewLine, 'available' | 'poolAssigned'>>({
  lines,
}: {
  lines: T[];
}): T | undefined =>
  lines.reduce<T | undefined>(
    (best, line) => (best && takeBackRoom({ line: best }) >= takeBackRoom({ line }) ? best : line),
    undefined,
  );
