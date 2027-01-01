import 'dart:io';

import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/book.dart';
import 'package:lajur/book_day.dart';
import 'package:lajur/controller.dart';
import 'package:lajur/data/reviewed.dart';
import 'package:lajur/data/session.dart';
import 'package:lajur/planner.dart';
import 'package:lajur/server.dart';
import 'package:material_ui/material_ui.dart';

import 'reviewed_test.dart' show Memory;
import 'server_widget_test.dart' show capture, page;

class _CalendarApi extends ServerSession {
  _CalendarApi() : super(Uri.parse('https://synthetic.invalid'), Memory());
  @override
  Owner get owner => Owner(origin, 1, 'IDR');
  @override
  Future<bool> restore() async => true;
  String zone = 'WIB';
  int writes = 0, reads = 0;
  final open = <String, dynamic>{
    'id': 'current',
    'subscriptionId': 'net',
    'dueDate': '2028-02-29',
    'status': 'upcoming',
  };
  @override
  Future<Object?> request(
    String path, {
    Object? body,
    String? key,
    String? method,
  }) async {
    if (body == null) reads++;
    switch (path.split('?').first) {
      case '/user':
        return {'id': 1};
      case '/accounts':
        return [
          {
            'id': 'account',
            'name': 'Tunai',
            'userId': 1,
            'status': 'active',
            'currencyCode': 'IDR',
            'type': 'system',
            'accountCategory': 'cash',
            'currentBalance': 820000,
          },
        ];
      case '/user/settings':
        return {'timezone': zone};
      case '/user/settings/timezone':
        expect(method, 'PATCH');
        writes++;
        final change = body as Json;
        if (change['before'] != zone) throw const Refusal(409);
        zone = change['after'];
        return {'timezone': zone};
      case '/transactions':
      case '/categories':
        return [];
      case '/stats/net-worth-history':
        return {'points': []};
      case '/subscriptions':
        return [
          {
            'id': 'net',
            'userId': 1,
            'name': 'Internet rumah',
            'type': 'subscription',
            'frequency': 'monthly',
            'transactionType': 'expense',
            'expectedAmount': 255000,
            'expectedCurrencyCode': 'IDR',
            'accountId': 'account',
            'isActive': true,
            'autoRecord': false,
            'currentPeriod': open,
          },
          if (!path.contains('isActive=true'))
            {
              'id': 'water',
              'userId': 1,
              'name': 'Air',
              'expectedAmount': 78000,
              'expectedCurrencyCode': 'IDR',
              'isActive': true,
              'currentPeriod': {'dueDate': '2028-03-01', 'status': 'upcoming'},
            },
        ];
      case '/subscriptions/net/periods':
        return {
          'total': 3,
          'periods': [
            open,
            {
              'id': 'prev',
              'subscriptionId': 'net',
              'dueDate': '2028-01-31',
              'status': 'paid',
              'transactionId': 'old',
            },
            {
              'id': 'dec',
              'subscriptionId': 'net',
              'dueDate': '2027-12-31',
              'status': 'skipped',
            },
          ],
        };
      default:
        throw StateError(path);
    }
  }
}

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  setUpAll(() async {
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
  for (final (index, zone) in zones.indexed) {
    testWidgets('Tengah malam $zone, lanjut dari latar dan timer berhenti', (
      t,
    ) async {
      final due = DateTime.utc(2028, 2, 29);
      final start = instantOf(due, index);
      var now = start.subtract(const Duration(seconds: 2));
      await t.pumpWidget(
        MaterialApp(
          home: BookDay(
            zone: index,
            clock: () => now,
            builder: (day) => Text(DueTiming.compare(due, day).label),
          ),
        ),
      );
      expect(find.text('Belum jatuh tempo'), findsOneWidget);
      now = start;
      await t.pump(const Duration(seconds: 2));
      expect(find.text('Jatuh tempo hari ini'), findsOneWidget);
      t.binding.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
      t.binding.handleAppLifecycleStateChanged(AppLifecycleState.hidden);
      t.binding.handleAppLifecycleStateChanged(AppLifecycleState.paused);
      now = start.add(const Duration(days: 1));
      t.binding.handleAppLifecycleStateChanged(AppLifecycleState.hidden);
      t.binding.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
      t.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
      await t.pumpAndSettle();
      expect(find.text('Lewat jatuh tempo'), findsOneWidget);
      await t.pumpWidget(const SizedBox());
      expect(t.takeException(), isNull);
    });
  }
  testWidgets(
    'Detail jadwal perangkat menyala saat jatuh tempo tanpa mencatat otomatis',
    (t) async {
      t.view.devicePixelRatio = 1;
      t.view.physicalSize = const Size(320, 640);
      addTearDown(t.view.reset);
      final due = DateTime.utc(2028, 3, 1);
      var now = DateTime.utc(2028, 2, 29, 14, 59, 55);
      final schedule = Schedule(
        Line('Listrik', -80000, 0, 0, due, 'QRIS'),
        IntervalPlan.monthly,
      );
      final original = Book(
        zone: 2,
        now: now,
        accounts: const [Account('Tunai', 100000, 0)],
        schedules: [schedule],
      );
      final container = ProviderContainer(
        overrides: [
          workspaceProvider.overrideWithValue(
            Workspace(original, clock: () => now),
          ),
        ],
      );
      addTearDown(container.dispose);
      await t.pumpWidget(
        UncontrolledProviderScope(
          container: container,
          child: page(GlobalKey(), const PlannerPage(0, {})),
        ),
      );
      await t.pumpAndSettle();
      await t.tap(find.text('Listrik'));
      await t.pumpAndSettle();
      expect(find.text('Catat periode ini'), findsNothing);
      now = DateTime.utc(2028, 2, 29, 15);
      await t.pump(const Duration(seconds: 5));
      await t.pumpAndSettle();
      expect(find.text('Catat periode ini'), findsOneWidget);
      expect(find.text('Jatuh tempo hari ini · WIT'), findsOneWidget);
      expect(container.read(bookProvider).lines, isEmpty);
      expect(container.read(bookProvider).total, 100000);
      await t.binding.handlePopRoute();
      await t.pumpAndSettle();
    },
  );

  for (final width in [320, 393]) {
    testWidgets('Zona server dan tagihan lintas tanggal, $width dp', (t) async {
      t.view.devicePixelRatio = 1;
      t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
      addTearDown(t.view.reset);
      final api = _CalendarApi();
      final shot = GlobalKey();
      var now = DateTime.utc(2028, 2, 29, 15, 59, 55);
      await t.pumpWidget(
        page(shot, ServerPage(api, hidden: false, clock: () => now)),
      );
      await t.pumpAndSettle();
      int frame = 0;
      Future<void> sample(int n) async {
        if (width != 320 || Platform.environment['ZONE_MOTION'] != '1') {
          return;
        }
        for (int i = 0; i < n; i++) {
          await t.pump(const Duration(milliseconds: 40));
          await capture(
            t,
            shot,
            width,
            'frame-${(frame++).toString().padLeft(3, '0')}',
          );
        }
      }

      Future<void> tap(Finder f, {int frames = 0}) async {
        await t.ensureVisible(f.last);
        await t.pumpAndSettle();
        await t.tap(f.last);
        await sample(frames);
        await t.pumpAndSettle();
        expect(t.takeException(), isNull);
      }

      Future<void> choose(String label) => tap(find.text(label));
      Future<void> back() async {
        await t.binding.handlePopRoute();
        await t.pumpAndSettle();
      }

      Finder key(String id) => find.byKey(ValueKey(id));
      expect(t.getSize(key('server-zone')).height, greaterThanOrEqualTo(48));
      await tap(key('server-zone'));
      await tap(key('zone-WIT'));
      await back();
      expect(api.writes, 0);
      await tap(key('server-zone'));
      for (final zone in zones) {
        expect(t.getSize(key('zone-$zone')).height, greaterThanOrEqualTo(48));
      }
      expect(find.text('1 Mar 2028 · 00:59'), findsOneWidget);
      await capture(t, shot, width, 'zona');
      await sample(24);
      await tap(key('zone-WITA'), frames: 36);
      await capture(t, shot, width, 'periksa');
      await tap(find.text('Simpan zona'), frames: 32);
      await sample(14);
      expect(api.writes, 1);
      expect(api.zone, 'WITA');
      expect(find.text('Rp820.000'), findsWidgets);
      await choose('Rencana, aset dan pengaturan');
      await choose('Tagihan');
      expect(find.text('Jatuh tempo hari ini'), findsOneWidget);
      expect(find.text('Belum jatuh tempo'), findsOneWidget);
      await capture(t, shot, width, 'sebelum');
      final reads = api.reads;
      now = DateTime.utc(2028, 2, 29, 16);
      await t.pump(const Duration(seconds: 5));
      await t.pumpAndSettle();
      expect(api.reads, reads);
      expect(find.text('Lewat jatuh tempo'), findsOneWidget);
      expect(find.text('Jatuh tempo hari ini'), findsOneWidget);
      await capture(t, shot, width, 'sesudah');
      await choose('Internet rumah');
      expect(find.text('Lewat jatuh tempo · WITA'), findsOneWidget);
      await choose('Riwayat periode');
      expect(find.text('Lewat jatuh tempo'), findsOneWidget);
      expect(find.text('Lunas'), findsOneWidget);
      expect(find.text('Dilewati'), findsOneWidget);
      expect(api.open['status'], 'upcoming');
      await back();
      await choose('Ringkasan server');
      expect(find.text('Lewat jatuh tempo'), findsOneWidget);
      expect(find.text('29 Feb 2028'), findsOneWidget);
      await back();
      await tap(key('server-zone'));
      await tap(key('zone-WIT'));
      api.zone = 'WIB';
      await choose('Simpan zona');
      expect(api.zone, 'WIB');
      expect(find.textContaining('Zona sudah berubah'), findsOneWidget);
      expect(api.writes, 2);
      await tap(find.byTooltip('Samarkan nominal'));
      expect(key('server-zone'), findsNothing);
      expect(find.text('Rp820.000'), findsNothing);
      expect(await api.queue.pending(), isEmpty);
    });
  }
}
