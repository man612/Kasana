import type { BankConnection } from '@/api/bank-data-providers';
import type { VehicleModel } from '@/api/vehicles';
import type { AccountGroups } from '@/common/types/models';
import {
  ACCOUNT_CATEGORIES,
  ACCOUNT_STATUSES,
  BANK_PROVIDER_TYPE,
  type AccountModel,
  type RecordId,
} from '@bt/shared/types';
import { describe, expect, it } from 'vitest';
import { ref } from 'vue';

import { useAccountInventorySections } from './use-account-inventory-sections';

const account = (id: string, overrides: Partial<AccountModel> = {}): AccountModel =>
  ({ id, status: ACCOUNT_STATUSES.active, ...overrides }) as AccountModel;
const shared = { isOwner: false } as AccountModel['share'];
const group = (id: string, overrides: Partial<AccountGroups> = {}): AccountGroups =>
  ({ id, name: id, accounts: [], childGroups: [], ...overrides }) as AccountGroups;
const makeConnection = ({ id, accountsCount }: { id: RecordId; accountsCount: number }): BankConnection => ({
  id,
  providerType: BANK_PROVIDER_TYPE.MONOBANK,
  providerName: 'Synthetic provider',
  isActive: false,
  lastSyncAt: null,
  accountsCount,
  createdAt: '2026-01-01T00:00:00.000Z',
  bankName: null,
  bankLogoDomain: null,
});
const vehicle = (id: string, accountId: string, value: AccountModel | null): VehicleModel =>
  ({ id, accountId, account: value }) as VehicleModel;
const accountIds = (list: readonly { id: string }[]) => list.map(({ id }) => id);

function createSources() {
  return {
    accounts: ref<AccountModel[]>(),
    activeAccounts: ref<AccountModel[]>(),
    accountGroups: ref<AccountGroups[]>(),
    vehicles: ref<VehicleModel[]>(),
    bankConnections: ref<BankConnection[]>(),
  };
}

