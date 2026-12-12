import { ACCOUNT_CATEGORIES_TRANSLATION_KEYS } from '@/common/const';
import { FULL_SHARE } from '@bt/shared/goals/goal-math';
import {
  ACCOUNT_STATUSES,
  type AccountModel,
  type GoalAccountShare,
  type GoalModel,
  type RecordId,
} from '@bt/shared/types';
import { computed, type Ref } from 'vue';
import type { useI18n } from 'vue-i18n';

import { isGoalEligibleAccount } from '../form-helpers';
import { type FixedAmountHolder, getAccountFixedHolders, getAccountShareCapacity } from '../helpers';

export interface GoalAccountChoice {
  account: AccountModel;
  max: number;
  holders: string;
  fixedHolders: FixedAmountHolder[];
}

/** The account choices already available to the dialog. No queries or share writes. */
export function useGoalAccountChoices({
  accounts,
  goals,
  links,
  editingGoalId,
  baseCurrencyCode,
  search,
  t,
}: {
  accounts: Readonly<Ref<AccountModel[] | undefined>>;
  goals: Readonly<Ref<GoalModel[] | undefined>>;
  links: () => GoalAccountShare[];
  editingGoalId: () => RecordId | undefined;
  baseCurrencyCode: () => string | undefined;
  search: Readonly<Ref<string>>;
  t: ReturnType<typeof useI18n>['t'];
}) {
  const linkedAccountIds = computed(() => links().map((share) => share.accountId));
  const rows = computed<GoalAccountChoice[]>(() => {
    const currentGoals = goals.value ?? [];
    const editingId = editingGoalId();
    const editingGoal = currentGoals.find((goal) => goal.id === editingId);
    const linkedIds = new Set(linkedAccountIds.value);
    const rank = ({ account, max }: GoalAccountChoice) => (linkedIds.has(account.id) ? 0 : max > 0 ? 1 : 2);

    return (accounts.value ?? [])
      .filter((account) => isGoalEligibleAccount({ account, linkedAccountIds: linkedAccountIds.value }))
      .map((account) => {
        const { max, holders } = getAccountShareCapacity({ goals: currentGoals, accountId: account.id, editingGoal });
        return {
          account,
          max,
          holders: holders
            .map(({ name, sharePercent }) => t('goals.accountsDialog.holder', { name, share: sharePercent }))
            .join(', '),
          fixedHolders: getAccountFixedHolders({
            goals: currentGoals,
            accountId: account.id,
            editingGoalId: editingId,
          }),
        };
      })
      .sort((a, b) => rank(a) - rank(b));
  });

  const visibleRows = computed(() => {
    const query = search.value.trim().toLowerCase();
    return query ? rows.value.filter(({ account }) => account.name.toLowerCase().includes(query)) : rows.value;
  });

  // Unavailable retained links are independent of the search filter and current draft.
  const unavailableShares = computed(() => {
    const eligibleIds = new Set(rows.value.map(({ account }) => account.id));
    return links().filter((share) => !eligibleIds.has(share.accountId));
  });

  const caption = ({ row: { account, max, holders }, checked }: { row: GoalAccountChoice; checked: boolean }) => {
    const parts = [t(ACCOUNT_CATEGORIES_TRANSLATION_KEYS[account.accountCategory])];
    if (account.currencyCode !== baseCurrencyCode()) parts.push(account.currencyCode);
    if (account.status === ACCOUNT_STATUSES.archived) parts.push(t('goals.accountsDialog.archived'));
    if (!checked && max <= 0) parts.push(t('goals.accountsDialog.fixedOnly', { holders }));
    else if (!checked && max < FULL_SHARE) parts.push(t('goals.accountsDialog.free', { free: max }));
    return parts.join(' · ');
  };

  return { rows, visibleRows, unavailableShares, caption };
}
