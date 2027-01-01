part of 'bridge.dart';

// Recover the identical approved body after a crash between the SQLite
// reservation and secure-storage write. Never overwrite a cancellation.
Future<void> restoreDispatch(Ledger db, ReviewedQueue queue) async {
  final saved = await db.prepared(queue.owner.scope);
  if (saved == null) return;
  final rows = await queue.pending();
  if (rows.isEmpty) {
    await queue.enqueue(saved);
    return;
  }
  if (rows.length != 1 ||
      jsonEncode({...rows.single}..remove('cancel')) != jsonEncode(saved)) {
    throw const Refusal(409);
  }
}

enum SendResult { empty, sent, held, interrupted }

extension Outgoing on BookBridge {
  Future<SendResult> sendApproved({
    required bool Function() active,
    Exchange? exchange,
  }) async {
    final owner = scope;
    final session = server.session;
    final queue = session.queue;
    bool current() => active() && owner == scope;
    if (!current()) return SendResult.interrupted;
    final approvals = await db.approvals(owner);
    if (approvals.isEmpty) return SendResult.empty;
    final item = approvals.first;
    if (item.blocked) return SendResult.held;
    if ((await queue.pending()).isNotEmpty ||
        await db.prepared(owner) != null ||
        await BillCheck.pending(session) != null ||
        !current()) {
      return SendResult.interrupted;
    }
    final rule = (await db.rules(owner))
        .where((r) => r.revision == item.revision)
        .firstOrNull;
    if (rule == null || !current()) return SendResult.interrupted;
    final account = server.usable
        .where((a) => a['id'] == rule.source)
        .firstOrNull;
    final line = book.lines.where((l) => l.id == item.id).firstOrNull;
    Future<SendResult> hold() async {
      await db.pauseApproval(item.id);
      return SendResult.held;
    }

    final category = server.categories
        .where((c) => c['id'] == item.category)
        .firstOrNull;
    if (account == null ||
        item.categoryName == null ||
        category == null ||
        category['name'] != item.categoryName ||
        line == null ||
        line.transfer ||
        account['name'] != item.name ||
        line.bank != rule.bank ||
        line.category != incomingCategories[item.category] ||
        _payments[line.via] == null ||
        rupiah(account['currentBalance']) != item.before) {
      return hold();
    }
    // Compare all new incoming IDs before any POST, even when the net balance
    // is unchanged. A review conflict remains paused until explicit action.
    final check = await pull(rule, active: current);
    if (!current()) return SendResult.interrupted;
    if (check.review > 0 || (await db.held(rule)).isNotEmpty) return hold();
    if ((await queue.pending()).isNotEmpty ||
        await BillCheck.pending(session) != null ||
        !current()) {
      return SendResult.interrupted;
    }
    final command = reviewCommand(
      Line(line.title, line.value, line.category, line.bank, line.at, line.via),
      source: rule.source,
      before: item.before,
      paymentType: _payments[line.via]!,
      categoryId: item.category,
    );
    command['body']['approval'] = {
      'accountName': item.name,
      'categoryName': item.categoryName,
      'categoryKey': category['key'],
    };
    command['local'] = line.id;
    command['approvedName'] = item.name;
    await db.stageCommand(rule, item, line, command, current);
    await restoreDispatch(db, queue);
    if (!current()) return SendResult.interrupted;
    final result = await queue.drain(
      exchange ?? session.exchange,
      retryKey: command['key'],
      active: current,
      link: (id, remote) => db.confirm(owner, id, remote),
    );
    return result.singleOrNull == 'post'
        ? SendResult.sent
        : SendResult.interrupted;
  }
}
