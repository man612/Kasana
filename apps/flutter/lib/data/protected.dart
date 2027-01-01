import 'dart:io';
import 'dart:isolate';
import 'dart:math';

import 'package:drift/native.dart';
import 'package:sqlite3/sqlite3.dart';

import 'ledger.dart';
import 'reviewed.dart';

const _keyName = 'lajur.local.sqlcipher.v1';
const _header = 'SQLite format 3\x00';

void _requireCipher(Database db) {
  if (db.select('PRAGMA cipher_version').isEmpty) {
    throw StateError('SQLCipher tidak tersedia');
  }
}

void _unlock(Database db, String key) {
  _requireCipher(db);
  try {
    db.execute('PRAGMA key = "x\'$key\'"');
    db.select('SELECT count(*) FROM sqlite_master');
  } on SqliteException {
    throw StateError('Kunci buku tidak cocok');
  }
  db.execute('PRAGMA temp_store = MEMORY');
}

// Only the app startup path runs this, before any Drift isolate opens the file.
// Keep the original until the encrypted copy has been independently reopened.
void _convert(String path, String key) {
  final tmp = File('$path.encrypting');
  if (tmp.existsSync()) tmp.deleteSync();
  late final int version;
  final counts = <String, int>{};
  try {
    final source = sqlite3.open(path, mode: OpenMode.readWrite);
    try {
      _requireCipher(source);
      version = source.select('PRAGMA user_version').single.values.first as int;
      if (source.select('PRAGMA journal_mode=DELETE').single.values.first !=
              'delete' ||
          !{1, 2}.contains(version) ||
          source.select('PRAGMA integrity_check').single.values.first != 'ok') {
        throw StateError('Buku lama perlu diperiksa');
      }
      for (final table in [
        'accounts',
        'journal',
        'prefs',
        if (version == 2) 'links',
      ]) {
        counts[table] =
            source.select('SELECT count(*) FROM $table').single.values.first
                as int;
      }
      tmp.createSync(exclusive: true);
      source.execute('ATTACH DATABASE ? AS sealed KEY ?', [
        tmp.path,
        "x'$key'",
      ]);
      source.select("SELECT sqlcipher_export('sealed')");
      source.execute('PRAGMA sealed.user_version = $version');
      source.execute('DETACH DATABASE sealed');
    } finally {
      source.close();
    }
    final copy = sqlite3.open(tmp.path, mode: OpenMode.readOnly);
    try {
      _unlock(copy, key);
      if (copy.select('PRAGMA integrity_check').single.values.first != 'ok' ||
          copy.select('PRAGMA foreign_key_check').isNotEmpty ||
          copy.select('PRAGMA user_version').single.values.first != version ||
          counts.entries.any(
            (e) =>
                copy
                    .select('SELECT count(*) FROM ${e.key}')
                    .single
                    .values
                    .first !=
                e.value,
          )) {
        throw StateError('Salinan terenkripsi tidak cocok');
      }
    } finally {
      copy.close();
    }
    tmp.renameSync(path);
  } on SqliteException {
    // Native errors may include SQL parameters. Never expose them to logs.
    throw StateError('Enkripsi buku gagal');
  } finally {
    if (tmp.existsSync()) tmp.deleteSync();
  }
}

Future<Ledger> openProtected(File file, Vault vault) async {
  final existing = await file.exists() && await file.length() > 0;
  var plain = false;
  if (existing) {
    final stream = await file.open();
    try {
      plain = String.fromCharCodes(await stream.read(16)) == _header;
    } finally {
      await stream.close();
    }
  }
  var saved = await vault.read(_keyName);
  if (saved == null && (!existing || plain)) {
    final random = Random.secure();
    final fresh = List.generate(
      32,
      (_) => random.nextInt(256).toRadixString(16).padLeft(2, '0'),
    ).join();
    await vault.write(_keyName, fresh);
    saved = await vault.read(_keyName);
    if (fresh != saved) throw StateError('Kunci belum tersimpan');
  }
  if (saved == null || !RegExp(r'^[0-9a-f]{64}$').hasMatch(saved)) {
    throw StateError('Kunci buku tidak tersedia');
  }
  final key = saved;
  final path = file.path;
  if (plain) await Isolate.run(() => _convert(path, key));
  return Ledger(
    NativeDatabase.createInBackground(file, setup: (db) => _unlock(db, key)),
  );
}
