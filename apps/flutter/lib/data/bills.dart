import 'dart:convert';

import 'package:uuid/uuid.dart';

import '../book.dart' show zones;
import 'reviewed.dart';
import 'server_book.dart';
import 'session.dart';

const billFrequencies = {
  'monthly': 'Bulanan',
  'weekly': 'Mingguan',
  'biweekly': 'Setiap 2 minggu',
  'quarterly': 'Setiap 3 bulan',
  'semi_annual': 'Setiap 6 bulan',
  'annual': 'Tahunan',
};
const billOccurrenceLimit = 2147483647;

extension ScheduleBook on ServerBook {
  Json createBill({
    required String source,
    required String name,
    required int amount,
    required String frequency,
    required String due,
    int? maxOccurrences,
  }) {
    if (name.trim().isEmpty ||
        name.trim().length > 200 ||
        amount < 1 ||
        amount > 999999999999 ||
        (maxOccurrences != null &&
            (maxOccurrences < 1 || maxOccurrences > billOccurrenceLimit)) ||
        !billFrequencies.containsKey(frequency)) {
      throw const Refusal(422);
    }
    return draft(
      'createBill',
      source,
      payload: {
        'name': name.trim(),
        'amount': amount,
        'frequency': frequency,
        'due': _date(due),
        'maxOccurrences': ?maxOccurrences,
      },
    );
  }

  bool canResumeBill(Json row) => row['isActive'] == false && _manualBill(row);

  bool _scheduledType(Json row) => switch (row['type']) {
    'subscription' => true,
    'installment' => row['maxOccurrences'] is int && row['maxOccurrences'] > 0,
    _ => false,
  };

  bool _manualBill(Json row) =>
      row['completedAt'] == null &&
      row['currentPeriod'] != null &&
      _manualTerms(row);

  bool _manualTerms(Json row) =>
      row['userId'] == session.owner.actor &&
      _scheduledType(row) &&
      row['autoRecord'] == false &&
      row['notifyEmail'] == false &&
      row['transactionType'] == 'expense' &&
      row['expectedCurrencyCode'] == 'IDR' &&
      row['endDate'] == null &&
      (row['matchingRules']?['rules'] as List?)?.isNotEmpty != true &&
      row['expectedAmount'] is num &&
      row['expectedAmount'] > 0 &&
      row['expectedAmount'] <= 999999999999 &&
      row['expectedAmount'] % 1 == 0 &&
      usable.any((a) => a['id'] == row['accountId']);

  bool canCorrectBill(Json row) =>
      row['isActive'] == true &&
      (row['type'] == 'installment' || row['maxOccurrences'] == null) &&
      const {'upcoming', 'overdue'}.contains(row['currentPeriod']?['status']) &&
      row['currentPeriod']?['updatedAt'] is String &&
      _manualBill(row);

  bool canReopenBill(Json row) =>
      canCorrectBill(row) ||
      (row['type'] == 'installment' &&
          row['isActive'] == false &&
          row['completedAt'] is String &&
          row['currentPeriod'] == null &&
          _manualTerms(row));

  Json? reopenablePeriod(Json bill, List<Json> history) {
    if (history.isEmpty || !canReopenBill(bill)) return null;
    final current = bill['currentPeriod'];
    if (current != null &&
        (history.length < 2 ||
            history.first['id'] != current['id'] ||
            history.first['updatedAt'] != current['updatedAt'] ||
            history.first['notes'] != null)) {
      return null;
    }
    final settled = history[current == null ? 0 : 1];
    return const {'skipped', 'paid'}.contains(settled['status']) &&
            settled['transactionInTrash'] == false
        ? settled
        : null;
  }

  bool _expense(Json bill, Json tx) =>
      tx['userId'] == session.owner.actor &&
      tx['accountId'] == bill['accountId'] &&
      tx['transactionType'] == 'expense' &&
      tx['currencyCode'] == 'IDR' &&
      tx['transferNature'] == 'not_transfer' &&
      tx['isPlanned'] == false &&
      tx['isPending'] != true &&
      tx['deletedAt'] == null &&
      tx['reviewVersion'] is String &&
      tx['refundLinked'] != true &&
      tx['installmentPart'] != true &&
      tx['isBalanceAdjustment'] != true &&
      tx['paymentParentId'] == null &&
      (tx['paymentParts'] as List?)?.isNotEmpty != true &&
      (tx['splits'] as List?)?.isNotEmpty != true &&
      rupiah(tx['amount']) > 0;

