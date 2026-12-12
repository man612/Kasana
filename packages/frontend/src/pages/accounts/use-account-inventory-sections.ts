import type { BankConnection } from '@/api/bank-data-providers';
import type { VehicleModel } from '@/api/vehicles';
import type { AccountGroups } from '@/common/types/models';
import { flattenAccounts } from '@/components/sidebar/accounts-view/helpers/account-totals';
import { ACCOUNT_CATEGORIES, ACCOUNT_STATUSES, type AccountModel } from '@bt/shared/types';
import { type Ref, computed } from 'vue';

import { collectManualAccounts, mapFolderGroupNames, pruneBankLinkedAccounts } from './manual-accounts-split';

/** Inventory read model; the route owns queries, sort, totals and interactions. */
export function useAccountInventorySections({
  accounts,
  activeAccounts,
  accountGroups,
  vehicles,
  bankConnections,
}: {
  accounts: Readonly<Ref<AccountModel[] | null | undefined>>;
  activeAccounts: Readonly<Ref<AccountModel[] | null | undefined>>;
  accountGroups: Readonly<Ref<AccountGroups[] | null | undefined>>;
  vehicles: Readonly<Ref<VehicleModel[] | null | undefined>>;
  bankConnections: Readonly<Ref<BankConnection[] | null | undefined>>;
}) {
  // id -> account map for every account nested anywhere in the group tree, so the
  // ungrouped list can exclude anything already shown under a group.
  const accountsInGroups = computed(() => flattenAccounts({ groups: accountGroups.value ?? [] }));

  // Bank connections are driven by the accounts' own connection link, not group membership:
  // regrouping a synced account must never move it out of this section (or hide the connection).
  const bankAccountsByConnectionId = computed(() => {
    const map = new Map<string, AccountModel[]>();
    for (const account of activeAccounts.value ?? []) {
      if (!account.bankDataProviderConnectionId || account.share?.isOwner === false) continue;
      const bucket = map.get(account.bankDataProviderConnectionId);
      if (bucket) bucket.push(account);
      else map.set(account.bankDataProviderConnectionId, [account]);
    }
    return map;
  });

  const connectionRows = computed(() =>
    (bankConnections.value ?? []).map((connection) => ({
      connection,
      accounts: bankAccountsByConnectionId.value.get(connection.id) ?? [],
    })),
  );

  // Manual section shows only manual accounts: folder groups pruned of bank-linked accounts
  // (those render under their connection above), dropped entirely when nothing manual remains.
  const manualFolderGroups = computed(() =>
    pruneBankLinkedAccounts({
      groups: (accountGroups.value ?? []).filter((group) => group.bankDataProviderConnectionId == null),
    }),
  );

  const folderGroupNames = computed(() => mapFolderGroupNames({ groups: accountGroups.value ?? [] }));

  const vehicleAccountIds = computed(() => new Set((vehicles.value ?? []).map((v) => v.accountId)));

  // Manual, ungrouped, owned money accounts: everything not already under a group,
  // not a vehicle or loan (those have their own sections/pages), and not shared in.
  const ungroupedAccounts = computed(() =>
    (activeAccounts.value ?? []).filter(
      (account) =>
        !accountsInGroups.value[account.id] &&
        account.accountCategory !== ACCOUNT_CATEGORIES.vehicle &&
        !vehicleAccountIds.value.has(account.id) &&
        account.accountCategory !== ACCOUNT_CATEGORIES.loan &&
        account.share?.isOwner !== false,
    ),
  );

  const sharedAccounts = computed(() => (accounts.value ?? []).filter((account) => account.share?.isOwner === false));

  const archivedAccounts = computed(() =>
    (accounts.value ?? []).filter(
      (account) => account.status === ACCOUNT_STATUSES.archived && account.share?.isOwner !== false,
    ),
  );

  // Overview net worth spans grouped + ungrouped money accounts (vehicles counted separately),
  // excluding archived accounts so a grouped-but-archived one doesn't skew net worth.
  const moneyAccounts = computed(() =>
    [...Object.values(accountsInGroups.value), ...ungroupedAccounts.value].filter(
      (account) =>
        account.accountCategory !== ACCOUNT_CATEGORIES.vehicle &&
        account.accountCategory !== ACCOUNT_CATEGORIES.loan &&
        account.status !== ACCOUNT_STATUSES.archived,
    ),
  );

  // VehicleModel.account is nullable — render/count only vehicles that have one, so the
  // section, its count, its total, and the overview all agree and no row null-derefs.
  // Shared-in vehicles render under "Shared with me" and stay out of the caller's totals.
  const sharedAccountIds = computed(() => new Set(sharedAccounts.value.map((account) => account.id)));
  const vehiclesWithAccount = computed(() =>
    (vehicles.value ?? []).filter((v) => v.account != null && !sharedAccountIds.value.has(v.accountId)),
  );

  // Loose rows of the Manual section: ungrouped manual accounts, plus manual accounts a
  // user placed inside a connection-managed group (that group only renders under Bank
  // connections implicitly, so without this rescue they would vanish from the page).
  const manualLooseAccounts = computed(() => [
    ...ungroupedAccounts.value.filter((account) => !account.bankDataProviderConnectionId),
    ...collectManualAccounts({
      groups: (accountGroups.value ?? []).filter((group) => group.bankDataProviderConnectionId != null),
    }),
  ]);

  return {
    connectionRows,
    manualFolderGroups,
    folderGroupNames,
    sharedAccounts,
    archivedAccounts,
    moneyAccounts,
    vehiclesWithAccount,
    manualLooseAccounts,
  };
}
