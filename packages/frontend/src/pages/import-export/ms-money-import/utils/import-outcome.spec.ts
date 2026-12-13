import type { MsMoneyImportError, MsMoneyImportSummary } from '@bt/shared/types';
import { describe, expect, it } from 'vitest';

import { projectMsMoneyImportResult } from './import-outcome';

const rowError = (): MsMoneyImportError => ({ rowIndex: 3, error: 'Row could not be created' });

const balanceDesyncError = (): MsMoneyImportError => ({
  rowIndex: null,
  error: 'Balance could not be restored',
  code: 'account-balance-desync',
});

const aSummary = (overrides: Partial<MsMoneyImportSummary> = {}): MsMoneyImportSummary => ({
  accountsCreated: 0,
  accountsLinked: 1,
  accountsSkipped: 0,
  categoriesCreated: 0,
  payeesCreated: 0,
  transactionsImported: 0,
  transfersImported: 0,
  outOfWalletImported: 0,
  duplicatesSkipped: 0,
  errors: [],
  ...overrides,
});

const readOutcome = (summary: MsMoneyImportSummary) => projectMsMoneyImportResult({ summary }).outcome;

describe('MS Money completed-result outcome', () => {
  it('is a success when rows landed and nothing failed', () => {
    expect(readOutcome(aSummary({ transactionsImported: 12 }))).toBe('success');
  });

  it('counts transfers, out-of-wallet legs and voided rows as imported', () => {
    expect(readOutcome(aSummary({ transfersImported: 1 }))).toBe('success');
    expect(readOutcome(aSummary({ outOfWalletImported: 1 }))).toBe('success');
    expect(readOutcome(aSummary({ voidedImported: 1 }))).toBe('success');
  });

  it('is a success when every row merged into a planned transaction', () => {
    expect(readOutcome(aSummary({ merged: 8 }))).toBe('success');
  });

  it('is partial when merged rows landed alongside errors', () => {
    expect(readOutcome(aSummary({ merged: 8, errors: [rowError()] }))).toBe('partial');
  });

  it('is partial when rows landed alongside errors', () => {
    expect(readOutcome(aSummary({ transactionsImported: 5, errors: [rowError()] }))).toBe('partial');
  });

  it('is partial when the only failure is a balance desync', () => {
    expect(readOutcome(aSummary({ transactionsImported: 5, errors: [balanceDesyncError()] }))).toBe('partial');
  });

  it('is empty when every row was skipped and nothing failed', () => {
    // Regression guard: an import whose rows were all detected duplicates used to
    // render the "nothing could be created, see the errors" banner over an empty
    // error list.
    expect(readOutcome(aSummary({ duplicatesSkipped: 40 }))).toBe('empty');
  });

  it('is empty for a file that held no importable rows at all', () => {
    expect(readOutcome(aSummary())).toBe('empty');
  });

  it('is a failure only when nothing landed and something failed', () => {
    expect(readOutcome(aSummary({ errors: [rowError(), balanceDesyncError()] }))).toBe('failure');
  });
});
