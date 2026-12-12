import {
  INVESTMENT_IMPORT_SIDE_SKIP,
  INVESTMENT_TRANSACTION_CATEGORY,
  type InvestmentColumnMapping,
  type InvestmentImportSideSkip,
  type InvestmentImportTransactionSide,
} from '@bt/shared/types/investments';
import { computed, ref, watch } from 'vue';

import type { InvestmentImportParseCsvResult } from './parse-csv-local';

export type SideMappingValue = InvestmentImportTransactionSide | InvestmentImportSideSkip;

// Auto-pick a column when the header text matches one of these patterns. Order
// inside each array matters — earlier patterns win. Keep lower-case.
const AUTO_PICK_PATTERNS: Record<keyof InvestmentColumnMapping, string[]> = {
  symbol: ['symbol', 'ticker', 'instrument', 'security'],
  date: ['date', 'trade date', 'transaction date', 'execution date'],
  side: ['side', 'action', 'type', 'transaction type', 'operation'],
  quantity: ['quantity', 'qty', 'shares', 'units', 'amount'],
  price: ['price', 'unit price', 'execution price', 'avg price', 'average price'],
  fees: ['fees', 'fee', 'commission', 'costs'],
  currency: ['currency', 'ccy', 'quote currency'],
  name: ['name', 'description', 'security name'],
  // These two aren't headers — never auto-picked.
  defaultCurrency: [],
  defaultAssetClassHint: [],
  sideValueMapping: [],
};

// Maps lower-cased CSV side-cell values to the canonical category we'd
// auto-suggest. Cash-movement values resolve to the SKIP sentinel because we
// don't model cash deposits/withdrawals in portfolios yet — the user can still
// override to a real category if they want.
const SIDE_AUTO_PICK: Record<string, SideMappingValue> = {
  b: INVESTMENT_TRANSACTION_CATEGORY.buy,
  buy: INVESTMENT_TRANSACTION_CATEGORY.buy,
  bought: INVESTMENT_TRANSACTION_CATEGORY.buy,
  purchase: INVESTMENT_TRANSACTION_CATEGORY.buy,
  s: INVESTMENT_TRANSACTION_CATEGORY.sell,
  sell: INVESTMENT_TRANSACTION_CATEGORY.sell,
  sold: INVESTMENT_TRANSACTION_CATEGORY.sell,
  sale: INVESTMENT_TRANSACTION_CATEGORY.sell,
  div: INVESTMENT_TRANSACTION_CATEGORY.dividend,
  dividend: INVESTMENT_TRANSACTION_CATEGORY.dividend,
  dividends: INVESTMENT_TRANSACTION_CATEGORY.dividend,
  'cash dividend': INVESTMENT_TRANSACTION_CATEGORY.dividend,
  'cash dividends': INVESTMENT_TRANSACTION_CATEGORY.dividend,
  transfer: INVESTMENT_TRANSACTION_CATEGORY.transfer,
  tax: INVESTMENT_TRANSACTION_CATEGORY.tax,
  fee: INVESTMENT_TRANSACTION_CATEGORY.fee,
  cancel: INVESTMENT_TRANSACTION_CATEGORY.cancel,
  deposit: INVESTMENT_IMPORT_SIDE_SKIP,
  withdrawal: INVESTMENT_IMPORT_SIDE_SKIP,
  withdraw: INVESTMENT_IMPORT_SIDE_SKIP,
  'cash in': INVESTMENT_IMPORT_SIDE_SKIP,
  'cash out': INVESTMENT_IMPORT_SIDE_SKIP,
};

function autoPickHeader(headers: string[], field: keyof InvestmentColumnMapping): string | null {
  const patterns = AUTO_PICK_PATTERNS[field];
  const lower = headers.map((h) => h.trim().toLowerCase());
  for (const pat of patterns) {
    const i = lower.indexOf(pat);
    if (i >= 0) return headers[i]!;
  }
  return null;
}

