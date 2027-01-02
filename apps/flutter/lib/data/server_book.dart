import 'package:uuid/uuid.dart';

import '../book.dart';
import 'report_money.dart';
import 'reviewed.dart';
import 'session.dart';

const pageSize = 30;
String dayOf(DateTime d) => d.toIso8601String().substring(0, 10);
List<Json> rowsOf(Object? data) => (data as List).cast<Json>();
int rupiah(Object? n) {
  if (n is! num || n.abs() > 9007199254740991 || n.toInt() != n) {
    throw const Refusal(502);
  }
  return n.toInt();
}

class ServerBook {
  final ServerSession session;
  final List<Json> accounts, categories;
  final int zone;
  final String scope;
  ServerBook._(
    this.session,
    this.accounts,
    this.categories,
    this.zone,
    this.scope,
  );
  static Future<ServerBook> load(ServerSession session) async {
    final owner = session.owner;
    final results = await Future.wait([
      session.request('/user'),
      session.request('/accounts'),
      session.request('/categories'),
      session.request('/user/settings'),
    ]);
    if (session.owner.scope != owner.scope ||
        (results.first as Json)['id'] != owner.actor) {
      throw const Refusal(403);
    }
    final accounts = rowsOf(results[1])
        .where(
          (a) =>
              a['userId'] == owner.actor &&
              a['status'] == 'active' &&
              a['currencyCode'] == 'IDR',
        )
        .toList();
    for (final a in accounts) {
      if (a['accountCategory'] == 'vehicle') {
        reportCents(a['currentBalance']);
      } else {
        rupiah(a['currentBalance']);
      }
    }
    final zone = zones.indexOf((results[3] as Json)['timezone'] ?? 'WIB');
    if (zone < 0) throw const Refusal(422);
    return ServerBook._(
      session,
      accounts,
      rowsOf(results[2]),
      zone,
      owner.scope,
    );
  }

  Future<void> changeZone(int next) async {
    if (session.owner.scope != scope) throw const Refusal(403);
    if (next < 0 || next >= zones.length || next == zone) {
      throw const Refusal(422);
    }
    final result = await session.request(
      '/user/settings/timezone',
      method: 'PATCH',
      body: {'before': zones[zone], 'after': zones[next]},
    );
    if (session.owner.scope != scope) throw const Refusal(403);
    if (result is! Json || result['timezone'] != zones[next]) {
      throw const Refusal(502);
    }
  }

  List<Json> get usable => accounts
      .where(
        (a) =>
            a['type'] == 'system' &&
            !const [
              'loan',
              'vehicle',
              'investment',
            ].contains(a['accountCategory']),
      )
      .toList();
  DateTime get now => localTime(DateTime.now(), zone);
  num get total => totalCents / 100;
  int get totalCents => accounts
      .where((a) => a['excludeFromStats'] != true)
      .fold(0, (v, a) => v + reportCents(a['currentBalance']));
  Json account(String id) => accounts.singleWhere((a) => a['id'] == id);
  Map<String, String> _journalFilters({
    required String search,
    String? bank,
    DateTime? month,
    DateTime? day,
  }) {
    final n = RegExp(
      r'^(?:[+−-]?Rp\s*)?(\d{1,12}|\d{1,3}(?:\.\d{3}){1,3})$',
      caseSensitive: false,
    ).firstMatch(search.trim())?.group(1)?.replaceAll('.', '');
    final from =
        day ?? (month == null ? null : DateTime.utc(month.year, month.month));
    final until =
        day?.add(const Duration(days: 1)) ??
        (month == null ? null : DateTime.utc(month.year, month.month + 1));
    return {
      'accountIds': ?bank,
      if (n != null) ...{
        'amountGte': n,
        'amountLte': n,
      } else if (search.trim().isNotEmpty)
        'noteSearch': search.trim(),
      if (from != null && until != null) ...{
        'from': instantOf(from, zone).toIso8601String(),
        'to': instantOf(
          until,
          zone,
        ).subtract(const Duration(milliseconds: 1)).toIso8601String(),
      },
    };
  }

