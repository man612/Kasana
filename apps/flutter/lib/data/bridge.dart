import 'package:uuid/uuid.dart';

import '../book.dart';
import '../controller.dart';
import 'ledger.dart';
import 'reviewed.dart';
import 'server_book.dart';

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

/// Explicit one-time copies. Do not mirror deletes, corrections, opening
/// balances or permissions. Only verified receipts close outgoing links.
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
    final attempt = await db.reserve(scope, line.id, command['key']);
    command['key'] = attempt;
    if (!line.transfer) command['body']['command'] = attempt;
    await queue.enqueue({...command, 'local': line.id});
    await deliver(exchange: exchange);
  }

  bool eligible(Json row) =>
      row['userId'] == server.session.owner.actor &&
      server.usable.any((a) => a['id'] == row['accountId']) &&
      row['currencyCode'] == 'IDR' &&
      row['transferNature'] == 'not_transfer' &&
      row['isPlanned'] == false &&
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
    final fresh = await server.session.exchange('/transactions/$id');
    if (!eligible(fresh) ||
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
        ].any((k) => row[k] != fresh[k])) {
      throw const Refusal(409);
    }
    final note = (fresh['note'] as String?)?.trim() ?? '';
    final line = Line(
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
    await local.receive(scope, id, line, before);
  }
}
