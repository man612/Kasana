// Run only against the isolated synthetic API.
import 'package:drift/native.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/book.dart';
import 'package:lajur/controller.dart';
import 'package:lajur/data/bridge.dart';
import 'package:lajur/data/ledger.dart';
import 'package:lajur/data/reviewed.dart';
import 'package:lajur/data/server_book.dart';
import 'package:lajur/data/session.dart';
import 'package:uuid/uuid.dart';

import '../test/reviewed_test.dart' show Memory;
import 'server_test.dart' show Loopback;

void main() {
  budgetSync(grouped: false);
  budgetSync(grouped: true);
}

void budgetSync({required bool grouped}) {
  final label = grouped
      ? 'Batas gabungan · anggota tepat, jumlah sama, dan konflik atomik'
      : 'Batas IDR · dua sesi, konflik atomik, akses dan dua arah';
  test(label, () async {
    const uuid = Uuid();
    final email = '${uuid.v4()}@example.test', pass = uuid.v4();
    Future<ServerSession> login({
      bool other = false,
      bool first = false,
    }) async {
      final s = ServerSession(
        Uri.parse('https://synthetic.invalid'),
        Memory(),
        adapter: Loopback(),
      );
      addTearDown(s.close);
      await s.login(
        other ? '${uuid.v4()}@example.test' : email,
        pass,
        name: other || first ? 'Penguji' : null,
      );
      return s;
    }

    final api = await login(first: true);
    final phone = await login();
    final a = await api.exchange(
      '/accounts',
      body: {
        'name': 'Kas',
        'currencyCode': 'IDR',
        'initialBalance': 100000,
        'accountCategory': 'cash',
      },
    );
    final book = await ServerBook.load(api);
    final db = Ledger(NativeDatabase.memory());
    addTearDown(db.close);
    final work = await Workspace.load(db);
    final container = ProviderContainer(
      overrides: [workspaceProvider.overrideWithValue(work)],
    );
    addTearDown(container.dispose);
    final local = container.read(bookProvider.notifier);
    await local.add(const Account('Kas', 100000, 0));
    final link = BookBridge(local, book);
    bool active() => true;
    final month = DateTime.utc(book.now.year, book.now.month);
    final plan = await api.exchange(
      '/budget-plans',
      body: {
        'name': 'Bulan ini',
        'type': 'category_caps',
        'cadence': 'months',
        'intervalN': 1,
        'zone': zones[book.zone],
        'anchorDate': dayOf(month),
        'accountIds': [a['id']],
      },
    );
    final id = plan['plan']['id'] as String;
    final base = '/budget-plans/$id';
    final periods = rowsOf(await api.request('$base/periods'));
    final period =
        periods.firstWhere((e) => e['startDate'] == dayOf(month))['id']
            as String;
    for (final group
        in grouped
            ? [
                [0, 1],
                [2],
              ]
            : [
                [0],
                [1],
              ]) {
      await api.request(
        '$base/lines',
        body: {
          'name': group.map((c) => categories[c]).join(' dan '),
          if (grouped) 'activeFrom': dayOf(month),
          'categoryIds': [
            for (final c in group)
              link.incomingCategories.entries
                  .singleWhere((e) => e.value == c)
                  .key,
          ],
        },
      );
    }
    Future<BudgetReview> load() => link.reviewBudget(id, period);
    await expectLater(load(), throwsFormatException);
    await link.enableIncoming(a['id'], 0, active: active);
    await local.setLimits(month, [23000, 34000, 0]);
    final review = await load();
    final put = '${review.base}/review-limits';
    final conflict = throwsA(
      isA<Refusal>().having((e) => e.status, 'status', 409),
    );
    if (grouped) {
      final pair = review.changes(true).single;
      expect(pair.grouped, isTrue);
      expect(pair.local, 57000);
      expect(pair.localLimits, {0: 23000, 1: 34000});
      final wrong = review.uploadBody();
      final change = (wrong['changes'] as List).single as Json;
      final next = review.pairs.last;
      final category = link.incomingCategories.entries
          .singleWhere((e) => e.value == next.category)
          .key;
      (change['members'] as List)[1] = {
        'categoryId': category,
        'key': 'shopping',
      };
      await expectLater(api.request(put, method: 'PUT', body: wrong), conflict);

      await local.setLimits(month, [33000, 24000, 0]);
      expect((await load()).changes(true).single.local, 57000);
      await expectLater(
        link.applyBudget(review, upload: true, active: active),
        conflict,
      );

      await local.setLimits(month, [33000, 24000, 21000]);
      final stale = await load();
      await phone.request(
        '${stale.base}/lines/${pair.id}/assignment',
        method: 'PUT',
        body: {'scope': 'this_period', 'amount': 17000},
      );
      await expectLater(
        api.request(put, method: 'PUT', body: stale.uploadBody()),
        conflict,
      );
      expect((await load()).pairs.last.remote, 0);
      await link.applyBudget(
        await load(),
        upload: true,
        active: active,
        selected: {0},
      );
      final saved = await load();
      expect(saved.pairs.map((p) => p.remote), [57000, 0]);
      expect(saved.changes(false), isEmpty);
      await local.setLimits(month, [33000, 0, 21000]);
      final incomplete = await load();
      expect(incomplete.pairs.first.canCopy(true), isFalse);
      expect(incomplete.pairs.first.canCopy(false), isFalse);
      expect((await db.preferences())[limitKey(month, 1)], 0);
      expect(local.current.total, 100000);
      expect((await ServerBook.load(phone)).total, 100000);
      await api.logout();
      await phone.logout();
      return;
    }

    expect(review.changes(true), hasLength(2));
    await expectLater(
      api.request(
        put,
        method: 'PUT',
        body: {...review.uploadBody(), 'zone': 'WIT'},
      ),
      conflict,
    );
    final foreign = await login(other: true);
    await expectLater(
      foreign.request(put, method: 'PUT', body: review.uploadBody()),
      throwsA(
        isA<Refusal>().having((e) => e.status, 'status', anyOf(403, 404)),
      ),
    );
    final row = review.pairs.last;
    await phone.request(
      '${review.base}/lines/${row.id}/assignment',
      method: 'PUT',
      body: {'scope': 'this_period', 'amount': 17000},
    );
    await expectLater(
      api.request(put, method: 'PUT', body: review.uploadBody()),
      conflict,
    );
    await expectLater(
      link.applyBudget(review, upload: true, active: active),
      conflict,
    );
    final changed = await load();
    expect(changed.pairs.map((p) => p.remote), [0, 17000]);
    await link.applyBudget(
      changed,
      upload: true,
      active: active,
      selected: {0},
    );
    final partial = await load();
    expect(partial.pairs.map((p) => p.remote), [23000, 17000]);
    await link.applyBudget(partial, upload: true, active: active);
    expect((await load()).changes(true), isEmpty);
    await expectLater(
      api.request(put, method: 'PUT', body: changed.uploadBody()),
      conflict,
    );
    await local.setLimits(month, [1, 2, 3]);
    final stale = await load();
    await local.setLimits(month, [2, 2, 3]);
    await expectLater(
      link.applyBudget(stale, upload: false, active: active, selected: {0}),
      conflict,
    );
    await link.applyBudget(
      await load(),
      upload: false,
      active: active,
      selected: {1},
    );
    final firstDownload = await db.preferences();
    expect(
      [firstDownload[limitKey(month, 0)], firstDownload[limitKey(month, 1)]],
      [2, 34000],
    );
    await link.applyBudget(await load(), upload: false, active: active);
    final saved = await db.preferences();
    expect(
      [for (int i = 0; i < 3; i++) saved[limitKey(month, i)]],
      [23000, 34000, 3],
    );
    Future<BudgetTotal> total() => book.budgetTotal(id, period);
    final empty = await total();
    expect(empty.value, 0);
    await db.configure(limitKey(month), 82000);
    final pending = await link.reviewTotal(empty);
    await db.configure(limitKey(month), 83000);
    await expectLater(
      link.applyTotal(pending, upload: true, active: active),
      conflict,
    );
    await link.applyTotal(
      await link.reviewTotal(empty),
      upload: true,
      active: active,
    );
    final uploaded = await total();
    expect(uploaded.value, 83000);
    expect(uploaded.version, isNot(empty.version));
    await expectLater(
      phone.request(empty.path, method: 'PUT', body: empty.write(90000)),
      conflict,
    );
    final stillThere = await phone.request(
      empty.path,
      method: 'PUT',
      body: empty.write(83000),
    ) as Json;
    expect(stillThere['version'], uploaded.version);
    await phone.request(
      uploaded.path,
      method: 'PUT',
      body: uploaded.write(75000),
    );
    await expectLater(
      link.applyTotal(pending, upload: false, active: active),
      conflict,
    );
    await link.applyTotal(
      await link.reviewTotal(await total()),
      upload: false,
      active: active,
    );
    expect((await db.preferences())[limitKey(month)], 75000);
    final remote = await total();
    await book.writeBudgetTotal(remote, 0);
    await link.applyTotal(
      await link.reviewTotal(await total()),
      upload: false,
      active: active,
    );
    expect((await db.preferences())[limitKey(month)] ?? 0, 0);
    expect((await load()).pairs.map((p) => p.remote), [23000, 34000]);
    await expectLater(
      foreign.request(empty.path),
      throwsA(isA<Refusal>().having((e) => e.status, 'status', 404)),
    );
    await local.add(const Account('Rekening belum dipasangkan', 0, 0));
    await expectLater(link.reviewTotal(await total()), throwsFormatException);
    expect(local.current.total, 100000);
    expect((await ServerBook.load(phone)).total, 100000);
    await foreign.logout();
    await api.logout();
    await phone.logout();
  }, timeout: const Timeout(Duration(minutes: 2)));
}
