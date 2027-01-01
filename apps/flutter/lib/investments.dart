part of 'book.dart';

const _scale = 1000000;
const portfolioHeader = 'referensi;tanggal;aset;jenis;unit;rupiah;biaya';

enum TradeKind {
  buy('Beli'),
  sell('Jual'),
  price('Harga'),
  income('Hasil');

  const TradeKind(this.label);
  final String label;
  bool get movesUnits => this == buy || this == sell;
}

int parseUnits(String raw) {
  final match = RegExp(r'^(\d{1,9})(?:[.,](\d{1,6}))?$').firstMatch(raw.trim());
  if (match == null) {
    throw const FormatException(
      'Unit maksimal 9 angka dan 6 desimal, tanpa pemisah ribuan.',
    );
  }
  return int.parse(match[1]!) * _scale +
      int.parse((match[2] ?? '').padRight(6, '0'));
}

String showUnits(int n) {
  final decimal = (n % _scale)
      .toString()
      .padLeft(6, '0')
      .replaceFirst(RegExp(r'0+$'), '');
  return '${n ~/ _scale}${decimal.isEmpty ? '' : ',$decimal'}';
}

int _rupiah(String raw) {
  if (!RegExp(r'^\d{1,12}$').hasMatch(raw.trim())) {
    throw const FormatException(
      'Gunakan rupiah utuh tanpa pemisah, maksimal 12 angka.',
    );
  }
  return int.parse(raw.trim());
}

// Exact proportional allocation, rounded half up. A final sale absorbs the remainder.
int _portion(int value, int units, int total) {
  final rounded =
      (BigInt.from(value) * BigInt.from(units) + BigInt.from(total ~/ 2)) ~/
      BigInt.from(total);
  if (rounded > BigInt.from(maxValue)) {
    throw const FormatException('Nilai posisi melebihi batas rupiah.');
  }
  return rounded.toInt();
}

String tradeDay(DateTime day) => day.toIso8601String().substring(0, 10);

class Trade {
  final String reference, asset;
  final DateTime day;
  final TradeKind kind;
  final int units, price, fee;
  final bool voided;

  const Trade({
    required this.reference,
    required this.asset,
    required this.day,
    required this.kind,
    required this.units,
    required this.price,
    required this.fee,
    this.voided = false,
  });

  factory Trade.parse({
    String? reference,
    required String asset,
    required String date,
    required TradeKind kind,
    required String units,
    required String price,
    required String fee,
  }) {
    final day = DateTime.tryParse('${date.trim()}T00:00:00Z');
    if (day == null || tradeDay(day) != date.trim() || day.year < 1) {
      throw const FormatException('Periksa tanggal, gunakan YYYY-MM-DD.');
    }
    return Trade(
      reference: reference?.trim() ?? const Uuid().v4(),
      asset: asset.trim().replaceAll(RegExp(' +'), ' ').toUpperCase(),
      day: day,
      kind: kind,
      units: parseUnits(units),
      price: _rupiah(price),
      fee: _rupiah(fee),
    );
  }

  void check() {
    if (!RegExp(r'^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$').hasMatch(reference)) {
      throw const FormatException('Periksa referensi transaksi.');
    }
    if (!RegExp(r'^[A-Z0-9][A-Z0-9 ./_-]{0,47}$').hasMatch(asset)) {
      throw const FormatException(
        'Isi nama aset hingga 48 karakter, awali huruf atau angka.',
      );
    }
    if (!day.isUtc ||
        day != dayOfMonth(day) ||
        day.year < 1 ||
        day.year > 9999) {
      throw const FormatException('Tanggal tidak valid.');
    }
    if (units < 0 ||
        units >= 1000000000 * _scale ||
        (kind.movesUnits != (units > 0))) {
      throw const FormatException(
        'Beli dan jual perlu unit positif. Harga dan hasil memakai unit 0.',
      );
    }
    if (price < 0 ||
        price > maxValue ||
        fee < 0 ||
        fee > maxValue ||
        (kind == TradeKind.price ? fee != 0 : price == 0) ||
        (kind.movesUnits && gross == 0) ||
        (kind == TradeKind.buy && gross + fee > maxValue) ||
        ((kind == TradeKind.sell || kind == TradeKind.income) && fee > gross)) {
      throw const FormatException('Periksa harga, nilai transaksi dan biaya.');
    }
  }

  int get gross => kind.movesUnits ? _portion(price, units, _scale) : price;
  int get net => switch (kind) {
    TradeKind.buy => -(gross + fee),
    TradeKind.price => 0,
    _ => gross - fee,
  };
  Trade cancel() => Trade(
    reference: reference,
    asset: asset,
    day: day,
    kind: kind,
    units: units,
    price: price,
    fee: fee,
    voided: true,
  );
  String get csv => [
    reference,
    tradeDay(day),
    asset,
    kind.label,
    showUnits(units),
    price,
    fee,
  ].join(';');
}

class Holding {
  final int units, cost, price, realized, income;
  final DateTime? quoted;
  final Trade? last;
  const Holding({
    this.units = 0,
    this.cost = 0,
    this.price = 0,
    this.realized = 0,
    this.income = 0,
    this.quoted,
    this.last,
  });
  int get value => _portion(price, units, _scale);
  int get unrealized => value - cost;
  int get gain => unrealized + realized + income;

