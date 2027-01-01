import '../book.dart' show maxValue;
import 'reviewed.dart';
import 'server_book.dart';

extension LoanBook on ServerBook {
  bool ownsLoan(Json loan) =>
      loan['userId'] == session.owner.actor &&
      loan['currencyCode'] == 'IDR' &&
      loan['type'] == 'system' &&
      loan['status'] == 'active' &&
      loan['accountCategory'] == 'loan' &&
      accounts.any(
        (a) => a['id'] == loan['id'] && a['accountCategory'] == 'loan',
      );

  Future<Json> loanDetail(String id) async {
    final scope = session.owner.scope;
    final loan = await session.exchange('/loans/$id');
    if (session.owner.scope != scope || loan['id'] != id || !ownsLoan(loan)) {
      throw const Refusal(403);
    }
    final balance = rupiah(loan['currentBalance']);
    if (balance > 0 ||
        balance != account(id)['currentBalance'] ||
        loan['projection']['isPaidOff'] != (balance == 0)) {
      throw const Refusal(409);
    }
    return loan;
  }

  Future<List<Json>> loanHistory(Json loan) async {
    if (!ownsLoan(loan)) throw const Refusal(403);
    final scope = session.owner.scope;
    final points = rowsOf(
      await session.request("/loans/${loan['id']}/balance-history"),
    );
    if (scope != session.owner.scope) throw const Refusal(403);
    if (points.isEmpty ||
        points.first['date'] != loan['loanDetails']['balanceAnchorDate'] ||
        points.last['amount'] != loan['currentBalance']) {
      throw const Refusal(409);
    }
    String lastDay = '';
    var balance = rupiah(loan['initialBalance']);
    for (final point in points) {
      final date = point['date'] as String;
      final next = rupiah(point['amount']);
      if (date.compareTo(lastDay) <= 0 ||
          dayOf(DateTime.parse(date)) != date ||
          next > 0 ||
          next < balance) {
        throw const Refusal(502);
      }
      lastDay = date;
      balance = next;
    }
    return points;
  }

  Json loanPlan(Json loan, int? after) {
    if (!ownsLoan(loan)) throw const Refusal(403);
    final id = loan['id'] as String;
    final before = loan['loanDetails']['plannedPayment'];
    if (loan['currentBalance'] != account(id)['currentBalance'] ||
        rupiah(loan['currentBalance']) >= 0 ||
        before == after ||
        (after != null && (after <= 0 || after > maxValue))) {
      throw const Refusal(409);
    }
    return draft('loanPlan', id, payload: {'before': before, 'after': after});
  }

  Future<Json> installments(Json loan, {int offset = 0}) async {
    if (!ownsLoan(loan)) throw const Refusal(403);
    final scope = session.owner.scope;
    final result = await session.exchange(
      '/transactions/reviewed/installments?loanId=${loan['id']}&offset=$offset',
    );
    if (session.owner.scope != scope) throw const Refusal(403);
    final items = rowsOf(result['items']);
    if (items.length > 10 ||
        result['hasNext'] is! bool ||
        result['unavailable'] is! int) {
      throw const Refusal(502);
    }
    for (final item in items) {
      final rows = rowsOf(item['rows']);
      final principal = rupiah(item['principal']),
          interest = rupiah(item['interest']);
      if (item['loanId'] != loan['id'] ||
          item['original'] is! String ||
          item['cancelled'] is! bool ||
          !usable.any((a) => a['id'] == item['source']) ||
          principal <= 0 ||
          interest < 0 ||
          principal + interest > maxValue ||
          rows.length != (interest == 0 ? 2 : 3) ||
          rows.map((r) => r['id']).toSet().length != rows.length ||
          rows.any((r) => r['id'] is! String || r['version'] is! String) ||
          item['note'] is! String ||
          DateTime.tryParse(item['time']) == null) {
        throw const Refusal(502);
      }
    }
    return result;
  }

  Json changeInstallment(Json loan, Json item) {
    if (!ownsLoan(loan) || loan['id'] != item['loanId']) {
      throw const Refusal(403);
    }
    final restore = item['cancelled'] as bool;
    final balance = rupiah(loan['currentBalance']);
    if (account(loan['id'])['currentBalance'] != balance ||
        (restore && rupiah(item['principal']) > -balance)) {
      throw const Refusal(409);
    }
    final command = draft(
      restore ? 'restoreInstallment' : 'voidInstallment',
      item['source'],
      second: loan['id'],
      payload: {'original': item['original']},
    );
    command['body']['rows'] = [
      for (final r in rowsOf(item['rows']))
        {'id': r['id'], 'version': r['version']},
    ];
    return command;
  }

  Json installment({
    required Json loan,
    required String source,
    required int total,
    required int interest,
    required String note,
    String? category,
  }) {
    if (!ownsLoan(loan)) throw const Refusal(403);
    final id = loan['id'] as String;
    final before = rupiah(account(id)['currentBalance']);
    final principal = total - interest;
    if (before != loan['currentBalance']) throw const Refusal(409);
    if (total > maxValue ||
        interest < 0 ||
        principal <= 0 ||
        principal > -before ||
        note.trim().isEmpty ||
        note.trim().length > 990) {
      throw const Refusal(422);
    }
    if (interest == 0) {
      return entry(source: source, destination: id, delta: -total, note: note);
    }
    if (category == null || !categories.any((c) => c['id'] == category)) {
      throw const Refusal(422);
    }
    return draft(
      'installment',
      source,
      second: id,
      payload: {
        'principal': principal,
        'interest': interest,
        'categoryId': category,
        'time': DateTime.now().toUtc().toIso8601String(),
        'note': note.trim(),
      },
    );
  }
}
