import 'dart:io';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/book.dart';
import 'package:lajur/controller.dart';
import 'package:lajur/data/ledger.dart';

void main() {
  test('SQLite di disk • tutup, buka ulang, 3 rekening, transfer, privasi dan UUID ganda', () async {
    final dir = await Directory.systemTemp.createTemp('lajur-test');
    addTearDown(() => dir.delete(recursive: true));
    final file = File('${dir.path}/isolated.db');
    final db = Ledger.open(file);
    final workspace = await Workspace.load(db);
    expect(workspace.initial.accounts, isEmpty);
    final scope = ProviderContainer(
      overrides: [workspaceProvider.overrideWithValue(workspace)],
    );
    final ctl = scope.read(bookProvider.notifier);
    for (final a in const [
      Account('BCA', 800000, 0),
      Account('Dua', 44000, 1),
      Account('Tiga', 0, 7),
    ]) {
      await ctl.add(a);
    }
    final expense = Line('Kopi', -32500, 0, 0, DateTime.now().toUtc(), 'QRIS');
    await Future.wait([
      ctl.post(expense),
      ctl.post(
        Line(
          'Pindah',
          -90000,
          4,
          0,
          expense.at,
          'Transfer bank',
          destination: 2,
        ),
      ),
    ]);
    await expectLater(ctl.post(expense), throwsArgumentError);
    await expectLater(db.record(expense), throwsA(isA<Exception>()));
    await ctl.setPref('private', 1);
    await ctl.setPref('zone', 2);
    expect(scope.read(bookProvider).balances, [677500, 44000, 90000]);
    scope.dispose();
    await db.close();
    final next = Ledger.open(file);
    final restored = await Workspace.load(next);
    expect(restored.initial.total, 811500);
    expect(restored.initial.lines.length, 2);
    expect(restored.initial.balances, [677500, 44000, 90000]);
    expect(restored.initial.zone, 2);
    expect(restored.prefs['private'], 1);
    expect(restored.initial.accounts.last.art, 7);
    await next.close();
  });
  test('Batas bulan Indonesia dan validasi rekening', () {
    final now = DateTime.utc(2027, 1, 1);
    final b = Book(accounts: const [Account('A', 0, 0)], now: now)
        .post(
          Line(
            'Makan',
            -12000,
            0,
            0,
            DateTime.utc(2026, 12, 31, 15, 30),
            'QRIS',
          ),
        )
        .post(
          Line(
            'Tiket',
            -8000,
            1,
            0,
            DateTime.utc(2026, 12, 31, 16, 30),
            'Debit',
          ),
        );
    for (final (zone, expected) in [(0, 0), (1, 8000), (2, 20000)]) {
      final view = b.refresh(now, region: zone);
      expect(view.period(4), 'Desember 2026');
      expect(view.flow(5).$2, expected);
      expect(view.flow(4).$2, 20000 - expected);
      expect(view.total, -20000);
    }
    expect(
      () =>
          b.post(Line('Sama', -1, 4, 0, now, 'Transfer bank', destination: 0)),
      throwsArgumentError,
    );
    expect(
      () => b.post(
        Line('Besok', -1, 0, 0, now.add(const Duration(days: 1)), 'QRIS'),
      ),
      throwsArgumentError,
    );
    expect(() => b.addAccount(const Account('a', 0, 1)), throwsArgumentError);
  });
}
