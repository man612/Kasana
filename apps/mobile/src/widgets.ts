// IDs and two-column packing follow WidgetCatalog.kt at 29a65798c.
// Full-width records keep all digits and actions reachable on narrow phones.
export const catalog = {
  'balance-trend': 'Dompet',
  'cash-flow': 'Masuk dan keluar',
  'spending-categories': 'Analisis pengeluaran',
  'net-flow': 'Tren enam bulan',
  'latest-records': 'Transaksi terbaru',
  'planned-overview': 'Transaksi terencana',
  'subscriptions-overview': 'Tagihan aktif',
  budget: 'Anggaran',
  'cash-accounts': 'Rekening tunai',
  'assets-liabilities': 'Aset dan utang',
  'net-worth': 'Kekayaan bersih',
} as const;
export type WidgetId = keyof typeof catalog;
export type Placement = { id: WidgetId; width: 1 | 2 };
export const widgets = Object.keys(catalog) as WidgetId[];
export function resizable(id: WidgetId) {
  return !['balance-trend', 'cash-flow', 'latest-records', 'net-worth'].includes(id);
}
export function available(id: WidgetId, local: boolean) {
  return !local || !['net-flow', 'subscriptions-overview', 'net-worth', 'budget'].includes(id);
}
export function placement(id: WidgetId, full = false): Placement {
  return { id, width: full || !resizable(id) ? 2 : 1 };
}
// Only choose a suggested order when opening a book without a saved layout.
// The unfiltered list sits outside the period-controlled group in both cases.
export function defaultWidgets(local: boolean, recentFirst = false) {
  const home: WidgetId[] = ['balance-trend', 'cash-flow', 'net-flow', 'spending-categories', 'latest-records'];
  if (recentFirst) home.splice(1, 0, ...home.splice(4, 1));
  return home.filter((id) => available(id, local)).map((id) => placement(id, local));
}
export function readWidgets(value: string | null, local: boolean, recentFirst = false): Placement[] {
  if (value)
    try {
      const data: unknown = JSON.parse(value);
      if (Array.isArray(data)) {
        const seen = new Set<WidgetId>();
        const saved: Placement[] = [];
        for (const row of data) {
          if (!row || !widgets.includes(row.id) || seen.has(row.id) || !available(row.id, local)) continue;
          seen.add(row.id);
          saved.push(placement(row.id, row.width === 2));
        }
        if (saved.length) return saved;
      }
    } catch {
      /* Keep the saved value until the owner explicitly saves a layout. */
    }
  return defaultWidgets(local, recentFirst);
}

export function dashboardRows(items: Placement[], paired: boolean) {
  const rows: Placement[][] = [];
  for (const item of items) {
    const last = rows.at(-1);
    if (paired && item.width === 1 && last?.length === 1 && last[0].width === 1) last.push(item);
    else rows.push([item]);
  }
  return rows;
}
