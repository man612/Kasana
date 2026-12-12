import type { Composer } from 'vue-i18n';

import {
  CASH_NODE_ID,
  DEFICIT_NODE_ID,
  formatShare,
  nodeLabel,
  type MoneyFlow,
  type MoneyFlowNode,
} from '../utils/build-money-flow';
import type {
  MoneyFlowTooltipContent as TooltipContent,
  MoneyFlowTooltipRow as TooltipRow,
} from './money-flow-sankey-scene';

const OTHER_TOOLTIP_MAX_ROWS = 20;

interface TooltipOutflow {
  id: 'taxes' | 'expenses' | 'savings';
  name: string;
  value: number;
  color: string;
}

/** Builds the localized copy for a Sankey render without owning its layout, measurement or hover state. */
export function createMoneyFlowTooltipContent({
  flow,
  colors,
  t,
  formatBaseCurrency,
}: {
  flow: Pick<MoneyFlow, 'net' | 'savingsNodes' | 'income' | 'taxNodes'>;
  colors: { appIncome: string; warningText: string };
  t: Composer['t'];
  formatBaseCurrency: (value: number) => string;
}) {
  const amountRow = ({ value, color }: { value: number; color: string }): TooltipRow => ({
    label: t('analytics.cashFlow.composition.amount'),
    value: formatBaseCurrency(value),
    color,
  });
  const categoryTooltip = ({
    node,
    color,
    shareLabel,
  }: {
    node: MoneyFlowNode;
    color: string;
    shareLabel: string;
  }) => ({
    title: node.parentName ? `${node.parentName} › ${nodeLabel({ node, t })}` : nodeLabel({ node, t }),
    rows: [
      amountRow({ value: node.value, color }),
      { label: shareLabel, value: formatShare(node.share) },
      ...otherBreakdownRows({ node, color }),
    ],
  });
  const otherBreakdownRows = ({ node, color }: { node: MoneyFlowNode; color: string }): TooltipRow[] => {
    const children = node.children ?? [];
    const rows = children.slice(0, OTHER_TOOLTIP_MAX_ROWS).map((c) => ({
      label: c.name,
      value: formatBaseCurrency(c.value),
      color: c.color ?? color,
    }));
    const hidden = children.length - rows.length;
    return hidden > 0
      ? [...rows, { label: t('analytics.cashFlow.composition.andMore', { count: hidden }), value: '' }]
      : rows;
  };
  const shareOfIncome = t('analytics.cashFlow.composition.shareOfIncome');
  const shareOfExpenses = t('analytics.cashFlow.composition.shareOfExpenses');

  const overspend = Math.max(0, -flow.net);
  const invested = flow.savingsNodes.filter((n) => n.id !== CASH_NODE_ID).reduce((sum, n) => sum + n.value, 0);
  const deficitDescription = () => {
    const money = (v: number) => formatBaseCurrency(v);
    if (overspend && invested) {
      return t('analytics.cashFlow.composition.deficitBoth', {
        overspend: money(overspend),
        invested: money(invested),
      });
    }
    if (overspend) return t('analytics.cashFlow.composition.deficitOverspend', { amount: money(overspend) });
    return t('analytics.cashFlow.composition.deficitInvested', { invested: money(invested), saved: money(flow.net) });
  };
  const leftTooltip = (node: MoneyFlowNode): TooltipContent =>
    node.id === DEFICIT_NODE_ID
      ? {
          title: nodeLabel({ node, t }),
          rows: [amountRow({ value: node.value, color: colors.warningText })],
          description: deficitDescription(),
        }
      : categoryTooltip({ node, color: colors.appIncome, shareLabel: shareOfIncome });
  const midTooltip = (node: TooltipOutflow) => ({
    title: node.name,
    rows: [
      amountRow({ value: node.value, color: node.color }),
      ...(flow.income > 0 ? [{ label: shareOfIncome, value: formatShare(node.value / flow.income) }] : []),
      ...(node.id === 'taxes' && flow.taxNodes.length > 1
        ? flow.taxNodes.map((n) => ({ label: n.name, value: formatBaseCurrency(n.value), color: n.color }))
        : []),
    ],
  });

  return { amountRow, categoryTooltip, leftTooltip, midTooltip, shareOfExpenses };
}
