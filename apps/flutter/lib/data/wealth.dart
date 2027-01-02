import '../book.dart' show parseCalendarDate, rp, zones;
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
    final from = parseCalendarDate(start), to = parseCalendarDate(end);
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
    final date = parseCalendarDate(value);
    if (date == null || date.isBefore(from) || date.isAfter(to)) {
      throw const Refusal(502);
    }
    return date;
  }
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

Future<Json> _load(
  ServerBook book,
  String path,
  WealthRange range, {
  String? timezone,
}) async {
  final api = book.session;
  if (api.owner.scope != book.scope) throw const Refusal(403);
  final response = await api.exchange(
    '$path?${range.query}',
    timezone: timezone,
  );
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

typedef WealthReconciledPeriod = ({
  DateTime from,
  DateTime to,
  int opening,
  int closing,
  int income,
  int expenses,
  int cash,
  int portfolio,
  int privateValue,
  int privateCash,
  int vehicles,
  int liabilities,
  int difference,
});

class WealthReconciliation {
  final List<WealthReconciledPeriod> periods;
  final WealthWarning warning;
  const WealthReconciliation._(this.periods, this.warning);

  static Future<WealthReconciliation> load(
    ServerBook book,
    WealthRange range,
  ) async {
    final api = book.session;
    if (api.owner.scope != book.scope) throw const Refusal(403);
    final data = await api.exchange(
      '/stats/net-worth-reconciliation?from=${dayOf(range.from)}&to=${dayOf(range.to)}',
    );
    if (api.owner.scope != book.scope) throw const Refusal(403);
    if (data['zone'] != zones[book.zone]) throw const Refusal(409);
    final points = _list(data['points']);
    final flows = _list(data['cash']);
    final portfolio = _list(data['portfolio']);
    if (points.length != flows.length ||
        points.length != portfolio.length ||
        points.isEmpty) {
      throw const Refusal(502);
    }
    final venture = <String, int>{};
    for (final item in _list(data['venture'])) {
      final row = _object(item);
      final month = row['month'];
      if (month is! String) throw const Refusal(502);
      final date = parseCalendarDate('$month-01');
      if (date == null ||
          date.isBefore(DateTime.utc(range.from.year, range.from.month)) ||
          date.isAfter(range.to) ||
          venture.containsKey(month)) {
        throw const Refusal(502);
      }
      venture[month] = reportCents(row['cash']);
    }
    const day = Duration(days: 1);
    var next = range.from;
    var opening = _anchor(data['opening'], next.subtract(day));
    final periods = <WealthReconciledPeriod>[];
    for (final (i, item) in points.indexed) {
      final flow = _object(flows[i]);
      final driver = _object(portfolio[i]);
      final to = range.checkedDate(flow['periodEnd']);
      final monthEnd = DateTime.utc(next.year, next.month + 1, 0);
      final expectedEnd = monthEnd.isBefore(range.to) ? monthEnd : range.to;
      if (flow['periodStart'] != dayOf(next) ||
          to != expectedEnd ||
          driver['periodEnd'] != dayOf(to)) {
        throw const Refusal(502);
      }
      final close = _anchor(item, to);
      final income = reportCents(flow['income']);
      final expenses = reportCents(flow['expenses']);
      final cash = reportCents(flow['netFlow']);
      if (income - expenses != cash) throw const Refusal(502);
      final result = reportCents(driver['growth']);
      final privateValue = close.ventures - opening.ventures;
      final privateCash = venture[dayOf(to).substring(0, 7)] ?? 0;
      final vehicles = close.vehicles - opening.vehicles;
      final liabilities = close.liabilities - opening.liabilities;
      periods.add((
        from: next,
        to: to,
        opening: opening.net,
        closing: close.net,
        income: income,
        expenses: expenses,
        cash: cash,
        portfolio: result,
        privateValue: privateValue,
        privateCash: privateCash,
        vehicles: vehicles,
        liabilities: liabilities,
        difference:
            close.net -
            opening.net -
            cash -
            result -
            privateValue -
            privateCash -
            vehicles -
            liabilities,
      ));
      opening = close;
      next = to.add(day);
    }
    if (next != range.to.add(day)) throw const Refusal(502);
    final warnings = _list(data['warnings']).map(_warning).toList();
    return WealthReconciliation._(periods, (
      missingPrices: warnings.any((warning) => warning.missingPrices),
      fallbackRates: warnings.any((warning) => warning.fallbackRates),
    ));
  }

  static ({int net, int liabilities, int ventures, int vehicles}) _anchor(
    Object? value,
    DateTime date,
  ) {
    final row = _object(value);
    final assets = _object(row['assets']);
    final assetsTotal = reportCents(row['assetsTotal']);
    final liabilities = reportCents(row['liabilitiesTotal']);
    final net = reportCents(row['netWorth']);
    if (row['date'] != dayOf(date) ||
        assetsTotal + liabilities != net ||
        assets.values.map(reportCents).fold(0, (a, b) => a + b) !=
            assetsTotal) {
      throw const Refusal(502);
    }
    return (
      net: net,
      liabilities: liabilities,
      ventures: reportCents(assets['ventures']),
      vehicles: reportCents(assets['vehicles']),
    );
  }
}

class WealthDrivers {
  final List<WealthMovement> periods;
  final Map<String, String> names;
  final WealthWarning warning;
  const WealthDrivers._(this.periods, this.names, this.warning);

  static Future<WealthDrivers> load(ServerBook book, WealthRange range) async {
    final response = await _load(
      book,
      '/stats/net-worth-drivers',
      range,
      timezone: zones[book.zone],
    );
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
