part of 'ledger.dart';

extension InvestmentStore on Ledger {
  Future<void> _investments() => customStatement(
    '''
    CREATE TABLE IF NOT EXISTS asset_events (
      seq INTEGER PRIMARY KEY, reference TEXT NOT NULL UNIQUE,
      asset TEXT NOT NULL, day INTEGER NOT NULL,
      kind TEXT NOT NULL CHECK(kind IN ('buy','sell','price','income')),
      units INTEGER NOT NULL CHECK(units>=0), price INTEGER NOT NULL CHECK(price>=0),
      fee INTEGER NOT NULL CHECK(fee>=0), voided INTEGER NOT NULL DEFAULT 0 CHECK(voided IN (0,1)))''',
  );

  Future<Portfolio> _portfolio() async {
    final rows = await customSelect('SELECT * FROM asset_events ORDER BY seq')
        .get();
    return Portfolio.restore(
      rows.map(
        (r) => Trade(
          reference: r.read('reference'),
          asset: r.read('asset'),
          day: _instant(r, 'day'),
          kind: TradeKind.values.byName(r.read('kind')),
          units: r.read('units'),
          price: r.read('price'),
          fee: r.read('fee'),
          voided: r.read<int>('voided') == 1,
        ),
      ),
    );
  }

  // Both counters are monotone. Check both so cancellation also invalidates old previews.
  Future<void> _verify(Portfolio seen) async {
    final totals = await customSelect(
      'SELECT COUNT(*) AS n,COALESCE(SUM(voided),0) AS cancelled FROM asset_events',
    ).getSingle();
    if (totals.read<int>('n') != seen.records.length ||
        totals.read<int>('cancelled') != seen.revoked) {
      throw StateError('Portofolio berubah');
    }
  }

  Future<void> saveTrades(Portfolio seen, List<Trade> rows) =>
      transaction(() async {
        await _verify(seen);
        for (final t in rows) {
          await customStatement(
            'INSERT INTO asset_events(reference,asset,day,kind,units,price,fee) VALUES (?,?,?,?,?,?,?)',
            [
              t.reference,
              t.asset,
              t.day.microsecondsSinceEpoch,
              t.kind.name,
              t.units,
              t.price,
              t.fee,
            ],
          );
        }
      });

  Future<void> cancelTrade(Portfolio seen, Trade trade) =>
      transaction(() async {
        await _verify(seen);
        final count = await customUpdate(
          '''UPDATE asset_events SET voided=1
      WHERE reference=? AND voided=0 AND seq=(SELECT MAX(seq) FROM asset_events WHERE asset=? AND voided=0)''',
          variables: [
            Variable.withString(trade.reference),
            Variable.withString(trade.asset),
          ],
        );
        if (count != 1) throw StateError('Periksa transaksi terakhir');
      });
}
