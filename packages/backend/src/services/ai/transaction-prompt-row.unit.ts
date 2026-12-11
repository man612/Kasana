import { TRANSACTION_TYPES } from '@bt/shared/types';
import { Money } from '@common/types/money';
import { describe, expect, it } from '@jest/globals';

import { cell } from './prompt-cells';
import { formatTransactionPromptRow } from './transaction-prompt-row';

describe('formatTransactionPromptRow', () => {
  it('keeps signed amounts, column order, sanitization, truncation and optional alias byte-identical', () => {
    const base = {
      amount: Money.fromDecimal(12.34),
      currencyCode: 'USD',
      time: new Date('2024-01-02T03:04:05.000Z'),
      account: { name: 'A|B\r\nC\x01' },
      payee: { name: 'p'.repeat(105) },
      note: 'n|\n' + 'x'.repeat(210),
      category: { name: 'cat\x7f' },
    };
    for (const transactionType of [TRANSACTION_TYPES.expense, TRANSACTION_TYPES.income]) {
      for (const tx of [
        { ...base, transactionType },
        { ...base, transactionType, account: undefined, payee: null, category: null, note: '' },
      ]) {
        const signed = transactionType === TRANSACTION_TYPES.expense ? tx.amount.negate() : tx.amount;
        const legacySide = [
          signed.toNumber(),
          tx.currencyCode,
          cell({ value: tx.account?.name, max: 100 }),
          tx.time.toISOString(),
          cell({ value: tx.payee?.name, max: 100 }),
          cell({ value: tx.note, max: 200 }),
          cell({ value: tx.category?.name, max: 100 }),
        ];
        expect(formatTransactionPromptRow({ tx })).toBe(legacySide.join('|'));
        for (const alias of [undefined, '', 't1', 'a|b']) {
          expect(formatTransactionPromptRow({ tx, alias })).toBe([...(alias ? [alias] : []), ...legacySide].join('|'));
        }
      }
    }
    expect(
      formatTransactionPromptRow({ tx: { ...base, transactionType: TRANSACTION_TYPES.expense }, alias: 't1' }),
    ).toBe(
      ['t1', '-12.34', 'USD', 'A B C', base.time.toISOString(), 'p'.repeat(100), 'n ' + 'x'.repeat(198), 'cat'].join(
        '|',
      ),
    );
  });
});