  Future<({List<Json> rows, bool more})> candidates(
    Json bill,
    int offset,
  ) async {
    if (!canCorrectBill(bill)) throw const Refusal(409);
    final scope = session.owner.scope;
    final matches = await journal(
      bank: bill['accountId'],
      search: '${rupiah(bill['expectedAmount'])}',
      offset: offset,
      billCandidateFor: _id(bill['id']),
    );
    if (scope != session.owner.scope) throw const Refusal(403);
    return (
      rows: matches
          .where(
            (tx) =>
                tx['availableForPeriod'] == true &&
                _expense(bill, tx) &&
                tx['amount'] == bill['expectedAmount'],
          )
          .toList(),
      more: matches.length == pageSize,
    );
  }

  Future<Json?> attachedExpense(Json bill, Json period) async {
    final key = period['transactionId'];
    if (key == null) return null;
    if (!canReopenBill(bill) ||
        period['subscriptionId'] != bill['id'] ||
        period['transactionInTrash'] != false) {
      throw const Refusal(409);
    }
    final scope = session.owner.scope;
    final rows = rowsOf(
      await session.request('/transactions/by-ids?ids=${_id(key)}'),
    );
    if (scope != session.owner.scope ||
        rows.length != 1 ||
        rows.single['id'] != key ||
        !_expense(bill, rows.single)) {
      throw const Refusal(409);
    }
    return rows.single;
  }

  // The presence of a settled period distinguishes reopening from linking.
  Json correctPeriod(Json bill, {Json? expense, Json? settled}) {
    final link = settled == null;
    if (link ? !canCorrectBill(bill) : !canReopenBill(bill)) {
      throw const Refusal(409);
    }
    final current = bill['currentPeriod'] as Json?;
    final target = settled ?? current!;
    if ((expense != null && !_expense(bill, expense)) ||
        (link
            ? (expense == null ||
                  expense['availableForPeriod'] != true ||
                  expense['amount'] != bill['expectedAmount'])
            : (settled['subscriptionId'] != bill['id'] ||
                  settled['transactionId'] != expense?['id'] ||
                  settled['transactionInTrash'] != false ||
                  !const {'skipped', 'paid'}.contains(settled['status']) ||
                  settled['updatedAt'] is! String ||
                  settled['transactionAutoCreated'] is! bool))) {
      throw const Refusal(409);
    }
    final source = _id(bill['accountId']);
    return {
      ...draft(
        link ? 'linkBill' : 'reopenBill',
        source,
        row: expense,
        payload: {
          'bill': _id(bill['id']),
          'version': bill['paymentVersion'],
          'sourceName': account(source)['name'],
          'period': _id(target['id']),
          'due': _date(target['dueDate']),
          'changedAt': target['updatedAt'],
          'status': target['status'],
          'auto': target['transactionAutoCreated'] ?? false,
          'next': link || current == null
              ? null
              : {
                  'id': _id(current['id']),
                  'due': _date(current['dueDate']),
                  'changedAt': current['updatedAt'],
                },
        },
      ),
      'scheduleName': bill['name'],
    };
  }

  Json setBillActive(Json row, {required bool active}) {
    if (row['isActive'] is! bool ||
        row['isActive'] == active ||
        (active && !canResumeBill(row)) ||
        (row['expectedAmount'] != null &&
            row['expectedCurrencyCode'] != 'IDR')) {
      throw const Refusal(409);
    }
    return _changeBill(row, active ? 'resumeBill' : 'stopBill');
  }

  bool canSetBillAuto(Json row, {DateTime? today}) =>
      row['userId'] == session.owner.actor &&
      (row['autoRecord'] == true ||
          (_manualBill(row) &&
              row['isActive'] == true &&
              row['currentPeriod']['status'] == 'upcoming' &&
              _date(row['currentPeriod']['dueDate'])
                      .compareTo(dayOf(today ?? now)) >
                  0));

  Json setBillAuto(Json row) {
    if (!canSetBillAuto(row)) throw const Refusal(409);
    final enable = row['autoRecord'] != true;
    return _changeBill(row, 'setBillAuto', {
      'enabled': enable,
      'zone': zones[zone],
      'sourceName': enable ? account(row['accountId'])['name'] : null,
    });
  }

