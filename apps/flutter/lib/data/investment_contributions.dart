import '../book.dart' show zones;
import 'reviewed.dart';
import 'server_book.dart';
import 'wealth.dart' show WealthRange, reportCents;

typedef ContributionPeriod = ({
  DateTime from,
  DateTime to,
  int total,
  int savings,
  List<({String name, int cents})> portfolios,
});

Future<List<ContributionPeriod>> loadContributions(
  ServerBook book,
  WealthRange range,
) async {
  final api = book.session;
  if (api.owner.scope != book.scope) throw const Refusal(403);
  final result = await api.exchange(
    '/stats/investment-contributions?${range.query}',
    timezone: zones[book.zone],
  );
  if (api.owner.scope != book.scope) throw const Refusal(403);
  final names = <String, String>{};
  if (result['portfolios'] is! List || result['buckets'] is! List) {
    throw const Refusal(502);
  }
  for (final row in rowsOf(result['portfolios'])) {
    final id = row['portfolioId'], name = row['name'];
    if (id is! String || name is! String || names.containsKey(id)) {
      throw const Refusal(502);
    }
    names[id] = name;
  }
  var next = range.from;
  const day = Duration(days: 1);
  final periods = <ContributionPeriod>[];
  for (final row in rowsOf(result['buckets'])) {
    final from = range.checkedDate(row['periodStart']);
    final to = range.checkedDate(row['periodEnd']);
    final monthEnd = DateTime.utc(next.year, next.month + 1, 0);
    if (from != next ||
        to != (monthEnd.isBefore(range.to) ? monthEnd : range.to) ||
        row['byPortfolio'] is! List) {
      throw const Refusal(502);
    }
    final seen = <String>{};
    final items = <({String name, int cents})>[];
    for (final slice in rowsOf(row['byPortfolio'])) {
      final id = slice['portfolioId'];
      if (id is! String || !names.containsKey(id) || !seen.add(id)) {
        throw const Refusal(502);
      }
      items.add((name: names[id]!, cents: reportCents(slice['amount'])));
    }
    final total = reportCents(row['total']);
    if (total != items.fold(0, (sum, item) => sum + item.cents)) {
      throw const Refusal(502);
    }
    periods.add((
      from: from,
      to: to,
      total: total,
      savings: reportCents(row['savingsNet']),
      portfolios: items,
    ));
    next = to.add(day);
  }
  if (next != range.to.add(day)) throw const Refusal(502);
  return periods;
}
