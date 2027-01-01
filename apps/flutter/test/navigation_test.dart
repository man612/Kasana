import 'package:material_ui/material_ui.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/pipit.dart';

import 'demo.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  setUpAll(StudioArt.load);
  tearDownAll(StudioArt.dispose);
  testWidgets('Seret dock, batal dan lepas lalu geser halaman dari luar tepi', (
    t,
  ) async {
    t.view.devicePixelRatio = 1;
    t.view.physicalSize = const Size(393, 852);
    addTearDown(t.view.reset);
    await t.pumpWidget(demo());
    await t.pumpAndSettle();
    Finder f(String id) => find.byKey(ValueKey(id));
    for (final cancel in [true, false]) {
      final start = t.getCenter(f('tab0'));
      final end = t.getCenter(f('tab2'));
      final finger = await t.startGesture(start);
      await finger.moveTo(start + const Offset(30, 0));
      await finger.moveTo(end);
      await t.pump();
      expect(f('flow'), findsOneWidget);
      if (cancel) {
        await finger.cancel();
      } else {
        await finger.up();
      }
      await t.pumpAndSettle();
      expect(f('flow'), cancel ? findsOneWidget : findsNothing);
    }
    expect(f('filter3'), findsOneWidget);
    await t.dragFrom(const Offset(40, 300), const Offset(170, 0));
    await t.pumpAndSettle();
    expect(f('filter3'), findsOneWidget);
    await t.dragFrom(const Offset(135, 300), const Offset(170, 0));
    await t.pumpAndSettle();
    expect(f('account0'), findsOneWidget);
  });
  testWidgets(
    'Transfer antarrekening, tukar, periksa, simpan. Total dan arus tetap.',
    (t) async {
      t.view.devicePixelRatio = 1;
      t.view.physicalSize = const Size(393, 852);
      addTearDown(t.view.reset);
      await t.pumpWidget(demo());
      await t.pumpAndSettle();
      Finder f(String id) => find.byKey(ValueKey(id));
      Future<void> tap(Finder finder) async {
        await t.tap(finder);
        await t.pumpAndSettle();
      }

      await tap(f('add'));
      await tap(find.text('Transfer'));
      await t.enterText(f('amount'), '100000');
      await t.pumpAndSettle();
      await tap(f('swap'));
      await tap(f('review'));
      expect(find.text('Rp634.500'), findsOneWidget);
      expect(find.text('Rp6.813.500'), findsOneWidget);
      await tap(f('save'));
      expect(find.text('Rp7.448.000'), findsOneWidget);
      expect(find.text('Rp347.000'), findsOneWidget);
      await tap(f('tab1'));
      await tap(f('account0'));
      expect(find.text('+Rp100.000'), findsOneWidget);
    },
  );
}
