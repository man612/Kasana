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
  test(
    'Edit jadwal terbatas, versi dua sesi dan bukti setelah respons hilang',
    () async {
      const uuid = Uuid();
      final vault = Memory(), wire = _DropReceipt();
      ServerSession open(Memory storage, [Loopback? adapter]) {
        final client = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          storage,
          adapter: adapter ?? Loopback(),
        );
        addTearDown(client.close);
        return client;
      }

      var api = open(vault, wire);
      final peer = open(Memory());
      final email = '${uuid.v4()}@example.test', password = uuid.v4();
      await api.login(email, password, name: 'Uji edit jadwal');
      await peer.login(email, password);
      final source =
          (await api.exchange(
                '/accounts',
                body: {
                  'name': 'Kas uji',
                  'initialBalance': 80000,
                  'currencyCode': 'IDR',
                  'accountCategory': 'cash',
                },
              ))['id']
              as String;
      Future<ServerBook> load() => ServerBook.load(api);
      Future<Json> bill() async =>
          rowsOf(await api.request('/subscriptions')).single;
      Matcher status(int code) =>
          throwsA(isA<Refusal>().having((e) => e.status, 'status', code));
      Future<Json> post(ServerSession client, Json command) => client.exchange(
        '/transactions/reviewed',
        body: command['body'],
        key: command['key'],
      );
      var book = await load();
      final firstDay = dayOf(book.now.add(const Duration(days: 3)));
      final moved = book.now.add(const Duration(days: 5));
      final nextDue = dayOf(moved);
      await book.submit(
        book.createBill(
          source: source,
          name: 'Tagihan awal',
          amount: 25000,
          frequency: 'monthly',
          due: firstDay,
          maxOccurrences: 2,
        ),
      );
      final original = await bill();
      final change = book.editBill(
        original,
        name: 'Tagihan berubah',
        amount: 17000,
        frequency: 'weekly',
        due: nextDue,
      );
      final stale = book.editBill(
        original,
        name: 'Nama lama',
        amount: 18000,
        frequency: 'weekly',
        due: nextDue,
      );
      wire.loseSchedule = true;
      await expectLater(book.submit(change), status(503));
      api.close();
      api = open(vault);
      expect(await api.restore(), true);
      expect(await api.queue.checkReceipts(api.exchange), ['editBill']);
      await expectLater(post(peer, stale), status(409));
      expect((await post(peer, change))['ids'], [original['id']]);
      final edited = await bill();
      expect(edited['name'], 'Tagihan berubah');
      expect(edited['expectedAmount'], 17000);
      expect(edited['frequency'], 'weekly');
      expect(edited['currentPeriod']['id'], original['currentPeriod']['id']);
      expect(edited['currentPeriod']['dueDate'], nextDue);
      expect(edited['maxOccurrences'], 2);
      book = await load();
      expect(book.total, 80000);
      expect(await book.journal(), isEmpty);
      expect(edited['consumedPeriodsCount'], 0);
      final expand = book.editBill(
        edited,
        name: edited['name'],
        amount: 17000,
        frequency: 'weekly',
        due: nextDue,
        maxOccurrences: 3,
      );
      final staleCount = book.editBill(
        edited,
        name: edited['name'],
        amount: 17000,
        frequency: 'weekly',
        due: nextDue,
        maxOccurrences: 4,
      );
      staleCount['body']['payload']['occurrences']['used'] = 1;
      await expectLater(post(peer, staleCount), status(409));
      await book.submit(expand);
      final expanded = await bill();
      expect(expanded['maxOccurrences'], 3);
      expect(expanded['currentPeriod'], edited['currentPeriod']);
      await BillCheck.submit(book, expanded, pay: true);
      book = await load();
      final live = await bill();
      final liveHistory = (await billHistory(api, live['id'], 0)).periods;
      final firstPaid = book.reopenablePeriod(live, liveHistory)!;
      final firstExpense = await book.attachedExpense(live, firstPaid);
      await book.submit(
        book.correctPeriod(live, settled: firstPaid, expense: firstExpense),
      );
      final firstAgain = await bill();
      expect(firstAgain['currentPeriod']['id'], firstPaid['id']);
      expect(firstAgain['paidPeriodsCount'], 0);
      final firstCandidate = (await book.candidates(firstAgain, 0)).rows.single;
      await book.submit(
        book.correctPeriod(firstAgain, expense: firstCandidate),
      );
      final openPeriod = await bill();
      final advanced = dayOf(moved.add(const Duration(days: 7)));
      expect(openPeriod['currentPeriod']['dueDate'], advanced);
      book = await load();
      expect(book.total, 63000);
      expect(openPeriod['consumedPeriodsCount'], 1);
      final noOpen = book.editBill(
        openPeriod,
        name: 'Bentrok',
        amount: 15000,
        frequency: 'weekly',
        due: advanced,
        maxOccurrences: 2,
      );
      noOpen['body']['payload']['occurrences']['total'] = 1;
      await expectLater(post(peer, noOpen), status(409));
      final consumedDate = book.editBill(
        openPeriod,
        name: 'Bentrok',
        amount: 15000,
        frequency: 'weekly',
        due: nextDue,
      );
      await expectLater(post(api, consumedDate), status(409));
      await book.submit(
        book.editBill(
          openPeriod,
          name: 'Periode kedua',
          amount: 15000,
          frequency: 'monthly',
          due: advanced,
          maxOccurrences: 2,
        ),
      );
      final second = await bill();
      expect(second['currentPeriod'], openPeriod['currentPeriod']);
      expect(second['paidPeriodsCount'], 1);
      expect(second['maxOccurrences'], 2);
      expect((await load()).total, 63000);
      await BillCheck.submit(await load(), second, pay: true);
      final done = await bill();
      expect(done['completedAt'], isNotNull);
      expect((await load()).total, 48000);
      expect(book.canEditBill(done), false);
      book = await load();
      final journal = await book.journal();
      final settled = (await billHistory(api, done['id'], 0)).periods.first;
      expect(book.reopenablePeriod(done, [settled]), settled);
      expect(
        book.reopenablePeriod({...done, 'completedAt': null}, [settled]),
        isNull,
      );
      final expense = await book.attachedExpense(done, settled);
      final reopen = book.correctPeriod(
        done,
        settled: settled,
        expense: expense,
      );
      final staleReopen = book.correctPeriod(
        done,
        settled: settled,
        expense: expense,
      );
      final proof = await post(api, reopen);
      expect((await post(peer, reopen))['ids'], proof['ids']);
      await expectLater(post(peer, staleReopen), status(409));
      final reopened = await bill();
      expect(reopened['isActive'], true);
      expect(reopened['completedAt'], isNull);
      expect(reopened['paidPeriodsCount'], 1);
      expect(reopened['currentPeriod']['id'], settled['id']);
      expect(await book.journal(), journal);
      final candidate = (await book.candidates(reopened, 0)).rows.single;
      expect(candidate['id'], expense!['id']);
      await book.submit(book.correctPeriod(reopened, expense: candidate));
      final finishedAgain = await bill();
      expect(finishedAgain['completedAt'], isNotNull);
      expect(finishedAgain['isActive'], false);
      expect(finishedAgain['currentPeriod'], isNull);
      expect(finishedAgain['paidPeriodsCount'], 2);
      expect(await book.journal(), journal);
      expect((await load()).total, 48000);

      expect(book.canExtendBill(finishedAgain), true);
      expect(
        book.canExtendBill({...finishedAgain, 'completedAt': null}),
        false,
      );
      final expectedDue = finishedAgain['extensionDueDate'];
      final extend = book.extendBill(finishedAgain, 3);
      final staleExtension = book.extendBill(finishedAgain, 4);
      final wrongDate = book.extendBill(finishedAgain, 3);
      wrongDate['body']['payload']['nextDue'] = advanced;
      await expectLater(post(peer, wrongDate), status(409));
      await book.submit(extend);
      expect((await post(peer, extend))['ids'], [finishedAgain['id']]);
      await expectLater(post(peer, staleExtension), status(409));
      final extended = await bill();
      expect(extended['isActive'], true);
      expect(extended['completedAt'], isNull);
      expect(extended['maxOccurrences'], 3);
      expect(extended['paidPeriodsCount'], 2);
      expect(extended['consumedPeriodsCount'], 2);
      expect(extended['currentPeriod']['dueDate'], expectedDue);
      final periods = (await billHistory(api, extended['id'], 0)).periods;
      expect(periods.map((p) => p['status']), ['upcoming', 'paid', 'paid']);
      expect(periods[1]['id'], settled['id']);
      expect(await book.journal(), journal);
      expect((await load()).total, 48000);
      await api.logout();
      await peer.logout();
    },
  );

  test('Jadwal dua periode dan pencatatan otomatis berizin', () async {
    const uuid = Uuid();
    final vault = Memory();
    final wire = _DropReceipt();
    ServerSession open(Memory storage, [Loopback? adapter]) {
      final client = ServerSession(
        Uri.parse('https://synthetic.invalid'),
        storage,
        adapter: adapter ?? Loopback(),
      );
      addTearDown(client.close);
      return client;
    }

    var api = open(vault, wire);
    final peer = open(Memory()), outsider = open(Memory());
    final email = '${uuid.v4()}@example.test', password = uuid.v4();
    await api.login(email, password, name: 'Tagihan dua periode');
    await peer.login(email, password);
    await outsider.login(
      '${uuid.v4()}@example.test',
      uuid.v4(),
      name: 'Terpisah',
    );
    final source =
        (await api.exchange(
              '/accounts',
              body: {
                'name': 'Kas',
                'initialBalance': 80000,
                'currencyCode': 'IDR',
                'accountCategory': 'cash',
              },
            ))['id']
            as String;
    var book = await ServerBook.load(api);
    final due = dayOf(book.now.add(const Duration(days: 3)));
    await book.submit(
      book.createBill(
        source: source,
        name: 'Dua kali',
        amount: 25000,
        frequency: 'monthly',
        due: due,
        maxOccurrences: 2,
      ),
    );
    Future<Json> bill() async =>
        rowsOf(await api.request('/subscriptions')).single;
    final original = await bill();
    final id = original['id'] as String;
    expect(original['type'], 'installment');
    expect(original['maxOccurrences'], 2);
    expect(original['autoRecord'], false);
    expect(original['notifyEmail'], false);
    await book.submit(book.setBillActive(original, active: false));
    final stopped = await bill();
    expect(stopped['isActive'], false);
    expect(stopped['currentPeriod'], original['currentPeriod']);
    await book.submit(book.setBillActive(stopped, active: true));
    final resumed = await bill();
    expect(resumed['isActive'], true);
    expect(resumed['currentPeriod'], original['currentPeriod']);
    final stale = book.setBillAuto(resumed);
    Matcher status(int code) =>
        throwsA(isA<Refusal>().having((e) => e.status, 'status', code));
    Future<Json> post(ServerSession client, Json cmd) => client.exchange(
      '/transactions/reviewed',
      body: cmd['body'],
      key: cmd['key'],
    );
    await expectLater(post(outsider, stale), status(404));
    await (await ServerBook.load(peer)).changeZone(2);
    await expectLater(post(api, stale), status(409));
    book = await ServerBook.load(api);
    final enable = book.setBillAuto(await bill());
    wire.loseSchedule = true;
    await expectLater(book.submit(enable), status(503));
    api.close();
    api = open(vault);
    expect(await api.restore(), true);
    expect(await api.queue.checkReceipts(api.exchange), ['setBillAuto']);
    expect(await api.queue.pending(), isEmpty);
    final enabled = await bill();
    expect(enabled['autoRecord'], true);
    expect(enabled['currentPeriod'], original['currentPeriod']);
    book = await ServerBook.load(api);
    expect(book.total, 80000);
    expect(await book.journal(), isEmpty);
    await expectLater(BillCheck.submit(book, enabled, pay: true), status(422));
    final disable = book.setBillAuto(enabled);
    final duplicate = await Future.wait([
      post(api, disable),
      post(peer, disable),
    ]);
    expect(duplicate.first, duplicate.last);
    expect((await post(api, enable))['ids'], [id]);
    final manual = await bill();
    expect(manual['autoRecord'], false);
    await BillCheck.submit(book, manual, pay: true);
    final next = await bill();
    expect(next['paidPeriodsCount'], 1);
    await BillCheck.submit(await ServerBook.load(api), next, pay: false);
    final done = await bill();
    expect(done['completedAt'], isNotNull);
    expect(done['consumedPeriodsCount'], 2);
    expect(done['isActive'], false);
    expect(done['currentPeriod'], isNull);
    expect(book.canResumeBill(done), false);
    expect(book.canSetBillAuto(done), false);
    final history = await billHistory(api, id, 0);
    expect(
      history.periods.map((p) => p['status']),
      unorderedEquals(['paid', 'skipped']),
    );
    book = await ServerBook.load(api);
    expect(book.total, 55000);
    expect((await book.journal()).single['amount'], 25000);

    await book.submit(
      book.createBill(
        source: source,
        name: 'Hari ini',
        amount: 30000,
        frequency: 'monthly',
        due: dayOf(book.now),
      ),
    );
    final today = rowsOf(await api.request('/subscriptions'))
        .singleWhere((r) => r['name'] == 'Hari ini');
    expect(book.canSetBillAuto(today), false);
    final invalid = book.setBillAuto(enabled);
    final data = invalid['body']['payload'] as Json;
    data.addAll({
      'bill': today['id'],
      'version': today['paymentVersion'],
      'updatedAt': today['updatedAt'],
      'period': today['currentPeriod']['id'],
      'due': today['currentPeriod']['dueDate'],
      'enabled': true,
      'sourceName': 'Kas',
    });
    await expectLater(post(api, invalid), status(409));
    expect((await ServerBook.load(api)).total, 55000);
  });

  test('Tautkan dan buka ulang tanpa mengubah jurnal, termasuk sesudah respons hilang', () async {
    const uuid = Uuid();
    final vault = Memory();
    final wire = _DropReceipt();
    ServerSession open(Memory store, Loopback adapter) {
      final client = ServerSession(
        Uri.parse('https://synthetic.invalid'),
        store,
        adapter: adapter,
      );
      addTearDown(client.close);
      return client;
    }

    var api = open(vault, wire);
    final other = open(Memory(), Loopback());
    final peer = open(Memory(), Loopback());
    final email = '${uuid.v4()}@example.test', password = uuid.v4();
    await api.login(email, password, name: 'Periode uji');
    await peer.login(email, password);
    await other.login('${uuid.v4()}@example.test', uuid.v4(), name: 'Terpisah');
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
    await book.submit(
      book.entry(
        source: account,
        delta: -25000,
        note: 'Wi-Fi Januari',
        category: book.categories.first['id'],
      ),
    );
    book = await ServerBook.load(api);
    final original = (await book.journal()).single;
    for (final name in ['Internet', 'Kabel']) {
      await book.submit(
        book.createBill(
          source: account,
          name: name,
          amount: 25000,
          frequency: 'monthly',
          due: '2028-01-31',
        ),
      );
    }
    Future<Json> bill(String name) async =>
        rowsOf(await api.request('/subscriptions?sortBy=dueDate'))
            .singleWhere((r) => r['name'] == name);
    final first = await bill('Internet');
    final second = await bill('Kabel');
    final tx = (await book.candidates(first, 0)).rows.single;
    final link = book.correctPeriod(first, expense: tx);
    final conflict = book.correctPeriod(second, expense: tx);
    Future<Json> post(Json cmd, {ServerSession? client}) => (client ?? api)
        .exchange('/transactions/reviewed', body: cmd['body'], key: cmd['key']);
    Matcher status(int n) =>
        throwsA(isA<Refusal>().having((e) => e.status, 'status', n));
    await expectLater(post(link, client: other), status(404));
    final stale = book.correctPeriod(
      first,
      expense: {...tx, 'reviewVersion': uuid.v4()},
    );
    await expectLater(post(stale), status(409));
    final cancelled = book.correctPeriod(first, expense: tx);
    await api.queue.enqueue(cancelled);
    await api.queue.requestCancellation(cancelled['key']);
    expect(await api.queue.drain(api.exchange), ['cancelled']);
    await expectLater(post(cancelled), status(409));
    wire.loseSchedule = true;
    await expectLater(book.submit(link), status(503));
    await expectLater(post(conflict, client: peer), status(409));
    api.close();
    api = open(vault, Loopback());
    expect(await api.restore(), isTrue);
    book = await ServerBook.load(api);
    expect(await api.queue.checkReceipts(api.exchange), ['linkBill']);
    expect(await api.queue.pending(), isEmpty);
    expect((await post(link))['ids'], [
      first['id'],
      first['currentPeriod']['id'],
      tx['id'],
    ]);
    expect((await book.candidates(second, 0)).rows, isEmpty);
    Future<List<Json>> history() async =>
        (await billHistory(api, first['id'], 0)).periods;
    final paid = (await history()).last;
    expect(paid['transactionAutoCreated'], false);
    final feb = await bill('Internet');
    expect(feb['currentPeriod']['dueDate'], '2028-02-29');
    final attached = await book.attachedExpense(feb, paid);
    final undo = book.correctPeriod(feb, expense: attached, settled: paid);
    final old = book.correctPeriod(feb, expense: attached, settled: paid);
    old['body']['payload']['next']['id'] = uuid.v4();
    await expectLater(post(old), status(409));
    final proofs = await Future.wait([post(undo), post(undo, client: peer)]);
    expect(proofs.first['ids'], proofs.last['ids']);
    expect((await history()).single['dueDate'], '2028-01-31');
    expect((await book.journal()).single, original);
    expect((await ServerBook.load(api)).total, 55000);
    await expectLater(
      post(book.correctPeriod(first, expense: tx)),
      status(409),
    );
    await expectLater(
      peer.exchange(
        '/subscriptions/${first['id']}/periods/${first['currentPeriod']['id']}/skip',
        body: {
          'review': {
            'paymentVersion': first['paymentVersion'],
            'dueDate': '2028-01-31',
            'periodChangedAt': first['currentPeriod']['updatedAt'],
          },
        },
      ),
      status(409),
    );
    // A delayed reviewed debit must not spend again after the same period
    // has been reopened, even though both its ID and the balance match.
    await expectLater(
      peer.exchange(
        '/subscriptions/${first['id']}/periods/${first['currentPeriod']['id']}/pay',
        body: {
          'createTransaction': true,
          'review': {
            'paymentVersion': first['paymentVersion'],
            'dueDate': '2028-01-31',
            'periodChangedAt': first['currentPeriod']['updatedAt'],
            'accountId': account,
            'amount': 25000,
            'balance': 55000,
          },
        },
      ),
      status(409),
    );
    expect((await book.journal()).single, original);
    final january = await bill('Internet');
    await BillCheck.submit(book, january, pay: false);
    final skipped = (await history()).last;
    expect(
      await book.submit(
        book.correctPeriod(await bill('Internet'), settled: skipped),
      ),
      ['reopenBill'],
    );
    expect((await history()).single['dueDate'], '2028-01-31');
    await BillCheck.submit(book, await bill('Internet'), pay: true);
    final generated = (await history()).last;
    expect(generated['transactionAutoCreated'], true);
    final newer = await bill('Internet');
    book = await ServerBook.load(api);
    final before = await book.journal();
    expect(book.total, 30000);
    final created = await book.attachedExpense(newer, generated);
    await book.submit(
      book.correctPeriod(newer, expense: created, settled: generated),
    );
    expect(await book.journal(), before);
    expect((await ServerBook.load(api)).total, 30000);
    expect((await history()).single['transactionId'], isNull);
    expect((await book.candidates(second, 0)).rows, hasLength(2));
    // Two different commands compete for one expense. Neither may debit again.
    final same = (await book.candidates(second, 0)).rows.first;
    final a = book.correctPeriod(await bill('Internet'), expense: same);
    final b = book.correctPeriod(second, expense: same);
    Future<int> attempt(Json cmd, ServerSession client) async {
      try {
        await post(cmd, client: client);
        return 200;
      } on Refusal catch (e) {
        return e.status;
      }
    }

    expect(
      await Future.wait([attempt(a, api), attempt(b, peer)]),
      unorderedEquals([200, 409]),
    );
    expect(await book.journal(), before);
    expect((await ServerBook.load(api)).total, 30000);
    expect((await book.candidates(await bill('Kabel'), 0)).rows, hasLength(1));
    // The older web client can still link the remaining payment. Both
    // clients must then agree that neither expense is available.
    final web = await bill('Kabel');
    final remaining = (await book.candidates(web, 0)).rows.single;
    final linked = await peer.exchange(
      '/subscriptions/${web['id']}/periods/${web['currentPeriod']['id']}/pay',
      body: {'transactionId': remaining['id']},
    );
    expect(linked['transactionId'], remaining['id']);
    expect((await book.candidates(await bill('Internet'), 0)).rows, isEmpty);
    expect((await ServerBook.load(api)).total, 30000);
    for (final client in [other, peer, api]) {
      await client.logout();
    }
  }, timeout: const Timeout(Duration(minutes: 2)));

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
