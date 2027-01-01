import 'dart:convert';

import 'package:uuid/uuid.dart';

import '../book.dart';
import '../controller.dart';
import 'ledger.dart';
import 'bills.dart';
import 'reviewed.dart';
import 'server_book.dart';

part 'incoming.dart';
part 'budget_sync.dart';
part 'outgoing.dart';

const _payments = {
  'QRIS': 'qris',
  'Debit': 'debitCard',
  'Transfer bank': 'bankTransfer',
  'Tunai': 'cash',
  'E-wallet': 'eWallet',
  'Virtual account': 'virtualAccount',
  'Kartu e-money': 'emoneyCard',
  'PayLater': 'payLater',
  'Kredit': 'creditCard',
  'Autodebit': 'autoDebit',
};

enum CopyStatus { same, changed, blocked }

class CopyReport {
  final int same;
  final List<CopyReview> changes;
  final List<Line> unavailable;
  CopyReport(this.same, List<CopyReview> changes, List<Line> unavailable)
    : changes = List.unmodifiable(changes),
      unavailable = List.unmodifiable(unavailable);
  int get total => same + changes.length + unavailable.length;
}

class CopyReview {
  final Line old;
  final String scope, remote, source, title;
  final int before, value;
  final CopyStatus status;
  final Json _row;
  CopyReview._(
    this.scope,
    this.remote,
    this.source,
    this.old,
    this.before,
    this.title,
    this.value,
    this.status,
    Json row,
  ) : _row = Map.unmodifiable(row);
  int get after => before - old.value + value;
}

/// Only verified receipts close outgoing links. Correction approval is separate.
class BookBridge {
  final BookController local;
  final ServerBook server;
  BookBridge(this.local, this.server);
  String get scope => server.session.owner.scope;
  Ledger get db => local.workspace.store!;
  Book get book => local.current;
  Future<List<Line>> available() async {
    final sent = await db.linked(scope);
    return book.lines.where((line) => !sent.contains(line.id)).toList();
  }

  Future<List<String>> deliver({Exchange? exchange}) =>
      server.session.queue.drain(
        exchange ?? server.session.exchange,
        link: (id, remote) => db.confirm(scope, id, remote),
      );
  Future<void> send(
    Line line,
    String source, {
    String? destination,
    String? category,
    Exchange? exchange,
  }) async {
    final queue = server.session.queue;
    final accounts = {
      for (final a in server.usable) a['id']: rupiah(a['currentBalance']),
    };
    if (!accounts.containsKey(source) ||
        !book.lines.contains(line) ||
        (destination != null && !accounts.containsKey(destination)) ||
        (!line.transfer &&
            !server.categories.any((c) => c['id'] == category)) ||
        (await queue.pending()).isNotEmpty) {
      throw const Refusal(409);
    }
    // A cancelled command stays settled on the server. New approvals get a
    // fresh UUID. Retries always reuse the durable copy already in the outbox.
    final command = reviewCommand(
      Line(
        line.title,
        line.value,
        line.category,
        line.bank,
        line.at,
        line.via,
        id: const Uuid().v4(),
        destination: line.destination,
      ),
      source: source,
      before: accounts[source]!,
      paymentType: _payments[line.via]!,
      destination: destination,
      destinationBalance: accounts[destination],
      categoryId: category,
    );
    final attempt = await db.reserve(
      scope,
      line.id,
      command['key'],
      source: source,
      expected: line,
    );
    command['key'] = attempt;
    if (!line.transfer) command['body']['command'] = attempt;
    await queue.enqueue({...command, 'local': line.id});
    await deliver(exchange: exchange);
  }

  bool eligible(Json row) =>
      row['installmentPart'] != true &&
      row['userId'] == server.session.owner.actor &&
      server.usable.any((a) => a['id'] == row['accountId']) &&
      row['currencyCode'] == 'IDR' &&
      row['transferNature'] == 'not_transfer' &&
      row['isPlanned'] == false &&
      row['deletedAt'] == null &&
      row['isPending'] != true &&
      row['isBalanceAdjustment'] != true &&
      row['refundLinked'] != true &&
      row['paymentParentId'] == null &&
      (row['paymentParts'] as List?)?.isNotEmpty != true &&
      (row['splits'] as List?)?.isNotEmpty != true &&
      row['excludeFromStats'] != true &&
      const {'income', 'expense'}.contains(row['transactionType']) &&
      rupiah(row['amount']) > 0 &&
      rupiah(row['amount']) <= maxValue;

  Future<void> receive(Json row, int bank, int category, int before) async {
    if (!eligible(row) ||
        (row['transactionType'] == 'income'
            ? category != 3
            : category < 0 || category > 2) ||
        (await server.session.queue.pending()).isNotEmpty) {
      throw const Refusal(422);
    }
    final id = row['id'] as String;
    // A stale journal must not bypass the duplicate comparison.
    for (final rule in await db.rules(scope)) {
      if ((await db.held(rule)).contains(id)) throw const Refusal(409);
    }
    final fresh = await _verified(row, id);
    await local.receive(
      scope,
      id,
      _newLine(fresh, bank, category),
      before,
      fresh['accountId'],
    );
  }

