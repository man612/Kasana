import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/book.dart' show parseCalendarDate;
import 'package:lajur/data/organizer.dart';
import 'package:lajur/data/session.dart';
import 'package:lajur/data/server_book.dart';
import 'package:lajur/data/reviewed.dart';
import 'package:lajur/data/venture.dart';
import 'package:lajur/data/wealth.dart';
import 'package:uuid/uuid.dart';

import '../test/reviewed_test.dart' show Memory;
import 'server_test.dart' show Loopback;

void main() {
  test(
    'Buku sintetis · kelompok, pelacak, penerima, aturan dan investasi privat',
    () async {
      ServerSession connect() {
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          Memory(),
          adapter: Loopback(),
        );
        addTearDown(api.close);
        return api;
      }

      final api = connect();
      const uuid = Uuid();
      Future<void> register(ServerSession s) =>
          s.login('${uuid.v4()}@example.test', uuid.v4(), name: 'Penguji');
      final email = '${uuid.v4()}@example.test', password = uuid.v4();
      await api.login(email, password, name: 'Penguji');
      final peer = connect();
      await peer.login(email, password);
      final a = await api.exchange(
        '/accounts',
        body: {
          'name': 'Saku',
          'initialBalance': 100000,
          'currencyCode': 'IDR',
          'accountCategory': 'cash',
        },
      );
      Future<ServerBook> load() => ServerBook.load(api);
      for (final n in [1000, 2000]) {
        final b = await load();
        await b.submit(
          b.entry(
            source: a['id'],
            delta: -n,
            note: 'Roti $n',
            category: b.categories.firstWhere((e) => e['key'] == 'food')['id'],
          ),
        );
      }
      final b = await load();
      final ids = (await b.journal()).map((e) => e['id']).toList();
      const title = {'name': 'Koperasi'};
      final receiver = await api.exchange('/payees', body: title);
      await api.request(
        '/payees/${receiver['id']}',
        method: 'PATCH',
        body: {'name': 'Koperasi sekolah'},
      );
      expect(
        (await Collection.payees.load(api)).single['name'],
        'Koperasi sekolah',
      );
      final receiverPath = '/payees/${receiver['id']}';
      final withAlias = await api.exchange(
        '$receiverPath/aliases',
        body: {'rawName': 'Kios siswa'},
      );
      final alias = rowsOf(withAlias['aliases'])
          .singleWhere((row) => row['rawName'] == 'Kios siswa');
      await expectLater(
        peer.exchange(
          '$receiverPath/aliases',
          body: {'rawName': '  Kios siswa  '},
        ),
        throwsA(isA<Refusal>().having((e) => e.status, 'status', 409)),
      );
      final group = await api.exchange(
        '/transaction-groups',
        body: {...title, 'transactionIds': ids},
      );
      expect((await Collection.groups.load(api)).single['transactionCount'], 2);
      expect(
        rowsOf(
          (await api.exchange(
            "/transaction-groups/${group['id']}",
          ))['transactions'],
        ),
        hasLength(2),
      );
      final tracker = await api.exchange(
        '/trackers',
        body: {...title, 'rulesEnabled': false, 'limitAmount': 5000},
      );
      await api.request(
        "/trackers/${tracker['id']}/transactions",
        body: {'transactionIds': ids},
      );
      final stats = await api.exchange("/trackers/${tracker['id']}/stats");
      expect(stats['summary']['actualExpense'], 3000);
      expect((await Collection.trackers.load(api)).single['limitAmount'], 5000);
      final rule = categoryRule(
        'Sarapan',
        'Roti',
        b.categories.firstWhere((e) => e['key'] == 'shopping')['id'],
      );
      final preview = await api.exchange(
        '/automations/preview',
        body: {'conditions': rule['conditions']},
      );
      expect(preview['matchedCount'], 0); // Entri manual dikecualikan.
      await api.request(
        '/transactions',
        body: {
          'accountId': a['id'],
          'amount': 1000,
          'categoryId': b.categories.firstWhere(
            (e) => e['key'] == 'food',
          )['id'],
          'transactionType': 'expense',
          'paymentType': 'bankTransfer',
          'transferNature': 'not_transfer',
          'time': DateTime.now().toUtc().toIso8601String(),
          'note': 'Roti dari integrasi',
          'payeeId': receiver['id'],
          'applyAutomations': true,
        },
      );
      final linkedPayee = await api.exchange(receiverPath);
      expect(linkedPayee['stats']['transactionCount'], 1);
      expect(linkedPayee['stats']['netFlowRef'], -1000);
      expect(
        (await b.journal(payee: receiver['id'])).single['note'],
        'Roti dari integrasi',
      );
      await api.request(
        '$receiverPath/aliases/${alias['id']}',
        method: 'DELETE',
      );
      expect(
        rowsOf((await api.exchange(receiverPath))['aliases'])
            .map((row) => row['rawName']),
        isNot(contains('Kios siswa')),
      );
      expect(
        (await b.journal(payee: receiver['id'])).single['payeeId'],
        receiver['id'],
      );
      final optedIn = await api.exchange(
        '/automations/preview',
        body: {'conditions': rule['conditions']},
      );
      expect(optedIn['matchedCount'], 1);
      expect(rowsOf(optedIn['matches']).single['note'], 'Roti dari integrasi');
      final saved = await api.exchange('/automations', body: rule);
      expect(saved['isEnabled'], false);
      for (final enabled in [true, false]) {
        await api.request(
          "/automations/${saved['id']}",
          method: 'PATCH',
          body: {'isEnabled': enabled},
        );
        final row = (await Collection.rules.load(api)).single;
        expect(ruleKeyword(row), 'Roti');
        expect(row['isEnabled'], enabled);
      }
      for (final name in ['Roti', 'Belanja']) {
        await api.exchange('/automations', body: {...rule, 'name': name});
      }
      final beforeRules = await Collection.rules.load(api);
      final beforeIds = beforeRules.map((row) => row['id']).toList();
      final newOrder = [beforeIds[1], beforeIds[2], beforeIds[0]];
      Future<List<Json>> reorder(
        ServerSession client,
        List<Object?> ids,
      ) async => rowsOf(
        await client.request(
          '/automations/reorder',
          method: 'PUT',
          body: {'ids': ids, 'before': beforeIds},
        ),
      );
      expect((await reorder(peer, newOrder)).map((row) => row['id']), newOrder);
      await expectLater(
        reorder(api, beforeIds.reversed.toList()),
        throwsA(isA<Refusal>().having((e) => e.status, 'status', 409)),
      );
      expect((await reorder(api, newOrder)).map((row) => row['id']), newOrder);
      expect(
        (await Collection.rules.load(api))
            .every((row) => row['isEnabled'] == false),
        true,
      );
      final platform = await api.exchange('/venture/platforms', body: title);
      expect(
        (await Collection.platforms.load(api)).single['id'],
        platform['id'],
      );
      final deal = await api.exchange(
        '/venture/deals',
        body: privateDeal('Seri A', '123000', platform['id'], b.now),
      );
      final dealId = deal['id'] as String;
      final before = await VentureDealView.load(await load(), dealId);
      expect(before.valued, false);
      expect(before.value, 'Rp123.000');
      expect(before.events, isEmpty);
      final day = dayOf(b.now);
      final initial = before.command();
      expect(await (await load()).submit(initial), ['ventureInitial']);
      final replay = await peer.exchange(
        '/transactions/reviewed',
        body: initial['body'],
        key: initial['key'],
      );
      expect(replay['ids'], hasLength(2));
      expect(replay['ids'].first, dealId);
      expect(
        (await VentureDealView.load(await load(), dealId)).events,
        hasLength(1),
      );
      for (final draft in [
        {
          'type': 'fee_payment',
          'cashFlowMode': 'out_of_wallet',
          'grossAmount': '1000.25',
        },
        {
          'type': 'nav_update',
          'cashFlowMode': 'none',
          'navAfter': '150000.125',
        },
        {
          'type': 'distribution',
          'cashFlowMode': 'out_of_wallet',
          'grossAmount': '15000',
        },
      ]) {
        await api.exchange(
          '/venture/deals/$dealId/events',
          body: {...draft, 'eventDate': day},
        );
      }
      final position = await VentureDealView.load(await load(), dealId);
      expect(position.valued, true);
      expect(position.value, 'Rp150.000,125');
      expect(position.cost, 'Rp124.000,25');
      expect(position.distributions, 'Rp15.000');
      expect(position.result, 'Rp40.999,875');
      expect(position.events.map((e) => e.kind), [
        'initial_investment',
        'fee_payment',
        'nav_update',
        'distribution',
      ]);
      expect(
        principalOf((await Collection.deals.load(api)).single['principal']),
        123000,
      );
      expect((await load()).total, 96000);
      final date = parseCalendarDate(day)!;
      final valuation = position.command(amount: 160000, when: date);
      final stale = position.command(amount: 160001, when: date);
      final denied = throwsA(
        isA<Refusal>().having((e) => e.status, 'status', 409),
      );
      await api.queue.enqueue(valuation);
      final receipts = await Future.wait([
        api.exchange(
          '/transactions/reviewed',
          body: valuation['body'],
          key: valuation['key'],
        ),
        peer.exchange(
          '/transactions/reviewed',
          body: valuation['body'],
          key: valuation['key'],
        ),
      ]);
      expect(receipts.first['ids'], receipts.last['ids']);
      await expectLater(
        peer.exchange(
          '/transactions/reviewed',
          body: stale['body'],
          key: stale['key'],
        ),
        denied,
      );
      expect(await api.queue.checkReceipts(api.exchange), ['ventureValuation']);

      final updatedBook = await load();
      final updated = await VentureDealView.load(updatedBook, dealId);
      expect(updated.value, 'Rp160.000');
      expect(updated.events, hasLength(5));
      expect(updatedBook.total, 96000);
      expect(await updatedBook.journal(), hasLength(3));
      final repeated = updated.command(amount: 160000, when: date);
      await expectLater(
        peer.exchange(
          '/transactions/reviewed',
          body: repeated['body'],
          key: repeated['key'],
        ),
        denied,
      );
      final cancel = updated.command(amount: 0, when: date);
      await api.queue.enqueue(cancel);
      await api.queue.requestCancellation(cancel['key']);
      expect(await api.queue.drain(api.exchange), ['cancelled']);
      await expectLater(
        peer.exchange(
          '/transactions/reviewed',
          body: cancel['body'],
          key: cancel['key'],
        ),
        denied,
      );
      expect(
        (await VentureDealView.load(await load(), dealId)).value,
        'Rp160.000',
      );
      final zero = updated.command(amount: 0, when: date);
      expect(await (await load()).submit(zero), ['ventureValuation']);
      expect((await VentureDealView.load(await load(), dealId)).value, 'Rp0');
      final incoming = await api.exchange(
        '/accounts',
        body: {
          'name': 'Tujuan',
          'initialBalance': 0,
          'currencyCode': 'IDR',
          'accountCategory': 'cash',
        },
      );
      final current = await load();
      await current.submit(
        current.entry(
          source: incoming['id'],
          delta: 2000,
          note: 'Pasangan',
          category: current.categories.firstWhere(
            (e) => e['key'] == 'income',
          )['id'],
        ),
      );
      final after = await load();
      final base = (await after.journal(search: 'Roti 2000')).single;
      final matches = await ReviewList.transfers.load(
        api,
        transaction: base['id'],
      );
      expect(matches.map((e) => e['note']), contains('Pasangan'));
      for (final source in [
        ReviewList.pending,
        ReviewList.history,
        ReviewList.imports,
      ]) {
        expect(await source.load(api), isEmpty);
      }
      expect((await load()).total, 98000);
      final beforeLink = await load();
      final beforeCash = await VentureDealView.load(beforeLink, dealId);
      final initialEvent = beforeCash.events.first;
      final distribution = beforeCash.events.firstWhere(
        (event) => event.kind == 'distribution',
      );
      expect(initialEvent.mode, 'out_of_wallet');
      final zone = beforeLink.zone;
      if (zone != 2) await beforeLink.changeZone(2);
      Future<ServerBook> post(int delta, String note) async {
        final book = await load();
        await book.submit(
          book.entry(
            source: a['id'],
            delta: delta,
            note: note,
            category: book.categories.firstWhere(
              (e) => e['key'] == (delta > 0 ? 'income' : 'food'),
            )['id'],
          ),
        );
        return load();
      }

      final cash = await post(15000, 'Distribusi uji');
      final journal = (await cash.journal(search: '15000')).single;
      final cashDay = parseCalendarDate(dayOf(cash.now))!;
      final currentDeal = await VentureDealView.load(cash, dealId);
      expect(
        VentureDealView.candidate(
          cash,
          journal,
          'distribution',
          cashDay,
          15000,
        ),
        isTrue,
      );
      expect(
        VentureDealView.candidate(cash, journal, 'fee_payment', cashDay, 15000),
        isFalse,
      );
      // A new event uses the WIT journal day and existing cash across retries.
      final dividend = currentDeal.cash(
        cash,
        kind: 'distribution',
        date: cashDay,
        gross: 15000,
        net: 15000,
        row: journal,
      );
      final staleLink = currentDeal.cash(
        cash,
        kind: 'distribution',
        date: cashDay,
        gross: 15000,
        net: 15000,
        row: journal,
      );
      final premature = currentDeal.cash(
        cash,
        kind: 'fee_payment',
        date: cashDay,
        gross: 900,
        net: 900,
      );
      await api.queue.enqueue(premature);
      await api.queue.requestCancellation(premature['key']);
      expect(await api.queue.drain(api.exchange), ['cancelled']);
      await api.queue.enqueue(dividend);
      Future<Json> send(ServerSession session, Json command) =>
          session.exchange(
            '/transactions/reviewed',
            body: command['body'],
            key: command['key'],
          );
      final results = await Future.wait([
        send(peer, dividend),
        send(api, dividend),
      ]);
      expect(results.first['ids'], results.last['ids']);
      expect(await api.queue.checkReceipts(api.exchange), ['ventureCash']);
      await expectLater(send(peer, staleLink), denied);
      var updatedCash = await load();
      var dealWithCash = await VentureDealView.load(updatedCash, dealId);
      final matchedEvent = dealWithCash.events.last;
      expect(matchedEvent.transactions, [journal['id']]);
      expect(matchedEvent.mode, 'linked');
      expect(dealWithCash.distributions, 'Rp30.000');
      expect(updatedCash.total, 113000);

      final linkedRow = await VentureDealView.journalRow(
        updatedCash,
        journal['id'],
      );
      expect(linkedRow['transferNature'], 'transfer_to_venture');
      final detach = dealWithCash.reconcile(
        updatedCash,
        matchedEvent,
        linkedRow,
        unlink: true,
      );
      expect(await updatedCash.submit(detach), ['ventureUnlink']);
      updatedCash = await load();
      dealWithCash = await VentureDealView.load(updatedCash, dealId);
      expect(dealWithCash.events.last.mode, 'out_of_wallet');
      expect(dealWithCash.distributions, 'Rp30.000');
      expect(
        dealWithCash.events
            .firstWhere((e) => e.id == distribution.id)
            .transactions,
        isEmpty,
      );
      final restored = await VentureDealView.journalRow(
        updatedCash,
        journal['id'],
      );
      expect(restored['transferNature'], 'not_transfer');
      expect(restored['amount'], 15000);
      final attach = dealWithCash.reconcile(
        updatedCash,
        dealWithCash.events.last,
        restored,
      );
      expect(await updatedCash.submit(attach), ['ventureLink']);
      final afterFeeCash = await post(-1250, 'Biaya uji');
      final expense = (await afterFeeCash.journal(search: 'Biaya uji')).single;
      final withFee = await VentureDealView.load(afterFeeCash, dealId);
      final fee = withFee.cash(
        afterFeeCash,
        kind: 'fee_payment',
        date: cashDay,
        gross: 1250,
        net: 1250,
        row: expense,
      );
      expect(await afterFeeCash.submit(fee), ['ventureCash']);
      final reconciled = await load();
      expect(reconciled.total, 111750);
      expect(await reconciled.journal(), hasLength(6));
      final end = await VentureDealView.load(reconciled, dealId);
      expect(end.cost, 'Rp125.250,25');
      expect(end.events.last.transactions, [expense['id']]);
      final span = WealthRange.parse(dayOf(cashDay), dayOf(cashDay), cashDay);
      final reconciliation = await WealthReconciliation.load(reconciled, span);
      final reconciledPeriod = reconciliation.periods.single;
      expect(reconciledPeriod.privateCash, 1375000);
      final history = await WealthHistory.load(reconciled, span);
      expect(reconciledPeriod.closing, history.points.single.net);
      expect(
        reconciledPeriod.cash,
        reconciledPeriod.income - reconciledPeriod.expenses,
      );
      expect(
        reconciledPeriod.opening +
            reconciledPeriod.cash +
            reconciledPeriod.portfolio +
            reconciledPeriod.privateValue +
            reconciledPeriod.privateCash +
            reconciledPeriod.vehicles +
            reconciledPeriod.liabilities +
            reconciledPeriod.difference,
        reconciledPeriod.closing,
      );
      final other = connect();
      await register(other);
      await expectLater(
        reorder(other, newOrder),
        throwsA(isA<Refusal>().having((e) => e.status, 'status', 409)),
      );
      await expectLater(
        other.exchange(receiverPath),
        throwsA(isA<Refusal>().having((e) => e.status, 'status', 404)),
      );
      await expectLater(
        send(other, fee),
        throwsA(isA<Refusal>().having((e) => e.status, 'status', 404)),
      );
      await expectLater(
        VentureDealView.load(await ServerBook.load(other), dealId),
        throwsA(isA<Refusal>().having((e) => e.status, 'status', 404)),
      );
      await expectLater(
        other.exchange(
          '/transactions/reviewed',
          body: repeated['body'],
          key: repeated['key'],
        ),
        throwsA(isA<Refusal>().having((e) => e.status, 'status', 404)),
      );
      for (final kind in Collection.values) {
        expect(await kind.load(other), isEmpty, reason: kind.name);
      }
      await expectLater(
        other.request("/trackers/${tracker['id']}/stats"),
        throwsA(
          isA<Refusal>().having((e) => e.status, 'status', anyOf(403, 404)),
        ),
      );
      await api.logout();
      await peer.logout();
      await other.logout();
    },
    timeout: const Timeout(Duration(minutes: 2)),
  );
}
