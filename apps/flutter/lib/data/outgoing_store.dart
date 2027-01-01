part of 'ledger.dart';

typedef ApprovedPost = ({
  String id,
  String revision,
  String name,
  String category,
  String? categoryName,
  int before,
  bool blocked,
});

extension OutgoingStore on Ledger {
  Future<void> _outgoingTables() async {
    await customStatement(
      '''CREATE TABLE IF NOT EXISTS destinations(
      revision TEXT PRIMARY KEY REFERENCES incoming(revision) ON DELETE CASCADE,
      name TEXT NOT NULL,balance INTEGER NOT NULL,names TEXT NOT NULL DEFAULT '{}')''',
    );
    await customStatement(
      '''CREATE TABLE IF NOT EXISTS approvals(
      uuid TEXT PRIMARY KEY REFERENCES journal(uuid),
      revision TEXT NOT NULL REFERENCES destinations(revision) ON DELETE CASCADE,
      name TEXT NOT NULL,category TEXT NOT NULL,prior INTEGER NOT NULL,blocked INTEGER NOT NULL DEFAULT 0,category_name TEXT)''',
    );
    // Stored separately from revocable approvals. Once dispatched, only a
    // verified remote outcome can release this reservation.
    await customStatement(
      '''CREATE TABLE IF NOT EXISTS dispatch(
      scope TEXT PRIMARY KEY,uuid TEXT NOT NULL UNIQUE REFERENCES journal(uuid),command TEXT NOT NULL)''',
    );
  }

  Future<void> rememberTarget(
    IncomingRule rule,
    String name,
    int balance,
    Map<String, String> names,
  ) => customStatement(
    '''INSERT INTO destinations(revision,name,balance,names)
    SELECT revision,?,?,? FROM incoming WHERE revision=? AND scope=? AND source=?
    ON CONFLICT(revision) DO UPDATE SET name=excluded.name,balance=excluded.balance,names=excluded.names''',
    [name, balance, jsonEncode(names), rule.revision, rule.scope, rule.source],
  );

  Future<List<SendTarget>> targets(String scope) async {
    final result = <SendTarget>[];
    final links = await rules(scope);
    for (final link in links) {
      final snapshot = await customSelect(
        '''SELECT d.name,d.balance,d.names FROM destinations d
         WHERE d.revision=? AND NOT EXISTS(SELECT 1 FROM links WHERE remote IS NULL)''',
        variables: [Variable.withString(link.revision)],
      ).getSingleOrNull();
      if (snapshot == null) continue;
      final names = Map<String, String>.from(
        jsonDecode(snapshot.read<String>('names')),
      );
      // Removing a queued approval invalidates any later projections. Never
      // show an inferred destination balance until that chain is resolved.
      final planned = await customSelect(
        '''SELECT a.name,a.prior,a.blocked,a.category,a.category_name,j.value FROM approvals a
           JOIN journal j ON a.uuid=j.uuid WHERE a.revision=? ORDER BY a.rowid''',
        variables: [Variable.withString(link.revision)],
      ).get();
      var projected = snapshot.read<int>('balance');
      var consistent = true;
      for (final item in planned) {
        if (item.read<int>('blocked') != 0 ||
            item.read<int>('prior') != projected ||
            item.readNullable<String>('category_name') !=
                names[item.read<String>('category')] ||
            item.read<String>('name') != snapshot.read<String>('name')) {
          consistent = false;
          break;
        }
        projected += item.read<int>('value');
      }
      if (!consistent) continue;
      final mapping = <int, String>{};
      for (final key in link.mapping.values.toSet()) {
        final ids = link.mapping.entries.where((e) => e.value == key);
        if (ids.length == 1 && names.containsKey(ids.single.key)) {
          mapping[key] = ids.single.key;
        }
      }
      if (mapping.isEmpty) continue;
      result.add(
        SendTarget(
          scope,
          link.revision,
          snapshot.read('name'),
          link.source,
          link.bank,
          projected,
          mapping,
          {for (final entry in mapping.entries) entry.key: names[entry.value]!},
        ),
      );
    }
    return result;
  }

  Future<void> recordApproved(Line line, SendTarget target) =>
      transaction(() async {
        final saved = (await targets(target.scope))
            .singleWhere((t) => t.revision == target.revision);
        final category = saved.categories[line.category];
        final categoryName = saved.categoryNames[line.category];
        if (category == null ||
            categoryName == null ||
            categoryName != target.categoryNames[line.category] ||
            line.transfer ||
            saved.bank != line.bank ||
            saved.name != target.name ||
            saved.source != target.source ||
            saved.balance != target.balance ||
            category != target.categories[line.category] ||
            line.title.length > 1000) {
          throw StateError('Tujuan berubah');
        }
        await record(line);
        await customStatement(
          'INSERT INTO approvals(uuid,revision,name,category,prior,category_name) VALUES(?,?,?,?,?,?)',
          [
            line.id,
            target.revision,
            target.name,
            category,
            target.balance,
            categoryName,
          ],
        );
      });

  Future<List<ApprovedPost>> approvals(String scope) async {
    final rows = await customSelect(
      '''SELECT a.* FROM approvals a JOIN incoming i ON a.revision=i.revision
      WHERE i.scope=? ORDER BY a.rowid''',
      variables: [Variable.withString(scope)],
    ).get();
    return [
      for (final row in rows)
        (
          id: row.read<String>('uuid'),
          revision: row.read<String>('revision'),
          name: row.read<String>('name'),
          category: row.read<String>('category'),
          categoryName: row.readNullable<String>('category_name'),
          before: row.read<int>('prior'),
          blocked: row.read<int>('blocked') != 0,
        ),
    ];
  }

  Future<void> pauseApproval(String id) =>
      customStatement('UPDATE approvals SET blocked=1 WHERE uuid=?', [id]);

  Future<void> cancelApproval(String id) =>
      customStatement('DELETE FROM approvals WHERE uuid=?', [id]);

  Future<Map<String, dynamic>?> prepared(String scope) async {
    final row = await customSelect(
      'SELECT command FROM dispatch WHERE scope=?',
      variables: [Variable.withString(scope)],
    ).getSingleOrNull();
    return row == null ? null : jsonDecode(row.read('command'));
  }

  Future<void> stageCommand(
    IncomingRule rule,
    ApprovedPost approved,
    Line line,
    Map<String, dynamic> command,
    bool Function() active,
  ) => transaction(() async {
    await _checkRule(rule, active);
    if (approved.blocked ||
        !(await approvals(rule.scope)).contains(approved) ||
        line.id != approved.id ||
        approved.revision != rule.revision ||
        rule.bank != line.bank ||
        line.transfer ||
        line.category != rule.mapping[approved.category] ||
        await locked(line.id) ||
        (await held(rule)).isNotEmpty) {
      throw StateError('Periksa transaksi lagi');
    }
    final key = command['key'] as String;
    final reserved = await reserve(
      rule.scope,
      line.id,
      key,
      source: rule.source,
      expected: line,
    );
    if (reserved != key) throw StateError('Sudah diantrekan');
    await customStatement('INSERT INTO dispatch VALUES(?,?,?)', [
      rule.scope,
      line.id,
      jsonEncode(command),
    ]);
    if (!active()) throw StateError('Pengiriman dijeda');
  });
}
