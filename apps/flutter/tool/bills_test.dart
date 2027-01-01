// Isolated synthetic API started with scripts/mobile-dev.sh.
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/data/bills.dart';
import 'package:lajur/data/reviewed.dart';
import 'package:lajur/data/server_book.dart';
import 'package:lajur/data/session.dart';
import 'package:uuid/uuid.dart';

import '../test/reviewed_test.dart' show Memory;
import 'server_test.dart' show Loopback;

class _DropReceipt extends Loopback {
  int payments = 0;
  bool dropSkip = true;
  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    final response = await super.fetch(options, requestStream, cancelFuture);
    final pay = options.path.endsWith('/pay');
    if (pay || (dropSkip && options.path.endsWith('/skip'))) {
      if (pay) {
        payments++;
      } else {
        dropSkip = false;
      }
      expect(response.statusCode, inInclusiveRange(200, 299));
      await response.stream.drain<void>();
      return ResponseBody.fromString('{}', 503);
    }
    return response;
  }
}

void main() {
  test(
    'Enam jadwal, respons hilang, buka ulang dan satu pengeluaran',
    () async {
      final vault = Memory();
      final adapter = _DropReceipt();
      ServerSession connect(Loopback transport) {
        final client = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          vault,
          adapter: transport,
        );
        addTearDown(client.close);
        return client;
      }

      const uuid = Uuid();
      var api = connect(adapter);
      await api.login(
        '${uuid.v4()}@example.test',
        uuid.v4(),
        name: 'Uji tagihan',
      );
      final account = (await api.exchange(
        '/accounts',
        body: {
          'name': 'Tunai',
          'initialBalance': 50000,
          'currencyCode': 'IDR',
          'accountCategory': 'cash',
        },
      ))['id'];
      final book = await ServerBook.load(api);
      const schedule = {
        'weekly': '2028-02-07',
        'biweekly': '2028-02-14',
        'monthly': '2028-02-29',
        'quarterly': '2028-04-30',
        'semi_annual': '2028-07-31',
        'annual': '2029-01-31',
      };
      expect(billFrequencies.keys, unorderedEquals(schedule.keys));
      Future<List<Json>> list() async => rowsOf(
        await api.request('/subscriptions?isActive=true&sortBy=dueDate'),
      );
      for (final frequency in schedule.keys) {
        await api.request(
          '/subscriptions',
          body: {
            'name': billFrequencies[frequency],
            'frequency': frequency,
            'accountId': account,
            'expectedAmount': 3000,
            'expectedCurrencyCode': 'IDR',
            'startDate': '2028-01-31',
            'dueDate': '2028-01-31',
            'autoRecord': false,
            'notifyEmail': false,
          },
        );
      }
      final all = await list();
      expect(all.map((b) => b['frequency']), unorderedEquals(schedule.keys));
      for (final bill in all) {
        if (adapter.dropSkip) {
          await expectLater(
            BillCheck.submit(book, bill, pay: false),
            throwsA(isA<Refusal>().having((e) => e.status, 'status', 503)),
          );
          final skipped = (await BillCheck.pending(api))!;
          expect(skipped.pay, isFalse);
          expect((await skipped.inspect(api)).matches, isTrue);
          await skipped.dismiss(api);
        } else {
          await BillCheck.submit(book, bill, pay: false);
        }
        final history = await billHistory(api, bill['id'], 0);
        expect(history.total, 2);
        expect(history.periods.last['status'], 'skipped');
        expect(history.periods.first['dueDate'], schedule[bill['frequency']]);
      }
      expect((await ServerBook.load(api)).total, 50000);
      final monthly = (await list()).singleWhere(
        (b) => b['frequency'] == 'monthly',
      );
      await expectLater(
        BillCheck.submit(book, monthly, pay: true),
        throwsA(isA<Refusal>().having((e) => e.status, 'status', 503)),
      );
      expect(adapter.payments, 1);
      api.close();
      api = connect(Loopback());
      expect(await api.restore(), isTrue);
      final fresh = await ServerBook.load(api);
      final check = (await BillCheck.pending(api))!;
      expect(check.due, '2028-02-29');
      expect((await check.inspect(api)).matches, isTrue);
      expect((await check.inspect(api)).matches, isTrue);
      final next = (await list()).singleWhere((b) => b['id'] == monthly['id']);
      expect(next['currentPeriod']['dueDate'], '2028-03-31');
      await expectLater(
        BillCheck.submit(fresh, next, pay: true),
        throwsA(isA<Refusal>().having((e) => e.status, 'status', 409)),
      );
      expect((await ServerBook.load(api)).total, 47000);
      expect((await fresh.journal()).length, 1);
      final other = connect(Loopback());
      await other.login(
        '${uuid.v4()}@example.test',
        uuid.v4(),
        name: 'Uji terpisah',
      );
      expect(await BillCheck.pending(other), isNull);
      await expectLater(check.inspect(other), throwsA(isA<Refusal>()));
      await expectLater(
        billHistory(other, check.bill, 0),
        throwsA(isA<Refusal>().having((e) => e.status, 'status', 404)),
      );
      await check.dismiss(api);
      expect(await BillCheck.pending(api), isNull);
      await api.logout();
      await other.logout();
    },
    timeout: const Timeout(Duration(minutes: 2)),
  );
}
