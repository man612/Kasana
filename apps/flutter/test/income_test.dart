import 'dart:io';

import 'package:drift/native.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:lajur/book.dart';
import 'package:lajur/controller.dart';
import 'package:lajur/data/ledger.dart';
import 'package:lajur/main.dart';
import 'package:lajur/pipit.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  setUpAll(StudioArt.load);
  tearDownAll(StudioArt.dispose);
  testWidgets(
    'Pemasukan diperiksa dan tetap sama di empat tab sesudah buka ulang SQLite',
    (t) async {
      t.view.devicePixelRatio = 1;
      t.view.physicalSize = const Size(393, 852);
      addTearDown(t.view.reset);
      final dir = Directory.systemTemp.createTempSync('lajur-income');
      addTearDown(() => dir.deleteSync(recursive: true));
      final file = File('${dir.path}/book.db');
      final db = Ledger(NativeDatabase(file));
      final now = DateTime.utc(2027, 1, 18, 1);
      await db.account(0, const Account('Saku', 50000, 0));
      await db.configure('studio', const DesignPreset(light: true).code);
      final initial = Workspace(
        await db.read(now: now),
        store: db,
        prefs: await db.preferences(),
        clock: () => now,
      );
      await t.pumpWidget(Lajur(initial));
      await t.pumpAndSettle();
      Finder f(String key) => find.byKey(ValueKey(key));
      Future<void> tap(String key) async {
        await t.tap(f(key));
        await t.pumpAndSettle();
      }

      await tap('add');
      await t.tap(
        find.descendant(
          of: find.byType(EntrySheet),
          matching: find.text('Masuk'),
        ),
      );
      await t.pumpAndSettle();
      await t.enterText(f('amount'), '12000');
      await t.pumpAndSettle();
      await tap('review');
      expect((await db.read(now: now)).total, 50000);
      await tap('save');
      expect(find.text('Rp62.000'), findsWidgets);
      await t.pumpWidget(const SizedBox.shrink());
      await t.pumpAndSettle();
      await db.close();
      final next = Ledger(NativeDatabase(file));
      final data = await next.read(now: now);
      final prefs = await next.preferences();
      expect(DesignPreset.decode(prefs['studio'])!.light, true);
      expect(data.lines.single.value, 12000);
      await next.close();
      await t.pumpWidget(
        Lajur(Workspace(data, prefs: prefs, clock: () => now)),
      );
      await t.pumpAndSettle();
      expect(find.text('Rp62.000'), findsWidgets);
      await tap('tab1');
      expect(find.text('Rp62.000'), findsWidgets);
      await tap('tab2');
      expect(find.text('+Rp12.000'), findsOneWidget);
      await tap('tab3');
      expect(find.text('Rp12.000'), findsWidgets);
    },
  );
}
