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

  Future<void> receiveBatch(
    IncomingRule rule,
    List<IncomingEntry> rows,
    bool Function() active,
  ) => transaction(() async {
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
    for (final item in rows) {
      if (!active() ||
          item.line.bank != allowed.bank ||
          !allowed.mapping.containsValue(item.line.category)) {
        throw StateError('Salinan dibatalkan');
      }
      await receive(allowed.scope, item.remote, item.line, allowed.source);
    }
    if (!active()) throw StateError('Salinan dibatalkan');
  });
}
