import 'package:uuid/uuid.dart';

import '../book.dart' show localTime, maxValue, parseCalendarDate, zones;
import 'reviewed.dart';
import 'server_book.dart';

// Venture values are decimal strings with up to ten fractional digits.
// Group the digits directly so a past valuation never goes through a double.
String ventureRupiah(Object? value) {
  final match = RegExp(r'^(-?)(\d{1,20})(?:\.(\d{1,10}))?$')
      .firstMatch('$value');
  if (match == null) throw const Refusal(502);
  final integer = match[2]!.replaceAllMapped(
    RegExp(r'(\d)(?=(\d{3})+(?!\d))'),
    (m) => '${m[1]}.',
  );
  final fraction = (match[3] ?? '').replaceFirst(RegExp(r'0+$'), '');
  return '${match[1]!.isEmpty ? '' : '−'}Rp$integer${fraction.isEmpty ? '' : ',$fraction'}';
}

const ventureCashKinds = {
  'distribution': 'Distribusi',
  'fee_payment': 'Biaya investasi',
  'capital_call': 'Tambahan modal',
  'capital_refund': 'Pengembalian modal',
  'exit': 'Divestasi',
};

String ventureKind(String kind) =>
    ventureCashKinds[kind] ??
    switch (kind) {
      'initial_investment' => 'Investasi awal',
      'nav_update' => 'Pembaruan valuasi',
      'writedown' => 'Penurunan nilai',
      _ => 'Peristiwa lain',
    };

bool ventureInflow(String kind) =>
    const {'distribution', 'capital_refund', 'exit'}.contains(kind);

typedef VentureEvent = ({
  String id,
  DateTime date,
  String kind,
  String mode,
  String? gross,
  String? net,
  int? wholeNet,
  String? value,
  String? notes,
  List<String> transactions,
});

class VentureDealView {
  final String name, platform, principal, value, cost, distributions, result;
  final String id, status;
  final String? revision;
  final DateTime date;
  final bool valued;
  final List<VentureEvent> events;

  const VentureDealView._({
    required this.id,
    required this.status,
    required this.revision,
    required this.name,
    required this.platform,
    required this.date,
    required this.principal,
    required this.value,
    required this.cost,
    required this.distributions,
    required this.result,
    required this.valued,
    required this.events,
  });

  bool get editable =>
      revision != null &&
      const {'outstanding', 'partial_exit'}.contains(status);

  Json command({int? amount, DateTime? when}) {
    final initial = amount == null;
    if (!editable ||
        (initial && (events.isNotEmpty || cost == 'Rp0')) ||
        (!initial &&
            (when == null ||
                amount < 0 ||
                amount > maxValue ||
                events.isEmpty ||
                when.isBefore(events.last.date)))) {
      throw const Refusal(409);
    }
    return _draft(initial ? 'ventureInitial' : 'ventureValuation', {
      if (!initial) ...{'date': dayOf(when!), 'amount': amount},
    });
  }

  static bool candidate(
    ServerBook book,
    Json row,
    String kind,
    DateTime date,
    int amount,
  ) {
    final time = DateTime.tryParse(row['time'] ?? '')?.toUtc();
    return book.usable.any((a) => a['id'] == row['accountId']) &&
        row['userId'] == book.session.owner.actor &&
        row['currencyCode'] == 'IDR' &&
        row['transactionType'] ==
            (ventureInflow(kind) ? 'income' : 'expense') &&
        row['amount'] == amount &&
        row['transferNature'] == 'not_transfer' &&
        row['transferId'] == null &&
        row['reviewVersion'] is String &&
        row['isPlanned'] == false &&
        row['isPending'] != true &&
        row['isBalanceAdjustment'] != true &&
        row['refundLinked'] != true &&
        row['installmentPart'] != true &&
        row['paymentParentId'] == null &&
        rowsOf(row['paymentParts'] ?? []).isEmpty &&
        rowsOf(row['splits'] ?? []).isEmpty &&
        time != null &&
        dayOf(localTime(time, book.zone)) == dayOf(date);
  }

  static Future<Json> journalRow(ServerBook book, String id) async {
    final query = Uri(queryParameters: {'ids': id}).query;
    final rows = rowsOf(
      await book.session.request('/transactions/by-ids?$query'),
    );
    if (book.session.owner.scope != book.scope ||
        rows.length != 1 ||
        rows.single['id'] != id ||
        rows.single['userId'] != book.session.owner.actor) {
      throw const Refusal(409);
    }
    return rows.single;
  }

  Json cash(
    ServerBook book, {
    required String kind,
    required DateTime date,
    required int gross,
    required int net,
    int? value,
    Json? row,
  }) {
    if (!editable ||
        events.isEmpty ||
        date.isBefore(events.last.date) ||
        !ventureCashKinds.containsKey(kind) ||
        net <= 0 ||
        net > gross ||
        gross > maxValue ||
        (row != null && !candidate(book, row, kind, date, net))) {
      throw const Refusal(409);
    }
    return _draft(
      'ventureCash',
      {
        'kind': kind,
        'date': dayOf(date),
        'gross': gross,
        'net': net,
        'value': ?value,
        if (row != null) 'source': _source(book, row),
      },
      book: book,
      row: row,
    );
  }

