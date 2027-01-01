import 'dart:io';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/book.dart';
import 'package:lajur/controller.dart';
import 'package:lajur/data/ledger.dart';
import 'package:lajur/data/protected.dart';

import 'reviewed_test.dart' show Memory;

const trades = '''a;2027-01-01;Dana A;Beli;2,5;10000;100
b;2027-01-02;DANA A;Beli;1,5;12000;100
c;2027-01-02;Dana A;Jual;1;15000;200
d;2027-01-03;Dana A;Hasil;0;1200;100
e;2027-01-04;Dana A;Harga;0;16000;0''';

void main() {
  final day = DateTime.utc(2027, 1, 4);
  const empty = Portfolio.empty();
  test('Harga rata-rata, biaya, hasil, pelepasan dan ekspor ulang', () {
    final p = empty.append(parseTrades(trades), day);
    expect(p.holdings.keys, ['DANA A']);
    expect(p.holdings.values.single.units, 3000000);
    expect(p.value, 48000);
    expect(p.cost, 32400);
    expect(p.income, 1100);
    expect(p.realized, 4000);
    expect(p.gain, 20700);
    expect(empty.append(parseTrades(p.csv), day).csv, p.csv);
    final closed = p.append(
      parseTrades('f;2027-01-04;DANA A;Jual;3;9000;100'),
      day,
    );
    expect(closed.value, 0);
    expect(closed.cost, 0);
    expect(closed.realized, -1500);
    expect(closed.gain, -400);
    expect(closed.cancel(closed.records.last).csv, p.csv);
    expect(() => p.cancel(p.records.first), throwsStateError);
  });

  test('Enam desimal dan pembulatan rupiah tanpa kehilangan presisi', () {
    expect(showUnits(parseUnits('999999999.999999')), '999999999,999999');
    expect(showUnits(parseUnits('0.000001')), '0,000001');
    final p = empty.append(
      parseTrades('a;2027-01-04;A;Beli;0,000001;500000;0'),
      day,
    );
    expect(p.value, 1);
    final big = empty.append(
      parseTrades('a;2027-01-04;A;Beli;999999999,999999;999;0'),
      day,
    );
    expect(big.value, 999000000000);
    final rows = parseTrades(
      'a;2027-01-01;A;Beli;3;1;1\nb;2027-01-02;A;Jual;1;2;0\nc;2027-01-03;A;Jual;2;2;0',
    );
    final closed = empty.append(rows, day);
    expect(closed.cost, 0);
    expect(closed.gain, 2);
  });

  test('Urutan, unit, batas harga, referensi dan kolom berbahaya ditolak', () {
    final p = empty.append(parseTrades(trades), day);
    for (final bad in [
      'f;2027-01-03;Dana A;Beli;1;1000;0',
      'f;2027-01-05;Dana A;Beli;1;1000;0',
      'f;2026-02-30;A;Beli;1;1000;0',
      'f;2027-01-04;A;Beli;1.0000001;1;0',
      'f;2027-01-04;DANA A;Jual;3.000001;1000;0',
      'f;2027-01-04;Dana A;Hasil;0;200;201',
      'f;2027-01-04;Dana A;Harga;0;200;50',
      'f;2027-01-04;Dana A;Harga;0;999999999999;0',
      'f;2027-01-04;A;Harga;0;200;0',
      'a;2027-01-04;A;Beli;1;200;0',
      'f;2027-01-04;=A;Beli;1;200;0',
      '@a;2027-01-04;A;Beli;1;200;0',
      'f;2027-01-04;A;Beli;1;1e3;0',
      'f;2027-01-04;A;Beli;1;20;-1',
      'f;2027-01-04;A;Beli;1;20',
      List.filled(101, 'f;2027-01-04;A;Beli;1;20;0').join('\n'),
    ]) {
      expect(
        () => p.append(parseTrades(bad), day),
        throwsFormatException,
        reason: bad,
      );
    }
    expect(p.gain, 20700);
  });

  test('Impor multi-aset, pemisahan akun dan pembatalan per aset', () {
    final p = empty.append(
      parseTrades('$trades\nz;2027-01-01;B;Beli;10;300;5'),
      day,
    );
    expect(p.value, 51000);
    final undo = p.cancel(p.records[4]);
    expect(undo.value, 48000);
    expect(undo.revoked, 1);
    expect(undo.records.last.asset, 'B');
    expect(() => undo.append([p.records[4]], day), throwsFormatException);
    expect(empty.append(parseTrades(undo.csv), day).gain, undo.gain);
  });

  test(
    'Migrasi SQLCipher v4, rollback batch, dua pengiriman dan buka ulang',
    () async {
      final dir = await Directory.systemTemp.createTemp();
      final file = File('${dir.path}/book.db');
      final vault = Memory();
      var db = await openProtected(file, vault);
      final clock = DateTime.utc(2027, 1, 3, 15);
      await db.account(0, const Account('Saku', 50000, 0));
      await db.configure('zone', 2);
      final old = Line('Kopi', -3000, 0, 0, clock, 'QRIS');
      await db.receive('owner', 'remote', old, 'bank');
      await db.configure('budget-2027-1-0', 16000);
      await db.changeGoal(null, SavingsGoal('Mimpi', 100000, {0: 40}));
      await db.customStatement('DROP TABLE asset_events');
      await db.customStatement('PRAGMA user_version=4');
      await db.close();
      db = await openProtected(file, vault);
      final w = Workspace(
        await db.read(now: clock),
        store: db,
        clock: () => clock,
      );
      final scope = ProviderContainer(
        overrides: [workspaceProvider.overrideWithValue(w)],
      );
      addTearDown(() async {
        scope.dispose();
        await db.close();
        await dir.delete(recursive: true);
      });
      final ctl = scope.read(bookProvider.notifier);
      final start = ctl.current.portfolio;
      final rows = parseTrades(trades);
      await db.customStatement(
        "CREATE TRIGGER block_row BEFORE INSERT ON asset_events WHEN NEW.reference='d' BEGIN SELECT RAISE(ABORT,'uji'); END",
      );
      await expectLater(ctl.invest(start, rows), throwsA(anything));
      expect((await db.read()).portfolio.records, isEmpty);
      expect(ctl.current.portfolio.records, isEmpty);
      await db.customStatement('DROP TRIGGER block_row');
      final first = ctl.invest(start, rows);
      final again = ctl.invest(start, rows);
      await first;
      await expectLater(again, throwsStateError);
      await expectLater(db.saveTrades(start, [rows.first]), throwsStateError);
      expect(ctl.current.portfolio.gain, 20700);
      await ctl.post(Line('Kopi lagi', -1000, 0, 0, clock, 'QRIS'));
      expect(ctl.current.portfolio.value, 48000);
      final active = ctl.current.portfolio;
      await ctl.cancelInvestment(active, active.records.last);
      await expectLater(
        db.saveTrades(active, parseTrades('z;2027-01-01;B;Beli;10;300;5')),
        throwsStateError,
      );
      await db.close();
      db = await openProtected(file, vault);
      final book = await db.read(now: clock);
      expect(book.portfolio.value, 45000);
      expect(book.portfolio.gain, 17700);
      expect(book.portfolio.revoked, 1);
      expect(book.total, 46000);
      expect(book.lines, hasLength(2));
      expect(book.goals.single.saved(book), 18400);
      expect((await db.preferences())['budget-2027-1-0'], 16000);
      expect(await db.linked('owner'), {old.id});
      expect(book.flow(today), (0, 4000));
    },
  );
}
