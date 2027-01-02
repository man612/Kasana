import 'server_book.dart' show dayOf;
import 'wealth.dart';

String wealthReconciliationCsv(WealthReconciliation data, String zone) => [
  'Tanggal awal;Tanggal akhir;Zona;Kekayaan awal (Rp);Kekayaan akhir (Rp);Perubahan (Rp);'
      'Pemasukan (Rp);Pengeluaran (Rp);Arus kas bersih (Rp);Hasil portofolio (Rp);Perubahan nilai privat (Rp);'
      'Mutasi privat tertaut (Rp);Perubahan nilai kendaraan (Rp);Perubahan kewajiban (Rp);'
      'Sisa perubahan (Rp);Harga perkiraan;Kurs perkiraan',
  for (final row in data.periods.reversed)
    [
      dayOf(row.from),
      dayOf(row.to),
      zone,
      _money(row.opening),
      _money(row.closing),
      _money(row.closing - row.opening),
      _money(row.income),
      _money(row.expenses),
      _money(row.cash),
      _money(row.portfolio),
      _money(row.privateValue),
      _money(row.privateCash),
      _money(row.vehicles),
      _money(row.liabilities),
      _money(row.difference),
      data.warning.missingPrices ? 'Ya' : 'Tidak',
      data.warning.fallbackRates ? 'Ya' : 'Tidak',
    ].join(';'),
].join('\n');

String _money(int cents) {
  final n = cents.abs();
  return '${cents < 0 ? '-' : ''}${n ~/ 100}.${(n % 100).toString().padLeft(2, '0')}';
}