  Json reconcile(
    ServerBook book,
    VentureEvent event,
    Json row, {
    bool unlink = false,
  }) {
    final valid = unlink
        ? event.mode == 'linked' &&
              event.transactions.length == 1 &&
              event.transactions.single == row['id'] &&
              row['transferNature'] == 'transfer_to_venture' &&
              row['userId'] == book.session.owner.actor &&
              row['reviewVersion'] is String &&
              book.usable.any((a) => a['id'] == row['accountId'])
        : event.mode == 'out_of_wallet' &&
              event.transactions.isEmpty &&
              event.wholeNet != null &&
              candidate(book, row, event.kind, event.date, event.wholeNet!);
    if (revision == null || !events.contains(event) || !valid) {
      throw const Refusal(409);
    }
    return _draft(
      unlink ? 'ventureUnlink' : 'ventureLink',
      {'event': event.id, ..._source(book, row)},
      book: book,
      row: row,
    );
  }

  Json _source(ServerBook book, Json row) => {
    'sourceName': book.account(row['accountId'])['name'],
    'zone': zones[book.zone],
  };

  Json _draft(String operation, Json payload, {ServerBook? book, Json? row}) {
    final key = const Uuid().v4();
    return {
      'key': key,
      'transfer': false,
      'subjectName': name,
      'body': {
        'command': key,
        'operation': operation,
        'accounts': [
          if (row != null)
            {
              'id': row['accountId'],
              'balance': rupiah(
                book!.account(row['accountId'])['currentBalance'],
              ),
            },
        ],
        'rows': [
          if (row != null) {'id': row['id'], 'version': row['reviewVersion']},
        ],
        'payload': {'deal': id, 'version': revision, ...payload},
      },
    };
  }

  static Future<VentureDealView> load(ServerBook book, String id) async {
    final api = book.session;
    if (api.owner.scope != book.scope) throw const Refusal(403);
    final deal = await api.exchange(
      '/venture/deals/$id?includeEvents=true&includeMetrics=true',
    );
    if (api.owner.scope != book.scope ||
        deal['id'] != id ||
        deal['userId'] != api.owner.actor ||
        deal['currencyCode'] != 'IDR') {
      throw const Refusal(403);
    }
    final date = parseCalendarDate(deal['investmentDate']);
    if (date == null || deal['metrics'] is! Json || deal['events'] is! List) {
      throw const Refusal(502);
    }
    final events = rowsOf(deal['events']);
    final metrics = deal['metrics'] as Json;
    String? optional(Object? value) =>
        value == null ? null : ventureRupiah(value);
    return VentureDealView._(
      id: id,
      status: deal['status'] as String? ?? '',
      revision: deal['reviewVersion'] as String?,
      name: deal['name'],
      platform: deal['platform']?['name'] ?? '—',
      date: date,
      principal: ventureRupiah(deal['principal']),
      value: ventureRupiah(metrics['currentValue']),
      cost: ventureRupiah(metrics['costBasis']),
      distributions: ventureRupiah(metrics['totalDistributions']),
      result: ventureRupiah(metrics['pnlAbsolute']),
      valued:
          events.any(
            (e) =>
                e['navAfter'] != null &&
                const {
                  'nav_update',
                  'writedown',
                  'exit',
                  'distribution',
                }.contains(e['type']),
          ) ||
          const {'fully_exited', 'written_off'}.contains(deal['status']),
      events: [
        for (final event in events)
          () {
            final time = parseCalendarDate(event['eventDate']);
            final net = optional(event['lpNetAmount']);
            final wholeNet = net == null || net.contains(',')
                ? null
                : int.tryParse(net.replaceAll(RegExp(r'Rp|\.'), ''));
            if (time == null ||
                event['dealId'] != id ||
                event['userId'] != api.owner.actor ||
                event['currencyCode'] != 'IDR') {
              throw const Refusal(502);
            }
            return (
              id: event['id'] as String,
              date: time,
              kind: event['type'] as String,
              mode: event['cashFlowMode'] as String,
              gross: optional(event['grossAmount']),
              net: net,
              wholeNet: wholeNet != null && wholeNet > 0 && wholeNet <= maxValue
                  ? wholeNet
                  : null,
              value: optional(event['navAfter']),
              notes: event['notes'] as String?,
              transactions: [
                for (final link in rowsOf(event['links'] ?? []))
                  if (link['ventureEventId'] == event['id'] &&
                      link['currencyCode'] == 'IDR')
                    link['transactionId'] as String,
              ],
            );
          }(),
      ],
    );
  }
}
