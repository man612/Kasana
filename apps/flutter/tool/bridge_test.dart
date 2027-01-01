import 'dart:io';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/book.dart';
import 'package:lajur/controller.dart';
import 'package:lajur/data/bridge.dart';
import 'package:lajur/data/protected.dart';
import 'package:lajur/data/reviewed.dart';
import 'package:lajur/data/server_book.dart';
import 'package:lajur/data/session.dart';
import 'package:uuid/uuid.dart';

import '../test/reviewed_test.dart' show Memory;
import 'server_test.dart' show Loopback;

void main() {
  test('Dua buku IDR, buka ulang, bukti, hak baca dan pencabutan', () async {
    final dir = await Directory.systemTemp.createTemp();
    addTearDown(() => dir.delete(recursive: true));
    final file = File('${dir.path}/test.db');
    final vault = Memory();
    const uuid = Uuid();
    ServerSession session(Memory store) {
      final api = ServerSession(
        Uri.parse('https://synthetic.invalid'),
        store,
        adapter: Loopback(),
      );
      addTearDown(api.close);
      return api;
    }

    Future<BookController> open() async {
      final db = await openProtected(file, vault);
      final workspace = await Workspace.load(db);
      final container = ProviderContainer(
        overrides: [workspaceProvider.overrideWithValue(workspace)],
      );
      addTearDown(container.dispose);
      return container.read(bookProvider.notifier);
    }

    var local = await open();
    await local.add(const Account('Saku', 100000, 0));
    await local.add(const Account('Kedua', 0, 1));
    final coffee = Line('Kopi', -15000, 0, 0, DateTime.now().toUtc(), 'QRIS');
    await local.post(coffee);
    var api = session(vault);
    final login = '${uuid.v4()}@example.test', pass = uuid.v4();
    await api.login(login, pass, name: 'Satu');
    Future<String> create(String name) async => (await api.exchange(
      '/accounts',
      body: {
        'name': name,
        'initialBalance': 100000,
        'currencyCode': 'IDR',
        'accountCategory': 'cash',
      },
    ))['id'];
    final a = await create('Kantong'), b = await create('Bank');
    Future<BookBridge> bridge() async =>
        BookBridge(local, await ServerBook.load(api));
    var sync = await bridge();
    final food = sync.server.categories.firstWhere(
      (c) => c['key'] == 'food',
    )['id'];
    await expectLater(
      sync.send(
        coffee,
        a,
        category: food,
        exchange: (path, {body, key}) async {
          final proof = await api.exchange(path, body: body, key: key);
          if (path != '/user') throw const Refusal(0);
          return proof;
        },
      ),
      throwsA(isA<Refusal>().having((e) => e.status, 'koneksi', 0)),
    );
    await sync.db.close();
    api.close();
    api = session(vault);
    expect(await api.restore(), true);
    local = await open();
    sync = await bridge();
    expect(
      await api.queue.checkReceipts(
        api.exchange,
        link: (id, remote) => sync.db.confirm(sync.scope, id, remote),
      ),
      ['post'],
    );
    expect(await sync.available(), isEmpty);
    expect((await bridge()).server.total, 185000);
    final posted = (await sync.server.journal()).single;
    await expectLater(sync.receive(posted, 0, 0, 85000), throwsA(anything));
    expect(local.current.total, 85000);
    expect((await sync.db.read()).lines, hasLength(1));
    final move = Line(
      'Pindah',
      -1000,
      4,
      0,
      DateTime.now().toUtc(),
      'Transfer bank',
      destination: 1,
    );
    await local.post(move);
    await expectLater(
      sync.send(
        move,
        a,
        destination: b,
        exchange: (path, {body, key}) async {
          final result = await api.exchange(path, body: body, key: key);
          if (path == '/transactions/reviewed/transfer') throw const Refusal(0);
          return result;
        },
      ),
      throwsA(isA<Refusal>()),
    );
    expect(
      await api.queue.checkReceipts(
        api.exchange,
        link: (id, remote) => sync.db.confirm(sync.scope, id, remote),
      ),
      ['transfer'],
    );
    sync = await bridge();
    expect(sync.server.account(a)['currentBalance'], 84000);
    expect(sync.server.account(b)['currentBalance'], 101000);
    expect(await sync.available(), isEmpty);
    await sync.server.submit(
      sync.server.entry(source: a, delta: -3000, category: food, note: 'Roti'),
    );
    sync = await bridge();
    final bread = (await sync.server.journal(search: 'Roti')).single;
    expect(sync.eligible(bread), true);
    await sync.receive(bread, 0, 0, 84000);
    expect(local.current.total, 82000);
    await expectLater(sync.receive(bread, 0, 0, 81000), throwsA(anything));
    expect((await sync.db.read()).total, 82000);
    expect(await sync.available(), isEmpty);
    Future<Json> breadRow() async =>
        (await sync.server.journal(search: 'Roti')).single;
    // Independent cookie jar for the same account on another device.
    final otherDevice = session(Memory());
    await otherDevice.login(login, pass);
    Future<void> edit(int amount) async {
      final remote = await ServerBook.load(otherDevice);
      await remote.submit(
        remote.draft(
          'edit',
          a,
          row: (await remote.journal(search: 'Roti')).single,
          payload: {'amount': amount, 'note': 'Roti baru'},
        ),
      );
      sync = await bridge();
    }

    expect((await sync.compare([bread])).values.single.status, CopyStatus.same);
    await edit(3200);
    expect(await sync.server.journal(bank: b, search: 'Roti'), isEmpty);
    final detected = (await sync.scan(active: () => true))!;
    expect(detected.same, 1);
    expect(detected.total, 2); // The transfer is deliberately out of scope.
    final stale = detected.changes.single;
    expect(stale.status, CopyStatus.changed);
    expect(stale.after, 80800);
    await edit(3300);
    await expectLater(sync.apply(stale), throwsA(isA<Refusal>()));
    expect(local.current.total, 82000);
    final change = (await sync.compare([await breadRow()])).values.single;
    expect(
      (await sync.compare([
        {...await breadRow(), 'accountId': b},
      ])).values.single.status,
      CopyStatus.blocked,
    );
    await sync.apply(change);
    await expectLater(sync.apply(change), throwsStateError);
    expect(local.current.total, 81700);
    await sync.db.close();
    local = await open();
    sync = await bridge();
    expect(local.current.total, 81700);
    expect(local.current.lines, hasLength(3));
    expect(
      (await sync.db.history(sync.scope, change.old.id)).single.value,
      -3000,
    );
    expect(
      (await sync.compare([await breadRow()])).values.single.status,
      CopyStatus.same,
    );
    final reviewed = await breadRow();
    final remoteBook = await ServerBook.load(otherDevice);
    await remoteBook.submit(remoteBook.draft('trash', a, row: reviewed));
    final missing = (await sync.scan(active: () => true))!;
    expect(missing.unavailable.single.id, change.old.id);
    expect(missing.changes, isEmpty);
    expect(local.current.total, 81700);
    await otherDevice.exchange(
      '/transactions/trash/restore',
      body: {
        'transactionIds': [reviewed['id']],
      },
    );
    expect((await sync.scan(active: () => true))!.same, 2);
    final second = session(Memory());
    final email = '${uuid.v4()}@example.test';
    await second.login(email, uuid.v4(), name: 'Dua');
    await expectLater(
      BookBridge(local, await ServerBook.load(second)).available(),
      throwsStateError,
    );
    await sync.db.close();

    final invite = await api.exchange(
      '/share/invitations',
      body: {
        'resourceId': a,
        'resourceType': 'account',
        'permission': 'read',
        'inviteeEmail': email,
      },
    );
    expect(invite['emailOutcome'], 'skipped');
    final invitation = rowsOf(
      await second.request('/share/invitations/received'),
    ).single;
    await second.request(
      '/share/invitations/${invitation['token']}/accept',
      body: {},
    );
    expect(
      rowsOf(await second.request('/share/shared-with-me'))
          .single['resourceId'],
      a,
    );
    expect((await ServerBook.load(second)).accounts, isEmpty);
    expect(
      rowsOf(await second.request('/transactions/by-ids?ids=${bread['id']}')),
      isEmpty,
    );
    expect((await second.exchange('/accounts/$a'))['currentBalance'], 80700);
    expect(await (await ServerBook.load(second)).journal(bank: a), isNotEmpty);
    await expectLater(
      second.request(
        '/accounts/$a',
        method: 'PUT',
        body: {'name': 'Tidak boleh'},
      ),
      throwsA(isA<Refusal>()),
    );
    final members = '/share/resources/account/$a/members';
    expect(rowsOf((await api.exchange(members))['members']), hasLength(2));
    final member = '$members/${second.owner.actor}';
    await api.request(
      member,
      method: 'PATCH',
      body: {
        'permission': 'write',
        'policy': {'transactionsWriteScope': 'own'},
      },
    );
    expect(
      rowsOf(await second.request('/share/shared-with-me'))
          .single['permission'],
      'write',
    );
    await api.request(member, method: 'DELETE');
    expect(rowsOf(await second.request('/share/shared-with-me')), isEmpty);
    await expectLater(second.exchange('/accounts/$a'), throwsA(isA<Refusal>()));
    await api.request(
      '/accounts/$b',
      method: 'PUT',
      body: {'name': 'Baru', 'status': 'archived'},
    );
    expect((await ServerBook.load(api)).accounts, hasLength(1));
    await api.request(
      '/accounts/$b',
      method: 'PUT',
      body: {'status': 'active'},
    );
    expect((await ServerBook.load(api)).account(b)['name'], 'Baru');
    final other = session(Memory());
    await other.login(login, pass);
    expect(await api.sessionDates(), hasLength(3));
    await api.revokeOthers();
    expect(await api.sessionDates(), hasLength(1));
    await expectLater(otherDevice.request('/user'), throwsA(isA<Refusal>()));
    await expectLater(other.request('/user'), throwsA(isA<Refusal>()));
    await api.logout();
    await second.logout();
  }, timeout: const Timeout(Duration(minutes: 2)));
}