  bool canEditBill(Json row) =>
      row['isActive'] == true &&
      _manualBill(row) &&
      const {'upcoming', 'overdue'}.contains(row['currentPeriod']['status']) &&
      billFrequencies.containsKey(row['frequency']);

  bool canExtendBill(Json row) =>
      row['type'] == 'installment' &&
      row['isActive'] == false &&
      row['completedAt'] is String &&
      row['currentPeriod'] == null &&
      row['extensionDueDate'] is String &&
      row['maxOccurrences'] is int &&
      row['maxOccurrences'] < billOccurrenceLimit &&
      row['consumedPeriodsCount'] == row['maxOccurrences'] &&
      _manualTerms(row);

  Json extendBill(Json row, int total) {
    if (!canExtendBill(row)) throw const Refusal(409);
    final used = row['consumedPeriodsCount'] as int;
    if (total <= used || total > billOccurrenceLimit) throw const Refusal(422);
    return _changeBill(row, 'extendBill', {
      'total': total,
      'used': used,
      'nextDue': _date(row['extensionDueDate']),
      'zone': zones[zone],
    });
  }

  Json editBill(
    Json row, {
    required String name,
    required int amount,
    required String frequency,
    required String due,
    int? maxOccurrences,
  }) {
    final used = row['consumedPeriodsCount'];
    if (!canEditBill(row) ||
        name.trim().isEmpty ||
        name.trim().length > 200 ||
        amount < 1 ||
        amount > 999999999999 ||
        !billFrequencies.containsKey(frequency) ||
        (maxOccurrences != null &&
            (row['type'] != 'installment' ||
                used is! int ||
                maxOccurrences <= used ||
                maxOccurrences > billOccurrenceLimit))) {
      throw const Refusal(422);
    }
    return _changeBill(row, 'editBill', {
      'name': name.trim(),
      'amount': amount,
      'frequency': frequency,
      'newDue': _date(due),
      'zone': zones[zone],
      if (maxOccurrences != null)
        'occurrences': {'total': maxOccurrences, 'used': used},
    });
  }

  Json _changeBill(Json row, String operation, [Json extra = const {}]) {
    if (row['userId'] != session.owner.actor) throw const Refusal(403);
    if (row['paymentVersion'] is! String || row['updatedAt'] is! String) {
      throw const Refusal(409);
    }
    final period = row['currentPeriod'];
    final key = const Uuid().v4();
    return {
      'key': key,
      'scheduleName': row['name'],
      'transfer': false,
      'body': {
        'command': key,
        'operation': operation,
        'accounts': [],
        'rows': [],
        'payload': {
          'bill': _id(row['id']),
          'version': row['paymentVersion'],
          'updatedAt': row['updatedAt'],
          'period': period == null ? null : _id(period['id']),
          'due': period == null ? null : _date(period['dueDate']),
          ...extra,
        },
      },
    };
  }
}

const billPageSize = 6;

String _id(Object? value) {
  if (value is! String || !RegExp(r'^[a-zA-Z0-9_-]+$').hasMatch(value)) {
    throw const Refusal(502);
  }
  return value;
}

String _date(Object? value) {
  final d = DateTime.tryParse('${value}T00:00Z');
  if (d == null || dayOf(d) != value) throw const Refusal(502);
  return dayOf(d);
}

Future<({List<Json> periods, int total})> billHistory(
  ServerSession api,
  String bill,
  int offset,
) async {
  final scope = api.owner.scope;
  final data = await api.exchange(
    '/subscriptions/${_id(bill)}/periods?limit=$billPageSize&offset=$offset',
  );
  if (api.owner.scope != scope) throw const Refusal(403);
  final periods = rowsOf(data['periods']);
  final total = data['total'] as int;
  if (periods.length > billPageSize || total < periods.length) {
    throw const Refusal(502);
  }
  for (final p in periods) {
    if (p['subscriptionId'] != bill) throw const Refusal(403);
    _date(p['dueDate']);
  }
  return (periods: periods, total: total);
}

/// A receipt lookup, never a second payment command. Keep only the fields
/// needed to identify the reviewed period and check any resulting debit.
class BillCheck {
  final String scope, bill, period, due, account;
  final int? amount;
  bool get pay => amount != null;

  BillCheck._(this.scope, Json data)
    : bill = _id(data['bill']),
      period = _id(data['period']),
      due = _date(data['due']),
      account = _id(data['account']),
      amount = data['amount'] == null ? null : rupiah(data['amount']);

