import 'reviewed.dart';
import 'server_book.dart';

String wealthRange(DateTime now) =>
    '/stats/net-worth-history?from=${dayOf(DateTime.utc(now.year, now.month - 5))}&to=${dayOf(now)}&granularity=monthly';

/// Read on demand. Never combine these figures with the device ledger.
class ServerOverview {
  final List<Json> cash, planned, bills, points;
  final bool degraded;
  ServerOverview._(
    this.cash,
    this.planned,
    this.bills,
    this.points,
    this.degraded,
  );

  int get cashTotal => cash.fold(0, (n, a) => n + rupiah(a['currentBalance']));

  static Future<ServerOverview> load(ServerBook book) async {
    final api = book.session;
    final scope = api.owner.scope;
    final data = await Future.wait([
      book.journal(planned: true),
      api.request('/subscriptions?isActive=true&sortBy=dueDate'),
      api.request(wealthRange(book.now)),
    ]);
    if (api.owner.scope != scope) throw const Refusal(403);
    final own = book.accounts.map((e) => e['id']).toSet();
    final cash = book.accounts
        .where(
          (a) =>
              a['accountCategory'] == 'cash' && a['excludeFromStats'] != true,
        )
        .toList();
    final plans = rowsOf(data.first)
        .where(
          (r) =>
              r['isPlanned'] == true &&
              r['userId'] == api.owner.actor &&
              own.contains(r['accountId']) &&
              r['currencyCode'] == 'IDR' &&
              r['transferNature'] == 'not_transfer',
        )
        .take(5)
        .toList();
    final bills =
        rowsOf(data[1])
            .where(
              (b) =>
                  b['userId'] == api.owner.actor &&
                  b['isActive'] == true &&
                  b['transactionType'] == 'expense' &&
                  (b['accountId'] == null || own.contains(b['accountId'])) &&
                  b['currentPeriod']?['dueDate'] != null &&
                  (b['expectedAmount'] == null ||
                      b['expectedCurrencyCode'] == 'IDR'),
            )
            .toList()
          ..sort(
            (a, b) => (a['currentPeriod']['dueDate'] as String).compareTo(
              b['currentPeriod']['dueDate'],
            ),
          );
    final wealth = data.last as Json;
    final points = rowsOf(wealth['points']).toList()
      ..sort((a, b) => (a['date'] as String).compareTo(b['date']));
    for (final point in points) {
      // The API already signs liabilities, including positive overpayments.
      if (rupiah(point['assetsTotal']) + rupiah(point['liabilitiesTotal']) !=
          rupiah(point['netWorth'])) {
        throw const Refusal(502);
      }
    }
    for (final b in bills) {
      if (b['expectedAmount'] != null) rupiah(b['expectedAmount']);
    }
    for (final item in plans) {
      rupiah(item['amount']);
      DateTime.parse(item['time']);
    }
    return ServerOverview._(
      cash,
      plans,
      bills.take(5).toList(),
      points,
      wealth['degraded'] != null && wealth['degraded'] != false,
    );
  }
}