  Future<List<Json>> journal({
    bool planned = false,
    int offset = 0,
    String search = '',
    String? bank,
    String? billCandidateFor,
    String? payee,
    DateTime? month,
    DateTime? day,
    DateTime? first,
    DateTime? last,
  }) async {
    final query = Uri(
      queryParameters: {
        'isPlanned': '$planned',
        'limit': '$pageSize',
        'offset': '$offset',
        'order': planned ? 'ASC' : 'DESC',
        'billCandidateFor': ?billCandidateFor,
        'payeeIds': ?payee,
        ..._journalFilters(search: search, bank: bank, month: month, day: day),
        if (first != null) 'from': first.toUtc().toIso8601String(),
        if (last != null) 'to': last.toUtc().toIso8601String(),
      },
    ).query;
    return rowsOf(await session.request('/transactions?$query'));
  }

  Future<List<Json>> journalExport({
    required String search,
    required bool notes,
    String? bank,
    DateTime? month,
  }) async {
    if (session.owner.scope != scope) throw const Refusal(403);
    final query = Uri(
      queryParameters: {
        ..._journalFilters(search: search, bank: bank, month: month),
        'notes': '$notes',
      },
    ).query;
    final data = rowsOf(
      await session.request('/transactions/reviewed/export?$query'),
    );
    if (session.owner.scope != scope) throw const Refusal(403);
    return data;
  }

  Json draft(
    String operation,
    String source, {
    Object? payload,
    Json? row,
    String? second,
  }) {
    final key = const Uuid().v4();
    final loanPair = const {
      'installment',
      'linkPrincipal',
      'unlinkPrincipal',
      'voidInstallment',
      'restoreInstallment',
    }.contains(operation);
    bool accepts(String id, {required bool loan}) => loan
        ? accounts.any(
            (a) =>
                a['id'] == id &&
                a['type'] == 'system' &&
                a['accountCategory'] == 'loan',
          )
        : usable.any((a) => a['id'] == id);
    if (!accepts(
          source,
          loan: const {'loanPlan', 'loanNote'}.contains(operation),
        ) ||
        (loanPair && second == null) ||
        (second != null &&
            (source == second || !accepts(second, loan: loanPair))) ||
        (row != null &&
            (row['accountId'] != source ||
                row['reviewVersion'] == null ||
                row['installmentPart'] == true ||
                row['transferNature'] != 'not_transfer'))) {
      throw const Refusal(409);
    }
    return {
      'key': key,
      'transfer': false,
      'body': {
        'command': key,
        'operation': operation,
        'accounts': [
          for (final id in [source, ?second])
            {'id': id, 'balance': rupiah(account(id)['currentBalance'])},
        ],
        'rows': [
          if (row != null) {'id': row['id'], 'version': row['reviewVersion']},
        ],
        'payload': ?payload,
      },
    };
  }

  Json entry({
    required String source,
    required int delta,
    required String note,
    String? category,
    String? destination,
    String payment = 'qris',
    DateTime? planned,
    Json? refund,
    String? second,
    int split = 0,
  }) {
    if (delta == 0 ||
        delta.abs() > maxValue ||
        note.length > 1000 ||
        !usable.any((a) => a['id'] == source)) {
      throw const Refusal(422);
    }
    if (destination != null) {
      final target = account(destination);
      final loan = target['accountCategory'] == 'loan';
      final balance = rupiah(target['currentBalance']);
      if (planned != null ||
          second != null ||
          refund != null ||
          delta > 0 ||
          (loan ? balance - delta > 0 : !usable.contains(target))) {
        throw const Refusal(422);
      }
      final cmd = reviewCommand(
        Line(note, delta, 4, 0, DateTime.now(), 'Transfer'),
        source: source,
        before: rupiah(account(source)['currentBalance']),
        paymentType: 'bankTransfer',
        destination: destination,
        destinationBalance: balance,
      );
      if (loan) cmd['body']['payload']['transferNature'] = 'transfer_to_loan';
      return cmd;
    }
    if (!categories.any((c) => c['id'] == category) ||
        (planned != null && !planned.isAfter(DateTime.now())) ||
        (refund != null &&
            (refund['transactionType'] != 'expense' ||
                delta < 1 ||
                delta > refund['amount'] ||
                planned != null)) ||
        (second != null
            ? split <= 0 || split >= -delta || planned != null
            : split != 0)) {
      throw const Refusal(422);
    }
    return draft(
      'post',
      source,
      row: refund,
      second: second,
      payload: {
        'accountId': source,
        'amount': delta.abs() - split,
        'note': note.trim(),
        'paymentType': payment,
        'categoryId': category,
        'transactionType': delta < 0 ? 'expense' : 'income',
        'transferNature': 'not_transfer',
        'isPlanned': planned != null,
        'time': (planned ?? DateTime.now()).toUtc().toIso8601String(),
        if (refund != null) 'refundForTxId': refund['id'],
        if (second != null)
          'paymentLegs': [
            {'accountId': second, 'amount': split},
          ],
      },
    );
  }

