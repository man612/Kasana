import 'dart:convert';

import 'package:uuid/uuid.dart';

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

extension ScheduleBook on ServerBook {
  Json createBill({
    required String source,
    required String name,
    required int amount,
    required String frequency,
    required String due,
  }) {
    if (name.trim().isEmpty ||
        name.trim().length > 200 ||
        amount < 1 ||
        amount > 999999999999 ||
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
      },
    );
  }

  bool canResumeBill(Json row) =>
      row['isActive'] == false &&
      row['userId'] == session.owner.actor &&
      row['type'] == 'subscription' &&
      row['autoRecord'] == false &&
      row['notifyEmail'] == false &&
      row['transactionType'] == 'expense' &&
      row['expectedCurrencyCode'] == 'IDR' &&
      row['endDate'] == null &&
      row['currentPeriod'] != null &&
      (row['matchingRules']?['rules'] as List?)?.isNotEmpty != true &&
      row['expectedAmount'] is num &&
      row['expectedAmount'] > 0 &&
      row['expectedAmount'] <= 999999999999 &&
      row['expectedAmount'] % 1 == 0 &&
      usable.any((a) => a['id'] == row['accountId']);

  Json setBillActive(Json row, {required bool active}) {
    if (row['userId'] != session.owner.actor) throw const Refusal(403);
    if (row['isActive'] is! bool ||
        row['isActive'] == active ||
        (active && !canResumeBill(row)) ||
        row['paymentVersion'] is! String ||
        row['updatedAt'] is! String ||
        (row['expectedAmount'] != null &&
            row['expectedCurrencyCode'] != 'IDR')) {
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
        'operation': active ? 'resumeBill' : 'stopBill',
        'accounts': [],
        'rows': [],
        'payload': {
          'bill': _id(row['id']),
          'version': row['paymentVersion'],
          'updatedAt': row['updatedAt'],
          'period': period == null ? null : _id(period['id']),
          'due': period == null ? null : _date(period['dueDate']),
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
