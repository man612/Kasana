import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:lajur/main.dart';
import 'package:lajur/accounts.dart';
import 'package:lajur/book.dart';
import 'package:lajur/pipit.dart';
import 'package:lajur/controller.dart';
import 'package:remix/remix.dart' show RemixButton;

import 'demo.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  setUpAll(StudioArt.load);
  tearDownAll(StudioArt.dispose);
  test('Preset dibatasi, stabil saat dibuka ulang, dan tanpa data buku', () {
    for (final p in [
      const DesignPreset(),
      const DesignPreset(radius: 8, padding: 20, motion: 540, light: true),
    ]) {
      expect(DesignPreset.decode(p.code)!.json, p.json);
      expect(DesignPreset.parse(p.json).code, p.code);
      expect(
        () => DesignPreset.parse(p.json.replaceFirst('}', ',"saldo":42}')),
        throwsFormatException,
      );
      expect(
        () => DesignPreset.parse(
          p.json.replaceFirst('"radius":${p.radius}', '"radius":99'),
        ),
        throwsFormatException,
      );
    }
    expect(DesignPreset.decode(0), isNull);
  });
  Finder f(String key) => find.byKey(ValueKey(key));
  for (final width in [320.0, 393.0]) {
    testWidgets(
      'Studio $width · uji draf terpisah, terapkan, simpan satu kali',
      (t) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width, 740);
        addTearDown(t.view.reset);
        await t.pumpWidget(demo());
        await t.pumpAndSettle();
        Future<void> tap(Finder target) async {
          await t.ensureVisible(target);
          await t.pumpAndSettle();
          await t.tap(target);
          await t.pumpAndSettle();
        }

        await tap(f('settings'));
        await tap(f('studio'));
        expect(find.byType(DesignStudio), findsOneWidget);
        await tap(f('tab3'));
        await tap(f('add'));
        await t.enterText(f('amount'), '1000');
        await t.pumpAndSettle();
        await tap(f('review'));
        expect(find.text('Tutup pratinjau'), findsOneWidget);
        await tap(f('save'));
        await tap(find.text('Terapkan desain'));
        expect(find.text('Rp7.448.000'), findsOneWidget);
        await tap(f('next-card'));
        await tap(f('add'));
        expect(find.byType(RemixButton), findsOneWidget);
        await t.enterText(f('amount'), '1000');
        await t.pumpAndSettle();
        await tap(f('review'));
        await tap(f('save'));
        expect(find.text('Rp7.447.000'), findsOneWidget);
        await tap(f('privacy'));
        expect(find.text('Rp7.447.000'), findsNothing);
      },
    );
  }
  testWidgets(
    'Gerak antartab jauh dapat dialihkan, reduced motion langsung sampai',
    (t) async {
      t.view.devicePixelRatio = 1;
      t.view.physicalSize = const Size(393, 852);
      addTearDown(t.view.reset);
      final data = demo().workspace;
      await t.pumpWidget(
        Lajur(
          Workspace(
            data.initial,
            clock: data.clock,
            prefs: {'studio': const DesignPreset().code},
          ),
        ),
      );
      await t.pumpAndSettle();
      final pages = t.widget<PageView>(find.byType(PageView)).controller!;
      await t.tap(f('tab3'));
      await t.pump();
      await t.pump(const Duration(milliseconds: 105));
      expect(pages.page, inExclusiveRange(0, 3));
      await t.tap(f('tab1'));
      await t.pumpAndSettle();
      expect(pages.page, 1);
      t.binding.platformDispatcher.accessibilityFeaturesTestValue =
          const FakeAccessibilityFeatures(disableAnimations: true);
      addTearDown(
        t.binding.platformDispatcher.clearAccessibilityFeaturesTestValue,
      );
      await t.pumpAndSettle();
      await t.tap(f('tab3'));
      await t.pump();
      expect(pages.page, 3);
      await t.pumpAndSettle();
    },
  );

  testWidgets('Jurnal mencari nominal dan mereset filter saat privasi aktif', (
    t,
  ) async {
    t.view.devicePixelRatio = 1;
    t.view.physicalSize = const Size(393, 852);
    addTearDown(t.view.reset);
    await t.pumpWidget(demo());
    await t.pumpAndSettle();
    await t.tap(f('tab2'));
    await t.pumpAndSettle();
    await t.tap(f('journal-filter'));
    await t.pumpAndSettle();
    await t.enterText(f('journal-search'), 'Rp34.500');
    await t.tap(find.text('Terapkan'));
    await t.pumpAndSettle();
    expect(find.text('Kopi susu'), findsOneWidget);
    expect(find.text('Kereta bandara'), findsNothing);
    await t.tap(f('privacy'));
    await t.pumpAndSettle();
    expect(find.text('Kereta bandara'), findsOneWidget);
    expect(find.text('−Rp34.500'), findsNothing);
  });

  testWidgets(
    '10.000 transaksi · mutasi dan jurnal membangun baris yang terlihat saja',
    (t) async {
      final now = DateTime.utc(2027, 1, 18);
      final book = Book(
        now: now,
        accounts: const [Account('Uji', 20000, 0)],
        lines: [
          for (int i = 0; i < 10000; i++)
            Line(
              'Baris $i',
              -1,
              0,
              0,
              now.subtract(Duration(minutes: i)),
              'Tunai',
              id: 'row$i',
            ),
        ],
      );
      expect(book.total, 10000);
      for (final accounts in [false, true]) {
        final scroll = ScrollController();
        addTearDown(scroll.dispose);
        int built = 0;
        Widget row(Line l, {bool reverse = false}) {
          built++;
          return SizedBox(height: 64, child: Text(l.title));
        }

        await t.pumpWidget(
          MaterialApp(
            home: Scaffold(
              body: accounts
                  ? AccountsView(
                      book: book,
                      private: false,
                      bank: 0,
                      scroll: scroll,
                      inset: 12,
                      choose: (_) {},
                      createAccount: () {},
                      transaction: row,
                    )
                  : JournalView(book, false, scroll, 12, row),
            ),
          ),
        );
        await t.pumpAndSettle();
        expect(find.text('Baris 0'), findsOneWidget);
        expect(built, lessThan(100));
        expect(find.text('Baris 9999'), findsNothing);
      }
    },
  );
}
