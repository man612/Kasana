import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/data/organizer.dart';
import 'package:lajur/data/session.dart';
import 'package:lajur/data/server_book.dart';
import 'package:lajur/data/reviewed.dart';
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
      await register(api);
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
          'applyAutomations': true,
        },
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
      final platform = await api.exchange('/venture/platforms', body: title);
      expect(
        (await Collection.platforms.load(api)).single['id'],
        platform['id'],
      );
      await api.exchange(
        '/venture/deals',
        body: privateDeal('Seri A', '123000', platform['id'], b.now),
      );
      expect(
        principalOf((await Collection.deals.load(api)).single['principal']),
        123000,
      );
      expect((await load()).total, 96000);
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
      final other = connect();
      await register(other);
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
      await other.logout();
    },
    timeout: const Timeout(Duration(minutes: 2)),
  );
}
