import '../book.dart' show localTime;
import 'reviewed.dart';
import 'server_book.dart';
import 'wealth.dart' show reportCents;

typedef ImportBatch = ({
  String id,
  String account,
  DateTime date,
  int count,
  int originalCount,
});

typedef ImportEntry = ({
  String id,
  String? account,
  String? version,
  DateTime date,
  String note,
  int cents,
});

class ImportHistory {
  final ServerBook book;
  const ImportHistory(this.book);

  Future<Object?> _get(String path) async {
    final session = book.session;
    if (session.owner.scope != book.scope) throw const Refusal(403);
    final result = await session.request('/transactions/reviewed/imports$path');
    if (session.owner.scope != book.scope) throw const Refusal(403);
    return result;
  }

  DateTime _time(Object? value) {
    final parsed = value is String ? DateTime.tryParse(value) : null;
    if (parsed == null) throw const Refusal(502);
    return localTime(parsed, book.zone);
  }

  Future<({List<ImportBatch> items, int? next})> page(int offset) async {
    final result = await _get('?offset=$offset');
    if (result is! Json || result['items'] is! List) throw const Refusal(502);
    final next = result['next'];
    if (next != null && (next is! int || next <= offset)) {
      throw const Refusal(502);
    }
    final items = <ImportBatch>[];
    for (final row in rowsOf(result['items'])) {
      final id = row['batch'], account = row['account'];
      final count = row['count'], originalCount = row['originalCount'];
      if (id is! String ||
          !RegExp(r'^[a-f0-9-]{36}$').hasMatch(id) ||
          account is! String ||
          count is! int ||
          originalCount is! int ||
          count < 1 ||
          count > originalCount ||
          originalCount > 20) {
        throw const Refusal(502);
      }
      items.add((
        id: id,
        account: account,
        date: _time(row['recordedAt']),
        count: count,
        originalCount: originalCount,
      ));
    }
    return (items: items, next: next as int?);
  }

  Future<List<ImportEntry>> entries(ImportBatch batch) async {
    final rows = rowsOf(await _get('/${Uri.encodeComponent(batch.id)}'));
    return [
      for (final row in rows)
        (
          id: row['id'] as String,
          account: row['accountId'] as String?,
          version: row['reviewVersion'] as String?,
          date: _time(row['time']),
          note: (row['note'] as String?)?.trim() ?? '',
          cents:
              reportCents(row['amount']) *
              (row['transactionType'] == 'expense' ? -1 : 1),
        ),
    ];
  }

  Json? trash(ImportBatch batch, List<ImportEntry> items) {
    final source = items.firstOrNull?.account;
    if (source == null ||
        items.length != batch.originalCount ||
        !book.usable.any((account) => account['id'] == source) ||
        items.any(
          (row) =>
              row.account != source ||
              row.version == null ||
              row.cents % 100 != 0,
        ) ||
        items.map((row) => row.id).toSet().length != items.length) {
      return null;
    }
    final command = book.draft('trash', source);
    command['body']['rows'] = [
      for (final row in items) {'id': row.id, 'version': row.version},
    ];
    return command;
  }
}
