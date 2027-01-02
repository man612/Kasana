import 'package:uuid/uuid.dart';

import '../book.dart' show maxValue, parseCalendarDate;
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

class VentureDealView {
  final String name, platform, principal, value, cost, distributions, result;
  final String id, status;
  final String? revision;
  final DateTime date;
  final bool valued;
  final List<
    ({
      DateTime date,
      String kind,
      String mode,
      String? gross,
      String? net,
      String? value,
      String? notes,
    })
  >
  events;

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
    final key = const Uuid().v4();
    return {
      'key': key,
      'transfer': false,
      'subjectName': name,
      'body': {
        'command': key,
        'operation': initial ? 'ventureInitial' : 'ventureValuation',
        'accounts': [],
        'rows': [],
        'payload': {
          'deal': id,
          'version': revision,
          if (!initial) ...{'date': dayOf(when!), 'amount': amount},
        },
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
            if (time == null ||
                event['dealId'] != id ||
                event['userId'] != api.owner.actor ||
                event['currencyCode'] != 'IDR') {
              throw const Refusal(502);
            }
            return (
              date: time,
              kind: event['type'] as String,
              mode: event['cashFlowMode'] as String,
              gross: optional(event['grossAmount']),
              net: optional(event['lpNetAmount']),
              value: optional(event['navAfter']),
              notes: event['notes'] as String?,
            );
          }(),
      ],
    );
  }
}