  Future<List<String>> submit(Json command) async {
    final queue = session.queue;
    if ((await queue.pending()).isNotEmpty) throw const Refusal(409);
    await queue.enqueue(command);
    return queue.drain(session.exchange);
  }

  List<Json> statement(String input) {
    final lines = input.trim().split(RegExp(r'\r?\n'));
    if (lines.length > 20 || input.length > 5500) {
      throw const FormatException('Maksimal 20 baris dan 5.500 karakter.');
    }
    return statementRows([
      for (final line in lines) line.split(RegExp(r'[;\t]')),
    ]);
  }

  List<Json> statementRows(List<List<String>> lines, {bool dateOnly = false}) {
    if (lines.isEmpty || lines.length > 20) {
      throw const FormatException('Impor 1–20 baris mutasi per kelompok.');
    }
    final seen = <String>{};
    final today = now;
    return [
      for (final (i, line) in lines.indexed)
        (() {
          final parts = line.map((s) => s.trim()).toList();
          final error = FormatException(
            'Periksa baris ${i + 1} dan referensi ganda.',
          );
          if (parts.length != 4) throw error;
          final [ref, date, value, note] = parts;
          final stamp = dateOnly && parseCalendarDate(date) != null
              ? '$date 00:00'
              : date;
          final reference = ref.toUpperCase();
          final d = DateTime.tryParse('${stamp.replaceFirst(' ', 'T')}:00Z');
          final delta = int.tryParse(value);
          if (!RegExp(r'^[A-Z0-9_.-]{1,64}$').hasMatch(reference) ||
              !seen.add(reference) ||
              d == null ||
              '${dayOf(d)} ${timeLabel(d)}' != stamp ||
              d.isAfter(today) ||
              !RegExp(r'^[+-]?\d{1,12}$').hasMatch(value) ||
              delta == null ||
              delta == 0 ||
              note.isEmpty ||
              note.length > 160) {
            throw error;
          }
          return <String, dynamic>{
            'reference': reference,
            'time': instantOf(d, zone).toIso8601String(),
            'delta': delta,
            'note': note,
            'categoryId': categories.firstWhere(
              (c) => c['key'] == (delta > 0 ? 'income' : 'other'),
            )['id'],
          };
        })(),
    ];
  }
}

/// Keep user text inert in spreadsheets and keep server decimal amounts exact.
String journalCsv(
  List<Json> rows,
  int zone,
  Map<String, String> names, {
  required bool notes,
}) {
  final output = <String>[
    'Waktu ${zones[zone]};Rekening;Rupiah${notes ? ';Catatan' : ''}',
  ];
  for (final row in rows) {
    final date = localTime(DateTime.parse(row['time']), zone);
    final amount = row['amount'];
    final magnitude =
        amount is String && RegExp(r'^\d+(?:\.\d{1,2})?$').hasMatch(amount)
        ? (amount.contains('.')
              ? amount.replaceFirst(RegExp(r'\.?0+$'), '')
              : amount)
        : (reportCents(amount) / 100)
              .toStringAsFixed(2)
              .replaceFirst(RegExp(r'\.?0+$'), '');
    final sign = row['transactionType'] == 'expense' ? '-' : '';
    output.add(
      [
        '${dayOf(date)} ${timeLabel(date)}',
        csvCell(
          row['account'] ?? names[row['accountId']] ?? 'Rekening terkait',
        ),
        '$sign$magnitude',
        if (notes) csvCell(row['note'] ?? ''),
      ].join(';'),
    );
  }
  return output.join('\r\n');
}