  Holding apply(Trade t) {
    if (last != null && t.day.isBefore(last!.day)) {
      throw const FormatException('Tanggal mendahului riwayat terakhir aset.');
    }
    if (t.kind != TradeKind.buy && units == 0) {
      throw const FormatException('Catat pembelian sebelum transaksi ini.');
    }
    if (t.kind == TradeKind.sell && t.units > units) {
      throw const FormatException('Unit yang dijual melebihi kepemilikan.');
    }
    final sold = t.kind == TradeKind.sell ? _portion(cost, t.units, units) : 0;
    final result = Holding(
      units:
          units +
          switch (t.kind) {
            TradeKind.buy => t.units,
            TradeKind.sell => -t.units,
            _ => 0,
          },
      cost: cost - sold + (t.kind == TradeKind.buy ? -t.net : 0),
      price: t.kind == TradeKind.income ? price : t.price,
      quoted: t.kind == TradeKind.income ? quoted : t.day,
      realized: realized + (t.kind == TradeKind.sell ? t.net - sold : 0),
      income: income + (t.kind == TradeKind.income ? t.net : 0),
      last: t,
    );
    if (result.units >= 1000000000 * _scale ||
        result.cost > maxValue ||
        result.income > maxValue ||
        result.realized.abs() > maxValue ||
        result.value > maxValue) {
      throw const FormatException(
        'Nilai atau jumlah unit aset melebihi batas.',
      );
    }
    return result;
  }
}

class Portfolio {
  final List<Trade> records;
  final Map<String, Holding> holdings;
  const Portfolio.empty() : records = const [], holdings = const {};
  Portfolio._(List<Trade> rows, Map<String, Holding> positions)
    : records = List.unmodifiable(rows),
      holdings = Map.unmodifiable(positions);
  factory Portfolio.restore(Iterable<Trade> rows) =>
      const Portfolio.empty()._append(rows, null);

  int get value => holdings.values.fold(0, (n, h) => n + h.value);
  int get cost => holdings.values.fold(0, (n, h) => n + h.cost);
  int get realized => holdings.values.fold(0, (n, h) => n + h.realized);
  int get income => holdings.values.fold(0, (n, h) => n + h.income);
  int get gain => value - cost + realized + income;
  int get revoked => records.where((t) => t.voided).length;
  String get csv => [
    portfolioHeader,
    for (final t in records)
      if (!t.voided) t.csv,
  ].join('\r\n');

  Portfolio append(List<Trade> entries, DateTime today) {
    if (entries.isEmpty || entries.length > 100) {
      throw const FormatException('Masukkan 1–100 baris.');
    }
    return _append(entries, dayOfMonth(today));
  }

  Portfolio _append(Iterable<Trade> entries, DateTime? today) {
    final positions = {...holdings}, rows = [...records];
    final refs = {for (final r in records) r.reference};
    var i = 0;
    for (final t in entries) {
      i++;
      try {
        t.check();
        if (!refs.add(t.reference)) {
          throw const FormatException('Referensi sudah digunakan.');
        }
        if (today != null && (t.voided || t.day.isAfter(today))) {
          throw const FormatException('Periksa tanggal atau status.');
        }
        if (!t.voided) {
          positions[t.asset] = (positions[t.asset] ?? const Holding()).apply(t);
        }
        rows.add(t);
      } on FormatException catch (e) {
        throw FormatException('Baris $i · ${e.message}');
      }
    }
    final next = Portfolio._(rows, positions);
    if ([
      next.cost,
      next.value,
      next.income,
      next.realized.abs(),
    ].any((n) => n > maxValue)) {
      throw const FormatException('Nilai portofolio melebihi batas.');
    }
    return next;
  }

  Portfolio cancel(Trade original) {
    if (holdings[original.asset]?.last != original) {
      throw StateError('Periksa transaksi aktif terakhir.');
    }
    return Portfolio.restore([
      for (final row in records) row == original ? row.cancel() : row,
    ]);
  }
}

List<Trade> parseTrades(String input) {
  final lines = input.trim().split(RegExp(r'\r?\n'));
  if (lines.first.trim().toLowerCase() == portfolioHeader) lines.removeAt(0);
  if (lines.isEmpty || lines.length > 100) {
    throw const FormatException('Tempel 1–100 baris.');
  }
  final entries = <Trade>[];
  for (final (i, line) in lines.indexed) {
    final parts = line.split(';');
    if (parts.length != 7) {
      throw FormatException('Baris ${i + 1} · Harus ada tujuh kolom.');
    }
    final kind = TradeKind.values
        .where((v) => v.label.toLowerCase() == parts[3].trim().toLowerCase())
        .firstOrNull;
    if (kind == null) {
      throw FormatException('Baris ${i + 1} · Jenis tidak dikenal.');
    }
    try {
      entries.add(
        Trade.parse(
          reference: parts[0],
          date: parts[1],
          asset: parts[2],
          kind: kind,
          units: parts[4],
          price: parts[5],
          fee: parts[6],
        ),
      );
    } on FormatException catch (e) {
      throw FormatException('Baris ${i + 1} · ${e.message}');
    }
  }
  return entries;
}
