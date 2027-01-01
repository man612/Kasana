part of 'ledger.dart';

extension PlanningStore on Ledger {
  Future<void> _planningTables() async {
    for (final sql in [
      '''CREATE TABLE IF NOT EXISTS schedules (
        id TEXT PRIMARY KEY NOT NULL, title TEXT NOT NULL, value INTEGER NOT NULL CHECK(value!=0),
        category INTEGER NOT NULL, bank INTEGER NOT NULL REFERENCES accounts(id),
        destination INTEGER REFERENCES accounts(id), instant INTEGER NOT NULL, via TEXT NOT NULL,
        frequency TEXT NOT NULL, cycle INTEGER NOT NULL DEFAULT 0, stopped INTEGER NOT NULL DEFAULT 0)''',
      '''CREATE TABLE IF NOT EXISTS occurrences (
        plan TEXT NOT NULL REFERENCES schedules(id), cycle INTEGER NOT NULL, due INTEGER NOT NULL,
        resolved INTEGER NOT NULL, entry TEXT UNIQUE REFERENCES journal(uuid), PRIMARY KEY(plan,cycle))''',
      '''CREATE TABLE IF NOT EXISTS goals (
        id TEXT PRIMARY KEY NOT NULL, name TEXT NOT NULL, target INTEGER NOT NULL CHECK(target>0),
        revision INTEGER NOT NULL)''',
      '''CREATE TABLE IF NOT EXISTS allocations (
        goal TEXT NOT NULL REFERENCES goals(id) ON DELETE CASCADE,
        bank INTEGER NOT NULL REFERENCES accounts(id), percent INTEGER NOT NULL CHECK(percent BETWEEN 1 AND 100),
        PRIMARY KEY(goal,bank))''',
      '''CREATE TABLE IF NOT EXISTS discarded (
        uuid TEXT PRIMARY KEY NOT NULL REFERENCES journal(uuid), removed INTEGER NOT NULL)''',
      '''CREATE TABLE IF NOT EXISTS local_changes (
        uuid TEXT NOT NULL REFERENCES journal(uuid), changed INTEGER NOT NULL, action TEXT NOT NULL,
        title TEXT NOT NULL, value INTEGER NOT NULL, category INTEGER NOT NULL, bank INTEGER NOT NULL,
        destination INTEGER, instant INTEGER NOT NULL, via TEXT NOT NULL)''',
      'CREATE INDEX IF NOT EXISTS change_line ON local_changes(uuid)',
    ]) {
      await customStatement(sql);
    }
  }

  Future<void> addSchedule(Schedule s) => customStatement(
    'INSERT INTO schedules(id,title,value,category,bank,destination,instant,via,frequency) VALUES (?,?,?,?,?,?,?,?,?)',
    [..._fields(s.template), s.interval.name],
  );

  Future<void> resolve(Schedule before, Schedule after, Line? entry) =>
      transaction(() async {
        final count = await customUpdate(
          'UPDATE schedules SET cycle=?,stopped=? WHERE id=? AND cycle=? AND stopped=0',
          variables: [
            Variable.withInt(after.history.length),
            Variable.withInt(after.stopped ? 1 : 0),
            Variable.withString(before.id),
            Variable.withInt(before.history.length),
          ],
        );
        if (count != 1) throw StateError('Periode sudah ditangani');
        if (after.stopped) return;
        if (entry != null) await record(entry);
        final event = after.history.last;
        await customStatement('INSERT INTO occurrences VALUES (?,?,?,?,?)', [
          before.id,
          before.history.length,
          event.due.microsecondsSinceEpoch,
          event.resolved.microsecondsSinceEpoch,
          entry?.id,
        ]);
      });

  Future<List<Schedule>> _schedules() async {
    final events = <String, List<Resolution>>{};
    for (final row in await customSelect(
      '''SELECT o.*, j.value FROM occurrences o
        LEFT JOIN journal j ON j.uuid=o.entry ORDER BY o.plan,o.cycle''',
    ).get()) {
      final history = events.putIfAbsent(row.read<String>('plan'), () => []);
      if (row.read<int>('cycle') != history.length) {
        throw StateError('Urutan periode tidak cocok');
      }
      history.add((
        due: _instant(row, 'due'),
        resolved: _instant(row, 'resolved'),
        entry: row.readNullable<String>('entry'),
        value: row.readNullable<int>('value'),
      ));
    }
    final list = <Schedule>[];
    for (final row in await customSelect(
      'SELECT * FROM schedules ORDER BY rowid',
    ).get()) {
      final template = _line(row, key: 'id');
      final plan = Schedule(
        template,
        IntervalPlan.values.byName(row.read('frequency')),
        stopped: row.read<int>('stopped') == 1,
        history: events[template.id] ?? [],
      );
      if (plan.history.length != row.read<int>('cycle')) {
        throw StateError('Periode tidak lengkap');
      }
      list.add(plan);
    }
    return list;
  }

