import 'package:drift/native.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:lajur/book.dart';
import 'package:lajur/controller.dart';
import 'package:lajur/data/ledger.dart';
import 'package:lajur/insights.dart';
import 'package:lajur/main.dart';

void main() {
  for (final width in [320, 393]) {
    testWidgets('Rentang WIT dan CSV arus kas di $width dp', (t) async {
      t.view.devicePixelRatio = 1;
      t.view.physicalSize = Size(width.toDouble(), 720);
      addTearDown(t.view.reset);
      const january = '2027-01-01', end = '2027-01-03';
      final midnight = DateTime.utc(2026, 12, 31, 15);
      final book =
          Book(
                accounts: const [
                  Account('Kas "Pusat"; A', 0, 0),
                  Account('Saku', 0, 1),
                ],
                now: DateTime.utc(2027, 1, 5, 12),
                zone: 2,
              )
              .post(Line('Masuk', 30000, 3, 0, midnight, 'Tunai'))
              .post(
                Line(
                  'Keluar',
                  -8000,
                  0,
                  0,
                  midnight.subtract(const Duration(milliseconds: 1)),
                  'QRIS',
                ),
              )
              .post(
                Line(
                  'Di luar',
                  -6000,
                  0,
                  0,
                  midnight.add(const Duration(days: 3)),
                  'Tunai',
                ),
              )
              .post(
                Line(
                  'Transfer',
                  -12000,
                  4,
                  0,
                  midnight,
                  'Transfer bank',
                  destination: 1,
                ),
              );
      final messenger = t.binding.defaultBinaryMessenger;
      String? copied;
      messenger.setMockMethodCallHandler(SystemChannels.platform, (call) async {
        if (call.method == 'Clipboard.setData') {
          copied = call.arguments['text'] as String;
        }
        return null;
      });
      addTearDown(
        () => messenger.setMockMethodCallHandler(SystemChannels.platform, null),
      );
      await t.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: SingleChildScrollView(child: Comparison(book, today)),
          ),
        ),
      );
      Future<void> choose(String label) async {
        final target = find.text(label).last;
        await t.ensureVisible(target);
        await t.pumpAndSettle();
        await t.tap(target);
        await t.pumpAndSettle();
      }

      await choose('Ubah rentang');
      await t.enterText(find.byKey(const ValueKey('comparison-from')), january);
      await t.enterText(
        find.byKey(const ValueKey('comparison-to')),
        '2026-12-31',
      );
      await choose('Terapkan rentang');
      expect(
        find.text('Tanggal akhir mendahului tanggal awal.'),
        findsOneWidget,
      );
      await t.enterText(find.byKey(const ValueKey('comparison-to')), end);
      await choose('Terapkan rentang');
      await choose('Rekening');
      expect(find.text('+Rp30.000'), findsOneWidget);
      expect(find.text('−Rp8.000'), findsOneWidget);
      expect(find.text('−Rp6.000'), findsNothing);
      expect(find.text('−Rp12.000'), findsNothing);
      await choose('Ekspor CSV');
      expect(copied, isNull);
      await t.binding.handlePopRoute();
      await t.pumpAndSettle();
      expect(copied, isNull);
      await choose('Ekspor CSV');
      await choose('Salin CSV');
      expect(copied!.split('\n').skip(1), [
        '$january;$end;"Rekening";"Kas ""Pusat""; A";30000;0',
        '2026-12-29;2026-12-31;"Rekening";"Kas ""Pusat""; A";0;8000',
      ]);
      await choose('Pakai pilihan bulan');
      expect(find.text('−Rp6.000'), findsOneWidget);
      expect(t.takeException(), isNull);
    });
  }
  test('Perbandingan mengikuti batas tahun WIT, transfer netral', () {
    final t = DateTime.utc(2026, 12, 31, 15);
    final book =
        Book(
              accounts: const [Account('A', 0, 0), Account('B', 0, 1)],
              now: t,
              zone: 2,
            )
            .post(
              Line('Pindah', -12000, 4, 0, t, 'Transfer bank', destination: 1),
            )
            .post(Line('Gaji', 30000, 3, 0, t, 'Tunai'))
            .post(Line('Bis', -3000, 1, 1, t, 'QRIS'))
            .post(
              Line(
                'Kopi',
                -8000,
                0,
                1,
                t.subtract(const Duration(minutes: 1)),
                'Tunai',
              ),
            );
    for (final dimension in Dimension.values) {
      final current = pivot(book, today, dimension);
      expect(
        current.values.fold<int>(0, (s, c) => s + c.income - c.expense),
        27000,
      );
      expect(pivot(book, today - 1, dimension).values.single.expense, 8000);
    }
    expect(pivot(book, today, Dimension.payment)['QRIS']?.expense, 3000);
  });
  test('Simulasi setoran akhir bulan, bunga majemuk dan target', () {
    final flat = simulate(
      capital: 0,
      monthly: 100000,
      annualPercent: 0,
      years: 1,
      spending: 3000,
      withdrawal: 4,
    );
    expect(flat, (balance: 1200000, principal: 1200000, monthsToTarget: 9));
    final gain = simulate(
      capital: 1000000,
      monthly: 0,
      annualPercent: 12,
      years: 1,
      spending: 20000,
      withdrawal: 4,
    );
    expect(gain.balance, 1126825);
    expect(gain.monthsToTarget, isNull);
    expect(
      () => simulate(
        capital: 1,
        monthly: 0,
        annualPercent: 0,
        years: 0,
        spending: 1,
        withdrawal: 0,
      ),
      throwsArgumentError,
    );
  });
  test('Ganti nama dan kartu menjaga mutasi serta saldo awal', () async {
    final db = Ledger(NativeDatabase.memory());
    addTearDown(db.close);
    final data = await Workspace.load(db);
    final provider = ProviderContainer(
      overrides: [workspaceProvider.overrideWithValue(data)],
    );
    addTearDown(provider.dispose);
    final local = provider.read(bookProvider.notifier);
    await local.add(const Account('A', 40000, 0));
    await local.add(const Account('B', 20000, 1));
    await local.post(
      Line(
        'Pindah',
        -5000,
        4,
        0,
        DateTime.now().toUtc(),
        'Transfer bank',
        destination: 1,
      ),
    );
    await expectLater(
      local.updateAccount(0, const Account('b', 0, 2)),
      throwsArgumentError,
    );
    await local.updateAccount(0, const Account('Utama', 0, 8));
    final result = await db.read();
    expect(result.balances, [35000, 25000]);
    expect(result.accounts.first.opening, 40000);
    expect(result.banks, ['Utama', 'B']);
    expect(result.accounts.first.art, 8);
    expect(result.lines.single.id, local.current.lines.single.id);
  });
  testWidgets('Simulasi tidak mengubah buku dan bisa ditutup di 320 dp', (
    t,
  ) async {
    t.view.devicePixelRatio = 1;
    t.view.physicalSize = const Size(320, 690);
    addTearDown(t.view.reset);
    await t.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: Builder(
            builder: (c) => TextButton(
              onPressed: () => sheet<void>(
                c,
                'Simulasi investasi',
                (_) => [const Scenario()],
              ),
              child: const Text('Buka'),
            ),
          ),
        ),
      ),
    );
    await t.tap(find.text('Buka'));
    await t.pumpAndSettle();
    await t.enterText(find.byType(TextField).first, '1000');
    await t.enterText(find.byType(TextField).at(1), '10000');
    await t.pumpAndSettle();
    expect(find.text('Rp1.201.000'), findsWidgets);
    await t.ensureVisible(find.text('Tutup simulasi'));
    await t.pumpAndSettle();
    await t.tap(find.text('Tutup simulasi'));
    await t.pumpAndSettle();
    expect(find.byType(Scenario), findsNothing);
  });
}
