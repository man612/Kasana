import 'package:drift/native.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/book.dart';
import 'package:lajur/controller.dart';
import 'package:lajur/data/bridge.dart';
import 'package:lajur/data/ledger.dart';
import 'package:lajur/data/reviewed.dart';
import 'package:lajur/data/server_book.dart';
import 'package:lajur/data/session.dart';
import 'package:lajur/server.dart';
import 'package:material_ui/material_ui.dart';

import 'reviewed_test.dart' show Memory;
import 'server_widget_test.dart' show capture, page;

class _Feed extends ServerSession {
  _Feed() : super(Uri.parse('https://synthetic.invalid'), Memory());
  @override
  Owner get owner => Owner(origin, 1, 'IDR');
  @override
  Future<bool> restore() async => true;
  int count = 0, calls = 0;
  bool offline = false, stale = false;
  Future<void> Function()? during;
  String id(int i) =>
      '00000000-0000-4000-8000-${i.toString().padLeft(12, "0")}';
  @override
  Future<Object?> request(
    String path, {
    Object? body,
    String? key,
    String? method,
  }) async {
    final uri = Uri.parse(path);
    final params = uri.queryParameters;
    switch (uri.path) {
      case '/user':
        return {'id': 1};
      case '/user/settings':
        return {'timezone': 'WIB'};
      case '/accounts':
        return [
          {
            'id': 'a',
            'name': 'Harian',
            'currentBalance': 250000 - count * 12000,
            'userId': 1,
            'type': 'system',
            'status': 'active',
            'currencyCode': 'IDR',
            'accountCategory': 'cash',
          },
        ];
      case '/categories':
        return [
          for (final key in ['food', 'transportation', 'shopping', 'income'])
            {'id': key, 'key': key},
        ];
      case '/transactions/reviewed/incoming':
        calls++;
        final next = params['after'] != null;
        if (next && offline) throw const Refusal(0);
        if (next) expect(params['after'], id(49));
        return {
          'accountId': 'a',
          'actor': 1,
          'since': '2025-01-01T00:00:00.000Z',
          if (params.containsKey('since')) ...{
            'hasNext': count > 50 && !next,
            'items': [
              for (var i = next ? 50 : 0; i < count && (next || i < 50); i++)
                {
                  'id': id(i),
                  'reviewVersion': 'v1',
                  'createdAt': '2025-01-02T00:00:00.000Z',
                },
            ],
          },
        };
      case '/transactions':
      case '/transactions/by-ids':
        final journal = uri.path == '/transactions';
        if (!journal) await during?.call();
        final ids = journal
            ? List.generate(count, id)
            : params['ids']!.split(',');
        return [
          for (final k in ids)
            {
              'id': k,
              'reviewVersion': stale ? 'v2' : 'v1',
              'amount': 12000,
              'note': 'Sarapan',
              'time': '2025-01-02T00:00:00.000Z',
              'categoryId': 'food',
              'transactionType': 'expense',
              'accountId': 'a',
              'userId': 1,
              'transferNature': 'not_transfer',
              'isPlanned': false,
              'currencyCode': 'IDR',
              'paymentType': 'qris',
            },
        ];
      default:
        throw StateError(uri.path);
    }
  }
}

Future<BookBridge> _setup(_Feed api) async {
  final db = Ledger(NativeDatabase.memory());
  addTearDown(db.close);
  addTearDown(api.close);
  await db.account(0, const Account('Saku utama', 1000000, 0));
  final workspace = await Workspace.load(db);
  final container = ProviderContainer(
    overrides: [workspaceProvider.overrideWithValue(workspace)],
  );
  addTearDown(container.dispose);
  return BookBridge(
    container.read(bookProvider.notifier),
    await ServerBook.load(api),
  );
}

