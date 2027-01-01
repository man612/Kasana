part of 'bridge.dart';

typedef IncomingResult = ({int added, int review});

class IncomingMatch {
  final IncomingRule rule;
  final Json _row;
  final Line line;
  String get remote => _row['id'];
  IncomingMatch._(this.rule, Json row, this.line)
    : _row = Map.unmodifiable(row);
}

const _supported = ['food', 'transportation', 'shopping', 'income'];

extension Incoming on BookBridge {
  Map<String, int> get incomingCategories => {
    for (final c in server.categories)
      if (_supported.contains(c['key']))
        c['id'] as String: _supported.indexOf(c['key']),
  };

  Future<Json> _feed(String source, {String? since, String? after}) async {
    final owner = server.session.owner;
    if (!server.usable.any((a) => a['id'] == source)) throw const Refusal(403);
    final uri = Uri(
      path: '/transactions/reviewed/incoming',
      queryParameters: {'accountId': source, 'since': ?since, 'after': ?after},
    );
    final page = await server.session.exchange(uri.toString());
    if (scope != owner.scope ||
        page['actor'] != owner.actor ||
        page['accountId'] != source ||
        page['since'] is! String ||
        !DateTime.parse(page['since']).isUtc ||
        (since != null && since != page['since'])) {
      throw const Refusal(502);
    }
    return page;
  }

  Future<void> enableIncoming(
    String source,
    int bank, {
    required bool Function() active,
  }) async {
    final owner = scope;
    final mapping = incomingCategories;
    final seen = book;
    bool current() => active() && owner == scope && identical(book, seen);
    if (!current() ||
        mapping.isEmpty ||
        bank < 0 ||
        bank >= seen.accounts.length) {
      throw const Refusal(422);
    }
    final marker = await _feed(source);
    await db.allow(
      IncomingRule(
        owner,
        source,
        bank,
        marker['since'],
        const Uuid().v4(),
        mapping,
      ),
      current,
    );
  }

