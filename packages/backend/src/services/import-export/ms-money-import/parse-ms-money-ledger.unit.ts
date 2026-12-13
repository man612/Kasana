import { MsMoneyAccountType, TRANSACTION_TYPES } from '@bt/shared/types';
import { i18nextReady } from '@i18n/index';
import { beforeAll, expect, it, jest } from '@jest/globals';
import MDBReader from 'mdb-reader';

import { parseMsMoneyFile } from './parse-ms-money.service';

// A small fixture cap exercises the production path without constructing a 100k-row export.
jest.mock('@bt/shared/types', () => ({
  ...jest.requireActual<typeof import('@bt/shared/types')>('@bt/shared/types'),
  MS_MONEY_MAX_ROWS: 4,
}));
jest.mock('mdb-reader', () => ({ __esModule: true, default: jest.fn() }));
jest.mock('./decrypt-msisam', () => ({
  decryptMsisam: ({ buffer }: { buffer: Buffer }) => ({ buffer, encryption: 'legacy-jet' }),
}));

const columns = {
  CRNC: ['hcrnc', 'szIsoCode'],
  ACCT: ['hacct', 'szFull', 'at', 'hcrnc'],
  CAT: ['hcat', 'szFull', 'hcatParent', 'nLevel'],
  PAY: ['hpay', 'szFull'],
  TRN_SPLIT: ['htrn', 'htrnParent'],
  TRN: ['htrn', 'hacct', 'hacctLink', 'dt', 'amt', 'hcat', 'lHpay', 'mMemo', 'szId', 'cs', 'grftt'],
  TRN_XFER: ['htrnFrom', 'htrnLink'],
} as const;
type Table = keyof typeof columns;
type Tables = Partial<Record<Table, readonly object[]>>;
const date = (day: number) => new Date(Date.UTC(2026, 0, day));
const trn = (htrn: number, overrides: Record<string, unknown> = {}) => ({
  htrn,
  hacct: 1,
  hacctLink: null,
  dt: date(htrn),
  amt: -2,
  hcat: null,
  lHpay: -1,
  mMemo: null,
  szId: null,
  cs: 0,
  grftt: 0,
  ...overrides,
});
const inputTables = {
  CRNC: [
    { hcrnc: 1, szIsoCode: ' usd ' },
    { hcrnc: 2, szIsoCode: 'idr' },
  ],
  ACCT: [
    { hacct: 1, szFull: 'USD Cash', at: MsMoneyAccountType.cash, hcrnc: 1 },
    { hacct: 2, szFull: 'IDR Cash', at: MsMoneyAccountType.cash, hcrnc: 2 },
    { hacct: 3, szFull: 'Investment', at: MsMoneyAccountType.investment, hcrnc: 1 },
  ],
  PAY: [{ hpay: 8, szFull: 'Cafe' }],
  CAT: [
    { hcat: 5, szFull: 'Expense', hcatParent: null, nLevel: 0 },
    { hcat: 6, szFull: 'Food', hcatParent: 5, nLevel: 1 },
    { hcat: 7, szFull: 'Coffee', hcatParent: 6, nLevel: 2 },
  ],
  TRN_SPLIT: [],
  TRN_XFER: [],
} satisfies Tables;

beforeAll(async () => {
  await i18nextReady;
});

function parse(tables: Tables) {
  const reads: Table[] = [];
  const createReader = MDBReader as unknown as jest.Mock<() => object>;
  createReader.mockImplementationOnce(() => ({
    getTableNames: () => Object.keys(tables),
    getTable: (name: Table) => {
      reads.push(name);
      return { getColumnNames: () => columns[name], getData: () => tables[name] };
    },
  }));
  return { result: parseMsMoneyFile({ buffer: Buffer.from('fixture'), fallbackCurrency: 'EUR' }), reads };
}