  Line _newLine(Json fresh, int bank, int category) {
    final note = (fresh['note'] as String?)?.trim() ?? '';
    return Line(
      note.isEmpty ? categories[category] : note,
      rupiah(fresh['amount']) * (category == 3 ? 1 : -1),
      category,
      bank,
      DateTime.parse(fresh['time']).toUtc(),
      _payments.entries
              .where((e) => e.value == fresh['paymentType'])
              .firstOrNull
              ?.key ??
          'Lainnya',
    );
  }

  Future<Map<String, Json>> _batch(List<String> ids) async {
    if (ids.isEmpty ||
        ids.length > 50 ||
        ids.any((id) => !RegExp(r'^[A-Za-z0-9_-]+$').hasMatch(id))) {
      throw const Refusal(422);
    }
    final uri = Uri(
      path: '/transactions/by-ids',
      queryParameters: {'ids': ids.join(',')},
    );
    final rows = rowsOf(await server.session.request(uri.toString()));
    final result = <String, Json>{};
    for (final row in rows) {
      final id = row['id'];
      if (id is! String ||
          !ids.contains(id) ||
          result.containsKey(id) ||
          row['userId'] != server.session.owner.actor) {
        throw const Refusal(502);
      }
      result[id] = row;
    }
    return result;
  }

  // No journal filters or offsets. Publish only a complete scan, never a
  // misleading 'up to date' count from a partially failed request.
  Future<CopyReport?> scan({required bool Function() active}) async {
    final owner = scope;
    final original = book;
    bool current() => active() && scope == owner && identical(original, book);
    final links = await db.copyLinks(owner);
    if (!current()) return null;
    final refs = links.keys.toList();
    final lines = {for (final line in original.lines) line.id: line};
    final changes = <CopyReview>[];
    final unavailable = <Line>[];
    var same = 0;
    for (var i = 0; i < refs.length; i += 50) {
      if (!current()) return null;
      final ids = refs.skip(i).take(50).toList();
      final batch = await _batch(ids);
      if (!current()) return null;
      for (final id in ids) {
        final link = links[id]!;
        final old = lines[link.id];
        if (old == null || old.transfer) throw const Refusal(409);
        final row = batch[id];
        if (row == null || row['accountId'] != link.source || !eligible(row)) {
          unavailable.add(old);
          continue;
        }
        final copy = _compare(owner, row, old, link.source);
        switch (copy.status) {
          case CopyStatus.changed:
            changes.add(copy);
          case CopyStatus.same:
            same++;
          case CopyStatus.blocked:
            unavailable.add(old);
        }
      }
    }
    return CopyReport(same, changes, unavailable);
  }

  Future<Json> _verified(Json row, String id) async {
    final fresh = (await _batch([id]))[id];
    if (fresh == null ||
        fresh['reviewVersion'] == null ||
        !eligible(fresh) ||
        [
          'id',
          'accountId',
          'amount',
          'note',
          'transactionType',
          'categoryId',
          'time',
          'paymentType',
          'updatedAt',
          'reviewVersion',
        ].any((k) => row[k] != fresh[k])) {
      throw const Refusal(409);
    }
    return fresh;
  }

  Future<Map<String, CopyReview>> compare(List<Json> page) async {
    final owner = scope;
    final matches = await db.matches(owner, [
      for (final r in page) r['id'] as String,
    ]);
    if (matches.isEmpty) return {};
    final ids = matches.values.map((e) => e.id).toSet();
    final lines = {
      for (final l in book.lines)
        if (ids.contains(l.id)) l.id: l,
    };
    final result = <String, CopyReview>{};
    for (final row in page) {
      final id = row['id'] as String;
      final link = matches[id];
      if (link == null) continue;
      final old = lines[link.id];
      if (old == null || old.transfer) continue;
      result[id] = _compare(owner, row, old, link.source);
    }
    return result;
  }

  CopyReview _compare(String owner, Json row, Line old, String? linkedSource) {
    final id = row['id'] as String;
    final source = row['accountId'] as String;
    final note = (row['note'] as String?)?.trim() ?? '';
    final title = note.isEmpty ? categories[old.category] : note;
    final value =
        rupiah(row['amount']) * (row['transactionType'] == 'income' ? 1 : -1);
    final allowed =
        !book.scheduledEntries.contains(old.id) &&
        source == linkedSource &&
        eligible(row) &&
        row['reviewVersion'] != null &&
        old.value.sign == value.sign;
    final status = !allowed
        ? CopyStatus.blocked
        : old.title.trim() == title && old.value == value
        ? CopyStatus.same
        : CopyStatus.changed;
    return CopyReview._(
      owner,
      id,
      source,
      old,
      book.balance(old.bank),
      title,
      value,
      status,
      row,
    );
  }

  Future<void> apply(CopyReview proposal) async {
    if (proposal.status != CopyStatus.changed ||
        scope != proposal.scope ||
        (await server.session.queue.pending()).isNotEmpty) {
      throw const Refusal(409);
    }
    await _verified(proposal._row, proposal.remote);
    if (scope != proposal.scope) throw const Refusal(409);
    await local.correct(
      scope,
      proposal.remote,
      proposal.source,
      proposal.old,
      proposal.before,
      proposal.title,
      proposal.value,
    );
  }
}
