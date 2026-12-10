import {
  AccountOptionValue,
  CategoryOptionValue,
  type ColumnMappingConfig,
  CurrencyOptionValue,
  TransactionTypeOptionValue,
} from '@bt/shared/types';
import { describe, expect, it } from '@jest/globals';
import * as helpers from '@tests/helpers';

import { parseAmount } from '../core/parse/parse-amount';

describe('CSV grouped amounts at the import entry', () => {
  it('keeps row indices, signed cents, legacy decimals and per-row amount errors', async () => {
    const amounts = [
      '3,250,000',
      '-1.500.000',
      '(12,345,678)',
      '+1.234,56',
      '1,234.56',
      '1,234',
      '1.234',
      '10.996',
      '21474836.47',
      '1.2.3',
      '1,00,000',
      ',250,000',
      '1234,567,890',
      'abc',
    ];
    const fileContent = [
      'Date;Amount;Description;Category;Currency;Account',
      ...amounts.map((amount, i) => `2024-01-15;${amount};Row ${i + 2};Food;USD;Main Account`),
    ].join('\n');
    const columnMapping: ColumnMappingConfig = {
      date: 'Date',
      dateFieldOrder: 'month-first',
      amount: 'Amount',
      description: 'Description',
      category: { option: CategoryOptionValue.mapDataSourceColumn, columnName: 'Category' },
      currency: { option: CurrencyOptionValue.dataSourceColumn, columnName: 'Currency' },
      transactionType: { option: TransactionTypeOptionValue.amountSign },
      account: { option: AccountOptionValue.dataSourceColumn, columnName: 'Account' },
    };
    const result = await helpers.detectDuplicates({
      payload: {
        fileContent,
        delimiter: ';',
        columnMapping,
        accountMapping: { 'Main Account': { action: 'create-new', currentBalance: null } },
        categoryMapping: {},
      },
      raw: true,
    });
    expect(
      result.validRows.map(({ rowIndex, amount, transactionType }) => ({ rowIndex, amount, transactionType })),
    ).toEqual([
      { rowIndex: 2, amount: 325000000, transactionType: 'income' },
      { rowIndex: 3, amount: 150000000, transactionType: 'expense' },
      { rowIndex: 4, amount: 1234567800, transactionType: 'expense' },
      { rowIndex: 5, amount: 123456, transactionType: 'income' },
      { rowIndex: 6, amount: 123456, transactionType: 'income' },
      { rowIndex: 7, amount: 123, transactionType: 'income' },
      { rowIndex: 8, amount: 123, transactionType: 'income' },
      { rowIndex: 9, amount: 1100, transactionType: 'income' },
      { rowIndex: 10, amount: 2147483647, transactionType: 'income' },
    ]);
    expect(result.invalidRows.map((row) => row.rowIndex)).toEqual([11, 12, 13, 14, 15]);
    for (const row of result.invalidRows) {
      expect(row.errors).toHaveLength(1);
      expect(row.errors[0]).toMatch(/amount/i);
    }
  });

  it('does not change the default parser behavior outside the CSV opt-in', () => {
    expect(parseAmount('1,234')).toBe(123);
    expect(parseAmount('3,250,000')).toBe(325);
    expect(parseAmount('3,250,000', { repeatedGrouping: true })).toBe(325000000);
  });
});
