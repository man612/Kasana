import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/book.dart';
import 'package:lajur/components.dart';
import 'package:lajur/data/loan_projection.dart';
import 'package:lajur/loan_simulation.dart';
import 'package:material_ui/material_ui.dart';

void main() {
  test('Persen tahunan dengan koma atau titik, maksimal empat desimal', () {
    expect(annualRate('0'), 0);
    expect(annualRate('12,5'), 125000);
    expect(annualRate('12.5000'), 125000);
    expect(annualRate('99,9999'), 999999);
    for (final s in ['100', '-1', '1.23456', '0,', '5e1', 'NaN', '']) {
      expect(annualRate(s), isNull);
    }
  });
  test('Bunga menurun, cicilan terakhir dan batas rupiah', () {
    final plan = estimateLoan(balance: 100000, rate: 120000, monthly: 51000);
    expect(plan.paidOff, isTrue);
    expect(plan.totalInterest, 1500);
    expect(plan.months, [
      (principal: 50000, interest: 1000, remaining: 50000),
      (principal: 50000, interest: 500, remaining: 0),
    ]);
    expect(
      estimateLoan(balance: 50, rate: 120000, monthly: 100).totalInterest,
      1,
    );
    final large = estimateLoan(
      balance: maxValue,
      rate: 999999,
      monthly: maxValue,
    );
    expect(large.months.first.interest, 83333250000);
    expect(large.months.fold(0, (n, row) => n + row.principal), maxValue);
    expect(
      () => estimateLoan(balance: maxValue + 1, rate: 0, monthly: 100),
      throwsArgumentError,
    );
  });
  test('Tanpa bunga, cicilan terlalu kecil dan batas 1.200 bulan', () {
    expect(estimateLoan(balance: 1200, rate: 0, monthly: 1).paidOff, isTrue);
    final tooLong = estimateLoan(balance: 1201, rate: 0, monthly: 1);
    expect(tooLong.paidOff, isFalse);
    expect(tooLong.months, hasLength(1200));
    for (final amount in [999, 1000]) {
      final plan = estimateLoan(balance: 100000, rate: 120000, monthly: amount);
      expect(plan.paidOff, isFalse);
      expect(plan.months, isEmpty);
    }
  });
  testWidgets('Simulasi 320 dp membandingkan tambahan dan mereset bulan', (
    t,
  ) async {
    t.view.devicePixelRatio = 1;
    t.view.physicalSize = const Size(320, 640);
    addTearDown(t.view.reset);
    await t.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: Builder(
            builder: (c) => TextButton(
              onPressed: () => sheet<void>(
                c,
                'Simulasi pinjaman',
                (_) => [const LoanSimulation()],
              ),
              child: const Text('Buka'),
            ),
          ),
        ),
      ),
    );
    await t.tap(find.text('Buka'));
    await t.pumpAndSettle();
    Future<void> enter(int i, String value) async {
      await t.enterText(find.byType(TextField).at(i), value);
      await t.pumpAndSettle();
    }

    await enter(0, '100000');
    expect(find.text('100.000'), findsOneWidget);
    await enter(1, '12,0');
    await enter(2, '1000');
    expect(find.textContaining('belum melebihi'), findsOneWidget);
    await enter(2, '21000');
    expect(find.text('5 bulan'), findsOneWidget);
    await enter(3, '30000');
    expect(find.text('2 bulan'), findsOneWidget);
    expect(find.textContaining('Hemat bunga Rp1.480'), findsOneWidget);
    await t.ensureVisible(find.byType(Slider));
    await t.pumpAndSettle();
    await t.drag(find.byType(Slider), const Offset(130, 0));
    await t.pumpAndSettle();
    expect(find.text('Rp50.500'), findsOneWidget);
    expect(find.text('Rp0'), findsOneWidget);
    await enter(2, '100000');
    expect(find.text('Bulan ke-1 dari 1'), findsOneWidget);
    expect(find.byType(Slider), findsNothing);
    await enter(3, '1.');
    await enter(3, '1.5');
    expect(find.text('Perkiraan lunas'), findsNothing);
    await enter(3, '1.50');
    expect(find.text('Perkiraan lunas'), findsNothing);
    await enter(3, '-1000');
    expect(find.text('Perkiraan lunas'), findsNothing);
    await t.ensureVisible(find.text('Tutup simulasi'));
    await t.pumpAndSettle();
    await t.tap(find.text('Tutup simulasi'));
    await t.pumpAndSettle();
    await t.tap(find.text('Buka'));
    await t.pumpAndSettle();
    expect(
      t.widget<EditableText>(find.byType(EditableText).first).controller.text,
      isEmpty,
    );
    expect(find.text('Perkiraan lunas'), findsNothing);
  });
}