  Future<IncomingResult> pull(
    IncomingRule rule, {
    required bool Function() active,
    void Function(List<IncomingMatch>)? onHeld,
    void Function(String local, String remote, String version)? onLinked,
  }) async {
    final seen = book;
    bool current() => active() && scope == rule.scope && identical(seen, book);
    Future<void> check() async {
      if (!current() ||
          (await server.session.queue.pending()).isNotEmpty ||
          await BillCheck.pending(server.session) != null ||
          !(await db.rules(scope)).any((r) => r.revision == rule.revision) ||
          !current()) {
        throw const Refusal(409);
      }
    }

    await check();
    final linked = await db.linked(scope);
    final candidates = <(int, int, int, int)>{};
    for (final e in [...seen.lines, ...seen.trash]) {
      if (linked.contains(e.id)) continue;
      final d = seen.local(e.at);
      if (e.bank == rule.bank) {
        candidates.add((e.value, d.year, d.month, d.day));
      }
      if (e.destination == rule.bank) {
        candidates.add((-e.value, d.year, d.month, d.day));
      }
    }
    final mapping = incomingCategories;
    final rows = <IncomingEntry>[];
    final prior = await db.held(rule);
    final held = <IncomingMatch>[];
    final boundary = DateTime.parse(rule.since);
    String? cursor;
    var review = 0;
    while (true) {
      if (!current()) throw const Refusal(409);
      final page = await _feed(rule.source, since: rule.since, after: cursor);
      final items = rowsOf(page['items']);
      if (items.length > 50 ||
          page['hasNext'] is! bool ||
          (page['hasNext'] && items.length != 50)) {
        throw const Refusal(502);
      }
      final versions = <String, String>{};
      for (final item in items) {
        final id = item['id'] as String;
        if (!Uuid.isValidUUID(fromString: id) ||
            (cursor != null && id.compareTo(cursor) <= 0) ||
            !DateTime.parse(item['createdAt']).isAfter(boundary)) {
          throw const Refusal(502);
        }
        versions[id] = item['reviewVersion'] as String;
        cursor = id;
      }
      final known = await db.matches(scope, versions.keys.toList());
      if (onLinked != null) {
        for (final entry in known.entries) {
          if (entry.value.source == rule.source) {
            onLinked(entry.value.id, entry.key, versions[entry.key]!);
          }
        }
      }
      final ids = versions.keys.where((id) => !known.containsKey(id)).toList();
      if (ids.isNotEmpty) {
        if (!current()) throw const Refusal(409);
        final batch = await _batch(ids);
        for (final id in ids) {
          final row = batch[id];
          if (row == null ||
              row['accountId'] != rule.source ||
              row['reviewVersion'] != versions[id]) {
            throw const Refusal(409);
          }
          final index = rule.mapping[row['categoryId']];
          if (index == null ||
              index != mapping[row['categoryId']] ||
              !eligible(row) ||
              (row['transactionType'] == 'income') != (index == 3)) {
            review++;
            continue;
          }
          final line = _newLine(row, rule.bank, index);
          final d = seen.local(line.at);
          if (line.at.isAfter(local.workspace.clock().toUtc())) {
            review++;
            continue;
          }
          if (prior.contains(id) ||
              candidates.contains((line.value, d.year, d.month, d.day))) {
            held.add(IncomingMatch._(rule, row, line));
            review++;
            continue;
          }
          rows.add((remote: id, line: line));
        }
      }
      if (!page['hasNext']) break;
    }
    await check();
    final holds = {for (final match in held) match.remote}..removeAll(prior);
    if (rows.isNotEmpty || holds.isNotEmpty) {
      await local.receiveBatch(seen, rule, rows, active, holds: holds);
    }
    if (active() && scope == rule.scope) {
      final source = server.account(rule.source);
      final mapped = incomingCategories;
      final names = <String, String>{};
      for (final c in server.categories) {
        final id = c['id'] as String;
        final name = c['name'];
        if (mapped.containsKey(id) &&
            mapped[id] == rule.mapping[id] &&
            name is String &&
            name.trim().isNotEmpty &&
            name.length <= 255) {
          names[id] = name;
        }
      }
      await db.rememberTarget(
        rule,
        source['name'],
        rupiah(source['currentBalance']),
        names,
      );
    }
    onHeld?.call(List.unmodifiable(held));
    return (added: rows.length, review: review);
  }

  Future<List<Line>> candidatesFor(IncomingMatch match, Book seen) async {
    if (scope != match.rule.scope || !identical(seen, book)) {
      throw const Refusal(409);
    }
    final linked = await db.linked(scope);
    return [
      for (final entry in seen.lines)
        if (!entry.transfer &&
            entry.bank == match.rule.bank &&
            entry.value == match.line.value &&
            seen.date(entry) == seen.date(match.line) &&
            !linked.contains(entry.id) &&
            !seen.scheduledEntries.contains(entry.id))
          entry,
    ];
  }

  // Match on exact remote version and an explicitly selected local UUID.
  // Never infer identity from a date, title or amount.
  Future<void> resolveMatch(
    IncomingMatch match,
    Book seen, {
    required Line? existing,
    required bool Function() active,
  }) async {
    final rule = match.rule;
    bool current() => active() && scope == rule.scope && identical(seen, book);
    Future<void> check() async {
      if (!current() ||
          (await server.session.queue.pending()).isNotEmpty ||
          await BillCheck.pending(server.session) != null ||
          !(await db.held(rule)).contains(match.remote) ||
          !current()) {
        throw const Refusal(409);
      }
    }

    await check();
    if (existing != null &&
        !(await candidatesFor(match, seen)).contains(existing)) {
      throw const Refusal(409);
    }
    final fresh = BookBridge(local, await ServerBook.load(server.session));
    if (!current() ||
        fresh.incomingCategories[match._row['categoryId']] !=
            match.line.category) {
      throw const Refusal(409);
    }
    final verified = await fresh._verified(match._row, match.remote);
    if (verified['accountId'] != rule.source ||
        rule.mapping[verified['categoryId']] != match.line.category) {
      throw const Refusal(409);
    }
    await check();
    await local.decideIncoming(
      seen,
      rule,
      (remote: match.remote, line: match.line),
      existing,
      current,
    );
  }
}