describe('useAccountInventorySections', () => {
  it('returns empty rows, labels and overview membership before the queries resolve', () => {
    const sections = useAccountInventorySections(createSources());

    expect(sections.folderGroupNames.value).toEqual({});
    for (const result of [
      sections.connectionRows,
      sections.manualFolderGroups,
      sections.manualLooseAccounts,
      sections.sharedAccounts,
      sections.archivedAccounts,
      sections.moneyAccounts,
      sections.vehiclesWithAccount,
    ]) {
      expect(result.value).toEqual([]);
    }
  });

  it('keeps independent display sections and preserves the overview selection and row order', () => {
    const input = createSources();
    const connectionId = '11111111-1111-4111-8111-111111111111' as RecordId;
    const emptyConnectionId = '22222222-2222-4222-8222-222222222222' as RecordId;
    const bankFolder = account('bank-in-folder', { bankDataProviderConnectionId: connectionId });
    const bankManaged = account('bank-in-managed-group', { bankDataProviderConnectionId: connectionId });
    const bankLoose = account('bank-loose', { bankDataProviderConnectionId: connectionId });
    const sharedBank = account('shared-bank', { bankDataProviderConnectionId: connectionId, share: shared });
    const manualLoose = account('manual-loose');
    const manualNested = account('manual-nested');
    const rescued = account('manual-rescued');
    const archived = account('archived', { status: ACCOUNT_STATUSES.archived });
    const archivedShared = account('archived-shared', { status: ACCOUNT_STATUSES.archived, share: shared });
    const ownedVehicle = account('owned-vehicle', { accountCategory: ACCOUNT_CATEGORIES.vehicle });
    const vehicleByIdOnly = account('vehicle-by-id-only');
    const sharedVehicle = account('shared-vehicle', { accountCategory: ACCOUNT_CATEGORIES.vehicle, share: shared });
    const loan = account('loan', { accountCategory: ACCOUNT_CATEGORIES.loan });

    input.activeAccounts.value = [
      bankLoose,
      bankFolder,
      bankManaged,
      sharedBank,
      manualLoose,
      manualNested,
      rescued,
      ownedVehicle,
      vehicleByIdOnly,
      sharedVehicle,
      loan,
    ];
    input.accounts.value = [...input.activeAccounts.value, archived, archivedShared];
    input.accountGroups.value = [
      group('manual', {
        accounts: [archived, bankFolder],
        childGroups: [group('child', { accounts: [manualNested] })],
      }),
      group('managed', { bankDataProviderConnectionId: connectionId, accounts: [bankManaged, rescued] }),
    ];
    input.bankConnections.value = [
      makeConnection({ id: emptyConnectionId, accountsCount: 0 }),
      makeConnection({ id: connectionId, accountsCount: 3 }),
    ];
    input.vehicles.value = [
      vehicle('missing-vehicle', 'missing-account', null),
      vehicle('owned', ownedVehicle.id, ownedVehicle),
      vehicle('shared', sharedVehicle.id, sharedVehicle),
      vehicle('found-by-id', vehicleByIdOnly.id, vehicleByIdOnly),
    ];

    const sections = useAccountInventorySections(input);
    expect(
      sections.connectionRows.value.map(({ connection, accounts }) => [connection.id, accountIds(accounts)]),
    ).toEqual([
      [emptyConnectionId, []],
      [connectionId, [bankLoose.id, bankFolder.id, bankManaged.id]],
    ]);
    expect(accountIds(sections.manualFolderGroups.value)).toEqual(['manual']);
    expect(accountIds(sections.manualFolderGroups.value[0]!.accounts)).toEqual([archived.id]);
    expect(accountIds(sections.manualFolderGroups.value[0]!.childGroups[0]!.accounts)).toEqual([manualNested.id]);
    expect(accountIds(input.accountGroups.value[0]!.accounts)).toEqual([archived.id, bankFolder.id]);
    expect(sections.folderGroupNames.value).toEqual({
      [archived.id]: 'manual',
      [bankFolder.id]: 'manual',
      [manualNested.id]: 'child',
    });
    expect(accountIds(sections.manualLooseAccounts.value)).toEqual([manualLoose.id, rescued.id]);
    expect(accountIds(sections.sharedAccounts.value)).toEqual([sharedBank.id, sharedVehicle.id, archivedShared.id]);
    expect(accountIds(sections.archivedAccounts.value)).toEqual([archived.id]);
    expect(accountIds(sections.moneyAccounts.value)).toEqual([
      bankFolder.id,
      manualNested.id,
      bankManaged.id,
      rescued.id,
      bankLoose.id,
      manualLoose.id,
    ]);
    expect(accountIds(sections.vehiclesWithAccount.value)).toEqual(['owned', 'found-by-id']);
  });

  it('updates section membership when queried grouping or the share changes without replacing the read model', () => {
    const input = createSources();
    const base = account('flex');
    input.accounts.value = [base];
    input.activeAccounts.value = input.accounts.value;
    const sections = useAccountInventorySections(input);

    expect(accountIds(sections.manualLooseAccounts.value)).toEqual(['flex']);
    expect(accountIds(sections.moneyAccounts.value)).toEqual(['flex']);

    input.accountGroups.value = [group('new-folder', { accounts: [base] })];
    expect(sections.manualLooseAccounts.value).toEqual([]);
    expect(accountIds(sections.manualFolderGroups.value[0]!.accounts)).toEqual(['flex']);
    expect(sections.folderGroupNames.value).toEqual({ flex: 'new-folder' });

    input.accountGroups.value = [];
    input.accounts.value = [account('flex', { share: shared })];
    input.activeAccounts.value = input.accounts.value;
    expect(accountIds(sections.sharedAccounts.value)).toEqual(['flex']);
    expect(sections.manualFolderGroups.value).toEqual([]);
    expect(sections.manualLooseAccounts.value).toEqual([]);
    expect(sections.moneyAccounts.value).toEqual([]);
  });
});
