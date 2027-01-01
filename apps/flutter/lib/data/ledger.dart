import 'dart:convert';
import 'dart:io';

import 'package:drift/drift.dart';
import 'package:drift/native.dart';

import '../book.dart';

part 'planning_store.dart';
part 'investment_store.dart';
part 'incoming_store.dart';
part 'outgoing_store.dart';

/// One local book per sandbox. Session credentials stay in secure storage.
class Ledger extends GeneratedDatabase {
  Ledger(super.executor);
  Ledger.open(File file) : super(NativeDatabase.createInBackground(file));
  @override
  int get schemaVersion => 9;
  Future<void> _corrections() async {
    // Old copies have no verified remote account. Never infer it from a name.
    await customStatement('ALTER TABLE links ADD COLUMN source TEXT');
    await customStatement('''CREATE TABLE corrections (
      uuid TEXT NOT NULL REFERENCES journal(uuid), changed INTEGER NOT NULL,
      prior_title TEXT NOT NULL, prior_value INTEGER NOT NULL,
      title TEXT NOT NULL, value INTEGER NOT NULL)''');
    await customStatement('CREATE INDEX corrections_line ON corrections(uuid)');
  }

  Future<void> _links() => customStatement(
    'CREATE TABLE links (uuid TEXT PRIMARY KEY REFERENCES journal(uuid), scope TEXT NOT NULL, attempt TEXT NOT NULL UNIQUE, remote TEXT, UNIQUE(scope,remote))',
  );
  @override
  Iterable<TableInfo<Table, Object?>> get allTables => const [];
  @override
  MigrationStrategy get migration => MigrationStrategy(
    onCreate: (_) async {
      await customStatement(
        'CREATE TABLE accounts (id INTEGER PRIMARY KEY, name TEXT NOT NULL UNIQUE COLLATE NOCASE, opening INTEGER NOT NULL CHECK(opening>=0), art INTEGER NOT NULL)',
      );
      await customStatement(
        '''CREATE TABLE journal (
        uuid TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, value INTEGER NOT NULL CHECK(value!=0),
        category INTEGER NOT NULL CHECK(category BETWEEN 0 AND 4), bank INTEGER NOT NULL REFERENCES accounts(id),
        destination INTEGER REFERENCES accounts(id), instant INTEGER NOT NULL, via TEXT NOT NULL,
        CHECK((category=4)=(destination IS NOT NULL)), CHECK(destination!=bank), CHECK((category=3)=(value>0)))''',
      );
      await customStatement('CREATE INDEX journal_time ON journal(instant)');
      await customStatement(
        'CREATE TABLE prefs (name TEXT PRIMARY KEY, value INTEGER NOT NULL)',
      );
      await _links();
      await _corrections();
      await _planningTables();
      await _investments();
      await _incoming();
      await _holds();
      await _outgoingTables();
    },
    onUpgrade: (_, from, to) async {
      if (from < 1 || from > 8 || to != 9) {
        throw StateError('Versi buku belum didukung');
      }
      if (from == 1) {
        await customStatement('DROP INDEX IF EXISTS journal_time');
        await customStatement('CREATE INDEX journal_time ON journal(instant)');
        await _links();
      }
      if (from < 3) await _corrections();
      if (from < 4) await _planningTables();
      if (from < 5) await _investments();
      await _incoming();
      await _holds();
      await _outgoingTables();
      if (from == 8) {
        // A v8 draft never showed a server category name. Do not infer
        // consent by filling it from the next server response.
        await customStatement(
          "ALTER TABLE destinations ADD COLUMN names TEXT NOT NULL DEFAULT '{}'",
        );
        await customStatement(
          'ALTER TABLE approvals ADD COLUMN category_name TEXT',
        );
        await customStatement('UPDATE approvals SET blocked=1');
      }
    },
    beforeOpen: (_) => customStatement('PRAGMA foreign_keys=ON'),
  );
  Future<void> account(int index, Account a) => customStatement(
    'INSERT INTO accounts VALUES (?,?,?,?)',
    [index, a.name, a.opening, a.art],
  );
  Future<void> updateAccount(int index, Account account) async {
    final n = await customUpdate(
      'UPDATE accounts SET name=?,art=? WHERE id=?',
      variables: [
        Variable.withString(account.name),
        Variable.withInt(account.art),
        Variable.withInt(index),
      ],
    );
    if (n != 1) throw StateError('Rekening tidak ditemukan');
  }

