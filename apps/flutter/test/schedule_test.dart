import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/book.dart';
import 'package:lajur/data/bills.dart';
import 'package:lajur/data/reviewed.dart';
import 'package:lajur/data/server_book.dart';
import 'package:lajur/data/session.dart';
import 'package:lajur/server.dart';
import 'package:material_ui/material_ui.dart';

import 'reviewed_test.dart' show Memory;
import 'server_widget_test.dart' show capture, page;

class _Schedule extends ServerSession {
  _Schedule() : super(Uri.parse('https://synthetic.invalid'), Memory());
  @override
  Owner get owner => Owner(origin, 1, 'IDR');
  @override
  Future<bool> restore() async => true;
  int checks = 0;
  final sent = <String>[];
  Json? bill, receipt;
  @override
  Future<Object?> request(
    String path, {
    Object? body,
    String? key,
    String? method,
  }) async {
    switch (path.split('?').first) {
      case '/user':
        return {'id': 1};
      case '/user/settings':
        return {'timezone': 'WIB'};
      case '/accounts':
        return [
          {
            'id': 'bank',
            'name': 'Rekening harian',
            'userId': 1,
            'status': 'active',
            'currencyCode': 'IDR',
            'type': 'system',
            'accountCategory': 'cash',
            'currentBalance': 80000,
          },
        ];
      case '/categories':
      case '/transactions':
        return [];
      case '/subscriptions':
        return [?bill];
      case '/transactions/reviewed/receipt':
        checks++;
        expect(receipt?['command'], key);
        return receipt;
      case '/transactions/reviewed':
        final cmd = body as Json;
        final payload = cmd['payload'] as Json;
        final op = cmd['operation'] as String;
        sent.add(op);
        expect(cmd['command'], key);
        if (op == 'createBill') {
          expect(payload['name'], 'Internet rumah');
          expect(payload['amount'], 25000);
          expect(cmd['accounts'], [
            {'id': 'bank', 'balance': 80000},
          ]);
          bill = {
            'userId': 1,
            'id': 'bill',
            'isActive': true,
            'name': payload['name'],
            'frequency': payload['frequency'],
            'accountId': 'bank',
            'autoRecord': false,
            'notifyEmail': false,
            'type': 'subscription',
            'transactionType': 'expense',
            'expectedCurrencyCode': 'IDR',
            'expectedAmount': payload['amount'],
            'paymentVersion': 'v1',
            'updatedAt': '2027-01-01T00:00:00.000Z',
            'currentPeriod': {
              'id': 'period',
              'dueDate': payload['due'],
              'status': 'upcoming',
            },
          };
        } else {
          expect(cmd['accounts'], isEmpty);
          expect(payload['period'], 'period');
          expect(payload['bill'], 'bill');
          expect(payload['due'], bill!['currentPeriod']['dueDate']);
          expect(op, bill!['isActive'] ? 'stopBill' : 'resumeBill');
          bill!['isActive'] = op == 'resumeBill';
        }
        receipt = {
          'command': key,
          'operation': op,
          'ids': ['bill', if (op == 'createBill') 'period'],
        };
        if (op == 'createBill') throw const Refusal(503);
        return receipt;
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
  test('Bukti tidak lengkap atau salah jadwal tetap menunggu', () async {
    final api = _Schedule();
    addTearDown(api.close);
    final book = await ServerBook.load(api);
    final create = book.createBill(
      source: 'bank',
      name: 'Internet rumah',
      amount: 25000,
      frequency: 'monthly',
      due: '2028-02-29',
    );
    await expectLater(book.submit(create), throwsA(isA<Refusal>()));
    Future<void> wrong(List<String> ids) async {
      final previous = api.receipt;
      api.receipt = {...previous!, 'ids': ids};
      await expectLater(
        api.queue.checkReceipts(api.exchange),
        throwsA(isA<Refusal>()),
      );
      expect(await api.queue.pending(), hasLength(1));
      api.receipt = previous;
    }

    await wrong(['bill']);
    await wrong(['bill', 'bill']);
    expect(await api.queue.checkReceipts(api.exchange), ['createBill']);
    final stop = book.setBillActive(api.bill!, active: false);
    await api.queue.enqueue(stop);
    await api.exchange(
      '/transactions/reviewed',
      body: stop['body'],
      key: stop['key'],
    );
    await wrong(['different']);
    expect(await api.queue.checkReceipts(api.exchange), ['stopBill']);
    for (final extra in [
      {'notifyEmail': true},
      {'autoRecord': true},
      {'userId': 2},
      {'currentPeriod': null},
      {'type': 'installment'},
      {'endDate': '2029-01-01'},
    ]) {
      expect(
        () => book.setBillActive({...api.bill!, ...extra}, active: true),
        throwsA(isA<Refusal>()),
      );
    }
  });
  for (final width in [320, 393]) {
    testWidgets('Jadwal, tanggal, privasi dan bukti di $width dp', (t) async {
      t.view.devicePixelRatio = 1;
      t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
      addTearDown(t.view.reset);
      final api = _Schedule();
      final shot = GlobalKey();
      await t.pumpWidget(page(shot, ServerPage(api, hidden: false)));
      await t.pumpAndSettle();
      Future<void> tap(Finder f) async {
        await t.ensureVisible(f.last);
        await t.pumpAndSettle();
        await t.tap(f.last);
        await t.pumpAndSettle();
        expect(t.takeException(), isNull);
      }

      Future<void> choose(String name) => tap(find.text(name));
      Future<void> schedules() async {
        await choose('Rencana, aset dan pengaturan');
        await choose('Tagihan');
      }

      Future<void> enter(String id, String value) async {
        final field = find.byKey(ValueKey('remote-$id'));
        await t.ensureVisible(field);
        await t.enterText(field, value);
        await t.pumpAndSettle();
      }

      await schedules();
      await choose('Tambah');
      await enter('name', 'Internet rumah');
      await enter('amount', '25000');
      await choose('Jatuh tempo');
      final now = localTime(DateTime.now(), 0);
      final alternative = DateTime.utc(
        now.year,
        now.month,
        now.day < 27 ? now.day + 1 : now.day - 1,
      );
      Finder day(DateTime d) => find.byKey(ValueKey('due-${dayOf(d)}'));
      expect(t.getSize(day(now)).height, greaterThanOrEqualTo(48));
      expect(t.getSize(day(now)).width, greaterThanOrEqualTo(48));
      await tap(find.bySemanticsLabel('Bulan berikutnya'));
      await tap(find.bySemanticsLabel('Bulan sebelumnya'));
      await tap(day(alternative));
      await choose('Jatuh tempo');
      await capture(t, shot, width, 'tanggal');
      expect(day(now), findsOneWidget);
      final lastDate = DateTime.utc(now.year, now.month + 1, 0);
      await t.dragFrom(t.getCenter(day(alternative)), const Offset(0, -1050));
      await t.pumpAndSettle();
      await tap(day(lastDate));
      expect(find.text(dateLabel(lastDate)), findsOneWidget);
      await choose('Jatuh tempo');
      await choose('Ketik tanggal');
      await enter('date', '2027-02-29');
      await choose('Pilih tanggal');
      expect(find.text('Tanggal tidak valid'), findsOneWidget);
      await enter('date', '2028-02-29');
      await choose('Pilih tanggal');
      await choose('Periksa');
      expect(find.text('29 Feb 2028'), findsOneWidget);
      expect(api.sent, isEmpty);
      await capture(t, shot, width, 'buat');
      await choose('Buat jadwal');
      expect(api.sent, ['createBill']);
      await capture(t, shot, width, 'tertunda');
      await tap(find.byTooltip('Samarkan nominal'));
      expect(find.text('Membuat jadwal'), findsNothing);
      expect(find.text('Internet rumah'), findsNothing);
      expect(api.checks, 0);
      await tap(find.byTooltip('Buka nominal'));
      expect(api.checks, 1);
      expect(api.sent, hasLength(1));
      await schedules();
      await choose('Internet rumah');
      await capture(t, shot, width, 'aktif');
      await choose('Hentikan');
      await choose('Kembali');
      expect(api.sent, hasLength(1));
      await schedules();
      await choose('Internet rumah');
      await choose('Hentikan');
      await choose('Hentikan');
      await schedules();
      await choose('Internet rumah');
      expect(find.text('Bayar'), findsNothing);
      await capture(t, shot, width, 'nonaktif');
      await choose('Aktifkan lagi');
      await choose('Aktifkan lagi');
      expect(api.sent, ['createBill', 'stopBill', 'resumeBill']);
      expect(api.bill!['isActive'], true);
      expect(await api.queue.pending(), isEmpty);
    });
  }
}
