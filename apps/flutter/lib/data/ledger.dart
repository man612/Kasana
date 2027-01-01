import 'dart:io';

import 'package:drift/drift.dart';
import 'package:drift/native.dart';

import '../book.dart';

/// One isolated local book per sandbox. No server credentials or imported data.
class Ledger extends GeneratedDatabase {
  Ledger(super.executor);
  Ledger.open(File file) : super(NativeDatabase.createInBackground(file));
  @override
  int get schemaVersion => 1;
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
      await customStatement(
        'CREATE INDEX journal_time ON journal(instant DESC)',
      );
      await customStatement(
        'CREATE TABLE prefs (name TEXT PRIMARY KEY, value INTEGER NOT NULL)',
      );
    },
    beforeOpen: (_) => customStatement('PRAGMA foreign_keys=ON'),
  );
  Future<void> account(int index, Account a) => customStatement(
    'INSERT INTO accounts VALUES (?,?,?,?)',
    [index, a.name, a.opening, a.art],
  );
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
    final lines = await customSelect(
      'SELECT * FROM journal ORDER BY instant DESC, rowid DESC',
    ).get();
    return Book(
      now: now,
      zone: (await preferences())['zone'] ?? 0,
      accounts: [
        for (final r in accounts)
          Account(r.read('name'), r.read('opening'), r.read('art')),
      ],
      lines: [
        for (final r in lines)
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
      ],
    );
  });
}
