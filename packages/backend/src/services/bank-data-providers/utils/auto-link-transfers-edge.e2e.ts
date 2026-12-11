import type { RecordId } from '@bt/shared/types';
import { ACCOUNT_TYPES, TRANSACTION_TRANSFER_NATURE, TRANSACTION_TYPES } from '@bt/shared/types';
import { describe, expect, it } from '@jest/globals';
import { DOMAIN_EVENTS, type TransactionsSyncedPayload, eventBus } from '@root/services/common/event-bus';
import * as helpers from '@tests/helpers';
import { useSelfHost } from '@tests/helpers/self-host';
import Transactions from '@models/transactions.model';
import { persistSyntheticExternalRows, seedSyntheticBankAccount, seedSyntheticBankConnection } from '@tests/helpers/synthetic-bank';
import { linkAndEmitSyncedTransactions } from './link-and-emit-synced-transactions';

type FixedTransaction = { amount: string; currency: string; isExpense: boolean; bookingDate: string; valueDate: string; entryReference: string; counterpartyIban: string | null; remittanceInformation: string[]; status?: 'BOOK' | 'PDNG' };

useSelfHost();

describe('Normalized transfer matching edge contracts', () => {
  // Synthetic account identities, never fetched from a bank.
  const MAIN_ACCOUNT_IBAN = 'FI1234567890123456';
  const SAVINGS_ACCOUNT_IBAN = 'FI9876543210987654';

  async function setupTwoAccounts() {
    const owner = await helpers.getUserInfo({ raw: true });
    await helpers.addUserCurrencies({ currencyCodes: ['EUR'], raw: true });
    const connection = await seedSyntheticBankConnection({ userId: owner.id });
    const mainAccountId = await seedSyntheticBankAccount({ userId: owner.id, connectionId: connection.id, currencyCode: 'EUR', iban: MAIN_ACCOUNT_IBAN });
    const savingsAccountId = await seedSyntheticBankAccount({ userId: owner.id, connectionId: connection.id, currencyCode: 'EUR', iban: SAVINGS_ACCOUNT_IBAN });
    return { connectionId: connection.id, mainAccountId, savingsAccountId };
  }

  async function syncAccountWith({ accountId, transactions }: { connectionId: string; accountId: RecordId; transactions: FixedTransaction[] }) {
    const owner = await helpers.getUserInfo({ raw: true });
    const created: RecordId[] = [];
    const settled: RecordId[] = [];
    for (const tx of transactions) {
      const status = tx.status ?? 'BOOK';
      const existing = await Transactions.findOne({ where: { userId: owner.id, accountId, originalId: tx.entryReference } });
      if (existing) {
        // Fixture state transition only: actual retained matcher below handles the ledger pair.
        if (status === 'BOOK' && (existing.externalData?.rawTransaction as { status?: string } | undefined)?.status === 'PDNG') {
          await existing.update({ externalData: { ...existing.externalData, rawTransaction: { status } } });
          settled.push(existing.id);
        }
        continue;
      }
      created.push(...await persistSyntheticExternalRows({ accountId, entries: [{ amount: tx.amount, transactionType: tx.isExpense ? TRANSACTION_TYPES.expense : TRANSACTION_TYPES.income, originalId: tx.entryReference, time: new Date(tx.bookingDate + 'T10:00:00.000Z'), note: tx.remittanceInformation.join(' '), externalData: { ...(tx.isExpense ? { creditorAccount: tx.counterpartyIban } : { debtorAccount: tx.counterpartyIban }), rawTransaction: { status } } }] }));
    }
    await linkAndEmitSyncedTransactions({ userId: owner.id, accountId, transactionIds: created, extraAutoLinkCandidateIds: settled });
  }

  function listTransactions({ accountId }: { accountId: RecordId }) {
    return helpers.getTransactions({ accountIds: [accountId], raw: true });
  }

  const expenseLeg = (overrides: Partial<FixedTransaction> = {}): FixedTransaction => ({
    amount: '150.00',
    currency: 'EUR',
    isExpense: true,
    bookingDate: '2024-03-15',
    valueDate: '2024-03-15',
    entryReference: 'transfer_out_001',
    counterpartyIban: SAVINGS_ACCOUNT_IBAN,
    remittanceInformation: ['OWN TRANSFER'],
    ...overrides,
  });

  const incomeLeg = (overrides: Partial<FixedTransaction> = {}): FixedTransaction => ({
    amount: '150.00',
    currency: 'EUR',
    isExpense: false,
    bookingDate: '2024-03-15',
    valueDate: '2024-03-15',
    entryReference: 'transfer_in_001',
    counterpartyIban: MAIN_ACCOUNT_IBAN,
    remittanceInformation: ['OWN TRANSFER-IN'],
    ...overrides,
  });

  /** Manual account in the same currency as the mocked bank accounts, so its rows can be candidates. */
  async function createManualAccount(): Promise<RecordId> {
    const account = await helpers.createAccount({
      payload: helpers.buildAccountPayload({
        name: 'Cash wallet',
        type: ACCOUNT_TYPES.system,
        currencyCode: 'EUR',
      }),
      raw: true,
    });

    return account.id;
  }

  function createManualExpense({
    accountId,
    amount = 150,
    note = 'MOVED TO SAVINGS',
  }: {
    accountId: RecordId;
    amount?: number;
    note?: string;
  }) {
    return helpers.createTransaction({
      payload: helpers.buildTransactionPayload({
        accountId,
        amount,
        note,
        transactionType: TRANSACTION_TYPES.expense,
        time: new Date('2024-03-15T10:00:00.000Z').toISOString(),
      }),
      raw: true,
    });
  }

  it('links a transfer pair confirmed by counterparty IBANs', async () => {
    const { connectionId, mainAccountId, savingsAccountId } = await setupTwoAccounts();

    await syncAccountWith({ connectionId, accountId: mainAccountId, transactions: [expenseLeg()] });
    await syncAccountWith({ connectionId, accountId: savingsAccountId, transactions: [incomeLeg()] });

    const [mainTx] = await listTransactions({ accountId: mainAccountId });
    const [savingsTx] = await listTransactions({ accountId: savingsAccountId });

    expect(mainTx!.transactionType).toBe(TRANSACTION_TYPES.expense);
    expect(mainTx!.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.common_transfer);
    expect(savingsTx!.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.common_transfer);

    expect(mainTx!.transferId).toBeTruthy();
    expect(mainTx!.transferId).toBe(savingsTx!.transferId);
  });

  it('links an unambiguous pair even without counterparty IBANs', async () => {
    const { connectionId, mainAccountId, savingsAccountId } = await setupTwoAccounts();

    await syncAccountWith({
      connectionId,
      accountId: mainAccountId,
      transactions: [expenseLeg({ counterpartyIban: null })],
    });
    await syncAccountWith({
      connectionId,
      accountId: savingsAccountId,
      transactions: [incomeLeg({ counterpartyIban: null })],
    });

    const [mainTx] = await listTransactions({ accountId: mainAccountId });
    const [savingsTx] = await listTransactions({ accountId: savingsAccountId });

    expect(mainTx!.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.common_transfer);
    expect(savingsTx!.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.common_transfer);
  });

  it('does not link when two same-amount candidates make the pairing ambiguous', async () => {
    const { connectionId, mainAccountId, savingsAccountId } = await setupTwoAccounts();

    await syncAccountWith({
      connectionId,
      accountId: mainAccountId,
      transactions: [
        expenseLeg({ counterpartyIban: null, entryReference: 'ambiguous_a' }),
        expenseLeg({ counterpartyIban: null, entryReference: 'ambiguous_b' }),
      ],
    });
    await syncAccountWith({
      connectionId,
      accountId: savingsAccountId,
      transactions: [incomeLeg({ counterpartyIban: null })],
    });

    const mainTxs = await listTransactions({ accountId: mainAccountId });
    const savingsTxs = await listTransactions({ accountId: savingsAccountId });

    expect(mainTxs.length).toBe(2);
    for (const tx of [...mainTxs, ...savingsTxs]) {
      expect(tx.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.not_transfer);
    }
  });

  it('does not link when a counterparty IBAN contradicts the other account', async () => {
    const { connectionId, mainAccountId, savingsAccountId } = await setupTwoAccounts();

    await syncAccountWith({
      connectionId,
      accountId: mainAccountId,
      transactions: [expenseLeg({ counterpartyIban: 'DE89370400440532013000' })],
    });
    await syncAccountWith({
      connectionId,
      accountId: savingsAccountId,
      transactions: [incomeLeg({ counterpartyIban: null })],
    });

    const [mainTx] = await listTransactions({ accountId: mainAccountId });
    const [savingsTx] = await listTransactions({ accountId: savingsAccountId });

    expect(mainTx!.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.not_transfer);
    expect(savingsTx!.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.not_transfer);
  });

  it('does not link transactions outside the date window', async () => {
    const { connectionId, mainAccountId, savingsAccountId } = await setupTwoAccounts();

    await syncAccountWith({
      connectionId,
      accountId: mainAccountId,
      transactions: [expenseLeg({ bookingDate: '2024-03-01', valueDate: '2024-03-01' })],
    });
    await syncAccountWith({
      connectionId,
      accountId: savingsAccountId,
      transactions: [incomeLeg({ bookingDate: '2024-03-10', valueDate: '2024-03-10' })],
    });

    const [mainTx] = await listTransactions({ accountId: mainAccountId });
    const [savingsTx] = await listTransactions({ accountId: savingsAccountId });

    expect(mainTx!.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.not_transfer);
    expect(savingsTx!.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.not_transfer);
  });

  it('links legs sitting exactly on the edge of the date window', async () => {
    const { connectionId, mainAccountId, savingsAccountId } = await setupTwoAccounts();

    await syncAccountWith({
      connectionId,
      accountId: mainAccountId,
      transactions: [expenseLeg({ bookingDate: '2024-03-12', valueDate: '2024-03-12' })],
    });
    await syncAccountWith({
      connectionId,
      accountId: savingsAccountId,
      transactions: [incomeLeg({ bookingDate: '2024-03-15', valueDate: '2024-03-15' })],
    });

    const [mainTx] = await listTransactions({ accountId: mainAccountId });
    const [savingsTx] = await listTransactions({ accountId: savingsAccountId });

    expect(mainTx!.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.common_transfer);
    expect(savingsTx!.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.common_transfer);
    expect(mainTx!.transferId).toBe(savingsTx!.transferId);
  });

  it('does not link when one IBAN confirms two equally plausible expenses', async () => {
    const { connectionId, mainAccountId, savingsAccountId } = await setupTwoAccounts();

    await syncAccountWith({
      connectionId,
      accountId: mainAccountId,
      transactions: [
        expenseLeg({ counterpartyIban: null, entryReference: 'confirmed_ambiguous_a' }),
        expenseLeg({ counterpartyIban: null, entryReference: 'confirmed_ambiguous_b' }),
      ],
    });
    await syncAccountWith({
      connectionId,
      accountId: savingsAccountId,
      transactions: [incomeLeg({ counterpartyIban: MAIN_ACCOUNT_IBAN })],
    });

    const mainTxs = await listTransactions({ accountId: mainAccountId });
    const savingsTxs = await listTransactions({ accountId: savingsAccountId });

    expect(mainTxs.length).toBe(2);
    for (const tx of [...mainTxs, ...savingsTxs]) {
      expect(tx.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.not_transfer);
    }
  });

  it('skips pending rows and links them once they become booked', async () => {
    await helpers.patchUserSettings({ patch: { importPendingBankTransactions: true }, raw: true });
    const { connectionId, mainAccountId, savingsAccountId } = await setupTwoAccounts();

    await syncAccountWith({ connectionId, accountId: mainAccountId, transactions: [expenseLeg()] });
    await syncAccountWith({
      connectionId,
      accountId: savingsAccountId,
      transactions: [incomeLeg({ status: 'PDNG' })],
    });

    let [savingsTx] = await listTransactions({ accountId: savingsAccountId });
    expect(savingsTx!.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.not_transfer);

    await syncAccountWith({
      connectionId,
      accountId: savingsAccountId,
      transactions: [incomeLeg({ status: 'BOOK' })],
    });

    const savingsTxs = await listTransactions({ accountId: savingsAccountId });
    expect(savingsTxs.length).toBe(1);
    [savingsTx] = savingsTxs;
    const [mainTx] = await listTransactions({ accountId: mainAccountId });

    expect(savingsTx!.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.common_transfer);
    expect(mainTx!.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.common_transfer);
    expect(mainTx!.transferId).toBeTruthy();
    expect(mainTx!.transferId).toBe(savingsTx!.transferId);
  });

  it('keeps auto-linked legs out of the synced-transactions event', async () => {
    const { connectionId, mainAccountId, savingsAccountId } = await setupTwoAccounts();

    await syncAccountWith({ connectionId, accountId: mainAccountId, transactions: [expenseLeg()] });

    const emitted: TransactionsSyncedPayload[] = [];
    const collect = (payload: TransactionsSyncedPayload) => emitted.push(payload);
    eventBus.on(DOMAIN_EVENTS.TRANSACTIONS_SYNCED, collect);

    try {
      await syncAccountWith({
        connectionId,
        accountId: savingsAccountId,
        transactions: [
          incomeLeg(),
          expenseLeg({
            amount: '42.10',
            entryReference: 'unrelated_grocery_001',
            counterpartyIban: null,
            remittanceInformation: ['GROCERY STORE'],
          }),
        ],
      });
    } finally {
      eventBus.off(DOMAIN_EVENTS.TRANSACTIONS_SYNCED, collect);
    }

    const [mainTx] = await listTransactions({ accountId: mainAccountId });
    const savingsTxs = await listTransactions({ accountId: savingsAccountId });
    const linkedLeg = savingsTxs.find((tx) => tx.transferNature === TRANSACTION_TRANSFER_NATURE.common_transfer);
    const unrelatedTx = savingsTxs.find((tx) => tx.transferNature === TRANSACTION_TRANSFER_NATURE.not_transfer);

    expect(linkedLeg).toBeDefined();
    expect(unrelatedTx).toBeDefined();
    expect(mainTx!.transferId).toBe(linkedLeg!.transferId);

    const emittedIds = emitted.flatMap((payload) => payload.transactionIds);
    expect(emittedIds).toContain(unrelatedTx!.id);
    expect(emittedIds).not.toContain(linkedLeg!.id);
    expect(emittedIds).not.toContain(mainTx!.id);
  });

  it('does not re-link a pair the user unlinked', async () => {
    const { connectionId, mainAccountId, savingsAccountId } = await setupTwoAccounts();

    await syncAccountWith({ connectionId, accountId: mainAccountId, transactions: [expenseLeg()] });
    await syncAccountWith({ connectionId, accountId: savingsAccountId, transactions: [incomeLeg()] });

    const [linkedMainTx] = await listTransactions({ accountId: mainAccountId });
    expect(linkedMainTx!.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.common_transfer);

    await helpers.unlinkTransferTransactions({ transferIds: [linkedMainTx!.transferId!], raw: true });

    await syncAccountWith({
      connectionId,
      accountId: mainAccountId,
      transactions: [
        expenseLeg(),
        expenseLeg({
          amount: '42.10',
          bookingDate: '2024-03-16',
          valueDate: '2024-03-16',
          entryReference: 'unrelated_grocery_001',
          counterpartyIban: null,
          remittanceInformation: ['GROCERY STORE'],
        }),
      ],
    });

    const mainTxs = await listTransactions({ accountId: mainAccountId });
    const savingsTxs = await listTransactions({ accountId: savingsAccountId });

    expect(mainTxs.length).toBe(2);
    expect(savingsTxs.length).toBe(1);
    for (const tx of [...mainTxs, ...savingsTxs]) {
      expect(tx.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.not_transfer);
    }
  });

  describe('manual accounts as candidates', () => {
    it('does not link a manual row when the setting is off', async () => {
      const { connectionId, savingsAccountId } = await setupTwoAccounts();
      const manualAccountId = await createManualAccount();
      await createManualExpense({ accountId: manualAccountId });

      await syncAccountWith({
        connectionId,
        accountId: savingsAccountId,
        transactions: [incomeLeg({ counterpartyIban: null })],
      });

      const [manualTx] = await listTransactions({ accountId: manualAccountId });
      const [savingsTx] = await listTransactions({ accountId: savingsAccountId });

      expect(manualTx!.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.not_transfer);
      expect(savingsTx!.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.not_transfer);
    });

    it('links a manual row to the synced leg when the setting is on', async () => {
      const { connectionId, savingsAccountId } = await setupTwoAccounts();
      const manualAccountId = await createManualAccount();
      await createManualExpense({ accountId: manualAccountId });
      await helpers.patchUserSettings({ patch: { matchTransfersWithManualAccounts: true }, raw: true });

      await syncAccountWith({
        connectionId,
        accountId: savingsAccountId,
        transactions: [incomeLeg({ counterpartyIban: null })],
      });

      const [manualTx] = await listTransactions({ accountId: manualAccountId });
      const [savingsTx] = await listTransactions({ accountId: savingsAccountId });

      expect(manualTx!.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.common_transfer);
      expect(savingsTx!.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.common_transfer);
      expect(manualTx!.transferId).toBeTruthy();
      expect(manualTx!.transferId).toBe(savingsTx!.transferId);
    });

    it('does not link when two manual rows of the same amount compete', async () => {
      const { connectionId, savingsAccountId } = await setupTwoAccounts();
      const manualAccountId = await createManualAccount();
      await createManualExpense({ accountId: manualAccountId, note: 'MOVED TO SAVINGS A' });
      await createManualExpense({ accountId: manualAccountId, note: 'MOVED TO SAVINGS B' });
      await helpers.patchUserSettings({ patch: { matchTransfersWithManualAccounts: true }, raw: true });

      await syncAccountWith({
        connectionId,
        accountId: savingsAccountId,
        transactions: [incomeLeg({ counterpartyIban: null })],
      });

      const manualTxs = await listTransactions({ accountId: manualAccountId });
      const savingsTxs = await listTransactions({ accountId: savingsAccountId });

      expect(manualTxs.length).toBe(2);
      for (const tx of [...manualTxs, ...savingsTxs]) {
        expect(tx.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.not_transfer);
      }
    });
  });
});
