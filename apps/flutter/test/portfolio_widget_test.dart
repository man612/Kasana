import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/book.dart';
import 'package:lajur/controller.dart';
import 'package:lajur/main.dart';
import 'package:lajur/pipit.dart';
import 'package:material_ui/material_ui.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  setUpAll(StudioArt.load);
  tearDownAll(StudioArt.dispose);

  for (final width in [320.0, 393.0]) {
    testWidgets('Portofolio lokal, konfirmasi, riwayat dan privasi $width dp', (
      t,
    ) async {
      t.view.devicePixelRatio = 1;
      t.view.physicalSize = Size(width, width == 320 ? 640 : 852);
      addTearDown(t.view.reset);
      final now = DateTime.utc(2027, 1, 4, 4);
      final book = Book(accounts: const [Account('Bank', 200000, 0)], now: now);
      await t.pumpWidget(Lajur(Workspace(book, clock: () => now)));
      await t.pumpAndSettle();
      Finder key(String id) => find.byKey(ValueKey(id));
      Future<void> tap(Finder f) async {
        await t.ensureVisible(f.last);
        await t.pumpAndSettle();
        await t.tap(f.last);
        await t.pumpAndSettle();
      }

      Future<void> reach(Finder target, {bool up = false}) async {
        for (int i = 0; i < 5 && target.evaluate().isEmpty; i++) {
          await t.dragFrom(Offset(width / 2, 410), Offset(0, up ? 210 : -210));
          await t.pumpAndSettle();
        }
      }

      Future<void> press(String text) => tap(find.text(text));
      Future<void> enter(String id, String value) async {
        final f = key('invest-$id');
        await t.ensureVisible(f);
        await t.enterText(f, value);
        await t.pumpAndSettle();
      }

      Future<void> back() async {
        await t.binding.handlePopRoute();
        await t.pumpAndSettle();
      }

      await tap(key('tab3'));
      for (
        int i = 0;
        i < 6 && key('portfolio').hitTestable().evaluate().isEmpty;
        i++
      ) {
        await t.dragFrom(Offset(width / 2, 410), const Offset(0, -220));
        await t.pumpAndSettle();
      }
      await tap(key('privacy'));
      expect(key('portfolio'), findsNothing);
      await tap(key('privacy'));
      await tap(key('portfolio'));
      await press('Catat pembelian');
      await enter('name', 'Dana A');
      await enter('units', '2,5');
      await enter('price', '10000');
      await enter('fee', '100');
      await press('Periksa');
      expect(find.text('Rp25.100'), findsOneWidget);
      await press('Ubah isian');
      expect(find.text('2,5'), findsOneWidget);
      await press('Periksa');
      await press('Simpan portofolio');
      expect(find.text('Laba/rugi total −Rp100'), findsOneWidget);
      await reach(key('holding-DANA A'));
      await tap(key('holding-DANA A'));
      await tap(key('trade-sell'));
      await enter('units', '3');
      await enter('price', '15000');
      await press('Periksa');
      expect(find.textContaining('melebihi kepemilikan'), findsOneWidget);
      await enter('units', '1');
      await enter('fee', '100');
      await press('Periksa');
      await press('Simpan portofolio');
      expect(find.text('+Rp4.860'), findsOneWidget);
      await reach(find.text('Impor CSV'), up: true);
      await press('Impor CSV');
      const csv =
          'h1;2027-01-04;Dana A;Hasil;0;1200;100\nh2;2027-01-04;Dana A;Harga;0;16000;0\nh3;2027-01-04;Emas;Beli;0,1;100000;25';
      await enter('csv', csv);
      await press('Periksa');
      expect(find.text('3 catatan · 2 aset'), findsOneWidget);
      await press('Simpan portofolio');
      expect(find.text('Laba/rugi total +Rp14.875'), findsOneWidget);
      await reach(key('holding-DANA A'));
      await tap(key('holding-DANA A'));
      await press('Riwayat aset');
      await reach(key('trade-row-h2'));
      await tap(key('trade-row-h2'));
      await press('Batalkan catatan');
      await press('Ya, batalkan');
      expect(find.textContaining('Dibatalkan'), findsOneWidget);
      await reach(find.text('Impor CSV'), up: true);
      await press('Impor CSV');
      await enter('csv', csv);
      await press('Periksa');
      expect(find.textContaining('Referensi sudah digunakan'), findsOneWidget);
      await back();
      await press('Ekspor CSV');
      expect(find.text('Baris aktif'), findsOneWidget);
      await back();
      await back();
      await tap(key('tab0'));
      expect(find.text('Rp200.000'), findsWidgets);
      expect(t.takeException(), isNull);
    });
  }
}