it('keeps transfer, split, void, and standalone row identity matched to the preview aggregates', () => {
  const { result, reads } = parse({
    ...inputTables,
    TRN_SPLIT: [{ htrn: 4, htrnParent: 3 }],
    TRN_XFER: [
      { htrnFrom: 1, htrnLink: 2 },
      { htrnFrom: 5, htrnLink: 6 },
    ],
    TRN: [
      trn(1, { amt: '-12.25', hacctLink: 2 }),
      trn(2, { amt: '185000', hacct: 2, hacctLink: 1 }),
      trn(3, { amt: '-99.99' }),
      trn(4, { amt: '-3.50', hcat: 7, lHpay: 8, mMemo: ' receipt ', szId: ' ref ', cs: 2 }),
      trn(5, { amt: '-6', hacctLink: 3, hcat: 7 }),
      trn(6, { amt: '6', hacct: 3, hacctLink: 1 }),
      trn(7, { amt: '-50', hacctLink: 2, grftt: 0x200000, dt: new Date(Date.UTC(2000, 0, 1)), lHpay: 8 }),
      trn(8, { hacct: 99 }),
    ],
  });

  expect(reads).toEqual(['CRNC', 'ACCT', 'CAT', 'PAY', 'TRN_SPLIT', 'TRN', 'TRN_XFER']);
  expect(result.transfers).toEqual([
    expect.objectContaining({
      sourceAccountName: 'USD Cash',
      destinationAccountName: 'IDR Cash',
      sourceAmount: 12.25,
      destinationAmount: 185_000,
      rowIndices: [0, 1],
      sourceIds: [1, 2],
    }),
  ]);
  expect(result.transactions).toEqual([
    expect.objectContaining({
      rowIndex: 2,
      sourceId: 4,
      amount: -3.5,
      categoryName: 'Food:Coffee',
      payeeName: 'Cafe',
      referenceNumber: 'ref',
      note: 'receipt',
      reconciled: true,
      fromSplit: true,
      outOfWallet: false,
    }),
    expect.objectContaining({ rowIndex: 3, sourceId: 5, amount: -6, categoryName: null, outOfWallet: true }),
    expect.objectContaining({
      rowIndex: 4,
      sourceId: 7,
      amount: 0,
      voidedAmount: -50,
      type: TRANSACTION_TYPES.expense,
      isVoid: true,
      outOfWallet: false,
    }),
  ]);
  expect(result.accounts).toEqual([
    expect.objectContaining({
      originalName: 'IDR Cash',
      currency: 'IDR',
      transactionCount: 1,
      netImportedAmount: 185_000,
    }),
    expect.objectContaining({
      originalName: 'USD Cash',
      currency: 'USD',
      transactionCount: 4,
      netImportedAmount: -21.75,
    }),
  ]);
  expect(result.categories).toEqual([
    { fullName: 'Food:Coffee', name: 'Coffee', groupName: 'Food', transactionCount: 1 },
  ]);
  expect(result.payees).toEqual([{ name: 'Cafe', transactionCount: 2 }]);
  expect(result.dateRange).toEqual({ from: date(1).toISOString(), to: date(5).toISOString() });
  expect(result.baseCurrency).toBe('USD');
  expect(result.warnings.map(({ code, count }) => [code, count])).toEqual([
    ['account-type-unsupported', 1],
    ['transfer-counterpart-not-imported', 1],
    ['orphan-row-skipped', 1],
  ]);
});

it('shares one emission budget, claims dropped pairs, and preserves drop-warning order', () => {
  const { result } = parse({
    CRNC: inputTables.CRNC,
    ACCT: inputTables.ACCT.slice(0, 2),
    CAT: [],
    TRN_SPLIT: [],
    TRN_XFER: [
      { htrnFrom: 1, htrnLink: 2 },
      { htrnFrom: 3, htrnLink: 4 },
      { htrnFrom: 5, htrnLink: 6 },
    ],
    TRN: [
      trn(1, { amt: -8 }),
      trn(2, { hacct: 2, amt: 8 }),
      trn(3, { dt: null }),
      trn(4, { hacct: 2, dt: null, amt: 2 }),
      trn(5, { amt: '' }),
      trn(6, { hacct: 2, amt: 2 }),
      trn(7),
      trn(8),
      trn(9),
      trn(10),
    ],
  });

  expect(result.transfers).toHaveLength(1);
  expect(result.transactions.map(({ rowIndex, sourceId }) => [rowIndex, sourceId])).toEqual([
    [2, 7],
    [3, 8],
    [4, 9],
  ]);
  expect(result.warnings.map(({ code, count }) => [code, count])).toEqual([
    ['row-limit-reached', 1],
    ['row-missing-date', 2],
    ['row-amount-unreadable', 2],
    ['file-schema-unexpected', 1],
  ]);
});

it('counts both legs of a pair beyond the cap and never re-emits them as standalone rows', () => {
  const pairs = Array.from({ length: 5 }, (_, index) => ({ htrnFrom: index * 2 + 1, htrnLink: index * 2 + 2 }));
  const { result } = parse({
    ...inputTables,
    ACCT: inputTables.ACCT.slice(0, 2),
    TRN_XFER: pairs,
    TRN: [
      ...pairs.flatMap(({ htrnFrom, htrnLink }) => [trn(htrnFrom, { amt: -3 }), trn(htrnLink, { hacct: 2, amt: 3 })]),
      trn(11),
    ],
  });

  expect(result.transfers.map(({ rowIndices }) => rowIndices)).toEqual([
    [0, 1],
    [2, 3],
    [4, 5],
    [6, 7],
  ]);
  expect(result.transactions).toEqual([]);
  expect(result.warnings.map(({ code, count }) => [code, count])).toEqual([['row-limit-reached', 3]]);
});
