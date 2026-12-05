import type { BudgetPlanLineEntry, SetBudgetPlanLayoutPayload } from '@bt/shared/types';

import type { LineAmounts } from './reporting';

/** Keeps the input order inside each section. A line pointing at an unknown group counts as ungrouped. */
export const groupLines = <T extends { groupId: string | null }, G extends { id: string }>({
  lines,
  groups,
}: {
  lines: T[];
  groups: G[];
}) => {
  const linesByGroup = new Map(groups.map((group) => [group.id, [] as T[]]));
  const ungrouped: T[] = [];
  for (const line of lines) {
    const bucket = line.groupId ? linesByGroup.get(line.groupId) : undefined;
    (bucket ?? ungrouped).push(line);
  }
  return {
    ungrouped,
    groups: groups.map((group) => ({
      group,
      lines: linesByGroup.get(group.id)!,
    })),
  };
};

export const sumLineTotals = ({ lines }: { lines: LineAmounts[] }) => {
  // Rounds off float residue; `|| 0` turns -0 into 0, which would format as "−$0.00".
  const sum = ({ key }: { key: keyof LineAmounts }) =>
    Math.round(lines.reduce((total, line) => total + line[key], 0) * 100) / 100 || 0;
  return {
    carriedIn: sum({ key: 'carriedIn' }),
    assigned: sum({ key: 'assigned' }),
    activity: sum({ key: 'activity' }),
    available: sum({ key: 'available' }),
  };
};

interface LayoutLine {
  id: string;
  name: string;
}

export interface LayoutState {
  ungrouped: LayoutLine[];
  groups: { id: string; name: string; lines: LayoutLine[] }[];
}

/** Archived lines stay out: the layout endpoint leaves unlisted lines where they are. */
export const layoutStateFrom = ({
  lines,
  groups,
}: {
  lines: Pick<BudgetPlanLineEntry, 'id' | 'name' | 'sortOrder' | 'groupId' | 'activeUntil'>[];
  groups: { id: string; name: string }[];
}): LayoutState => {
  const live = lines.filter((line) => line.activeUntil === null).sort((a, b) => a.sortOrder - b.sortOrder);
  const toLayoutLine = ({ id, name }: LayoutLine): LayoutLine => ({ id, name });
  const sections = groupLines({ lines: live, groups });
  return {
    ungrouped: sections.ungrouped.map(toLayoutLine),
    groups: sections.groups.map(({ group, lines: groupLinesList }) => ({
      id: group.id,
      name: group.name,
      lines: groupLinesList.map(toLayoutLine),
    })),
  };
};

export const buildLayoutPayload = ({ state }: { state: LayoutState }): SetBudgetPlanLayoutPayload => ({
  groups: state.groups.map((group) => ({
    id: group.id,
    lineIds: group.lines.map((line) => line.id),
  })),
  ungroupedLineIds: state.ungrouped.map((line) => line.id),
});
