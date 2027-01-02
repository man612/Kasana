import '../book.dart' show rp;
import 'reviewed.dart';
import 'server_book.dart';

class WealthRange {
  final DateTime from, to;
  const WealthRange._(this.from, this.to);

  factory WealthRange.recent(DateTime today) => WealthRange._(
    DateTime.utc(today.year, today.month - 5),
    DateTime.utc(today.year, today.month, today.day),
  );

  factory WealthRange.parse(String start, String end, DateTime today) {
    final from = _date(start), to = _date(end);
    if (from == null ||
        to == null ||
        to.isBefore(from) ||
        dayOf(to).compareTo(dayOf(today)) > 0) {
      throw const FormatException('Periksa tanggal awal dan akhir.');
    }
    if ((to.year - from.year) * 12 + to.month - from.month >= 24) {
      throw const FormatException(
        'Laporan bulanan mencakup maksimal 24 bulan.',
      );
    }
    return WealthRange._(from, to);
  }

  String get query => 'from=${dayOf(from)}&to=${dayOf(to)}&granularity=monthly';

  DateTime checkedDate(Object? value) {
    final date = _date(value);
    if (date == null || date.isBefore(from) || date.isAfter(to)) {
      throw const Refusal(502);
    }
    return date;
  }
}

DateTime? _date(Object? value) {
  if (value is! String || !RegExp(r'^\d{4}-\d{2}-\d{2}$').hasMatch(value)) {
    return null;
  }
  final date = DateTime.tryParse('${value}T00:00:00Z');
  return date != null && date.year > 0 && dayOf(date) == value ? date : null;
}

// The report wire format has two decimal places. Check accounting identities
// in integer cents. Beyond 2^46 a wire double can skip decimal cent values.
int reportCents(Object? value) {
  if (value is! num || !value.isFinite || value.abs() >= 70_368_744_177_664) {
    throw const Refusal(502);
  }
  final cents = (value * 100).round();
  if (cents / 100 != value) throw const Refusal(502);
  return cents;
}

String reportRupiah(int cents) {
  final magnitude = cents.abs();
  final remainder = magnitude % 100;
  return '${cents < 0 ? '−' : ''}${rp(magnitude ~/ 100)}'
      '${remainder == 0 ? '' : ',${remainder.toString().padLeft(2, '0')}'}';
}

typedef WealthWarning = ({bool missingPrices, bool fallbackRates});
WealthWarning _warning(Object? value) {
  if (value == null || value == false) {
    return (missingPrices: false, fallbackRates: false);
  }
  if (value is! Json) throw const Refusal(502);
  return (
    missingPrices: _list(value['unpricedSecurities'] ?? []).isNotEmpty,
    fallbackRates: _list(value['fxFallbackCurrencies'] ?? []).isNotEmpty,
  );
}

List<Object?> _list(Object? data) =>
    data is List ? data : throw const Refusal(502);
Json _object(Object? data) => data is Json ? data : throw const Refusal(502);

Future<Json> _load(ServerBook book, String path, WealthRange range) async {
  final api = book.session;
  if (api.owner.scope != book.scope) throw const Refusal(403);
  final response = await api.exchange('$path?${range.query}');
  if (api.owner.scope != book.scope) throw const Refusal(403);
  return response;
}

typedef WealthPoint = ({DateTime date, int assets, int liabilities, int net});
typedef WealthMovement = ({
  DateTime from,
  DateTime to,
  int income,
  int expenses,
  int savings,
  int growth,
  int prices,
  int dividends,
  int fees,
  Map<String, int> portfolios,
});

class WealthHistory {
  final List<WealthPoint> points;
  final WealthWarning warning;
  const WealthHistory._(this.points, this.warning);

  static Future<WealthHistory> load(ServerBook book, WealthRange range) async {
    final response = await _load(book, '/stats/net-worth-history', range);
    final points = <WealthPoint>[];
    for (final item in _list(response['points'])) {
      final row = _object(item);
      final date = range.checkedDate(row['date']);
      final assets = reportCents(row['assetsTotal']);
      final debt = reportCents(row['liabilitiesTotal']);
      final net = reportCents(row['netWorth']);
      if (assets + debt != net ||
          (points.isNotEmpty && !date.isAfter(points.last.date))) {
        throw const Refusal(502);
      }
      points.add((date: date, assets: assets, liabilities: debt, net: net));
    }
    return WealthHistory._(points, _warning(response['degraded']));
  }
}

class WealthDrivers {
  final List<WealthMovement> periods;
  final Map<String, String> names;
  final WealthWarning warning;
  const WealthDrivers._(this.periods, this.names, this.warning);

  static Future<WealthDrivers> load(ServerBook book, WealthRange range) async {
    final response = await _load(book, '/stats/net-worth-drivers', range);
    final names = <String, String>{};
    for (final item in _list(response['portfolios'])) {
      final row = _object(item);
      final id = row['portfolioId'], name = row['name'];
      if (id is! String ||
          id.isEmpty ||
          name is! String ||
          names.containsKey(id)) {
        throw const Refusal(502);
      }
      names[id] = name;
    }
    final movements = <WealthMovement>[];
    for (final item in _list(response['buckets'])) {
      final row = _object(item);
      final start = range.checkedDate(row['periodStart']);
      final end = range.checkedDate(row['periodEnd']);
      if (end.isBefore(start) ||
          (movements.isNotEmpty && !start.isAfter(movements.last.to))) {
        throw const Refusal(502);
      }
      final savings = _object(row['savings']);
      final returns = _object(row['investments']);
      final income = reportCents(savings['income']);
      final expenses = reportCents(savings['expenses']);
      final net = reportCents(savings['net']);
      final growth = reportCents(returns['growth']);
      final prices = reportCents(returns['priceEffect']);
      final dividends = reportCents(returns['dividends']);
      final fees = reportCents(returns['feesAndTaxes']);
      final portfolios = <String, int>{};
      for (final item in _list(returns['byPortfolio'])) {
        final slice = _object(item);
        final id = slice['portfolioId'];
        if (id is! String ||
            !names.containsKey(id) ||
            portfolios.containsKey(id)) {
          throw const Refusal(502);
        }
        portfolios[id] = reportCents(slice['growth']);
      }
      if (income - expenses != net ||
          prices + dividends - fees != growth ||
          portfolios.values.fold(0, (n, value) => n + value) != growth) {
        throw const Refusal(502);
      }
      movements.add((
        from: start,
        to: end,
        income: income,
        expenses: expenses,
        savings: net,
        growth: growth,
        prices: prices,
        dividends: dividends,
        fees: fees,
        portfolios: portfolios,
      ));
    }
    return WealthDrivers._(movements, names, _warning(response['degraded']));
  }
}
