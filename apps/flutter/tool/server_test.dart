// Only for scripts/mobile-dev.sh. No external server or credentials.
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/book.dart' show instantOf, Portfolio, Trade, TradeKind;
import 'package:lajur/data/cash_comparison.dart';
import 'package:lajur/data/import_history.dart';
import 'package:lajur/data/investment_contributions.dart';
import 'package:lajur/data/portfolio_comparison.dart';
import 'package:lajur/data/session.dart';
import 'package:lajur/data/server_book.dart';
import 'package:lajur/data/statement.dart';
import 'package:lajur/data/overview.dart';
import 'package:lajur/data/organizer.dart';
import 'package:lajur/data/reviewed.dart';
import 'package:lajur/data/savings_goal.dart';
import 'package:lajur/data/wealth.dart';
import 'package:uuid/uuid.dart';

import '../test/reviewed_test.dart' show Memory;

class Loopback implements HttpClientAdapter {
  final delegate = HttpClientAdapter();
  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) {
    expect(options.followRedirects, isFalse);
    expect(options.uri.origin, 'https://synthetic.invalid');
    if (options.path.startsWith('/auth/')) {
      expect(options.headers['Origin'], options.uri.origin);
      options.headers['Origin'] = 'http://127.0.0.1:8091';
    }
    options.baseUrl = 'http://127.0.0.1:8090/api/v1';
    return delegate.fetch(options, requestStream, cancelFuture);
  }

  @override
  void close({bool force = false}) => delegate.close(force: force);
}

