import 'dart:convert';

import 'package:flutter/services.dart';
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
    testWidgets('Rencana dan siklus jurnal lokal $width dp', (t) async {
      t.view.devicePixelRatio = 1;
      t.view.physicalSize = Size(width, width == 320 ? 640 : 852);
      addTearDown(t.view.reset);
      final now = DateTime.utc(2028, 1, 31, 4);
      final book = Book(
        accounts: const [Account('Bank', 200000, 0), Account('Saku', 50000, 1)],
        now: now,
      ).post(Line('Kopi', -5000, 0, 0, now, 'QRIS'));
      await t.pumpWidget(Lajur(Workspace(book, clock: () => now)));
      await t.pumpAndSettle();
      Finder key(String id) => find.byKey(ValueKey(id));
      Future<void> tap(Finder f) async {
        await t.ensureVisible(f.last);
        await t.pumpAndSettle();
        await t.tap(f.last);
        await t.pumpAndSettle();
      }

      Future<void> press(String text) => tap(find.text(text));
      Future<void> enter(String id, String value) async {
        await t.ensureVisible(key(id));
        await t.enterText(key(id), value);
        await t.pumpAndSettle();
      }

      Future<void> back() async {
        await t.binding.handlePopRoute();
        await t.pumpAndSettle();
      }

      await tap(key('privacy'));
      expect(key('planner'), findsNothing);
      await tap(key('privacy'));
      await tap(key('planner'));
      await press('Buat jadwal');
      await enter('amount', '20000');
      await tap(key('Ulangi'));
      await press('Bulanan');
      await tap(key('date'));
      await tap(find.bySemanticsLabel('Bulan berikutnya'));
      expect(find.text('Februari 2028'), findsOneWidget);
      await tap(find.bySemanticsLabel('Bulan sebelumnya'));
      await press('Pilih 31 Jan 2028');
      await tap(key('review'));
      expect(
        find.text('Jadwal lokal tanpa debit otomatis. Saldo dan jurnal tetap.'),
        findsOneWidget,
      );
      await tap(key('save'));
      expect(find.text('1 jatuh tempo'), findsOneWidget);
      await press('Makan & minum');
      await press('Catat periode ini');
      await enter('Nominal dicatat', '18000');
      await press('Periksa');
      expect(find.text('Rp177.000'), findsOneWidget);
      await press('Simpan transaksi');
      expect(find.textContaining('29 Feb 2028'), findsOneWidget);
      await tap(key('plan-1'));
      await press('Atur batas kategori');
      await enter('Makan & minum', '25000');
      await press('Periksa batas');
      await press('Simpan anggaran');
      expect(find.text('Tersisa Rp2.000'), findsOneWidget);
      await tap(find.byTooltip('Bulan berikutnya'));
      expect(find.text('Terjadwal Rp20.000'), findsOneWidget);
      await press('Salin dari bulan lalu');
      await press('Simpan anggaran');
      expect(find.text('Tersisa Rp25.000'), findsOneWidget);
      await tap(key('plan-2'));
      await press('Buat target');
      await enter('goal-name', 'Dana darurat');
      await enter('Target tabungan', '500000');
      await enter('goal-bank-0', '50');
      await enter('goal-bank-1', '100');
      await press('Periksa target');
      expect(find.text('Rp138.500'), findsOneWidget);
      await press('Simpan target');
      expect(find.text('Kurang Rp361.500'), findsOneWidget);
      await back();
      await tap(key('tab2'));
      await tap(key('journal-filter'));
      await press('Urutkan');
      await press('Terkecil');
      await press('Terapkan');
      expect(
        t.getTopLeft(find.text('Kopi')).dy,
        lessThan(t.getTopLeft(find.text('Makan & minum')).dy),
      );
      await press('Reset');
      await press('Makan & minum');
      expect(find.text('Ubah transaksi'), findsNothing);
      await back();
      await press('Kopi');
      await press('Ubah transaksi');
      await enter('amount', '3000');
      await tap(key('review'));
      expect(find.text('Rp179.000'), findsOneWidget);
      await tap(key('save'));
      await press('Kopi');
      await press('Pindahkan ke sampah');
      await press('Pindahkan');
      expect(find.text('Kopi'), findsNothing);
      await tap(key('journal-tools'));
      await press('Sampah lokal (1)');
      await press('Kopi');
      await press('Pulihkan');
      expect(find.text('Kopi'), findsOneWidget);
      await tap(key('journal-tools'));
      expect(find.text('Rp21.000'), findsOneWidget);
      await press('Ekspor hasil CSV');
      expect(find.text('Sertakan catatan'), findsOneWidget);
      await back();
      const documents = MethodChannel('id.lajur.lab.lajur/csv');
      final messenger = t.binding.defaultBinaryMessenger;
      String? saved;
      messenger.setMockMethodCallHandler(documents, (call) async {
        expect(call.method, 'save');
        expect(call.arguments['name'], 'LAJUR-jurnal-lokal.csv');
        saved = utf8.decode(call.arguments['bytes'] as Uint8List);
        return true;
      });
      addTearDown(() => messenger.setMockMethodCallHandler(documents, null));
      await tap(key('journal-tools'));
      await press('Ekspor hasil CSV');
      await press('Sertakan catatan');
      expect(saved, isNull);
      await press('Simpan berkas CSV');
      expect(saved, contains('"Kopi"'));
      await tap(key('privacy'));
      expect(key('journal-tools'), findsNothing);
      expect(t.takeException(), isNull);
    });
  }
}
