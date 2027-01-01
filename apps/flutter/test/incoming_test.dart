import 'dart:io';

import 'package:drift/native.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/book.dart';
import 'package:lajur/controller.dart';
import 'package:lajur/components.dart' show EntrySheet;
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
  int count = 0, calls = 0, posts = 0;
  String categoryName = 'Makan di luar';
  bool renameAtPost = false, conflictAtPost = false;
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
            {'id': key, 'key': key, 'name': key == 'food' ? categoryName : key},
        ];
      case '/transactions/reviewed/receipt':
        throw const Refusal(404);
      case '/transactions/reviewed':
        final command = body as Json;
        expect(command['command'], key);
        expect(command['approval'], {
          'accountName': 'Harian',
          'categoryName': 'Makan di luar',
          'categoryKey': 'food',
          'comparison': {
            'since': '2025-01-01T00:00:00.000Z',
            'zone': 'WIB',
            'linked': [],
          },
        });
        expect(command['payload']['amount'], 12000);
        expect(command['payload']['accountId'], 'a');
        expect(command['payload']['note'], 'Sarapan');
        expect(
          DateTime.parse(command['payload']['time']),
          DateTime.utc(2025, 1, 2),
        );
        expect(command['accounts'].single['balance'], 250000);
        posts++;
        if (conflictAtPost) throw const Refusal(409);
        if (renameAtPost) {
          categoryName = 'Kebutuhan rumah';
          throw const Refusal(409);
        }
        count++;
        return {
          'command': key,
          'operation': 'post',
          'ids': [id(count - 1)],
        };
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
  test(
    'Kecocokan terdahulu bertahan sesudah edit lokal, batal dan pencabutan',
    () async {
      final api = _Feed();
      final link = await _setup(api);
      bool active() => true;
      final old = Line(
        'Pagi',
        -12000,
        0,
        0,
        DateTime.utc(2025, 1, 1, 18),
        'QRIS',
      );
      await link.local.post(old);
      await link.enableIncoming('a', 0, active: active);
      final rule = (await link.db.rules(link.scope)).single;
      api.count = 1;
      late IncomingMatch match;
      Future<IncomingResult> check() =>
          link.pull(rule, active: active, onHeld: (r) => match = r.single);
      expect(await check(), (added: 0, review: 1));
      final seen = link.book;
      await expectLater(
        link.db.receive(link.scope, match.remote, match.line, 'a'),
        throwsStateError,
      );
      expect((await link.candidatesFor(match, seen)).single.id, old.id);
      await link.local.revise(
        seen,
        old,
        replacement: Line('Baru', -14500, 0, 0, old.at, old.via, id: old.id),
      );
      await expectLater(
        link.resolveMatch(match, seen, existing: old, active: active),
        throwsA(isA<Refusal>()),
      );
      expect(await check(), (added: 0, review: 1));
      expect(await link.candidatesFor(match, link.book), isEmpty);
      await expectLater(
        link.resolveMatch(match, link.book, existing: old, active: active),
        throwsA(isA<Refusal>()),
      );
      var checks = 0;
      await expectLater(
        link.db.decide(
          rule,
          (remote: match.remote, line: match.line),
          null,
          () => ++checks < 2,
        ),
        throwsStateError,
      );
      expect((await link.db.read()).total, 985500);
      expect(await link.db.held(rule), {match.remote});
      api.during = () => link.db.revoke(rule);
      await expectLater(
        link.resolveMatch(match, link.book, existing: null, active: active),
        throwsA(isA<Refusal>()),
      );
      expect(await link.db.held(rule), isEmpty);
      expect(
        (await link.db.customSelect('SELECT * FROM incoming_holds').get()),
        isEmpty,
      );
      expect((await link.db.read()).total, 985500);
    },
  );
  testWidgets('Dua entri serupa · pilih ID dan salin terpisah di 320 dp', (
    t,
  ) async {
    t.view.devicePixelRatio = 1;
    t.view.physicalSize = const Size(320, 640);
    addTearDown(t.view.reset);
    final api = _Feed();
    final link = await _setup(api);
    for (final name in ['Sarapan A', 'Sarapan B']) {
      await link.local.post(
        Line(name, -12000, 0, 0, DateTime.utc(2025, 1, 2), 'QRIS'),
      );
    }
    await link.enableIncoming('a', 0, active: () => true);
    api.count = 2;
    await t.pumpWidget(
      page(GlobalKey(), ServerPage(api, hidden: false, local: link.local)),
    );
    await t.pumpAndSettle();
    Future<void> tap(Finder f) async {
      await t.ensureVisible(f.last);
      await t.pumpAndSettle();
      await t.tap(f.last);
      await t.pumpAndSettle();
      expect(t.takeException(), isNull);
    }

    await tap(find.text('Periksa 2 transaksi mirip'));
    await tap(find.textContaining('#000001'));
    expect(find.text('Sarapan B'), findsOneWidget);
    await tap(find.text('Ini transaksi berbeda'));
    await t.binding.handlePopRoute();
    await t.pumpAndSettle();
    expect(find.text('Bandingkan transaksi'), findsOneWidget);
    expect(link.book.total, 976000);
    await tap(find.text('Ini transaksi berbeda'));
    await tap(find.text('Salin sebagai transaksi baru'));
    expect(link.book.total, 964000);
    expect((await link.db.matches(link.scope, [api.id(0), api.id(1)])).keys, [
      api.id(1),
    ]);
    expect(find.text('Periksa 1 transaksi mirip'), findsOneWidget);
    await t.pumpWidget(const SizedBox.shrink());
  });
  test('Izin keluar gugur saat edit, buang dan pencabutan lokal', () async {
    final api = _Feed();
    final link = await _setup(api);
    bool active() => true;
    await link.enableIncoming('a', 0, active: active);
    final rule = (await link.db.rules(link.scope)).single;
    await link.pull(rule, active: active);
    Line entry() =>
        Line('Sarapan', -12000, 0, 0, DateTime.utc(2025, 1, 2), 'QRIS');
    final saved = (await link.db.targets(link.scope)).single;
    final first = entry();
    await link.local.postApproved(first, saved);
    await expectLater(
      link.local.postApproved(entry(), saved),
      throwsStateError,
    );
    expect(link.book.lines.length, 1);
    await link.local.revise(
      link.book,
      first,
      replacement: Line('Baru', -1000, 0, 0, first.at, first.via, id: first.id),
    );
    expect(await link.db.approvals(link.scope), isEmpty);
    final next = entry();
    await link.local.postApproved(next, saved);
    await link.local.revise(link.book, next);
    expect(await link.db.approvals(link.scope), isEmpty);
    await link.local.postApproved(entry(), saved);
    await link.db.revoke(rule);
    expect(await link.db.approvals(link.scope), isEmpty);
    await expectLater(
      link.local.postApproved(entry(), saved),
      throwsStateError,
    );
    expect(await link.sendApproved(active: active), SendResult.empty);
    expect(api.posts, 0);
  });
  test(
    'Izin keluar diblokir saat saldo sama tetapi entri mirip baru tiba',
    () async {
      final api = _Feed();
      final link = await _setup(api);
      bool active() => true;
      await link.enableIncoming('a', 0, active: active);
      final rule = (await link.db.rules(link.scope)).single;
      await link.pull(rule, active: active);
      await link.local.postApproved(
        Line('Sarapan', -12000, 0, 0, DateTime.utc(2025, 1, 2), 'QRIS'),
        (await link.db.targets(link.scope)).single,
      );
      api.count = 1;
      expect(await link.sendApproved(active: active), SendResult.held);
      expect((await link.db.approvals(link.scope)).single.blocked, true);
      expect((await link.db.held(rule)).length, 1);
      expect(api.posts, 0);
    },
  );
  test(
    'Izin keluar tidak memproyeksikan saldo dari antrean yang putus',
    () async {
      final api = _Feed();
      final link = await _setup(api);
      await link.enableIncoming('a', 0, active: () => true);
      final rule = (await link.db.rules(link.scope)).single;
      await link.pull(rule, active: () => true);
      final first = Line(
        'Satu',
        -12000,
        0,
        0,
        DateTime.utc(2025, 1, 2),
        'QRIS',
      );
      final second = Line('Dua', -3000, 0, 0, DateTime.utc(2025, 1, 3), 'QRIS');
      Future<SendTarget> option() async =>
          (await link.db.targets(link.scope)).single;
      await link.local.postApproved(first, await option());
      expect((await option()).balance, 238000);
      await link.local.postApproved(second, await option());
      expect((await option()).balance, 235000);
      await link.db.cancelApproval(first.id);
      expect(await link.db.targets(link.scope), isEmpty);
      expect(await link.sendApproved(active: () => true), SendResult.held);
      expect(api.posts, 0);
      await link.db.cancelApproval(second.id);
      expect((await option()).balance, 250000);
      expect(link.book.total, 985000);
    },
  );

  for (final width in [320, 393]) {
    testWidgets('Saldo sama, periksa bukti tanpa kirim ulang di $width dp', (
      t,
    ) async {
      t.view.devicePixelRatio = 1;
      t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
      addTearDown(t.view.reset);
      final api = _Feed()..conflictAtPost = true;
      final link = await _setup(api);
      await link.enableIncoming('a', 0, active: () => true);
      final rule = (await link.db.rules(link.scope)).single;
      await link.pull(rule, active: () => true);
      await link.local.postApproved(
        Line('Sarapan', -12000, 0, 0, DateTime.utc(2025, 1, 2), 'QRIS'),
        (await link.db.targets(link.scope)).single,
      );
      final shot = GlobalKey();
      await t.pumpWidget(
        page(shot, ServerPage(api, hidden: false, local: link.local)),
      );
      await t.pumpAndSettle();
      expect(find.text('Pengiriman ditahan'), findsOneWidget);
      expect(find.text('2 Jan 2025 · WIB'), findsOneWidget);
      expect(find.text('Kirim ulang'), findsNothing);
      expect(find.text('Coba otomatis hingga 3 kali'), findsNothing);
      final record =
          width == 320 &&
          Platform.environment['RACE_MOTION'] == '1' &&
          Platform.environment['RECEIPT_OUT'] != null;
      var frame = 0;
      Future<void> sample(int frames) async {
        if (!record) return;
        for (var i = 0; i < frames; i++) {
          await t.pump(const Duration(milliseconds: 40));
          await capture(
            t,
            shot,
            width,
            'frame-${(frame++).toString().padLeft(3, '0')}',
          );
        }
      }

      await capture(t, shot, width, 'tahan');
      await sample(22);
      await t.tap(find.text('Periksa bukti'));
      await sample(18);
      await t.pumpAndSettle();
      expect(api.posts, 1);
      expect(find.text('Kirim ulang'), findsNothing);
      await capture(t, shot, width, 'bukti');
      await sample(20);
      await t.tap(find.text('Minta pembatalan'));
      await sample(15);
      await t.pumpAndSettle();
      expect(find.text('Periksa dan batalkan'), findsOneWidget);
      await capture(t, shot, width, 'batal');
      await sample(24);
      await t.binding.handlePopRoute();
      await sample(16);
      await t.pumpAndSettle();
      expect((await api.queue.pending()).single['conflict'], true);
      expect((await api.queue.pending()).single['cancel'], isNull);
      expect(api.posts, 1);
      await t.pumpWidget(const SizedBox.shrink());
    });
  }

  testWidgets(
    'Izin keluar konflik setelah pemeriksaan, tanpa tombol kirim ulang',
    (t) async {
      t.view.devicePixelRatio = 1;
      t.view.physicalSize = const Size(320, 640);
      addTearDown(t.view.reset);
      final api = _Feed()..renameAtPost = true;
      final link = await _setup(api);
      await link.enableIncoming('a', 0, active: () => true);
      final rule = (await link.db.rules(link.scope)).single;
      await link.pull(rule, active: () => true);
      await link.local.postApproved(
        Line('Sarapan', -12000, 0, 0, DateTime.utc(2025, 1, 2), 'QRIS'),
        (await link.db.targets(link.scope)).single,
      );
      final shot = GlobalKey();
      await t.pumpWidget(
        page(shot, ServerPage(api, hidden: false, local: link.local)),
      );
      await t.pumpAndSettle();
      expect(find.text('Kebutuhan rumah'), findsOneWidget);
      expect(find.text('Kirim ulang'), findsNothing);
      expect(find.text('Coba otomatis hingga 3 kali'), findsNothing);
      expect(find.text('Minta pembatalan'), findsOneWidget);
      await capture(t, shot, 320, 'konflik');
      await t.tap(find.text('Periksa bukti'));
      await t.pumpAndSettle();
      expect(find.text('Kirim ulang'), findsNothing);
      expect(api.posts, 1);
      expect(
        (await api.queue.pending()).single['body']['approval']['categoryName'],
        'Makan di luar',
      );
      expect(link.book.total, 988000);
      await t.pumpWidget(const SizedBox.shrink());
    },
  );
  for (final renamed in [true, false]) {
    testWidgets(
      'Izin keluar tertahan dan dicabut di 320 dp, ganti kategori $renamed',
      (t) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = const Size(320, 640);
        addTearDown(t.view.reset);
        final api = _Feed();
        final link = await _setup(api);
        await link.enableIncoming('a', 0, active: () => true);
        final rule = (await link.db.rules(link.scope)).single;
        await link.pull(rule, active: () => true);
        await link.local.postApproved(
          Line('Sarapan', -12000, 0, 0, DateTime.utc(2025, 1, 2), 'QRIS'),
          (await link.db.targets(link.scope)).single,
        );
        if (renamed) {
          api.categoryName = 'Belanja kantor';
        } else {
          api.count = 1;
        }
        final shot = GlobalKey();
        await t.pumpWidget(
          page(shot, ServerPage(api, hidden: false, local: link.local)),
        );
        await t.pumpAndSettle();
        expect(await link.db.targets(link.scope), isEmpty);
        await t.tap(find.text('Pengiriman lokal · 1'));
        await t.pumpAndSettle();
        expect(find.text('Tertahan'), findsOneWidget);
        if (renamed) {
          expect(find.text('Makan di luar'), findsOneWidget);
          expect(find.text('Belanja kantor'), findsOneWidget);
          expect(find.text('Rp250.000'), findsAtLeastNWidgets(2));
        }
        await capture(t, shot, 320, renamed ? 'berubah' : 'tertahan');
        await t.tap(find.text('Batalkan izin kirim'));
        await t.pumpAndSettle();
        expect(await link.db.approvals(link.scope), isEmpty);
        expect(link.book.lines.single.title, 'Sarapan');
        expect(link.book.total, 988000);
        expect(api.posts, 0);
        await t.pumpWidget(const SizedBox.shrink());
      },
    );
  }
  for (final width in [320, 393]) {
    testWidgets('Izin keluar opsional, edit, privat dan bukti di $width dp', (
      t,
    ) async {
      t.view.devicePixelRatio = 1;
      t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
      addTearDown(t.view.reset);
      final api = _Feed();
      final link = await _setup(api);
      bool active() => true;
      await link.enableIncoming('a', 0, active: active);
      final rule = (await link.db.rules(link.scope)).single;
      await link.pull(rule, active: active);
      final targets = await link.db.targets(link.scope);
      final shot = GlobalKey();
      await t.pumpWidget(
        page(
          shot,
          Scaffold(
            body: Builder(
              builder: (context) => Center(
                child: TextButton(
                  onPressed: () => showModalBottomSheet<Line>(
                    context: context,
                    isScrollControlled: true,
                    useSafeArea: true,
                    backgroundColor: Colors.transparent,
                    builder: (_) => EntrySheet(
                      book: link.book.refresh(DateTime.utc(2025, 1, 2)),
                      initialBank: 0,
                      showPipit: false,
                      submit: link.local.post,
                      targets: targets,
                      serverActor: 'synthetic.invalid · pengguna 1',
                      approve: link.local.postApproved,
                    ),
                  ),
                  child: const Text('Catat'),
                ),
              ),
            ),
          ),
        ),
      );
      await t.pumpAndSettle();
      final record =
          width == 320 &&
          Platform.environment['SEND_MOTION'] == '1' &&
          Platform.environment['RECEIPT_OUT'] != null;
      var frame = 0;
      Future<void> sample(int frames) async {
        if (!record) return;
        for (var i = 0; i < frames; i++) {
          await t.pump(const Duration(milliseconds: 40));
          await capture(
            t,
            shot,
            width,
            'frame-${(frame++).toString().padLeft(3, '0')}',
          );
        }
      }

      var filming = false;
      Future<void> tap(Finder finder) async {
        if (finder.last.hitTestable().evaluate().isEmpty) {
          await t.ensureVisible(finder.last);
        }
        await t.pumpAndSettle();
        await t.tap(finder.last);
        if (filming) await sample(12);
        await t.pumpAndSettle();
        expect(t.takeException(), isNull);
      }

      Future<void> choose(String name) => tap(find.text(name));
      Future<void> key(String name) => tap(find.byKey(ValueKey(name)));
      await choose('Catat');
      await t.enterText(find.byKey(const ValueKey('amount')), '12000');
      await t.enterText(find.byType(TextField).last, 'Sarapan');
      FocusManager.instance.primaryFocus?.unfocus();
      await t.pumpAndSettle();
      await key('review');
      filming = true;
      await sample(20);
      await choose('Kirim ke server?');
      expect(find.text('Makan di luar'), findsOneWidget);
      await capture(t, shot, width, 'izin');
      await sample(25);
      await choose('Izinkan satu transaksi');
      await sample(20);
      filming = false;
      expect(find.text('Akan dikirim'), findsOneWidget);
      expect(await link.db.approvals(link.scope), isEmpty);
      await key('edit');
      await key('review');
      expect(find.text('Akan dikirim'), findsNothing);
      await choose('Kirim ke server?');
      await choose('Izinkan satu transaksi');
      for (final action in ['edit', 'save']) {
        final box = t.getRect(find.byKey(ValueKey(action)));
        expect(box.height, greaterThanOrEqualTo(48));
        expect(box.width, greaterThanOrEqualTo(48));
        expect(box.bottom, lessThanOrEqualTo(t.view.physicalSize.height));
      }
      expect(
        t.getTopLeft(find.text('Pengeluaran').last).dy,
        greaterThan(t.getBottomLeft(find.text('Periksa transaksi')).dy),
      );
      await capture(t, shot, width, 'periksa');
      await key('save');
      expect((await link.db.approvals(link.scope)).length, 1);
      expect(api.posts, 0);
      expect(link.book.total, 988000);
      await t.pumpWidget(const SizedBox.shrink());
      await t.pumpWidget(
        page(shot, ServerPage(api, local: link.local, hidden: true)),
      );
      await t.pumpAndSettle();
      expect(api.posts, 0);
      await choose('Tampilkan buku');
      expect(api.posts, 1);
      expect(
        find.text('1 transaksi diterima server. Saldo lokal tetap.'),
        findsOneWidget,
      );
      await capture(t, shot, width, 'diterima');
      await tap(find.byTooltip('Muat ulang'));
      expect(api.posts, 1);
      expect(link.book.total, 988000);
      expect(await link.db.approvals(link.scope), isEmpty);
      await t.pumpWidget(const SizedBox.shrink());
    });
    testWidgets('Bandingkan · tautkan atau salin di $width dp', (t) async {
      t.view.devicePixelRatio = 1;
      t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
      addTearDown(t.view.reset);
      final api = _Feed();
      final link = await _setup(api);
      await link.local.post(
        Line(
          'Bubur ayam',
          -12000,
          0,
          0,
          DateTime.utc(2025, 1, 2, 0, 3),
          'Tunai',
        ),
      );
      await link.enableIncoming('a', 0, active: () => true);
      api.count = 1;
      final shot = GlobalKey();
      await t.pumpWidget(
        page(shot, ServerPage(api, hidden: false, local: link.local)),
      );
      await t.pumpAndSettle();
      final record =
          width == 320 &&
          Platform.environment['MATCH_MOTION'] == '1' &&
          Platform.environment['RECEIPT_OUT'] != null;
      var frame = 0;
      Future<void> sample(int frames) async {
        if (!record) return;
        for (var i = 0; i < frames; i++) {
          await t.pump(const Duration(milliseconds: 40));
          await capture(
            t,
            shot,
            width,
            'frame-${(frame++).toString().padLeft(3, '0')}',
          );
        }
      }

      await sample(16);
      Future<void> tap(Finder f) async {
        if (f.last.hitTestable().evaluate().isEmpty) {
          await t.ensureVisible(f.last);
        }
        await t.pumpAndSettle();
        await t.tap(f.last);
        await sample(28);
        await t.pumpAndSettle();
        expect(t.takeException(), isNull);
      }

      Future<void> choose(String text) => tap(find.text(text));
      const review = 'Periksa 1 transaksi mirip';
      await choose(review);
      await capture(t, shot, width, 'bandingkan');
      await choose('Ini transaksi berbeda');
      expect(find.text('Rp976.000'), findsOneWidget);
      await capture(t, shot, width, 'terpisah');
      await choose('Kembali');
      expect(link.book.total, 988000);
      expect(find.text('Bandingkan transaksi'), findsOneWidget);
      await choose('Bubur ayam');
      await capture(t, shot, width, 'tautkan');
      await choose('Tautkan tanpa menyalin');
      expect(link.book.total, 988000);
      expect(link.book.lines.single.title, 'Bubur ayam');
      expect(find.text(review), findsNothing);
      expect(await link.available(), isEmpty);
      await tap(find.byTooltip('Samarkan nominal'));
      expect(find.text('Bubur ayam'), findsNothing);
      expect(find.text('Sarapan'), findsNothing);
      expect(find.text('Buku disamarkan'), findsOneWidget);
      expect(
        find.bySemanticsLabel(
          RegExp(r'Bubur ayam|Sarapan|Harian|Saku utama|988.000|12.000'),
        ),
        findsNothing,
      );
      await capture(t, shot, width, 'privat');
      await tap(find.byTooltip('Buka nominal'));
      expect(link.book.total, 988000);
      await t.pumpWidget(const SizedBox.shrink());
    });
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