  static String _key(String scope) => '$scope.billCheck';
  static Future<BillCheck?> pending(ServerSession api) async {
    final scope = api.owner.scope;
    final raw = await api.vault.read(_key(scope));
    if (api.owner.scope != scope) throw const Refusal(403);
    return raw == null ? null : BillCheck._(scope, jsonDecode(raw) as Json);
  }

  static Future<void> submit(
    ServerBook book,
    Json row, {
    required bool pay,
  }) async {
    final api = book.session;
    final current = row['currentPeriod'] as Json;
    final source = row['accountId'];
    final amount = rupiah(row['expectedAmount']);
    if (row['userId'] != api.owner.actor ||
        row['isActive'] != true ||
        row['autoRecord'] != false ||
        row['transactionType'] != 'expense' ||
        row['expectedCurrencyCode'] != 'IDR' ||
        amount <= 0 ||
        amount > 999999999999 ||
        !book.usable.any((a) => a['id'] == source) ||
        !const {'upcoming', 'overdue'}.contains(current['status']) ||
        row['paymentVersion'] is! String) {
      throw const Refusal(422);
    }
    final data = {
      'bill': row['id'],
      'period': current['id'],
      'due': current['dueDate'],
      'account': source,
      if (pay) 'amount': amount,
    };
    final check = BillCheck._(api.owner.scope, data);
    final balance = rupiah(book.account(check.account)['currentBalance']);
    if (pay) rupiah(balance - amount);
    if (await pending(api) != null) throw const Refusal(409);
    await api.vault.write(_key(check.scope), jsonEncode(data));
    if (api.owner.scope != check.scope) throw const Refusal(403);
    final result = await api.exchange(
      "/subscriptions/${check.bill}/periods/${check.period}/${pay ? 'pay' : 'skip'}",
      body: {
        if (pay) 'createTransaction': true,
        'review': {
          'dueDate': check.due,
          if (current['updatedAt'] != null)
            'periodChangedAt': current['updatedAt'],
          'paymentVersion': row['paymentVersion'],
          if (pay) ...{
            'accountId': source,
            'balance': balance,
            'amount': amount,
          },
        },
      },
    );
    if (!check._matches(result)) throw const Refusal(502);
    await check.dismiss(api);
  }

  bool _matches(Json p) =>
      p['subscriptionId'] == bill &&
      p['id'] == period &&
      p['dueDate'] == due &&
      (pay
          ? p['status'] == 'paid' &&
                p['transactionAutoCreated'] == true &&
                p['transactionId'] is String &&
                (p['transactionId'] as String).isNotEmpty
          : p['status'] == 'skipped' && p['transactionId'] == null);

  void _guard(ServerSession api) {
    if (api.owner.scope != scope) throw const Refusal(403);
  }

  Future<void> dismiss(ServerSession api) async {
    _guard(api);
    final saved = await pending(api);
    if (saved == null ||
        saved.bill != bill ||
        saved.period != period ||
        saved.due != due ||
        saved.account != account ||
        saved.amount != amount) {
      throw const Refusal(409);
    }
    await api.vault.write(_key(scope), null);
  }

  Future<({String? name, bool matches})> inspect(ServerSession api) async {
    _guard(api);
    try {
      final detail = await api.exchange('/subscriptions/$bill');
      _guard(api);
      if (detail['id'] != bill || detail['userId'] != api.owner.actor) {
        throw const Refusal(403);
      }
      final name = detail['name'] as String;
      final p = rowsOf(detail['periods'])
          .where((r) => r['id'] == period)
          .singleOrNull;
      if (p == null || !_matches(p) || p['transactionInTrash'] != false) {
        return (name: name, matches: false);
      }
      if (!pay) return (name: name, matches: true);
      final id = _id(p['transactionId']);
      final tx = await api.exchange('/transactions/$id');
      _guard(api);
      final matches =
          tx['id'] == id &&
          tx['userId'] == api.owner.actor &&
          tx['accountId'] == account &&
          tx['amount'] == amount &&
          tx['currencyCode'] == 'IDR' &&
          tx['transactionType'] == 'expense' &&
          tx['transferNature'] == 'not_transfer' &&
          tx['isPlanned'] == false &&
          tx['deletedAt'] == null;
      return (name: name, matches: matches);
    } on Refusal catch (e) {
      if (e.status != 404) rethrow;
      return (name: null, matches: false);
    }
  }
}