  Future<void> record(Line e) => customStatement(
    'INSERT INTO journal VALUES (?,?,?,?,?,?,?,?)',
    _fields(e),
  );
  // Links stay inside the encrypted ledger. A book is paired to one owner
  // on the first approved copy. No account names or list offsets are remote IDs.
  Future<void> _checkScope(String scope) async {
    if (await customSelect(
          'SELECT 1 FROM (SELECT scope FROM links UNION ALL SELECT scope FROM incoming) WHERE scope != ? LIMIT 1',
          variables: [Variable.withString(scope)],
        ).getSingleOrNull() !=
        null) {
      throw StateError('Buku ini terkait ke pengguna lain');
    }
  }

  Future<Set<String>> linked(String scope) async {
    await _checkScope(scope);
    final rows = await customSelect(
      'SELECT uuid FROM links WHERE remote IS NOT NULL',
    ).get();
    return {for (final row in rows) row.read<String>('uuid')};
  }

  Future<String> reserve(
    String scope,
    String id,
    String attempt, {
    String? source,
    Line? expected,
  }) => transaction(() async {
    await _checkScope(scope);
    if (expected != null) {
      if (expected.id != id) throw StateError('Transaksi tidak sesuai');
      await _unchanged(expected);
    }
    await customStatement(
      'INSERT INTO links(uuid,scope,attempt,source) VALUES(?,?,?,?) ON CONFLICT(uuid) DO NOTHING',
      [id, scope, attempt, source],
    );
    final record = await customSelect(
      'SELECT attempt,remote,source FROM links WHERE uuid=? AND scope=?',
      variables: [Variable.withString(id), Variable.withString(scope)],
    ).getSingle();
    if (record.readNullable<String>('source') != source) {
      throw StateError('Rekening tujuan berubah');
    }
    if (record.readNullable<String>('remote') != null) {
      throw StateError('Sudah dikirim');
    }
    await cancelApproval(id);
    return record.read<String>('attempt');
  });
  Future<void> confirm(String scope, String id, String? remote) =>
      transaction(() async {
        await customStatement('DELETE FROM dispatch WHERE scope=? AND uuid=?', [
          scope,
          id,
        ]);
        if (remote == null) {
          await customStatement(
            'DELETE FROM links WHERE uuid=? AND scope=? AND remote IS NULL',
            [id, scope],
          );
          return;
        }
        final n = await customUpdate(
          'UPDATE links SET remote=? WHERE uuid=? AND scope=? AND (remote IS NULL OR remote=?)',
          variables: [
            for (final s in [remote, id, scope, remote]) Variable.withString(s),
          ],
        );
        if (n != 1) throw StateError('Bukti tidak sesuai buku');
        await customStatement(
          'DELETE FROM incoming_holds WHERE remote=? AND revision IN (SELECT revision FROM incoming WHERE scope=?)',
          [remote, scope],
        );
      });
  Future<void> receive(String scope, String remote, Line line, String source) =>
      transaction(() async {
        if (await customSelect(
              '''SELECT 1 FROM incoming_holds h JOIN incoming i ON h.revision=i.revision WHERE i.scope=? AND h.remote=? LIMIT 1''',
              variables: [
                Variable.withString(scope),
                Variable.withString(remote),
              ],
            ).getSingleOrNull() !=
            null) {
          throw StateError('Transaksi mirip perlu diperiksa');
        }
        await record(line);
        await reserve(scope, line.id, line.id, source: source);
        await confirm(scope, line.id, remote);
      });

  // Limit network lookups to confirmed ordinary entries in this exact book.
  // Missing server rows never imply a local deletion.
  Future<Map<String, ({String id, String? source})>> copyLinks(
    String scope,
  ) async {
    final rows = await customSelect(
      '''SELECT l.uuid,l.remote,l.source FROM links l
         JOIN journal j ON j.uuid=l.uuid
         WHERE l.scope=? AND l.remote IS NOT NULL AND j.destination IS NULL
           AND NOT EXISTS (SELECT 1 FROM discarded d WHERE d.uuid=l.uuid)
         ORDER BY j.instant DESC, j.uuid''',
      variables: [Variable.withString(scope)],
    ).get();
    return _linkMap(rows);
  }

