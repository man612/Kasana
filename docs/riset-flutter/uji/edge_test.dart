import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lajur_studio/main.dart';
import 'package:lajur_studio/pipit.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  tearDownAll(StudioArt.dispose);
  setUpAll(() async {
    await StudioArt.load();
    for (final (font, src) in [
      ('Inter', 'assets/Inter.ttf'),
      (
        'packages/flutter_lucide/lucide',
        'packages/flutter_lucide/lib/fonts/lucide.ttf',
      ),
    ]) {
      await (FontLoader(font)..addFont(rootBundle.load(src))).load();
    }
  });
  testWidgets('Amati geser pelan dan pembuatan ulang root', (t) async {
    t.view.devicePixelRatio = 1;
    t.view.physicalSize = const Size(393, 852);
    addTearDown(t.view.reset);
    Finder f(String name) => find.byKey(ValueKey(name));
    Future<void> tap(String name) async {
      await t.tap(f(name));
      await t.pumpAndSettle();
    }

    await t.pumpWidget(const LajurStudio());
    await t.pumpAndSettle();
    expect(find.text('BCA Utama'), findsOneWidget);
    await t.timedDrag(
      f('next-card'),
      const Offset(-55, 0),
      const Duration(milliseconds: 750),
    );
    await t.pumpAndSettle();
    final changed = find.text('Mandiri Gold').evaluate().isNotEmpty;
    debugPrint('OBS slow drag -55dp/750ms changed=$changed');
    await tap('add');
    await t.enterText(f('amount'), '32500');
    await t.pumpAndSettle();
    await tap('review');
    await tap('save');
    expect(find.text('Rp7.415.500'), findsOneWidget);
    await t.pumpWidget(const SizedBox.shrink());
    await t.pumpWidget(const LajurStudio());
    await t.pumpAndSettle();
    debugPrint(
      'OBS root recreated, back to original total=${find.text("Rp7.448.000").evaluate().isNotEmpty}',
    );
  });
  for (final (w, h, top, bottom, keyboard) in [
    (320.0, 568.0, 28.0, 24.0, 312.0),
    (320.0, 640.0, 24.0, 48.0, 280.0),
    (393.0, 852.0, 59.0, 34.0, 325.0),
    (360.0, 800.0, 36.0, 24.0, 320.0),
  ]) {
    testWidgets('Batas layar dan satu kali catat $w × $h', (t) async {
      final v = t.view;
      v.devicePixelRatio = 1;
      v.physicalSize = Size(w, h);
      v.viewPadding = FakeViewPadding(top: top, bottom: bottom);
      v.padding = FakeViewPadding(top: top, bottom: bottom);
      addTearDown(v.reset);
      Finder f(String s) => find.byKey(ValueKey(s));
      Future<void> tap(String s) async {
        await t.tap(f(s));
        await t.pumpAndSettle();
      }

      await t.pumpWidget(const LajurStudio());
      await t.pumpAndSettle();
      final privacy = t.getRect(f('privacy'));
      final add = t.getRect(f('add'));
      expect(privacy.top, greaterThanOrEqualTo(top));
      expect(add.bottom, lessThanOrEqualTo(h - bottom));
      for (final s in [
        'privacy',
        'settings',
        'tab0',
        'tab1',
        'tab2',
        'tab3',
        'add',
      ]) {
        final r = t.getRect(f(s));
        expect(r.width, greaterThanOrEqualTo(48), reason: s);
        expect(r.height, greaterThanOrEqualTo(48), reason: s);
      }
      await tap('next-card');
      await tap('add');
      await t.enterText(f('amount'), '32500');
      v.viewInsets = FakeViewPadding(bottom: keyboard);
      v.padding = FakeViewPadding(top: top);
      await t.pumpAndSettle();
      final review = t.getRect(f('review'));
      final amount = t.getRect(f('amount'));
      debugPrint(
        'PROBE $w | privacy y=${privacy.top} | add end=${add.bottom} | amount=$amount | review end=${review.bottom} | IME y=${h - keyboard}',
      );
      expect(f('amount').hitTestable(), findsOneWidget);
      expect(f('review').hitTestable(), findsOneWidget);
      expect(review.bottom, lessThanOrEqualTo(h - keyboard));
      expect(amount.bottom, lessThanOrEqualTo(review.top));
      v.viewInsets = const FakeViewPadding();
      v.padding = FakeViewPadding(top: top, bottom: bottom);
      await t.pumpAndSettle();
      await tap('review');
      expect(t.getRect(f('edit')).bottom, lessThanOrEqualTo(h - bottom));
      expect(t.getRect(f('save')).bottom, lessThanOrEqualTo(h - bottom));
      for (final key in ['edit', 'save']) {
        expect(f(key).hitTestable(), findsOneWidget);
        expect(t.getSize(f(key)).height, greaterThanOrEqualTo(48));
      }
      await tap('save');
      expect(find.text('Rp7.415.500'), findsOneWidget);
      await tap('tab1');
      expect(find.text('Rp702.000'), findsOneWidget);
      await tap('tab2');
      expect(find.text('−Rp32.500'), findsOneWidget);
      await tap('tab3');
      expect(find.text('Rp379.500'), findsWidgets);
      expect(find.text('Rp221.000'), findsOneWidget);
    });
  }
}