  Future<List<SavingsGoal>> _goals() async {
    final shares = <String, Map<int, int>>{};
    for (final row in await customSelect('SELECT * FROM allocations').get()) {
      shares.putIfAbsent(row.read<String>('goal'), () => {})[row.read<int>(
        'bank',
      )] = row.read(
        'percent',
      );
    }
    return [
      for (final r in await customSelect(
        'SELECT * FROM goals ORDER BY rowid',
      ).get())
        SavingsGoal(
          r.read('name'),
          r.read('target'),
          shares[r.read<String>('id')] ?? {},
          id: r.read('id'),
          revision: r.read('revision'),
        ),
    ];
  }

  Future<void> changeGoal(SavingsGoal? old, SavingsGoal? next) =>
      transaction(() async {
        if (old != null) {
          final count = await customUpdate(
            'DELETE FROM goals WHERE id=? AND revision=?',
            variables: [
              Variable.withString(old.id),
              Variable.withInt(old.revision),
            ],
          );
          if (count != 1) throw StateError('Target sudah berubah');
        }
        if (next == null) return;
        await customStatement('INSERT INTO goals VALUES (?,?,?,?)', [
          next.id,
          next.name,
          next.target,
          next.revision,
        ]);
        for (final e in next.shares.entries) {
          await customStatement('INSERT INTO allocations VALUES (?,?,?)', [
            next.id,
            e.key,
            e.value,
          ]);
          final used = await customSelect(
            'SELECT SUM(percent) AS total FROM allocations WHERE bank=?',
            variables: [Variable.withInt(e.key)],
          ).getSingle();
          if (used.read<int>('total') > 100) {
            throw StateError('Porsi melebihi saldo');
          }
        }
      });

  Future<void> _unchanged(Line old, {bool discarded = false}) async {
    final row = await customSelect(
      '''SELECT * FROM journal WHERE uuid=? AND
      EXISTS(SELECT 1 FROM discarded d WHERE d.uuid=journal.uuid)=?''',
      variables: [
        Variable.withString(old.id),
        Variable.withInt(discarded ? 1 : 0),
      ],
    ).getSingleOrNull();
    if (row == null) throw StateError('Transaksi tidak tersedia');
    final original = _fields(old), actual = _fields(_line(row));
    for (final (i, v) in original.indexed) {
      if (v != actual[i]) throw StateError('Transaksi sudah berubah');
    }
  }

  Future<bool> locked(String id) async =>
      (await customSelect(
        'SELECT 1 FROM links WHERE uuid=? UNION ALL SELECT 1 FROM occurrences WHERE entry=? LIMIT 1',
        variables: [Variable.withString(id), Variable.withString(id)],
      ).getSingleOrNull()) !=
      null;

  Future<void> revise(
    Line old,
    Line? replacement,
    DateTime now, {
    required bool restore,
  }) => transaction(() async {
    await _unchanged(old, discarded: restore);
    if (await locked(old.id)) throw StateError('Transaksi terhubung');
    await cancelApproval(old.id);
    await customStatement(
      'INSERT INTO local_changes VALUES (?,?,?,?,?,?,?,?,?,?)',
      [
        old.id,
        now.microsecondsSinceEpoch,
        restore
            ? 'Dipulihkan'
            : replacement == null
            ? 'Dibuang'
            : 'Diubah',
        ..._fields(old).skip(1),
      ],
    );
    if (restore) {
      await customStatement('DELETE FROM discarded WHERE uuid=?', [old.id]);
    } else if (replacement == null) {
      await customStatement('INSERT INTO discarded VALUES (?,?)', [
        old.id,
        now.microsecondsSinceEpoch,
      ]);
    } else {
      await customStatement(
        'UPDATE journal SET title=?,value=?,category=?,bank=?,destination=?,instant=?,via=? WHERE uuid=?',
        [..._fields(replacement).skip(1), old.id],
      );
    }
  });

  Future<List<({String action, DateTime at, Line before})>> localHistory(
    String id,
  ) async => [
    for (final r in await customSelect(
      'SELECT * FROM local_changes WHERE uuid=? ORDER BY rowid DESC LIMIT 30',
      variables: [Variable.withString(id)],
    ).get())
      (
        action: r.read<String>('action'),
        at: _instant(r, 'changed'),
        before: _line(r),
      ),
  ];
}

List<Object?> _fields(Line e) => [
  e.id,
  e.title,
  e.value,
  e.category,
  e.bank,
  e.destination,
  e.at.microsecondsSinceEpoch,
  e.via,
];
DateTime _instant(QueryRow r, String name) =>
    DateTime.fromMicrosecondsSinceEpoch(r.read<int>(name), isUtc: true);
Line _line(QueryRow r, {String key = 'uuid'}) => Line(
  r.read('title'),
  r.read('value'),
  r.read('category'),
  r.read('bank'),
  _instant(r, 'instant'),
  r.read('via'),
  destination: r.readNullable('destination'),
  id: r.read(key),
);
