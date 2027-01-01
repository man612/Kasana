import 'dart:io';
import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/book.dart';
import 'package:lajur/data/ledger.dart';
import 'package:lajur/data/protected.dart';

import 'reviewed_test.dart' show Memory;

void main() {
  test(
    'Izin keluar v8 ditahan sampai pengguna meninjau nama kategori',
    () async {
      final dir = await Directory.systemTemp.createTemp();
      addTearDown(() => dir.delete(recursive: true));
      final file = File('${dir.path}/versi8.db');
      final vault = Memory();
      final db = await openProtected(file, vault);
      await db.account(0, const Account('Utama', 10000, 0));
      final rule = IncomingRule(
        'pemilik',
        'asal',
        0,
        '2026-01-01T00:00:00Z',
        'izin',
        {'makan': 0},
      );
      await db.allow(rule, () => true);
      final row = Line('Pagi', -3000, 0, 0, DateTime.utc(2026, 1, 3), 'Tunai');
      await db.record(row);
      await db.customStatement(
        'ALTER TABLE approvals DROP COLUMN category_name',
      );
      await db.customStatement('ALTER TABLE destinations DROP COLUMN names');
      await db.customStatement(
        "INSERT INTO destinations VALUES ('izin','Harian',20000)",
      );
      await db.customStatement(
        "INSERT INTO approvals VALUES (?, 'izin','Harian','makan',20000,0)",
        [row.id],
      );
      await db.customStatement('PRAGMA user_version=8');
      await db.close();
      final migrated = await openProtected(file, vault);
      addTearDown(migrated.close);
      final prior = (await migrated.approvals(rule.scope)).single;
      expect(prior.id, row.id);
      expect(prior.blocked, true);
      expect(prior.categoryName, isNull);
      await migrated.rememberTarget(rule, 'Harian', 20000, {
        'makan': 'Berubah',
      });
      expect(await migrated.targets(rule.scope), isEmpty);
      await migrated.cancelApproval(row.id);
      expect(
        (await migrated.targets(rule.scope)).single.categoryNames[0],
        'Berubah',
      );
      expect((await migrated.read()).total, 7000);
    },
  );
  test(
    'SQLCipher v7 mempertahankan izin masuk tanpa memberi izin keluar',
    () async {
      final dir = await Directory.systemTemp.createTemp();
      addTearDown(() => dir.delete(recursive: true));
      final file = File('${dir.path}/versi7.db');
      final vault = Memory();
      final db = await openProtected(file, vault);
      await db.account(0, const Account('Saku', 10000, 0));
      final rule = IncomingRule(
        'pemilik',
        'asal',
        0,
        '2026-01-01T00:00:00Z',
        'izin',
        {'makan': 0},
      );
      await db.allow(rule, () => true);
      await db.receiveBatch(rule, [], () => true, holds: {'cek'});
      for (final table in ['dispatch', 'approvals', 'destinations']) {
        await db.customStatement('DROP TABLE $table');
      }
      await db.customStatement('PRAGMA user_version=7');
      await db.close();
      final migrated = await openProtected(file, vault);
      addTearDown(migrated.close);
      expect((await migrated.rules('pemilik')).single.revision, rule.revision);
      expect(await migrated.held(rule), {'cek'});
      expect(await migrated.targets('pemilik'), isEmpty);
      expect(await migrated.approvals('pemilik'), isEmpty);
      expect(await migrated.prepared('pemilik'), isNull);
      expect((await migrated.read()).total, 10000);
    },
  );
  test(
    'SQLCipher v6 mempertahankan izin tanpa menciptakan entri tertahan',
    () async {
      final dir = await Directory.systemTemp.createTemp();
      addTearDown(() => dir.delete(recursive: true));
      final file = File('${dir.path}/versi6.db');
      final vault = Memory();
      final db = await openProtected(file, vault);
      await db.account(0, const Account('Saku', 10000, 0));
      final rule = IncomingRule(
        'pemilik',
        'asal',
        0,
        '2026-01-01T00:00:00Z',
        'izin',
        {'makan': 0},
      );
      await db.allow(rule, () => true);
      await db.customStatement('DROP TABLE incoming_holds');
      await db.customStatement('PRAGMA user_version=6');
      await db.close();
      final migrated = await openProtected(file, vault);
      addTearDown(migrated.close);
      expect((await migrated.rules('pemilik')).single.revision, rule.revision);
      expect(await migrated.held(rule), isEmpty);
      expect((await migrated.read()).total, 10000);
    },
  );
  test('SQLCipher v5 menjaga tautan dan tidak memberi izin otomatis', () async {
    final dir = await Directory.systemTemp.createTemp();
    addTearDown(() => dir.delete(recursive: true));
    final file = File('${dir.path}/versi5.db');
    final vault = Memory();
    final db = await openProtected(file, vault);
    await db.account(0, const Account('Saku', 10000, 0));
    final old = Line('Tertaut', -1500, 0, 0, DateTime.now().toUtc(), 'Tunai');
    await db.receive('pemilik', 'lama', old, 'asal');
    await db.customStatement('DROP TABLE incoming_holds');
    await db.customStatement('DROP TABLE incoming');
    await db.customStatement('PRAGMA user_version=5');
    await db.close();
    final migrated = await openProtected(file, vault);
    addTearDown(migrated.close);
    expect(await migrated.incomingPermissions(), isEmpty);
    expect((await migrated.read()).total, 8500);
    expect((await migrated.copyLinks('pemilik'))['lama']?.id, old.id);
    await expectLater(
      migrated.allow(
        IncomingRule('asing', 'asal', 0, '2026-01-01T00:00:00Z', 'r', {
          'makan': 0,
        }),
        () => true,
      ),
      throwsStateError,
    );
    expect(await migrated.incomingPermissions(), isEmpty);
  });
  for (final legacy in [false, true]) {
    test(
      'SQLCipher · buka ulang, kehilangan kunci dan integritas · migrasi $legacy',
      () async {
        final dir = await Directory.systemTemp.createTemp();
        addTearDown(() => dir.delete(recursive: true));
        final file = File('${dir.path}/buku.db');
        final vault = Memory();
        final first = legacy
            ? Ledger.open(file)
            : await openProtected(file, vault);
        await first.account(0, const Account('Saku Rahasia', 50000, 0));
        await first.record(Line('Pagi', -1234, 0, 0, DateTime.now(), 'Tunai'));
        await first.configure('private', 1);
        if (legacy) {
          // Recreate the pre-encryption schema for this synthetic fixture only.
          await first.customStatement('DROP TABLE corrections');
          await first.customStatement('DROP TABLE links');
          await first.customStatement('PRAGMA user_version=1');
        }
        await first.close();
        final db = await openProtected(file, vault);
        expect((await db.read()).total, 48766);
        expect(await db.linked('fixture'), isEmpty);
        expect((await db.preferences())['private'], 1);
        await db.close();
        final bytes = await file.readAsBytes();
        expect(latin1.decode(bytes), isNot(contains('SQLite format 3')));
        expect(latin1.decode(bytes), isNot(contains('Saku Rahasia')));
        final empty = Memory();
        await expectLater(openProtected(file, empty), throwsStateError);
        expect(empty.data, isEmpty);
        expect(await file.readAsBytes(), bytes);
        final again = await openProtected(file, vault);
        expect((await again.read()).lines.single.title, 'Pagi');
        await again.close();
      },
    );
  }
  test(
    'Migrasi buku v2 mempertahankan tautan dan menolak asal tanpa bukti',
    () async {
      final dir = await Directory.systemTemp.createTemp();
      addTearDown(() => dir.delete(recursive: true));
      final file = File('${dir.path}/versi2.db');
      final vault = Memory();
      final db = await openProtected(file, vault);
      await db.account(0, const Account('Saku', 5000, 0));
      final line = Line('Lama', -1000, 0, 0, DateTime.now().toUtc(), 'Tunai');
      await db.receive('pemilik', 'id', line, 'asal');
      await db.customStatement('DROP TABLE corrections');
      await db.customStatement('ALTER TABLE links DROP COLUMN source');
      await db.customStatement('PRAGMA user_version=2');
      await db.close();
      final next = await openProtected(file, vault);
      addTearDown(next.close);
      expect((await next.matches('pemilik', ['id']))['id'], (
        id: line.id,
        source: null,
      ));
      expect(await next.matches('lain', ['id']), isEmpty);
      await expectLater(
        next.correct(
          'pemilik',
          'id',
          'asal',
          line,
          'Baru',
          -2000,
          DateTime.now(),
        ),
        throwsStateError,
      );
      expect((await next.read()).total, 4000);
      expect(await next.history('pemilik', line.id), isEmpty);
    },
  );
  test('Batas halaman dengan waktu sama dan reservasi bersamaan', () async {
    final dir = await Directory.systemTemp.createTemp();
    addTearDown(() => dir.delete(recursive: true));
    final db = await openProtected(File('${dir.path}/buku.db'), Memory());
    addTearDown(db.close);
    await db.account(0, const Account('Kas', 10000, 0));
    await db.customStatement("""WITH RECURSIVE n(x) AS (
      VALUES(1) UNION ALL SELECT x+1 FROM n WHERE x<10000)
      INSERT INTO journal SELECT 'id-'||x,'Kopi',-1,0,0,NULL,
      CASE WHEN x<=7000 THEN 10 ELSE 20 END,'Tunai' FROM n""");
    final saved = await db.read();
    expect(saved.total, 0);
    expect(saved.lines.map((l) => l.id), [
      for (int i = 10000; i >= 1; i--) 'id-$i',
    ]);
    final commands = await Future.wait([
      db.reserve('owner', 'id-1', 'a'),
      db.reserve('owner', 'id-1', 'b'),
    ]);
    expect(commands.toSet(), hasLength(1));
    await db.confirm('owner', 'id-1', 'receipt');
    await db.confirm('owner', 'id-1', 'receipt');
    await expectLater(db.reserve('owner', 'id-1', 'c'), throwsStateError);
    await expectLater(db.linked('other'), throwsStateError);
    await expectLater(
      db.confirm('owner', 'id-1', 'different'),
      throwsStateError,
    );
  });
  test('File asing tetap utuh', () async {
    final dir = await Directory.systemTemp.createTemp();
    addTearDown(() => dir.delete(recursive: true));
    final file = File('${dir.path}/lama.db');
    const invalid = 'SQLite format 3\x00file tidak lengkap';
    await file.writeAsString(invalid);
    await expectLater(openProtected(file, Memory()), throwsA(anything));
    expect(await file.readAsString(), invalid);
  });
}
