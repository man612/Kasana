part of 'ledger.dart';

typedef IncomingEntry = ({String remote, Line line});

class IncomingRule {
  final String scope, source, since, revision;
  final int bank;
  final Map<String, int> mapping;
  IncomingRule(
    this.scope,
    this.source,
    this.bank,
    this.since,
    this.revision,
    Map<String, int> ids,
  ) : mapping = Map.unmodifiable(ids);
}

extension IncomingStore on Ledger {
  Future<void> _incoming() => customStatement(
    '''CREATE TABLE IF NOT EXISTS incoming (
    source TEXT PRIMARY KEY, scope TEXT NOT NULL, bank INTEGER NOT NULL UNIQUE REFERENCES accounts(id),
    since TEXT NOT NULL, revision TEXT NOT NULL UNIQUE, mapping TEXT NOT NULL)''',
  );

  Future<void> _holds() =>
      customStatement('''CREATE TABLE IF NOT EXISTS incoming_holds (
    revision TEXT NOT NULL REFERENCES incoming(revision) ON DELETE CASCADE,
    remote TEXT NOT NULL, PRIMARY KEY(revision,remote))''');

  Future<Set<String>> held(IncomingRule rule) async {
    final rows = await customSelect(
      '''SELECT h.remote FROM incoming_holds h JOIN incoming i ON i.revision=h.revision
      WHERE i.scope=? AND i.revision=?''',
      variables: [
        Variable.withString(rule.scope),
        Variable.withString(rule.revision),
      ],
    ).get();
    return {for (final row in rows) row.read<String>('remote')};
  }

  Future<List<IncomingRule>> rules(String scope) async {
    final rows = await customSelect(
      'SELECT * FROM incoming WHERE scope=? ORDER BY bank',
      variables: [Variable.withString(scope)],
    ).get();
    return [
      for (final r in rows)
        IncomingRule(
          scope,
          r.read('source'),
          r.read('bank'),
          r.read('since'),
          r.read('revision'),
          Map<String, int>.from(jsonDecode(r.read('mapping'))),
        ),
    ];
  }

  Future<void> allow(IncomingRule rule, bool Function() active) =>
      transaction(() async {
        await _checkScope(rule.scope);
        await customStatement(
          'INSERT INTO incoming(source,scope,bank,since,revision,mapping) VALUES(?,?,?,?,?,?)',
          [
            rule.source,
            rule.scope,
            rule.bank,
            rule.since,
            rule.revision,
            jsonEncode(rule.mapping),
          ],
        );
        if (!active()) throw StateError('Izin kedaluwarsa');
      });

  Future<List<String>> incomingPermissions() async => (await customSelect(
    'SELECT revision FROM incoming',
  ).get()).map((r) => r.read<String>('revision')).toList();

  Future<void> stopIncoming(List<String> revisions) => transaction(() async {
    for (final rev in revisions) {
      await customStatement('DELETE FROM incoming WHERE revision=?', [rev]);
    }
  });

  Future<void> revoke(IncomingRule rule) => customStatement(
    'DELETE FROM incoming WHERE scope=? AND revision=?',
    [rule.scope, rule.revision],
  );

  Future<void> _checkRule(IncomingRule rule, bool Function() active) async {
    final allowed = (await rules(rule.scope))
        .where((r) => r.revision == rule.revision)
        .single;
    if (!active() ||
        allowed.source != rule.source ||
        allowed.bank != rule.bank ||
        allowed.since != rule.since ||
        jsonEncode(allowed.mapping) != jsonEncode(rule.mapping) ||
        await customSelect('SELECT 1 FROM links WHERE remote IS NULL LIMIT 1')
                .getSingleOrNull() !=
            null) {
      throw StateError('Izin atau bukti kirim berubah');
    }
  }

  Future<void> receiveBatch(
    IncomingRule rule,
    List<IncomingEntry> rows,
    bool Function() active, {
    Set<String> holds = const {},
  }) => transaction(() async {
    await _checkRule(rule, active);
    final prior = await held(rule);
    for (final remote in holds.difference(prior)) {
      if ((await matches(rule.scope, [remote])).isNotEmpty) {
        throw StateError('Sudah tertaut');
      }
      await customStatement('INSERT INTO incoming_holds VALUES(?,?)', [
        rule.revision,
        remote,
      ]);
    }
    for (final item in rows) {
      if (prior.contains(item.remote) || holds.contains(item.remote)) {
        throw StateError('Perlu keputusan pengguna');
      }
      if (!active() ||
          item.line.bank != rule.bank ||
          !rule.mapping.containsValue(item.line.category)) {
        throw StateError('Salinan dibatalkan');
      }
      await receive(rule.scope, item.remote, item.line, rule.source);
    }
    if (!active()) throw StateError('Salinan dibatalkan');
  });

  // Both choices consume the hold in the same transaction as the unique link.
  Future<void> decide(
    IncomingRule rule,
    IncomingEntry item,
    Line? existing,
    bool Function() active,
  ) => transaction(() async {
    await _checkRule(rule, active);
    if (!(await held(rule)).contains(item.remote) ||
        item.line.bank != rule.bank ||
        !rule.mapping.containsValue(item.line.category)) {
      throw StateError('Periksa ulang salinan');
    }
    await customStatement(
      'DELETE FROM incoming_holds WHERE revision=? AND remote=?',
      [rule.revision, item.remote],
    );
    if (existing == null) {
      await receive(rule.scope, item.remote, item.line, rule.source);
    } else {
      if (existing.transfer ||
          existing.bank != rule.bank ||
          existing.value != item.line.value ||
          await locked(existing.id)) {
        throw StateError('Catatan tidak tersedia');
      }
      await reserve(
        rule.scope,
        existing.id,
        existing.id,
        source: rule.source,
        expected: existing,
      );
      await confirm(rule.scope, existing.id, item.remote);
    }
    if (!active()) throw StateError('Salinan dibatalkan');
  });
}
