import 'demo.dart';

import 'package:lajur/controller.dart';

import 'dart:io';
import 'dart:ui' as ui;

import 'package:material_ui/material_ui.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/main.dart';
import 'package:lajur/book.dart';
import 'package:lajur/pipit.dart';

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
  testWidgets('Kurangi gerak dan Kembali dari periksa', (tester) async {
    tester.platformDispatcher.accessibilityFeaturesTestValue =
        const FakeAccessibilityFeatures(disableAnimations: true);
    addTearDown(tester.platformDispatcher.clearAccessibilityFeaturesTestValue);
    await tester.pumpWidget(demo());
    Finder by(String key) => find.byKey(ValueKey(key));
    await tester.tap(by("next-card"));
    await tester.pump();
    expect(find.text('Mandiri Gold'), findsOneWidget);
    expect(find.text('BCA Utama'), findsNothing);
    await tester.pumpAndSettle();
    await tester.tap(by("add"));
    await tester.pumpAndSettle();
    await tester.enterText(by("amount"), '21000');
    await tester.pumpAndSettle();
    await tester.tap(by("review"));
    await tester.pumpAndSettle();
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
    expect(find.text('21.000'), findsOneWidget);
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
    expect(find.text('Rp7.448.000'), findsOneWidget);
  });
  for (final width in [320, 393]) {
    testWidgets('LAJUR $width', (tester) async {
      final view = tester.view;
      view.devicePixelRatio = 1;
      view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
      addTearDown(view.reset);
      final shotKey = GlobalKey();
      final out = Platform.environment['STUDIO_OUT'];
      Finder by(String key) => find.byKey(ValueKey(key));
      Future<void> capture(String name) async {
        expect(tester.takeException(), isNull);
        if (out == null) return;
        final layer =
            shotKey.currentContext!.findRenderObject() as RenderRepaintBoundary;
        await tester.runAsync(() async {
          final image = await layer.toImage(pixelRatio: 1);
          final bytes = await image.toByteData(format: ui.ImageByteFormat.png);
          final file = File('$out/$width-$name.png');
          await file.parent.create(recursive: true);
          await file.writeAsBytes(bytes!.buffer.asUint8List());
          image.dispose();
        });
      }

      var frame = 0;
      Future<void> play(int frames) async {
        if (Platform.environment['STUDIO_MOVIE'] != '$width' || out == null) {
          return;
        }
        for (int j = 0; j < frames; j++) {
          await tester.pump(const Duration(milliseconds: 50));
          await capture('frames/${(frame++).toString().padLeft(4, '0')}');
        }
      }

      Future<void> tap(String key) async {
        final size = tester.getSize(by(key));
        expect(size.width, greaterThanOrEqualTo(48), reason: key);
        expect(size.height, greaterThanOrEqualTo(48), reason: key);
        await tester.tap(by(key));
        await play(key == "save" ? 31 : 17);
        await tester.pumpAndSettle();
      }

      await tester.pumpWidget(RepaintBoundary(key: shotKey, child: demo()));
      await tester.runAsync(() async {
        for (final asset in [
          ...artwork,
          'assets/wallet_face.png',
          'assets/wallet_back.png',
        ]) {
          if (artwork.contains(asset)) {
            for (final n in [
              66.0,
              100.0,
              (width - (width == 320 ? 24 : 32)) *
                  (width == 320 ? 0.39 : 0.43) *
                  .74,
            ]) {
              await precacheImage(
                ResizeImage(AssetImage(asset), width: (n * 1.35).round()),
                tester.element(find.byType(LedgerShell)),
              );
            }
          }
          await precacheImage(
            AssetImage(asset),
            tester.element(find.byType(LedgerShell)),
          );
        }
      });
      await tester.pumpAndSettle();
      await capture('home');
      expect(
        tester.getRect(by('square-trend')).bottom,
        lessThanOrEqualTo(tester.getRect(by('add')).top),
      );
      await play(15);
      final scroll = await tester.startGesture(tester.getCenter(by('flow')));
      for (int i = 0; i < 16; i++) {
        await scroll.moveBy(const Offset(0, -19));
        await play(1);
      }
      await tester.pump(const Duration(milliseconds: 200));
      await scroll.up();
      await tester.pumpAndSettle();
      await capture('scroll');
      await play(14);
      final back = await tester.startGesture(Offset(width / 2, 116));
      for (int i = 0; i < 16; i++) {
        await back.moveBy(const Offset(0, 22));
        await play(1);
      }
      await back.up();
      await tester.pumpAndSettle();
      expect(find.text('Rp7.448.000'), findsOneWidget);
      await play(12);
      await tester.tap(by('pipit'));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 340));
      await capture('wave');
      await play(21);
      await tester.pumpAndSettle();
      final card = await tester.startGesture(tester.getCenter(by('next-card')));
      for (var i = 0; i < 9; i++) {
        await card.moveBy(const Offset(-9, 0));
        await play(1);
      }
      await card.up();
      await play(20);
      await tester.pumpAndSettle();
      await capture('bank');
      expect(find.text('Mandiri Gold'), findsOneWidget);
      await tap('privacy');
      await capture('hidden');
      expect(find.textContaining('Rp'), findsNothing);
      await tap('privacy');
      await tap('incoming');
      await capture('income');
      final chart = tester.getRect(by('flow'));
      expect(chart.width / 6, greaterThanOrEqualTo(48));
      await tester.tapAt(Offset(chart.left + 6, chart.center.dy));
      await play(12);
      await tester.pumpAndSettle();
      expect(find.text('Agustus 2026'), findsNWidgets(2));
      await capture('month');
      final finger = await tester.startGesture(
        Offset(chart.left + 5, chart.center.dy),
      );
      for (var i = 1; i <= 20; i++) {
        await finger.moveTo(
          Offset(chart.left + 5 + (chart.width - 10) * i / 20, chart.center.dy),
        );
        await play(1);
      }
      await finger.up();
      await play(10);
      await tester.pumpAndSettle();
      expect(find.text('Januari 2027'), findsNWidgets(2));
      await tap('outgoing');
      await tap('month');
      await capture('period');
      await tester.tap(find.text('Januari 2027').last);
      await play(10);
      await tester.pumpAndSettle();
      final rail = await tester.startGesture(tester.getCenter(by('tab0')));
      final distance =
          tester.getCenter(by('tab3')).dx - tester.getCenter(by('tab0')).dx;
      for (int i = 0; i < 16; i++) {
        await rail.moveBy(Offset(distance / 16, 0));
        await play(1);
      }
      await rail.up();
      await play(18);
      await tester.pumpAndSettle();
      expect(find.text('Pengeluaran Januari 2027'), findsOneWidget);
      await capture('analysis');
      await tap('tab1');
      await capture('accounts');
      await tap('account0');
      await capture('mutasi');
      final pencil = find.byTooltip('Ubah nama dan kartu');
      if (pencil.hitTestable().evaluate().isEmpty) {
        await tester.ensureVisible(pencil);
      }
      await tester.pumpAndSettle();
      await tester.tap(pencil);
      await tester.pumpAndSettle();
      expect(by('opening'), findsNothing);
      await tester.enterText(by('name'), 'BCA Harian');
      await tester.pumpAndSettle();
      await capture('edit-account');
      await tester.tap(find.text('Simpan rekening'));
      await tester.pumpAndSettle();
      expect(find.text('Mutasi BCA Harian'), findsOneWidget);
      await tester.dragFrom(Offset(width / 2, 210), const Offset(0, 485));
      await tester.pumpAndSettle();
      expect(find.text('BCA Harian'), findsWidgets);
      expect(find.text('Rp6.713.500'), findsWidgets);
      await tap('account1');
      await tap('tab2');
      await capture('journal');
      await tap('filter3');
      await capture('empty');
      await tap('tab0');
      await tap('add');
      for (final input in ['3', '32', '325', '3250', '32500']) {
        await tester.enterText(by('amount'), input);
        await play(3);
      }
      await tester.pumpAndSettle();
      await capture('input');
      await tap('date');
      await capture('calendar');
      await tester.tap(find.text('Minggu, 17'));
      await tester.pumpAndSettle();
      expect(find.text('Pilih 17 Jan 2027'), findsOneWidget);
      await capture('calendar-pick');
      await tester.binding.handlePopRoute();
      await tester.pumpAndSettle();
      await tap('review');
      await capture('review');
      expect(find.text('Rp702.000'), findsOneWidget);
      expect(find.text('Mandiri Gold'), findsWidgets);
      await tap('edit');
      await tap('review');
      await tap('save');
      await capture('saved');
      await play(12);
      expect(find.text('Rp702.000'), findsOneWidget);
      expect(find.text('Rp379.500'), findsOneWidget);
      expect(find.text('Rp7.415.500'), findsOneWidget);
      await tap('next-card');
      expect(find.text('Rp6.713.500'), findsOneWidget);
      await tap('tab3');
      await capture('after-analysis');
      expect(find.text('Rp221.000'), findsOneWidget);
      final sim = find.text('Simulasi investasi');
      for (int i = 0; i < 6; i++) {
        if (sim.hitTestable().evaluate().isNotEmpty) break;
        await tester.dragFrom(Offset(width / 2, 440), const Offset(0, -310));
        await tester.pumpAndSettle();
      }
      expect(sim.hitTestable(), findsOneWidget);
      expect(find.text('−Rp0'), findsNothing);
      expect(find.text('+Rp0'), findsNothing);
      await capture('comparison');
      await tester.tap(sim);
      await tester.pumpAndSettle();
      await tester.enterText(find.byType(TextField).first, '1000000');
      await tester.enterText(find.byType(TextField).at(1), '500000');
      await tester.pumpAndSettle();
      expect(find.text('Rp61.000.000'), findsWidgets);
      await capture('simulation');
      await tester.binding.handlePopRoute();
      await tester.pumpAndSettle();
      await play(12);
      await tap('tab0');
      await tap('settings');
      await tap('layout');
      await capture('layout');
      await tap('tile-1');
      await tap('tile-5');
      await tap('move-5--1');
      await tap('move-5--1');
      await tap('move-5--1');
      await tester.tap(find.text('Terapkan susunan'));
      await tester.pumpAndSettle();
      await tester.binding.handlePopRoute();
      await tester.pumpAndSettle();
      expect(by('next-card'), findsNothing);
      await tap('limit');
      await tester.enterText(by('budget-input'), '600000');
      await tester.tap(find.text('Simpan batas'));
      await tester.pumpAndSettle();
      expect(find.text('Rp220.500'), findsOneWidget);
      await capture('budget');
      await tester.pumpWidget(const SizedBox());
      await tester.pumpWidget(
        RepaintBoundary(key: shotKey, child: Lajur(Workspace(Book()))),
      );
      await tester.pumpAndSettle();
      await capture('first-use');
      await tap('start');
      await tester.enterText(by('name'), 'Rekening harian');
      await tester.enterText(by('opening'), '250000');
      await tester.pumpAndSettle();
      await tester.runAsync(() async {
        for (final asset in artwork.take(4)) {
          await precacheImage(
            ResizeImage(AssetImage(asset), width: 135),
            tester.element(by('name')),
          );
        }
      });
      await tester.pumpAndSettle();
      await capture('create');
      await tester.tap(find.text('Simpan rekening'));
      await tester.pumpAndSettle();
      expect(by('next-card'), findsNothing);
      expect(find.text('Rp250.000'), findsOneWidget);
      await capture('single');
      await tap('add');
      await tester.tap(find.text('Transfer'));
      await tester.pumpAndSettle();
      expect(find.textContaining('Tambahkan rekening kedua'), findsOneWidget);
    });
  }
}