  // Bound both the SELECT and its output to the visible server page.
  Future<Map<String, ({String id, String? source})>> matches(
    String scope,
    List<String> ids,
  ) async {
    if (ids.isEmpty) return {};
    final rows = await customSelect(
      'SELECT uuid,remote,source FROM links WHERE scope=? AND remote IN (${List.filled(ids.length, "?").join(",")})',
      variables: [
        for (final key in [scope, ...ids]) Variable.withString(key),
      ],
    ).get();
    return _linkMap(rows);
  }

  Map<String, ({String id, String? source})> _linkMap(List<QueryRow> rows) {
    return {
      for (final r in rows)
        r.read<String>('remote'): (
          id: r.read<String>('uuid'),
          source: r.readNullable<String>('source'),
        ),
    };
  }

  Future<List<({String title, int value, DateTime at})>> history(
    String scope,
    String id,
  ) async {
    final rows = await customSelect(
      '''SELECT prior_title,prior_value,changed FROM corrections c
      JOIN links l ON c.uuid=l.uuid WHERE l.scope=? AND c.uuid=? ORDER BY c.rowid DESC LIMIT 10''',
      variables: [Variable.withString(scope), Variable.withString(id)],
    ).get();
    return [
      for (final r in rows)
        (
          title: r.read<String>('prior_title'),
          value: r.read<int>('prior_value'),
          at: DateTime.fromMicrosecondsSinceEpoch(
            r.read<int>('changed'),
            isUtc: true,
          ),
        ),
    ];
  }

  Future<void> correct(
    String scope,
    String remote,
    String source,
    Line old,
    String title,
    int value,
    DateTime now,
  ) => transaction(() async {
    final n = await customUpdate(
      '''UPDATE journal SET title=?,value=?
      WHERE uuid=? AND title=? AND value=? AND bank=? AND category=? AND instant=? AND via=? AND destination IS NULL
      AND EXISTS(SELECT 1 FROM links WHERE uuid=journal.uuid AND scope=? AND remote=? AND source=?)''',
      variables: [
        Variable.withString(title),
        Variable.withInt(value),
        Variable.withString(old.id),
        Variable.withString(old.title),
        for (final v in [
          old.value,
          old.bank,
          old.category,
          old.at.microsecondsSinceEpoch,
        ])
          Variable.withInt(v),
        for (final key in [old.via, scope, remote, source])
          Variable.withString(key),
      ],
    );
    if (n != 1) throw StateError('Salinan sudah berubah');
    await customStatement('INSERT INTO corrections VALUES (?,?,?,?,?,?)', [
      old.id,
      now.microsecondsSinceEpoch,
      old.title,
      old.value,
      title,
      value,
    ]);
  });

  Future<void> configure(String key, int value) => customStatement(
    'INSERT OR REPLACE INTO prefs VALUES (?,?)',
    [key, value],
  );
  Future<Map<String, int>> preferences() async => {
    for (final r in await customSelect('SELECT * FROM prefs').get())
      r.read<String>('name'): r.read<int>('value'),
  };
  Future<Book> read({DateTime? now}) => transaction(() async {
    final accounts = await customSelect('SELECT * FROM accounts ORDER BY id')
        .get();
    // Keep all projections consistent in a single read transaction. Bound
    // the native result sets while materializing the immutable book.
    const size = 400;
    final lines = <Line>[], trash = <Line>[];
    final discarded = {
      for (final r in await customSelect('SELECT uuid FROM discarded').get())
        r.read<String>('uuid'),
    };
    int? lastInstant;
    int? cursor;
    while (true) {
      final page = await customSelect(
        'SELECT rowid AS seq, * FROM journal '
        '${cursor == null ? "" : "WHERE (instant,rowid)<(?,?) "}'
        'ORDER BY instant DESC, rowid DESC LIMIT $size',
        variables: cursor == null
            ? []
            : [Variable.withInt(lastInstant!), Variable.withInt(cursor)],
      ).get();
      for (final r in page) {
        final e = _line(r);
        (discarded.contains(e.id) ? trash : lines).add(e);
      }
      if (page.length < size) break;
      lastInstant = page.last.read<int>('instant');
      cursor = page.last.read<int>('seq');
    }
    return Book(
      now: now,
      zone: (await preferences())['zone'] ?? 0,
      accounts: [
        for (final r in accounts)
          Account(r.read('name'), r.read('opening'), r.read('art')),
      ],
      lines: lines,
      trash: trash,
      schedules: await _schedules(),
      goals: await _goals(),
      portfolio: await _portfolio(),
    );
  });
}