void main() {
  test('Pelacak manual memakai periode WIT dan tinjauan dua sesi', () async {
    const uuid = Uuid();
    ServerSession open() {
      final client = ServerSession(
        Uri.parse('https://synthetic.invalid'),
        Memory(),
        adapter: Loopback(),
      );
      addTearDown(client.close);
      return client;
    }

    final api = open(), peer = open(), outsider = open();
    final email = '${uuid.v4()}@example.test', password = uuid.v4();
    await api.login(email, password, name: 'Uji pelacak');
    await peer.login(email, password);
    await outsider.login(
      '${uuid.v4()}@example.test',
      uuid.v4(),
      name: 'Terpisah',
    );
    await (await ServerBook.load(api)).changeZone(2);
    final source =
        (await api.exchange(
              '/accounts',
              body: {
                'name': 'Kas',
                'initialBalance': 10000,
                'currencyCode': 'IDR',
                'accountCategory': 'cash',
              },
            ))['id']
            as String;
    const start = '2026-11-30T15:00:00.000Z', end = '2026-12-01T14:59:59.999Z';
    final tracker = await api.exchange(
      '/trackers',
      body: {
        'name': 'Makan',
        'limitAmount': 5000,
        'rulesEnabled': false,
        'startDate': start,
        'endDate': end,
      },
    );
    expect(tracker['startDate'], start);
    expect(tracker['endDate'], end);
    final book = await ServerBook.load(api);
    final category = book.categories.firstWhere(
      (c) => c['key'] == 'food',
    )['id'];
    for (final time in ['2026-11-30T14:59:59.999Z', start]) {
      final view = await ServerBook.load(api);
      final command = view.entry(
        source: source,
        delta: -500,
        note: time,
        category: category,
      );
      command['body']['payload']['time'] = time;
      await view.submit(command);
    }
    final candidates = await book.journal(
      first: DateTime.parse(start),
      last: DateTime.parse(end),
    );
    expect(candidates.single['note'], start);
    final path = '/trackers/${tracker['id']}/review-period';
    final change = {
      'before': {'startDate': start, 'endDate': end},
      'start': '2026-12-01',
      'end': '2026-12-02',
      'zone': 'WIT',
    };
    Matcher status(int code) =>
        throwsA(isA<Refusal>().having((error) => error.status, 'status', code));
    await expectLater(
      api.request(path, method: 'PUT', body: {...change, 'zone': 'WIB'}),
      status(409),
    );
    final updated =
        (await api.request(path, method: 'PUT', body: change)) as Json;
    expect(updated['endDate'], '2026-12-02T14:59:59.999Z');
    expect(await peer.request(path, method: 'PUT', body: change), updated);
    await expectLater(
      peer.request(path, method: 'PUT', body: {...change, 'end': '2026-12-03'}),
      status(409),
    );
    await expectLater(
      outsider.request(path, method: 'PUT', body: change),
      status(404),
    );
    expect((await ServerBook.load(api)).total, 9000);
  });

  test(
    'Inventaris pribadi IDR dengan penilaian dan pengulangan aman',
    () async {
      const uuid = Uuid();
      ServerSession open() {
        final session = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: Loopback(),
        );
        addTearDown(session.close);
        return session;
      }

      final api = open(), peer = open(), outsider = open();
      final email = '${uuid.v4()}@example.test', password = uuid.v4();
      await api.login(email, password, name: 'Inventaris barang');
      await peer.login(email, password);
      await outsider.login(
        '${uuid.v4()}@example.test',
        uuid.v4(),
        name: 'Terpisah',
      );
      await api.exchange(
        '/accounts',
        body: {
          'name': 'Kas',
          'initialBalance': 35000,
          'currencyCode': 'IDR',
          'accountCategory': 'cash',
        },
      );
      final id = uuid.v4();
      final draft = {
        'id': id,
        'name': 'Kamera',
        'purchaseDate': '2026-12-15',
        'purchasePrice': 125000.75,
      };
      final item = await api.exchange('/inventory', body: draft);
      expect(item['id'], id);
      expect(item['name'], 'Kamera');
      expect(item['purchaseDate'], '2026-12-15');
      expect(item['purchasePrice'], 125000.75);
      expect(await peer.exchange('/inventory', body: draft), item);
      expect(item['currencyCode'], 'IDR');
      final endpoint = '/inventory/$id';
      final update = {
        'command': uuid.v4(),
        'revision': item['revision'],
        'before': item['value'],
        'value': 98000.25,
      };
      final changed = await api.request(
        '$endpoint/value',
        method: 'PATCH',
        body: update,
      );
      expect(
        await peer.request('$endpoint/value', method: 'PATCH', body: update),
        changed,
      );
      Matcher status(int code) => throwsA(
        isA<Refusal>().having((error) => error.status, 'status', code),
      );
      await expectLater(
        peer.request(
          '$endpoint/value',
          method: 'PATCH',
          body: {...update, 'command': uuid.v4()},
        ),
        status(409),
      );
      await expectLater(
        peer.request(
          '$endpoint/value',
          method: 'PATCH',
          body: {...update, 'value': 0},
        ),
        status(409),
      );
      await expectLater(outsider.exchange(endpoint), status(404));
      await expectLater(
        outsider.request('$endpoint/value', method: 'PATCH', body: update),
        status(404),
      );
      expect((await outsider.exchange('/inventory'))['items'], isEmpty);
      final details = await api.exchange(endpoint);
      expect(details['item']['purchasePrice'], 125000.75);
      expect(details['item']['value'], 98000.25);
      expect(rowsOf(details['history']).single['after'], 98000.25);
      final lower = {
        'command': uuid.v4(),
        'revision': details['item']['revision'],
        'before': 98000.25,
        'value': 0,
      };
      await api.request('$endpoint/value', method: 'PATCH', body: lower);
      final finished = await api.exchange(endpoint);
      expect(finished['item']['value'], 0);
      expect(rowsOf(finished['history']).map((change) => change['after']), [
        0,
        98000.25,
      ]);
      expect((await ServerBook.load(api)).total, 35000);
    },
  );

  test('Saldo awal dan mutasi bersih rekening pribadi IDR', () async {
    const uuid = Uuid();
    ServerSession open() {
      final client = ServerSession(
        Uri.parse('https://synthetic.invalid'),
        Memory(),
        adapter: Loopback(),
      );
      addTearDown(client.close);
      return client;
    }

    final owner = open(), outsider = open();
    await owner.login('${uuid.v4()}@example.test', uuid.v4(), name: 'Pemilik');
    await outsider.login(
      '${uuid.v4()}@example.test',
      uuid.v4(),
      name: 'Terpisah',
    );
    final source =
        (await owner.exchange(
              '/accounts',
              body: {
                'name': 'Kas perbandingan',
                'initialBalance': 50000,
                'currencyCode': 'IDR',
                'accountCategory': 'cash',
              },
            ))['id']
            as String;
    final ledger = await ServerBook.load(owner);
    await ledger.submit(
      ledger.entry(
        source: source,
        delta: -1250,
        note: 'Belanja uji',
        category: ledger.categories.firstWhere((c) => c['key'] == 'food')['id'],
      ),
    );
    final snapshot = await owner.exchange('/accounts/$source');
    expect(snapshot['initialBalance'], 50000);
    expect(snapshot['currentBalance'], 48750);
    expect(await outsider.request('/accounts/$source'), isNull);
  });

  test(
    'Valuasi inventaris memeriksa versi dan mencatat selisih persis',
    () async {
      const uuid = Uuid();
      ServerSession open() {
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: Loopback(),
        );
        addTearDown(api.close);
        return api;
      }

      final api = open(), peer = open(), outsider = open();
      final email = '${uuid.v4()}@example.test', password = uuid.v4();
      await api.login(email, password, name: 'Inventaris uji');
      await peer.login(email, password);
      await outsider.login(
        '${uuid.v4()}@example.test',
        uuid.v4(),
        name: 'Buku lain',
      );
      final cash = await api.exchange(
        '/accounts',
        body: {
          'name': 'Kas',
          'initialBalance': 50000,
          'currencyCode': 'IDR',
          'accountCategory': 'cash',
        },
      );
      final vehicle = await api.exchange(
        '/vehicles',
        body: {
          'name': 'Mobil uji',
          'make': 'Merek uji',
          'model': 'Sedan',
          'year': 2026,
          'vehicleType': 'sedan',
          'vehicleClass': 'sedan',
          'currencyCode': 'IDR',
          'purchasePrice': 12500.75,
          'purchaseDate': '2026-04-01',
          'depreciationPreset': 'manual',
        },
      );
      final id = vehicle['accountId'];
      final detail = '/vehicles/${vehicle['id']}',
          adjust = '/accounts/$id/balance-adjustment';
      final before = await api.exchange(detail);
      expect((await api.exchange(detail))['updatedAt'], before['updatedAt']);
      final review = {
        'targetBalance': 12000,
        'review': {'balance': 12500.75, 'version': before['updatedAt']},
      };
      expect((await ServerBook.load(api)).totalCents, 6250075);
      final result = await api.exchange(adjust, body: review);
      expect(result['transaction']['isBalanceAdjustment'], true);
      expect(result['transaction']['amount'], 500.75);
      expect(result['newBalance'], 12000);
      final book = await ServerBook.load(api);
      expect(book.account(cash['id'])['currentBalance'], 50000);
      expect(book.totalCents, 6200000);
      final changes = (await book.journal(bank: id))
          .where((row) => row['isBalanceAdjustment'] == true);
      expect(changes.single['id'], result['transaction']['id']);
      expect(
        journalCsv(changes.toList(), book.zone, {
          id: 'Mobil uji',
        }, notes: false),
        contains(';-500.75'),
      );

      final conflict = throwsA(
        isA<Refusal>().having((e) => e.status, 'status', 409),
      );
      await expectLater(peer.exchange(adjust, body: review), conflict);
      // The original review remains stale after another authorized write restores the same amount.
      await peer.exchange(adjust, body: {'targetBalance': 12500.75});
      await expectLater(api.exchange(adjust, body: review), conflict);
      final restored = await api.exchange(detail);
      expect(restored['account']['currentBalance'], 12500.75);
      expect(restored['updatedAt'], isNot(before['updatedAt']));
      final unowned = throwsA(
        isA<Refusal>().having((e) => e.status, 'status', 404),
      );
      await expectLater(outsider.exchange(detail), unowned);
      await expectLater(outsider.exchange(adjust, body: review), unowned);
    },
  );

  test('Riwayat target memakai alokasi aktif dan akses pemilik', () async {
    const uuid = Uuid();
    Future<ServerSession> open(
      String email,
      String password, {
      bool register = true,
    }) async {
      final api = ServerSession(
        Uri.parse('https://synthetic.invalid'),
        Memory(),
        adapter: Loopback(),
      );
      addTearDown(api.close);
      await api.login(email, password, name: register ? 'Uji target' : null);
      return api;
    }

    final email = '${uuid.v4()}@example.test', password = uuid.v4();
    final api = await open(email, password),
        peer = await open(email, password, register: false),
        outsider = await open('${uuid.v4()}@example.test', uuid.v4());
    Future<String> account(String name) async =>
        (await api.exchange(
              '/accounts',
              body: {
                'name': name,
                'initialBalance': 0,
                'currencyCode': 'IDR',
                'accountCategory': 'cash',
              },
            ))['id']
            as String;
    final a = await account('Tunai'), b = await account('Simpanan');
    final goal = await api.exchange(
      '/goals',
      body: {
        'name': 'Dana darurat',
        'currencyCode': 'IDR',
        'targetAmount': 500,
        'accounts': [
          {'accountId': a, 'sharePercent': 25},
          {'accountId': b, 'sharePercent': 50},
        ],
      },
    );
    final path = '/goals/${goal['id']}';
    final used = heldGoalShares(rowsOf(await api.request('/goals')));
    expect(used, {a: 2500, b: 5000});
    final shares = [
      {'accountId': a, 'sharePercent': 75.01},
      {'accountId': b, 'sharePercent': 50},
    ];
    final excessive = {
      'name': 'Target berlebih',
      'currencyCode': 'IDR',
      'targetAmount': 600,
      'accounts': shares,
    };
    await expectLater(
      api.exchange('/goals', body: excessive),
      throwsA(isA<Refusal>().having((e) => e.status, 'status', 409)),
    );
    expect(heldGoalShares(rowsOf(await api.request('/goals'))), used);
    final today = DateTime.parse(goal['insights']['input']['today']);
    DateTime earlier(int months) =>
        DateTime.utc(today.year, today.month - months, 10, 9);
    Future<void> entry(String accountId, int delta, {DateTime? at}) async {
      final book = await ServerBook.load(api);
      final draft = book.entry(
        source: accountId,
        delta: delta,
        note: 'Bukti uji target',
        category: book.categories.first['id'],
      );
      if (at != null) draft['body']['payload']['time'] = at.toIso8601String();
      await book.submit(draft);
    }

    await entry(a, 401, at: earlier(2));
    await entry(b, 300, at: earlier(2));
    await entry(a, -101, at: earlier(1));
    await entry(a, 3);
    final saved = await api.exchange(path);
    expect(goalCurrentCents(saved), 22575);
    final history = goalHistory(saved);
    expect(history.take(2).map((month) => month.cents), [22500, 25025]);
    expect(history.first.change, -2525);
    expect(history.first.end, DateTime.utc(today.year, today.month, 0));
    await expectLater(
      outsider.exchange(path),
      throwsA(isA<Refusal>().having((e) => e.status, 'status', 404)),
    );
    final prior = {
      'updatedAt': saved['updatedAt'],
      'before': [
        {'accountId': a, 'sharePercent': 25},
        {'accountId': b, 'sharePercent': 50},
      ],
    };
    Json edit(double cashShare) => {
      'shareReview': prior,
      'accounts': [
        {'accountId': a, 'sharePercent': cashShare},
        {'accountId': b, 'sharePercent': 50},
      ],
    };
    Future<Json> apply(ServerSession client, double cashShare) async =>
        (await client.request(path, method: 'PATCH', body: edit(cashShare)))
            as Json;
    final edited = await apply(api, 30.25);
    expect(edited['updatedAt'], isNot(saved['updatedAt']));
    await expectLater(
      apply(peer, 32),
      throwsA(isA<Refusal>().having((e) => e.status, 'status', 409)),
    );
    final replayed = await apply(peer, 30.25);
    expect(replayed['accounts'], edited['accounts']);
    expect(replayed['updatedAt'], edited['updatedAt']);
    await expectLater(
      apply(outsider, 35),
      throwsA(isA<Refusal>().having((e) => e.status, 'status', 404)),
    );
    expect(heldGoalShares(rowsOf(await api.request('/goals'))), {
      a: 3025,
      b: 5000,
    });
    expect((await ServerBook.load(api)).total, 603);
    final historyPath = '$path/share-changes';
    final changeLog = await api.exchange(historyPath);
    final change = rowsOf(changeLog['changes']).single;
    expect(changeLog['next'], isNull);
    expect(change['changedAt'], edited['updatedAt']);
    expect(change['before'].first, {
      'accountId': a,
      'accountName': 'Tunai',
      'sharePercent': 25,
    });
    expect(change['after'].first['sharePercent'], 30.25);
    expect((await api.exchange('$historyPath?cursor=1'))['changes'], isEmpty);
    await expectLater(
      outsider.exchange(historyPath),
      throwsA(isA<Refusal>().having((e) => e.status, 'status', 404)),
    );
  });
  test(
    'Dua catatan mirip dipilih eksplisit dengan versi kedua mutasi',
    () async {
      const uuid = Uuid();
      ServerSession open() {
        final session = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: Loopback(),
        );
        addTearDown(session.close);
        return session;
      }

      final api = open(), peer = open();
      final email = '${uuid.v4()}@example.test', password = uuid.v4();
      await api.login(email, password, name: 'Jurnal uji WIT');
      await peer.login(email, password);
      final source =
          (await api.exchange(
                '/accounts',
                body: {
                  'name': 'Tunai',
                  'initialBalance': 50000,
                  'currencyCode': 'IDR',
                  'accountCategory': 'cash',
                },
              ))['id']
              as String;
      Future<ServerBook> load() => ServerBook.load(api);
      await (await load()).changeZone(2);
      for (final (note, utc, delta) in [
        ('Hari sebelumnya', '2025-02-01T14:59:59.999Z', -3000),
        ('Belanja asli', '2025-02-01T15:00:00.000Z', -3000),
        ('Catatan ganda', '2025-02-02T12:00:00.000Z', -3000),
        ('Pengembalian terpisah', '2025-02-02T13:00:00.000Z', 3000),
      ]) {
        final book = await load();
        final draft = book.entry(
          source: source,
          delta: delta,
          category: book.categories.first['id'],
          note: note,
        );
        draft['body']['payload']['time'] = utc;
        await book.submit(draft);
      }
      var book = await load();
      final base = (await book.journal(search: 'Catatan ganda')).single;
      final page = await book.journal(
        bank: source,
        day: book.duplicateDay(base),
        search: '3000',
      );
      expect(
        page.map((row) => row['note']),
        isNot(contains('Hari sebelumnya')),
      );
      final keep = page.where((row) => book.matchesDuplicate(base, row)).single;
      expect(keep['note'], 'Belanja asli');
      final stale = book.removeDuplicate(keep, base);
      final peerBook = await ServerBook.load(peer);
      await peerBook.submit(
        peerBook.draft(
          'edit',
          source,
          row: keep,
          payload: {'note': 'Bukti terverifikasi'},
        ),
      );
      await expectLater(
        api.exchange(
          '/transactions/reviewed',
          body: stale['body'],
          key: stale['key'],
        ),
        throwsA(isA<Refusal>().having((e) => e.status, 'status', 409)),
      );
      book = await load();
      expect(book.total, 44000);
      final fresh = (await book.journal(search: 'Bukti terverifikasi')).single;
      final reviewed = book.removeDuplicate(fresh, base);
      expect(await book.submit(reviewed), ['trashDuplicate']);
      final proof = await peer.exchange(
        '/transactions/reviewed',
        body: reviewed['body'],
        key: reviewed['key'],
      );
      expect(proof['ids'], [fresh['id'], base['id']]);
      book = await load();
      expect(book.total, 47000);
      expect(
        (await book.journal(search: 'Bukti terverifikasi')).single['id'],
        fresh['id'],
      );
      expect(await book.journal(search: 'Catatan ganda'), isEmpty);
      await api.logout();
      await peer.logout();
    },
  );

  test(
    'Pendorong kekayaan mematuhi rentang, transfer, dan kepemilikan',
    () async {
      const uuid = Uuid();
      Future<ServerSession> session() async {
        final client = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: Loopback(),
        );
        addTearDown(client.close);
        await client.login(
          '${uuid.v4()}@example.test',
          uuid.v4(),
          name: 'Uji laporan IDR',
        );
        return client;
      }

      Future<String> account(ServerSession api, String name) async =>
          (await api.exchange(
                '/accounts',
                body: {
                  'name': name,
                  'initialBalance': 100000,
                  'currencyCode': 'IDR',
                  'accountCategory': 'cash',
                },
              ))['id']
              as String;
      final api = await session(), outsider = await session();
      final source = await account(api, 'Kas'),
          destination = await account(api, 'Saku');
      final otherSource = await account(outsider, 'Kas lain');
      const inside = '2025-02-18T09:00:00.000Z';
      Future<void> entry(
        ServerSession client,
        String bank,
        int delta,
        String time,
      ) async {
        final book = await ServerBook.load(client);
        final change = book.entry(
          source: bank,
          delta: delta,
          note: 'Bukti uji',
          category: book.categories.first['id'],
        );
        change['body']['payload']['time'] = time;
        await book.submit(change);
      }

      await entry(api, source, 30000, inside);
      await entry(api, source, -12000, inside);
      await entry(api, source, -5000, '2025-02-19T09:00:00.000Z');
      await entry(outsider, otherSource, 90000, inside);
      final moving = await ServerBook.load(api);
      final transfer = moving.entry(
        source: source,
        destination: destination,
        delta: -9000,
        note: 'Antarrekening',
      );
      transfer['body']['payload']['time'] = inside;
      await moving.submit(transfer);
      final book = await ServerBook.load(api);
      final range = WealthRange.parse('2025-02-11', '2025-02-18', book.now);
      final report = await WealthDrivers.load(book, range);
      final movement = report.periods.single;
      expect(
        (movement.from, movement.to),
        (DateTime.utc(2025, 2, 11), DateTime.utc(2025, 2, 18)),
      );
      expect(
        (movement.income, movement.expenses, movement.savings, movement.growth),
        (3000000, 1200000, 1800000, 0),
      );
      final otherReport = await WealthDrivers.load(
        await ServerBook.load(outsider),
        range,
      );
      expect(otherReport.periods.single.savings, 9000000);
      final history = await WealthHistory.load(
        book,
        WealthRange.recent(book.now),
      );
      expect(history.points.last.net, 21300000);
      expect(history.points.last.liabilities, 0);
      expect((await ServerBook.load(outsider)).total, 190000);
      await book.changeZone(2);
      await entry(api, source, -25, '2025-02-17T14:59:59.999Z');
      await entry(api, source, 120, '2025-02-17T15:00:00.000Z');
      final cashBook = await ServerBook.load(api);
      final cashRange = CashWindow.parse(
        '2025-02-18',
        '2025-02-18',
        cashBook.now,
      );
      final comparison = await CashComparison.load(cashBook, cashRange);
      expect(comparison.zone, 'WIT');
      expect(comparison.recent, (income: 3012000, expenses: 1200000));
      expect(comparison.previous, (income: 0, expenses: 2500));
      expect(
        comparison.csv,
        contains(
          '2025-02-17;2025-02-17;WIT;Ringkasan;"Total";0.00;25.00;-25.00',
        ),
      );
      final original = (await cashBook.journal(search: '12000')).single;
      final refund = cashBook.entry(
        source: source,
        delta: 700,
        note: 'Pengembalian uji',
        category: cashBook.categories.first['id'],
        refund: original,
      );
      refund['body']['payload']['time'] = '2025-02-18T15:00:00.000Z';
      await cashBook.submit(refund);
      final nextRange = CashWindow.parse(
        '2025-02-19',
        '2025-02-19',
        cashBook.now,
      );
      final nextComparison = await CashComparison.load(cashBook, nextRange);
      expect(nextComparison.recent, (income: 0, expenses: 500000));
      expect(nextComparison.previous, (income: 3012000, expenses: 1130000));
      final created = await api.exchange(
        '/investments/portfolios',
        body: {'name': 'Portofolio uji', 'displayCurrencyCode': 'IDR'},
      );
      final portfolioId = created['id'] as String;
      for (final (kind, amount, date) in [
        ('deposit', '1250.75', '2025-02-18'),
        ('withdrawal', '250.25', '2025-02-19'),
      ]) {
        await api.request(
          '/investments/portfolios/$portfolioId/cash-transaction',
          body: {
            'type': kind,
            'amount': amount,
            'currencyCode': 'IDR',
            'date': date,
          },
        );
      }
      final witDay = WealthRange.parse(
        '2025-02-18',
        '2025-02-18',
        cashBook.now,
      );
      final witNext = WealthRange.parse(
        '2025-02-19',
        '2025-02-19',
        cashBook.now,
      );
      final deposit = (await loadContributions(cashBook, witDay)).single;
      final withdrawal = (await loadContributions(cashBook, witNext)).single;
      final drivers = (await WealthDrivers.load(
        cashBook,
        witDay,
      )).periods.single;
      expect((deposit.total, deposit.savings), (125075, 1882000));
      expect((withdrawal.total, withdrawal.savings), (-25025, -500000));
      expect(deposit.portfolios.single.name, 'Portofolio uji');
      expect(drivers.savings, deposit.savings);
      final isolated = await loadContributions(
        await ServerBook.load(outsider),
        witDay,
      );
      expect(isolated.single.total, 0);
      expect(isolated.single.portfolios, isEmpty);
      final positionsPath = '/investments/portfolios/$portfolioId/positions';
      Future<void> record(String symbol, int units, int cost, int price) async {
        final version = uuid.v4();
        final response = await api.exchange(
          positionsPath,
          body: {
            'version': version,
            'previous': null,
            'symbol': symbol,
            'name': 'Aset $symbol',
            'units': units,
            'cost': cost,
            'price': price,
          },
        );
        expect(response['version'], version);
      }

      await record('UJI', 1500000, 1503, 1001);
      await record('SERVER', 1000000, 300, 300);
      final localPortfolio = Portfolio.restore([
        Trade.parse(
          asset: 'UJI',
          date: '2025-02-17',
          kind: TradeKind.buy,
          units: '1,5',
          price: '1000',
          fee: '3',
        ),
        Trade.parse(
          asset: 'LOKAL',
          date: '2025-02-17',
          kind: TradeKind.buy,
          units: '2',
          price: '100',
          fee: '0',
        ),
      ]);
      final portfolio = await PortfolioComparison.load(
        cashBook,
        portfolioId,
        localPortfolio,
      );
      expect(
        (portfolio.localValue, portfolio.serverValue, portfolio.differences),
        (1700, 1802, 3),
      );
      expect(portfolio.positions.map((position) => position.status), [
        PositionStatus.different,
        PositionStatus.localOnly,
        PositionStatus.serverOnly,
      ]);
      expect(portfolio.positions.first.server!.units, 1500000);
      expect(portfolio.positions.first.server!.cost, 1503);
      expect(portfolio.positions.first.server!.value, 1502);
      final otherBook = await ServerBook.load(outsider);
      await expectLater(
        PortfolioComparison.load(
          otherBook,
          portfolioId,
          const Portfolio.empty(),
        ),
        throwsA(isA<Refusal>().having((e) => e.status, 'status', 404)),
      );
      await api.logout();
      await api.login(
        '${uuid.v4()}@example.test',
        uuid.v4(),
        name: 'Buku pengganti',
      );
      await expectLater(
        WealthDrivers.load(book, range),
        throwsA(isA<Refusal>().having((e) => e.status, 'status', 403)),
      );
      await expectLater(
        CashComparison.load(cashBook, cashRange),
        throwsA(isA<Refusal>().having((e) => e.status, 'status', 403)),
      );
      await expectLater(
        PortfolioComparison.load(cashBook, portfolioId, localPortfolio),
        throwsA(isA<Refusal>().having((e) => e.status, 'status', 403)),
      );
    },
  );

  test('Ganti kata sandi, rotasi sesi dan pertahankan antrean', () async {
    const uuid = Uuid();
    final vault = Memory();
    ServerSession connect(Memory storage) {
      final client = ServerSession(
        Uri.parse('https://synthetic.invalid'),
        storage,
        adapter: Loopback(),
      );
      addTearDown(client.close);
      return client;
    }

    final email = '${uuid.v4()}@example.test',
        old = uuid.v4(),
        next = uuid.v4();
    final api = connect(vault), peer = connect(Memory());
    await api.login(email, old, name: 'Uji penggantian sandi');
    await peer.login(email, old);
    final actor = api.owner.actor;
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
    final book = await ServerBook.load(api);
    final pending = book.entry(
      source: source,
      delta: -1000,
      note: 'Draf',
      category: book.categories.first['id'],
    );
    await api.queue.enqueue(pending);

    Matcher status(int code) =>
        throwsA(isA<Refusal>().having((e) => e.status, 'status', code));
    await expectLater(api.changePassword(old, 'pendek'), throwsFormatException);
    await expectLater(api.changePassword(uuid.v4(), next), status(400));
    expect((await peer.exchange('/user'))['id'], actor);
    await api.changePassword(old, next);
    await expectLater(peer.exchange('/user'), status(401));
    api.close();
    final reopened = connect(vault);
    expect(await reopened.restore(), true);
    expect(reopened.owner.actor, actor);
    expect((await reopened.queue.pending()).single['key'], pending['key']);
    expect((await ServerBook.load(reopened)).total, 80000);
    final login = connect(Memory());
    await expectLater(login.login(email, old), status(401));
    await login.login(email, next);
    expect(login.owner.actor, actor);
    await login.logout();
    await reopened.logout();
  });

  test(
    'Better Auth, dua pengguna, bukti, konflik, pembatalan dan buka ulang',
    () async {
      final vault = Memory();
      ServerSession connect() {
        final client = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          vault,
          adapter: Loopback(),
        );
        addTearDown(client.close);
        return client;
      }

      const uuid = Uuid();
      final email = '${uuid.v4()}@example.test', pass = uuid.v4();
      var api = connect();
      await api.login(email, pass, name: 'Penguji');
      final actor = api.owner.actor;
      Future<String> create(String name) async => (await api.exchange(
        '/accounts',
        body: {
          'name': name,
          'initialBalance': 100000,
          'currencyCode': 'IDR',
          'accountCategory': 'cash',
        },
      ))['id'];
      final a = await create('Tunai'), b = await create('Saku');
      Future<ServerBook> load() => ServerBook.load(api);
      var book = await load();
      final food =
          book.categories.firstWhere((c) => c['key'] == 'food')['id'] as String;
      final order = book.entry(
        source: a,
        delta: -12000,
        note: 'Nasi',
        category: food,
      );
      await api.queue.enqueue(order);
      await expectLater(
        api.queue.drain((path, {body, key}) async {
          final proof = await api.exchange(path, body: body, key: key);
          if (path != '/user') throw const Refusal(0);
          return proof;
        }),
        throwsA(isA<Refusal>().having((e) => e.status, 'status', 0)),
      );
      api.close();
      api = connect();
      expect(await api.restore(), true);
      expect(await api.queue.checkReceipts(api.exchange), ['post']);
      expect((await load()).total, 188000);
      final stale = book.entry(
        source: a,
        delta: 5000,
        note: 'Lama',
        category: food,
      );
      await expectLater(
        load().then((s) => s.submit(stale)),
        throwsA(isA<Refusal>().having((e) => e.status, 'status', 409)),
      );
      await api.logout();
      expect(await api.restore(), false);
      await api.login(
        '${uuid.v4()}@example.test',
        uuid.v4(),
        name: 'Penguji kedua',
      );
      expect(api.owner.actor, isNot(actor));
      expect(await api.queue.pending(), isEmpty);
      expect((await load()).accounts, isEmpty);
      await expectLater(
        api.exchange('/transactions/reviewed', body: order['body']),
        throwsA(
          isA<Refusal>().having((e) => e.status, 'status', anyOf(403, 404)),
        ),
      );
      await api.logout();
      await api.login(email, pass);
      expect(await api.queue.pending(), hasLength(1));
      expect(await api.queue.checkReceipts(api.exchange), isEmpty);
      expect(await api.queue.pending(), hasLength(1));
      await api.queue.requestCancellation(stale['key']);
      expect(await api.queue.drain(api.exchange), ['cancelled']);
      book = await load();
      await book.submit(
        book.entry(source: a, delta: -5000, note: 'Pindah', destination: b),
      );
      book = await load();
      expect(book.account(b)['currentBalance'], 105000);
      expect(book.total, 188000);
      final row = (await book.journal(search: 'Nasi', bank: a)).single;
      await book.submit(
        book.draft(
          'edit',
          a,
          row: row,
          payload: {'amount': 10000, 'note': 'Nasi goreng'},
        ),
      );
      book = await load();
      expect(book.total, 190000);
      final planned = book.entry(
        source: b,
        delta: 30000,
        category: food,
        note: 'Besok',
        planned: DateTime.now().add(const Duration(days: 1)),
      );
      await book.submit(planned);
      book = await load();
      expect(book.total, 190000);
      final overview = await ServerOverview.load(book);
      expect(overview.cashTotal, 190000);
      expect(overview.planned.single['note'], 'Besok');
      expect(overview.points, isNotEmpty);
      final next = (await book.journal(planned: true)).single;
      await book.submit(
        book.draft(
          'confirm',
          b,
          row: next,
          payload: {'amount': next['amount'], 'note': next['note']},
        ),
      );
      book = await load();
      expect(book.total, 220000);
      await book.submit(
        book.entry(
          source: a,
          delta: -10000,
          category: food,
          note: 'Patungan',
          second: b,
          split: 4000,
        ),
      );
      book = await load();
      expect(book.total, 210000);
      final csv = StatementTable.parse(
        '\uFEFFmemo,ID,amount,tanggal\r\n"Jajan, ""uji""",REF-1,-3000,2025-01-02 10:15\r\nUang,REF-2,+4000,2025-01-02',
        ',',
      );
      final lines = book.statementRows(
        csv.select([1, 3, 2, 0]),
        dateOnly: true,
      );
      expect(lines.first['note'], 'Jajan, "uji"');
      expect(
        lines.last['time'],
        instantOf(DateTime.utc(2025, 1, 2), book.zone).toIso8601String(),
      );
      final firstImport = book.draft('import', b, payload: lines);
      await book.submit(firstImport);
      book = await load();
      expect(book.total, 211000);
      expect(await book.journal(search: 'Rp3.000'), hasLength(1));
      expect(await book.journal(month: DateTime.utc(2025, 1)), hasLength(2));
      final duplicate = book.draft(
        'import',
        b,
        payload: [
          {...lines.last, 'reference': 'REF-BARU', 'note': 'Baris gugur'},
          lines.first,
        ],
      );
      await expectLater(
        api.exchange(
          '/transactions/reviewed',
          body: duplicate['body'],
          key: duplicate['key'],
        ),
        throwsA(isA<Refusal>().having((error) => error.status, 'status', 409)),
      );
      book = await load();
      expect(book.total, 211000);
      expect(await book.journal(search: 'Baris gugur'), isEmpty);
      expect(() => csv.select([0, 0, 2, 3]), throwsFormatException);
      expect(
        () => StatementTable.parse('a,b,c,d\n"tidak ditutup', ','),
        throwsFormatException,
      );
      expect(book.statement('A\t2025-01-02 10:30\t1\tTeks'), hasLength(1));
      for (final bad in [
        'A;2025-02-30 10:30;1;Tanggal',
        'A;2025-01-02 10:30;0;Nol',
        'A;2025-01-02 10:30;1;A\na;2025-01-02 11:30;1;B',
      ]) {
        expect(() => book.statement(bad), throwsFormatException);
      }
      Future<Json> latest() =>
          book.journal(search: 'Nasi').then((rows) => rows.single);
      final current = await latest();
      await book.submit(
        book.draft(
          'visibility',
          a,
          row: current,
          payload: {'amount': 10000, 'note': 'Nasi goreng', 'exclude': true},
        ),
      );
      expect((await latest())['excludeFromStats'], true);
      final tag = await api.exchange(
        '/tags',
        body: {'name': 'Harian', 'color': '#7597FF'},
      );
      await book.submit(
        book.draft(
          'tags',
          a,
          row: await latest(),
          payload: {
            'tag': tag['id'],
            'name': 'Harian',
            'add': true,
            'prior': [[]],
          },
        ),
      );
      expect((await latest())['tags'].first['name'], 'Harian');
      await book.submit(book.draft('trash', a, row: await latest()));
      expect((await load()).total, 221000);
      final item = rowsOf(await api.request('/transactions/trash')).single;
      expect(item['id'], current['id']);
      final restored = await api.exchange(
        '/transactions/trash/restore',
        body: {
          'transactionIds': [item['id']],
        },
      );
      expect(restored['restoredIds'], [item['id']]);
      book = await load();
      expect(book.total, 211000);
      await book.submit(
        book.entry(
          source: a,
          delta: 3000,
          note: 'Kembalian',
          category: food,
          refund: await latest(),
        ),
      );
      book = await load();
      expect(book.total, 214000);
      final day = dayOf(book.now);
      await api.request(
        '/loans',
        body: {
          'name': 'Kredit',
          'loanType': 'personal',
          'currencyCode': 'IDR',
          'originalPrincipal': 20000,
          'initialBalance': 20000,
          'interestRate': 0,
          'startDate': day,
          'termMonths': 12,
        },
      );
      book = await load();
      final loan = rowsOf(await api.request('/loans')).single;
      expect(
        () => book.entry(
          source: a,
          delta: -21000,
          destination: loan['id'],
          note: 'Lebih',
        ),
        throwsA(isA<Refusal>()),
      );
      await book.submit(
        book.entry(
          source: a,
          delta: -5000,
          destination: loan['id'],
          note: 'Cicilan',
        ),
      );
      expect(
        rowsOf(await api.request('/loans')).single['currentBalance'],
        -15000,
      );
      await api.request(
        '/goals',
        body: {
          'name': 'Dana darurat',
          'currencyCode': 'IDR',
          'targetAmount': 200000,
          'accounts': [
            {'accountId': a, 'sharePercent': 100},
          ],
        },
      );
      expect(
        rowsOf(await api.request('/goals')).single['targetAmount'],
        200000,
      );
      await api.request(
        '/subscriptions',
        body: {
          'name': 'Bulanan',
          'expectedAmount': 3000,
          'expectedCurrencyCode': 'IDR',
          'frequency': 'monthly',
          'accountId': b,
          'startDate': day,
          'dueDate': day,
          'autoRecord': false,
          'notifyEmail': false,
        },
      );
      final bill = rowsOf(
        await api.request('/subscriptions?isActive=true&sortBy=dueDate'),
      ).single;
      expect(bill['transactionType'], 'expense');
      expect((await ServerOverview.load(book)).bills.single['name'], 'Bulanan');
      final period = bill['currentPeriod'];
      final billPath =
          "/subscriptions/${bill['id']}/periods/${period['id']}/pay";
      final billReview = {
        'createTransaction': true,
        'review': {
          'accountId': b,
          'balance': book.account(b)['currentBalance'],
          'amount': 3000,
          'dueDate': period['dueDate'],
          'paymentVersion': bill['paymentVersion'],
        },
      };
      expect(
        (await api.exchange(billPath, body: billReview))['status'],
        'paid',
      );
      await expectLater(
        api.exchange(billPath, body: billReview),
        throwsA(isA<Refusal>().having((e) => e.status, 'status', 409)),
      );
      for (var batch = 0; batch < 2; batch++) {
        book = await load();
        final rows = book.statement(
          [
            for (var i = 0; i < 17; i++)
              'CSV-$batch-$i;2025-01-03 00:30;1;Riwayat ekspor',
          ].join('\n'),
        );
        await book.submit(book.draft('import', b, payload: rows));
      }
      book = await load();
      final exportMonth = DateTime.utc(2025, 1);
      expect(
        await book.journal(
          bank: b,
          month: exportMonth,
          search: 'Riwayat ekspor',
        ),
        hasLength(30),
      );
      final exported = await book.journalExport(
        bank: b,
        month: exportMonth,
        search: 'Riwayat ekspor',
        notes: false,
      );
      expect(exported.map((row) => row['id']).toSet(), hasLength(34));
      expect(
        exported.every(
          (row) => row['amount'] == '1.00' && !row.containsKey('note'),
        ),
        isTrue,
      );
      final withNotes = await book.journalExport(
        bank: b,
        month: exportMonth,
        search: 'Riwayat ekspor',
        notes: true,
      );
      expect(withNotes.every((row) => row['note'] == 'Riwayat ekspor'), isTrue);
      expect(
        await book.journalExport(
          bank: a,
          search: 'Riwayat ekspor',
          notes: false,
        ),
        isEmpty,
      );
      final history = ImportHistory(book);
      final groups = await history.page(0);
      expect(groups.items.map((group) => group.count), [17, 17, 2]);
      expect(groups.next, isNull);
      final imported = groups.items.last;
      expect(imported.id, firstImport['key']);
      expect(imported.account, 'Saku');
      final entries = await history.entries(imported);
      expect(entries.map((e) => e.cents), [-300000, 400000]);
      expect(entries.first.note, 'Jajan, "uji"');
      expect(entries.last.date, DateTime.utc(2025, 1, 2));
      final outsider = ServerSession(
        Uri.parse('https://synthetic.invalid'),
        Memory(),
        adapter: Loopback(),
      );
      addTearDown(outsider.close);
      await outsider.login(
        '${uuid.v4()}@example.test',
        uuid.v4(),
        name: 'Terpisah',
      );
      final foreign = ImportHistory(await ServerBook.load(outsider));
      expect((await foreign.page(0)).items, isEmpty);
      await expectLater(
        foreign.entries(imported),
        throwsA(isA<Refusal>().having((e) => e.status, 'status', 404)),
      );
      await outsider.logout();
      final importedRow = (await book.journal(search: 'Jajan')).single;
      final total = book.total;
      await book.submit(book.draft('trash', b, row: importedRow));
      final remaining = (await history.page(0)).items.last;
      expect(remaining.count, 1);
      expect(remaining.originalCount, 2);
      final remainingEntries = await history.entries(imported);
      expect(remainingEntries.single.cents, 400000);
      expect(history.trash(remaining, remainingEntries), isNull);
      expect((await load()).total, total + 3000);

      final batch = groups.items.first;
      final firstView = ImportHistory(await load());
      final oldEntries = await firstView.entries(batch);
      final staleTrash = firstView.trash(batch, oldEntries)!;
      final peer = ServerSession(
        Uri.parse('https://synthetic.invalid'),
        Memory(),
        adapter: Loopback(),
      );
      addTearDown(peer.close);
      await peer.login(email, pass);
      final peerBook = await ServerBook.load(peer);
      final edited = rowsOf(
        await peer.request('/transactions/by-ids?ids=${oldEntries.first.id}'),
      ).single;
      await peerBook.submit(
        peerBook.draft(
          'edit',
          b,
          row: edited,
          payload: {'note': 'Keterangan baru'},
        ),
      );
      await expectLater(
        api.exchange(
          '/transactions/reviewed',
          body: staleTrash['body'],
          key: staleTrash['key'],
        ),
        throwsA(isA<Refusal>().having((e) => e.status, 'status', 409)),
      );
      expect(await firstView.entries(batch), hasLength(17));
      expect((await load()).total, total + 3000);
      final fresh = ImportHistory(await load());
      final matched = await fresh.entries(batch);
      final command = fresh.trash(batch, matched)!;
      expect(await fresh.book.submit(command), ['trash']);
      final proof = await peer.exchange(
        '/transactions/reviewed',
        body: command['body'],
        key: command['key'],
      );
      expect(
        (proof['ids'] as List).toSet(),
        matched.map((row) => row.id).toSet(),
      );
      expect(
        (await fresh.page(0)).items.map((e) => e.id),
        isNot(contains(batch.id)),
      );
      expect((await load()).total, total + 3000 - 17);
      final recoveredImport = await api.exchange(
        '/transactions/trash/restore',
        body: {
          'transactionIds': [matched.first.id],
        },
      );
      expect(recoveredImport['restoredIds'], [matched.first.id]);
      expect((await fresh.entries(batch)).single.id, matched.first.id);
      expect((await load()).total, total + 3000 - 16);
      await peer.logout();
      await api.logout();
    },
    timeout: const Timeout(Duration(minutes: 2)),
  );
}