void main() {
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
  test(
    '51 entri, putus halaman dua, versi berubah dan cabut saat membaca',
    () async {
      final api = _Feed();
      final link = await _setup(api);
      bool active() => true;
      await link.enableIncoming('a', 0, active: active);
      final rule = (await link.db.rules(link.scope)).single;
      api.count = 51;
      api.offline = true;
      await expectLater(
        link.pull(rule, active: active),
        throwsA(isA<Refusal>()),
      );
      expect((await link.db.read()).lines, isEmpty);
      api.offline = false;
      api.stale = true;
      await expectLater(
        link.pull(rule, active: active),
        throwsA(isA<Refusal>()),
      );
      api.stale = false;
      api.during = () => link.db.revoke(rule);
      await expectLater(
        link.pull(rule, active: active),
        throwsA(isA<Refusal>()),
      );
      expect((await link.db.read()).lines, isEmpty);
      api.during = null;
      await link.enableIncoming('a', 0, active: active);
      final fresh = (await link.db.rules(link.scope)).single;
      expect(await link.pull(fresh, active: active), (added: 51, review: 0));
      expect(await link.pull(fresh, active: active), (added: 0, review: 0));
      expect(link.book.total, 388000);
      expect((await link.db.read()).total, 388000);
    },
  );
  test(
    'Transaksi lokal atomik saat aplikasi dijeda atau bukti belum ada',
    () async {
      final link = await _setup(_Feed());
      await link.enableIncoming('a', 0, active: () => true);
      final rule = (await link.db.rules(link.scope)).single;
      Line line() => Line('Contoh', -1000, 0, 0, DateTime.utc(2025), 'QRIS');
      final batch = [(remote: '1', line: line()), (remote: '2', line: line())];
      var checks = 0;
      await expectLater(
        link.local.receiveBatch(link.book, rule, batch, () => ++checks < 5),
        throwsStateError,
      );
      expect(await link.db.linked(link.scope), isEmpty);
      expect((await link.db.read()).lines, isEmpty);
      final pending = line();
      await link.local.post(pending);
      await link.db.reserve(link.scope, pending.id, 'pending', source: 'a');
      await expectLater(
        link.local.receiveBatch(link.book, rule, batch, () => true),
        throwsStateError,
      );
      expect((await link.db.read()).total, 999000);
    },
  );
  testWidgets('Cabut izin tanpa sesi dan tanpa jaringan', (t) async {
    final api = _Feed();
    final link = await _setup(api);
    await link.enableIncoming('a', 0, active: () => true);
    final calls = api.calls;
    api.close();
    await t.pumpWidget(
      MaterialApp(home: Scaffold(body: StopIncoming(link.db))),
    );
    await t.pumpAndSettle();
    await t.tap(find.text('Matikan salinan otomatis'));
    await t.pumpAndSettle();
    await t.tap(find.text('Kembali'));
    await t.pumpAndSettle();
    expect((await link.db.incomingPermissions()).length, 1);
    await t.tap(find.text('Matikan salinan otomatis'));
    await t.pumpAndSettle();
    await t.tap(find.text('Matikan semua izin'));
    await t.pumpAndSettle();
    expect(await link.db.incomingPermissions(), isEmpty);
    expect(api.calls, calls);
    expect(link.book.total, 1000000);
  });
  for (final width in [320, 393]) {
    testWidgets('Pilihan, salinan, privasi dan matikan di $width dp', (
      t,
    ) async {
      t.view.devicePixelRatio = 1;
      t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
      addTearDown(t.view.reset);
      final api = _Feed();
      final link = await _setup(api);
      final shot = GlobalKey();
      await t.pumpWidget(
        page(shot, ServerPage(api, hidden: false, local: link.local)),
      );
      await t.pumpAndSettle();
      Future<void> tap(Finder f) async {
        await t.ensureVisible(f.last);
        await t.pumpAndSettle();
        await t.tap(f.last);
        await t.pumpAndSettle();
        expect(t.takeException(), isNull);
      }

      Future<void> choose(String text) => tap(find.text(text));
      await choose('Salin otomatis');
      await choose('Periksa');
      expect(api.calls, 0);
      await capture(t, shot, width, 'izin');
      await choose('Izinkan salinan otomatis');
      expect((await link.db.rules(link.scope)).length, 1);
      await tap(find.byTooltip('Samarkan nominal'));
      final calls = api.calls;
      api.count = 1;
      await tap(find.byTooltip('Muat ulang'));
      expect(api.calls, calls);
      expect(link.book.lines, isEmpty);
      await tap(find.byTooltip('Buka nominal'));
      expect(link.book.lines.single.title, 'Sarapan');
      expect(find.text('1 disalin ke perangkat'), findsOneWidget);
      if (width == 320) {
        await t.drag(find.byType(ListView).first, const Offset(0, -205));
        await t.pumpAndSettle();
      }
      expect(find.textContaining('Tersalin'), findsOneWidget);
      await capture(t, shot, width, 'salinan');
      await choose('Salin otomatis');
      expect(
        t.getSize(find.widgetWithText(TextButton, 'Matikan')).height,
        greaterThanOrEqualTo(48),
      );
      await capture(t, shot, width, 'kelola');
      await choose('Matikan');
      expect(await link.db.rules(link.scope), isEmpty);
      expect(link.book.total, 988000);
      await t.pumpWidget(const SizedBox.shrink());
    });
  }
}
