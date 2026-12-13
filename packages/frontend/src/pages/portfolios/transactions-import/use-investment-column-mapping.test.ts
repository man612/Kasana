import { INVESTMENT_IMPORT_SIDE_SKIP, type InvestmentColumnMapping } from '@bt/shared/types/investments';
import { afterEach, describe, expect, it } from 'vitest';
import { type EffectScope, effectScope, nextTick } from 'vue';

import type { InvestmentImportParseCsvResult } from './parse-csv-local';
import { useInvestmentColumnMapping } from './use-investment-column-mapping';

const makePreview = (headers: string[], preview: Record<string, string>[]): InvestmentImportParseCsvResult => ({
  headers,
  preview,
  detectedDelimiter: ';',
  totalRows: preview.length,
});

const standardHeaders = ['Ticker', 'DATE', 'Action', 'Amount', 'Unit Price', 'Commission', 'Quote Currency', 'Name'];
const standardRows: Record<string, string>[] = [
  {
    Action: ' Buy ',
    Alternate: 'buy',
    Amount: '1.25',
    'Unit Price': '34.50',
    Commission: '0.10',
    'Quote Currency': 'IDR',
  },
  { Action: 'buy', Alternate: ' Cash out ' },
  { Action: 'deposit', Alternate: 'sell' },
  { Action: 'Broker adjustment', Alternate: 'sell' },
  { Action: ' Buy ', Alternate: '   ' },
];

let scope: EffectScope | undefined;
afterEach(() => scope?.stop());

function mappingFor(parseResult: InvestmentImportParseCsvResult, initialMapping?: InvestmentColumnMapping) {
  scope = effectScope();
  return scope.run(() => useInvestmentColumnMapping({ parseResult, initialMapping }))!;
}

describe('useInvestmentColumnMapping', () => {
  it('prefers established header synonyms in order and preserves the actual header string on the wire', () => {
    const mapping = mappingFor(makePreview(['Trade date', 'Quantity', ...standardHeaders], [{ Action: 'buy' }]));

    expect(mapping.requiredFilled.value).toBe(true);
    expect(mapping.buildMapping()).toEqual({
      symbol: 'Ticker',
      date: 'DATE',
      side: 'Action',
      quantity: 'Quantity',
      price: 'Unit Price',
      fees: 'Commission',
      currency: 'Quote Currency',
      name: 'Name',
      defaultCurrency: 'USD',
      defaultAssetClassHint: 'stocks',
      sideValueMapping: { buy: 'buy' },
    });
  });

  it('trims side values without folding their identity and does not decide unknown values for the user', () => {
    const mapping = mappingFor(makePreview(standardHeaders, standardRows));

    expect(mapping.uniqueSideValues.value).toEqual(['Buy', 'buy', 'deposit', 'Broker adjustment']);
    expect(mapping.sideValueMapping.value).toEqual({ Buy: 'buy', buy: 'buy', deposit: INVESTMENT_IMPORT_SIDE_SKIP });
    expect(mapping.requiredFilled.value).toBe(false);
    expect([...mapping.invalidSideValues.value]).toEqual([]);

    mapping.submitAttempted.value = true;
    expect([...mapping.invalidSideValues.value]).toEqual(['Broker adjustment']);
    mapping.sideValueMapping.value['Broker adjustment'] = 'fee';
    expect(mapping.requiredFilled.value).toBe(true);
    expect([...mapping.invalidSideValues.value]).toEqual([]);
  });

  it('restores picked and explicitly cleared headers, keeps overlapping overrides and revalidates after a side-column edit', async () => {
    const prior: InvestmentColumnMapping = {
      symbol: 'Exchange Code',
      date: 'DATE',
      side: 'Action',
      quantity: 'Amount',
      price: 'Unit Price',
      fees: null,
      currency: null,
      name: null,
      defaultCurrency: 'IDR',
      defaultAssetClassHint: 'crypto',
      sideValueMapping: {
        Buy: 'sell',
        buy: 'transfer',
        absent: 'fee',
        'Broker adjustment': INVESTMENT_IMPORT_SIDE_SKIP,
      },
    };
    const mapping = mappingFor(makePreview(['Exchange Code', 'Alternate', ...standardHeaders], standardRows), prior);
    expect(mapping.buildMapping()).toEqual({
      ...prior,
      sideValueMapping: {
        Buy: 'sell',
        buy: 'transfer',
        deposit: INVESTMENT_IMPORT_SIDE_SKIP,
        'Broker adjustment': INVESTMENT_IMPORT_SIDE_SKIP,
      },
    });
    expect(mapping.invalidFields.value.date).toBe(false);
    mapping.submitAttempted.value = true;
    mapping.dateColumn.value = null;
    expect(mapping.invalidFields.value.date).toBe(true);
    expect(mapping.requiredFilled.value).toBe(false);
    mapping.dateColumn.value = 'DATE';

    const submitted = mapping.buildMapping();
    mapping.sideColumn.value = 'Alternate';
    await nextTick();
    expect(mapping.sideValueMapping.value).toEqual({
      buy: 'transfer',
      'Cash out': INVESTMENT_IMPORT_SIDE_SKIP,
      sell: 'sell',
    });
    expect(submitted.sideValueMapping).toEqual({
      Buy: 'sell',
      buy: 'transfer',
      deposit: INVESTMENT_IMPORT_SIDE_SKIP,
      'Broker adjustment': INVESTMENT_IMPORT_SIDE_SKIP,
    });
    expect(prior.sideValueMapping).toEqual({
      Buy: 'sell',
      buy: 'transfer',
      absent: 'fee',
      'Broker adjustment': INVESTMENT_IMPORT_SIDE_SKIP,
    });
    expect(mapping.requiredFilled.value).toBe(true);
    mapping.defaultCurrency.value = '';
    expect(mapping.buildMapping()).toMatchObject({
      quantity: 'Amount',
      fees: null,
      currency: null,
      defaultCurrency: null,
    });
    expect(standardRows[0]?.Amount).toBe('1.25');
    expect(standardRows[0]?.Commission).toBe('0.10');
  });
});