/** State and wire projection for the portfolio CSV mapping step. */
export function useInvestmentColumnMapping(props: {
  readonly parseResult: InvestmentImportParseCsvResult;
  readonly initialMapping?: InvestmentColumnMapping | null;
}) {
  // Initial-value resolver: prefer the previously-persisted mapping (when the
  // user returns from review), fall back to header auto-pick for first visits.
  function initialColumn(field: keyof InvestmentColumnMapping): string | null {
    const fromMapping = props.initialMapping?.[field];
    if (typeof fromMapping === 'string' && fromMapping.length > 0) return fromMapping;
    if (fromMapping === null) return null;
    return autoPickHeader(props.parseResult.headers, field);
  }

  const symbolColumn = ref<string | null>(initialColumn('symbol'));
  const dateColumn = ref<string | null>(initialColumn('date'));
  const sideColumn = ref<string | null>(initialColumn('side'));
  const quantityColumn = ref<string | null>(initialColumn('quantity'));
  const priceColumn = ref<string | null>(initialColumn('price'));
  const feesColumn = ref<string | null>(initialColumn('fees'));
  const currencyColumn = ref<string | null>(initialColumn('currency'));
  const nameColumn = ref<string | null>(initialColumn('name'));

  const defaultCurrency = ref<string>(props.initialMapping?.defaultCurrency ?? 'USD');
  const defaultAssetClassHint = ref<'crypto' | 'stocks'>(props.initialMapping?.defaultAssetClassHint ?? 'stocks');

  // Side value mapping is keyed by the raw CSV cell value. Computed from the
  // preview rows of the currently-selected `sideColumn`. Re-derived whenever
  // that column changes, but existing user picks are preserved across changes
  // when the same raw value reappears. Initial value comes from `initialMapping`
  // when present so user picks survive a round-trip through the review step.
  const sideValueMapping = ref<Record<string, SideMappingValue>>({ ...(props.initialMapping?.sideValueMapping ?? {}) });

  const uniqueSideValues = computed<string[]>(() => {
    const col = sideColumn.value;
    if (!col) return [];
    const seen = new Set<string>();
    const values: string[] = [];
    for (const row of props.parseResult.preview) {
      const raw = (row[col] ?? '').trim();
      if (!raw) continue;
      if (seen.has(raw)) continue;
      seen.add(raw);
      values.push(raw);
    }
    return values;
  });

  // Auto-populate side-value mapping when the side column changes. Preserves
  // user overrides for values that are still present in the new column.
  watch(
    uniqueSideValues,
    (values) => {
      const next: Record<string, SideMappingValue> = {};
      for (const v of values) {
        const existing = sideValueMapping.value[v];
        if (existing) {
          next[v] = existing;
          continue;
        }
        const guess = SIDE_AUTO_PICK[v.toLowerCase()];
        if (guess) next[v] = guess;
      }
      sideValueMapping.value = next;
    },
    { immediate: true },
  );

  const requiredFilled = computed(
    () =>
      !!symbolColumn.value &&
      !!dateColumn.value &&
      !!sideColumn.value &&
      !!quantityColumn.value &&
      !!priceColumn.value &&
      uniqueSideValues.value.length > 0 &&
      uniqueSideValues.value.every((v) => !!sideValueMapping.value[v]),
  );

  // Stays false until the user first tries to submit. Once true, empty required
  // fields render in their invalid state. Validity is still computed live, so
  // the highlight clears as soon as the user fills the field.
  const submitAttempted = ref(false);

  const invalidFields = computed(() => ({
    symbol: submitAttempted.value && !symbolColumn.value,
    date: submitAttempted.value && !dateColumn.value,
    side: submitAttempted.value && !sideColumn.value,
    quantity: submitAttempted.value && !quantityColumn.value,
    price: submitAttempted.value && !priceColumn.value,
  }));

  const invalidSideValues = computed<Set<string>>(() => {
    if (!submitAttempted.value) return new Set();
    return new Set(uniqueSideValues.value.filter((v) => !sideValueMapping.value[v]));
  });

  function buildMapping(): InvestmentColumnMapping {
    return {
      symbol: symbolColumn.value!,
      date: dateColumn.value!,
      side: sideColumn.value!,
      quantity: quantityColumn.value!,
      price: priceColumn.value!,
      fees: feesColumn.value,
      currency: currencyColumn.value,
      name: nameColumn.value,
      defaultCurrency: defaultCurrency.value || null,
      defaultAssetClassHint: defaultAssetClassHint.value,
      sideValueMapping: { ...sideValueMapping.value },
    };
  }

  return {
    symbolColumn,
    dateColumn,
    sideColumn,
    quantityColumn,
    priceColumn,
    feesColumn,
    currencyColumn,
    nameColumn,
    defaultCurrency,
    defaultAssetClassHint,
    sideValueMapping,
    uniqueSideValues,
    requiredFilled,
    submitAttempted,
    invalidFields,
    invalidSideValues,
    buildMapping,
  };
}
