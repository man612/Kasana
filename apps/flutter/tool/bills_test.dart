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
  bool loseSchedule = false;
  bool dropSkip = true;
  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    final response = await super.fetch(options, requestStream, cancelFuture);
    if (loseSchedule && options.path == '/transactions/reviewed') {
      expect(response.statusCode, 200);
      await response.stream.drain<void>();
      return ResponseBody.fromString('{}', 503);
    }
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
  test('Jadwal IDR, duplikat, respons hilang, versi dan pembatalan', () async {
    final vault = Memory();
    final wire = _DropReceipt()..loseSchedule = true;
    ServerSession open({Memory? storage, Loopback? adapter}) {
      final client = ServerSession(
        Uri.parse('https://synthetic.invalid'),
        storage ?? vault,
        adapter: adapter ?? Loopback(),
      );
      addTearDown(client.close);
      return client;
    }

    const uuid = Uuid();
    var api = open(adapter: wire);
    final other = open(storage: Memory());
    for (final session in [api, other]) {
      await session.login(
        '${uuid.v4()}@example.test',
        uuid.v4(),
        name: 'Jadwal uji',
      );
    }
    final account =
        (await api.exchange(
              '/accounts',
              body: {
                'name': 'Tunai',
                'initialBalance': 80000,
                'currencyCode': 'IDR',
                'accountCategory': 'cash',
              },
            ))['id']
            as String;
    var book = await ServerBook.load(api);
    Json create() => book.createBill(
      source: account,
      name: 'Internet',
      amount: 25000,
      frequency: 'monthly',
      due: '2028-01-31',
    );
    Future<List<Json>> list() async =>
        rowsOf(await api.request('/subscriptions?sortBy=dueDate'));
    Future<Json> current() async => (await list()).single;
    Future<Json> post(Json cmd, {ServerSession? asUser}) => (asUser ?? api)
        .exchange('/transactions/reviewed', body: cmd['body'], key: cmd['key']);
    Matcher status(int code) =>
        throwsA(isA<Refusal>().having((e) => e.status, 'status', code));
    Future<void> reopen(String operation) async {
      api.close();
      api = open();
      expect(await api.restore(), isTrue);
      book = await ServerBook.load(api);
      expect(await api.queue.checkReceipts(api.exchange), [operation]);
      expect(await api.queue.pending(), isEmpty);
    }

    final first = create();
    await expectLater(book.submit(first), status(503));
    expect(await api.queue.pending(), hasLength(1));
    await reopen('createBill');
    final bill = await current();
    final proof = await post(first);
    expect(proof['ids'], [bill['id'], bill['currentPeriod']['id']]);
    expect((await billHistory(api, bill['id'], 0)).total, 1);
    expect(bill['autoRecord'], false);
    expect(bill['notifyEmail'], false);
    await expectLater(
      other.exchange('/transactions/reviewed/receipt', key: first['key']),
      status(404),
    );
    await expectLater(post(first, asUser: other), status(404));
    first['body']['payload']['amount'] = 24000;
    await expectLater(post(first), status(409));

    final stale = book.setBillActive(bill, active: false);
    await BillCheck.submit(book, bill, pay: false);
    await expectLater(post(stale), status(409));
    final next = await current();
    expect(next['currentPeriod']['dueDate'], '2028-02-29');
    final stop = book.setBillActive(next, active: false);
    final outOfDate = book.setBillActive(next, active: false);
    await expectLater(post(stop, asUser: other), status(404));
    await api.queue.enqueue(stop);
    final replies = await Future.wait([post(stop), post(stop)]);
    expect(replies.first['ids'], [bill['id']]);
    expect(replies.first['ids'], replies.last['ids']);
    await reopen('stopBill');
    final stopped = await current();
    expect(stopped['isActive'], isFalse);
    await expectLater(
      other.exchange('/transactions/reviewed/receipt', key: stop['key']),
      status(404),
    );
    await api.queue.enqueue(stop);
    await api.queue.requestCancellation(stop['key']);
    expect(await api.queue.drain(api.exchange), ['stopBill']);
    expect((await current())['isActive'], isFalse);
    final resume = book.setBillActive(stopped, active: true);
    final cancelled = book.setBillActive(stopped, active: true);
    await api.queue.enqueue(cancelled);
    await api.queue.requestCancellation(cancelled['key']);
    expect(await api.queue.drain(api.exchange), ['cancelled']);
    await expectLater(post(cancelled), status(409));
    expect((await current())['isActive'], false);
    expect(await book.submit(resume), ['resumeBill']);
    // Delayed stop after reactivation, both a replay and an old, never-sent command.
    expect((await post(stop))['ids'], [bill['id']]);
    await expectLater(post(outOfDate), status(409));
    expect((await current())['isActive'], true);
    expect((await billHistory(api, bill['id'], 0)).total, 2);
    final duplicate = create();
    final created = await Future.wait([post(duplicate), post(duplicate)]);
    expect(created.first['ids'], created.last['ids']);
    expect(created.first['ids'], isNot(proof['ids']));
    expect(await list(), hasLength(2));
    final abort = create();
    await api.queue.enqueue(abort);
    await api.queue.requestCancellation(abort['key']);
    expect(await api.queue.drain(api.exchange), ['cancelled']);
    await expectLater(post(abort), status(409));
    expect(await list(), hasLength(2));
    // A legacy bill can be stopped without manufacturing an account link.
    await api.request(
      '/subscriptions',
      body: {
        'name': 'Lama',
        'frequency': 'monthly',
        'type': 'bill',
        'startDate': '2028-01-01',
        'notifyEmail': false,
        'autoRecord': false,
      },
    );
    final legacy = (await list()).singleWhere((r) => r['name'] == 'Lama');
    expect(legacy['accountId'], isNull);
    expect(await book.submit(book.setBillActive(legacy, active: false)), [
      'stopBill',
    ]);
    final inactive = (await list()).singleWhere((r) => r['name'] == 'Lama');
    expect(inactive['isActive'], false);
    expect(book.canResumeBill(inactive), false);
    final invalid = book.setBillActive(legacy, active: false);
    invalid['body']['operation'] = 'resumeBill';
    invalid['body']['payload']['updatedAt'] = inactive['updatedAt'];
    await expectLater(post(invalid), status(409));
    // Simulate another client deleting synthetic schedules before settlement.
    final pending = book.setBillActive(legacy, active: false);
    // Existing receipt on a second dummy schedule. Simulate a stop with lost response.
    final target = (await list()).singleWhere(
      (s) => s['id'] == created.first['ids'][0],
    );
    final lost = book.setBillActive(target, active: false);
    await api.queue.enqueue(lost);
    await post(lost);
    expect(
      await api.request('/subscriptions/${target['id']}', method: 'DELETE'),
      isNull,
    );
    expect(await api.queue.checkReceipts(api.exchange), isEmpty);
    await expectLater(
      api.exchange(
        '/transactions/reviewed/settle',
        body: {
          'command': lost['key'],
          'schedule': true,
          'source': legacy['id'],
        },
      ),
      status(404),
    );
    await api.queue.requestCancellation(lost['key']);
    expect(await api.queue.drain(api.exchange), ['stopBill']);
    await api.request('/subscriptions/${legacy['id']}', method: 'DELETE');
    await api.queue.enqueue(pending);
    await api.queue.requestCancellation(pending['key']);
    expect(await api.queue.drain(api.exchange), ['cancelled']);
    await expectLater(post(pending), status(409));
    expect(await api.queue.pending(), isEmpty);
    expect(await list(), hasLength(1));
    expect((await ServerBook.load(api)).total, 80000);
    expect(await book.journal(), isEmpty);
    await other.logout();
    await api.logout();
  }, timeout: const Timeout(Duration(minutes: 2)));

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
