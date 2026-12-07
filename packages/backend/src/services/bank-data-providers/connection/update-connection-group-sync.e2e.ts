import { describe, expect, it } from '@jest/globals';
import * as helpers from '@tests/helpers';
import AccountGroup from '@models/accounts-groups/account-groups.model';
import { seedSyntheticBankConnection, seedSyntheticBankAccount } from '@tests/helpers/synthetic-bank';

async function createConnectionWithAccount({ providerName }: { providerName: string }) {
  const owner = await helpers.getUserInfo({ raw: true });
  const connection = await seedSyntheticBankConnection({ userId: owner.id });
  await connection.update({ providerName });
  const connectionId = connection.id;
  const accountId = await seedSyntheticBankAccount({ userId: owner.id, connectionId });
  const group = await AccountGroup.create({ name: providerName, userId: owner.id, bankDataProviderConnectionId: connectionId });
  await helpers.addAccountToGroup({ accountId, groupId: group.id, raw: true });
  return { connectionId, group };
}

/**
 * E2E tests for bank connection ↔ account group lifecycle.
 *
 * Covers: auto-creation, name sync, deletion, survival on
 * disconnect, and account grouping on link.
 */
describe('Bank connection account group lifecycle', () => {
  describe('Deletion of connection-linked groups', () => {
    it('should allow deletion of a connection-linked account group', async () => {
      const { group } = await createConnectionWithAccount({ providerName: 'Deletable' });

      const result = await helpers.deleteAccountGroup({ groupId: group.id, raw: false });

      expect(result.statusCode).toBe(200);
    });

    it('should remove the group from the groups list after deletion', async () => {
      const { group } = await createConnectionWithAccount({ providerName: 'Gone Soon' });

      await helpers.deleteAccountGroup({ groupId: group.id, raw: false });

      const groups = await helpers.getAccountGroups({ raw: true });

      expect(groups.find((g) => g.id === group.id)).toBeUndefined();
    });
  });

  describe('Group survival on disconnect', () => {
    it('should keep connection group when provider is disconnected (preserve accounts)', async () => {
      const { connectionId, group } = await createConnectionWithAccount({ providerName: 'Disconnect Test' });

      await helpers.bankDataProviders.disconnectProvider({
        connectionId,
        removeAssociatedAccounts: false,
        raw: true,
      });

      const groups = await helpers.getAccountGroups({ raw: true });
      const survivingGroup = groups.find((g) => g.id === group.id);

      expect(survivingGroup).toBeDefined();
      expect(survivingGroup!.bankDataProviderConnectionId).toBeNull();
    });

    it('should keep connection group when provider is disconnected (remove accounts)', async () => {
      const { connectionId, group } = await createConnectionWithAccount({ providerName: 'Remove All Test' });

      await helpers.bankDataProviders.disconnectProvider({
        connectionId,
        removeAssociatedAccounts: true,
        raw: true,
      });

      const groups = await helpers.getAccountGroups({ raw: true });
      const survivingGroup = groups.find((g) => g.id === group.id);

      expect(survivingGroup).toBeDefined();
      expect(survivingGroup!.bankDataProviderConnectionId).toBeNull();
    });
  });

  describe('Name sync on connection rename', () => {
    it('should sync account group name when connection name changes', async () => {
      const { connectionId } = await createConnectionWithAccount({ providerName: 'Original Name' });

      await helpers.bankDataProviders.updateConnectionDetails({
        connectionId,
        providerName: 'Renamed Connection',
        raw: true,
      });

      const groups = await helpers.getAccountGroups({ raw: true });
      const updatedGroup = groups.find((g) => g.bankDataProviderConnectionId === connectionId);

      expect(updatedGroup).toBeDefined();
      expect(updatedGroup!.name).toBe('Renamed Connection');
    });

    it('should NOT sync account group name when user has manually renamed the group', async () => {
      const { connectionId, group } = await createConnectionWithAccount({ providerName: 'Bank Connection' });

      await helpers.updateAccountGroup({
        groupId: group.id,
        name: 'My Custom Name',
        raw: true,
      });

      await helpers.bankDataProviders.updateConnectionDetails({
        connectionId,
        providerName: 'New Connection Name',
        raw: true,
      });

      const groups = await helpers.getAccountGroups({ raw: true });
      const unchangedGroup = groups.find((g) => g.bankDataProviderConnectionId === connectionId);

      expect(unchangedGroup).toBeDefined();
      expect(unchangedGroup!.name).toBe('My Custom Name');
    });

    it('should handle connection without an account group gracefully', async () => {
      const owner = await helpers.getUserInfo({ raw: true });
      const { id: connectionId } = await seedSyntheticBankConnection({ userId: owner.id });

      const result = await helpers.bankDataProviders.updateConnectionDetails({
        connectionId,
        providerName: 'Updated Name',
        raw: true,
      });

      expect(result.connection.providerName).toBe('Updated Name');
    });
  });
});
