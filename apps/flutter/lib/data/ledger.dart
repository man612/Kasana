import 'dart:io';

import 'package:drift/drift.dart';
import 'package:drift/native.dart';

import '../book.dart';

/// One local book per sandbox. Session credentials stay in secure storage.
class Ledger extends GeneratedDatabase {
  Ledger(super.executor);
  Ledger.open(File file) : super(NativeDatabase.createInBackground(file));
  @override
  int get schemaVersion => 2;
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
    },
    onUpgrade: (_, from, to) async {
      if (from != 1 || to != 2) throw StateError('Versi buku belum didukung');
      // Reverse scan on (instant, rowid) resolves ties without a temporary sort.
      await customStatement('DROP INDEX IF EXISTS journal_time');
      await customStatement('CREATE INDEX journal_time ON journal(instant)');
      await _links();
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

  Future<void> record(Line e) =>
      customStatement('INSERT INTO journal VALUES (?,?,?,?,?,?,?,?)', [
        e.id,
        e.title,
        e.value,
        e.category,
        e.bank,
        e.destination,
        e.at.microsecondsSinceEpoch,
        e.via,
      ]);
  // Links stay inside the encrypted ledger. A book is paired to one owner
  // on the first approved copy. No account names or list offsets are remote IDs.
  Future<void> _checkScope(String scope) async {
    if (await customSelect(
          'SELECT 1 FROM links WHERE scope != ? LIMIT 1',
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

  Future<String> reserve(String scope, String id, String attempt) =>
      transaction(() async {
        await _checkScope(scope);
        await customStatement(
          'INSERT INTO links(uuid,scope,attempt) VALUES(?,?,?) ON CONFLICT(uuid) DO NOTHING',
          [id, scope, attempt],
        );
        final record = await customSelect(
          'SELECT attempt,remote FROM links WHERE uuid=? AND scope=?',
          variables: [Variable.withString(id), Variable.withString(scope)],
        ).getSingle();
        if (record.readNullable<String>('remote') != null) {
          throw StateError('Sudah dikirim');
        }
        return record.read<String>('attempt');
      });
  Future<void> confirm(String scope, String id, String? remote) =>
      transaction(() async {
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
      });
  Future<void> receive(String scope, String remote, Line line) =>
      transaction(() async {
        await record(line);
        await reserve(scope, line.id, line.id);
        await confirm(scope, line.id, remote);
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
    final lines = <Line>[];
    int? cursor;
    while (true) {
      final page = await customSelect(
        'SELECT rowid AS seq, * FROM journal '
        '${cursor == null ? "" : "WHERE (instant,rowid)<(?,?) "}'
        'ORDER BY instant DESC, rowid DESC LIMIT $size',
        variables: cursor == null
            ? []
            : [
                Variable.withInt(lines.last.at.microsecondsSinceEpoch),
                Variable.withInt(cursor),
              ],
      ).get();
      for (final r in page) {
        lines.add(
          Line(
            r.read('title'),
            r.read('value'),
            r.read('category'),
            r.read('bank'),
            DateTime.fromMicrosecondsSinceEpoch(r.read('instant'), isUtc: true),
            r.read('via'),
            destination: r.readNullable('destination'),
            id: r.read('uuid'),
          ),
        );
      }
      if (page.length < size) break;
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
    );
  });
}
