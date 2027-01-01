import 'dart:io';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/book.dart';
import 'package:lajur/controller.dart';
import 'package:lajur/data/bridge.dart';
import 'package:lajur/data/ledger.dart';
import 'package:lajur/data/protected.dart';
import 'package:lajur/data/reviewed.dart';
import 'package:lajur/data/server_book.dart';
import 'package:lajur/data/session.dart';
import 'package:uuid/uuid.dart';

import '../test/reviewed_test.dart' show Memory;
import 'server_test.dart' show Loopback;

void main() {
  test('Kirim setelah izin, SQLCipher dibuka ulang, dua perangkat dan bukti', () async {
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
    final a = await create('Kantong');
    final phone = session(Memory());
    await phone.login(login, pass);
    Future<BookBridge> bridge() async =>
        BookBridge(local, await ServerBook.load(api));
    var sync = await bridge();
    bool active() => true;
    await sync.enableIncoming(a, 0, active: active);
    final rule = (await sync.db.rules(sync.scope)).single;
    await sync.pull(rule, active: active);
    Future<SendTarget> target() async =>
        (await sync.db.targets(sync.scope)).single;
    Line entry(String title, int value) =>
        Line(title, value, 0, 0, DateTime.now().toUtc(), 'QRIS');
    final before = entry('Pribadi', -2000);
    await local.post(before);
    expect(await sync.sendApproved(active: active), SendResult.empty);
    expect((await target()).balance, 100000);
    final first = entry('Makan siang', -15000);
    await local.postApproved(first, await target());
    final second = entry('Kopi', -5500);
    expect((await target()).balance, 85000);
    await local.postApproved(second, await target());
    expect(local.current.total, 77500);
    Future<void> reopen() async {
      await sync.db.close();
      api.close();
      api = session(vault);
      expect((await api.cachedOwner())?.scope, rule.scope);
      local = await open();
      expect(await api.restore(), true);
      sync = await bridge();
    }

    await reopen();
    expect(
      await sync.sendApproved(active: () => false),
      SendResult.interrupted,
    );
    expect((await sync.db.approvals(sync.scope)).length, 2);
    expect((await ServerBook.load(phone)).total, 100000);
    var posts = 0;
    await expectLater(
      sync.sendApproved(
        active: active,
        exchange: (path, {body, key}) async {
          final proof = await api.exchange(path, body: body, key: key);
          if (path == '/transactions/reviewed') {
            posts++;
            throw const Refusal(0);
          }
          return proof;
        },
      ),
      throwsA(isA<Refusal>().having((e) => e.status, 'offline', 0)),
    );
    expect(posts, 1);
    expect((await ServerBook.load(phone)).total, 85000);
    final command = (await api.queue.pending()).single;
    expect((await sync.db.prepared(sync.scope))?['key'], command['key']);
    // Simulate the secure outbox disappearing while the SQLite handoff remains.
    await vault.write('${sync.scope}.outbox', null);
    await reopen();
    await restoreDispatch(sync.db, api.queue);
    expect((await api.queue.pending()).single, {...command, 'recovered': true});
    await expectLater(
      sync.deliver(
        exchange: (path, {body, key}) async {
          expect(body, isNull);
          return api.exchange(path, body: body, key: key);
        },
      ),
      throwsA(isA<Refusal>().having((e) => e.status, 'recovered', 409)),
    );
    expect(
      await api.queue.checkReceipts(
        api.exchange,
        link: (id, remote) => sync.db.confirm(sync.scope, id, remote),
      ),
      ['post'],
    );
    expect(await sync.db.prepared(sync.scope), isNull);
    expect((await sync.db.approvals(sync.scope)).single.id, second.id);
    sync = await bridge();
    expect(await sync.sendApproved(active: active), SendResult.sent);
    await reopen();
    expect((await ServerBook.load(phone)).total, 79500);
    expect(await sync.sendApproved(active: active), SendResult.empty);
    expect(await sync.pull(rule, active: active), (added: 0, review: 0));
    expect(local.current.total, 77500);
    expect((await sync.available()).single.id, before.id);
    expect((await sync.scan(active: active))!.same, 2);
    final conflict = entry('Sore', -4200);
    await local.postApproved(conflict, await target());
    final other = await ServerBook.load(phone);
    await other.submit(
      other.entry(
        source: a,
        delta: -1000,
        category: rule.mapping.keys.firstWhere((key) => rule.mapping[key] == 0),
        note: 'Lain',
      ),
    );
    sync = await bridge();
    expect(await sync.sendApproved(active: active), SendResult.held);
    expect((await sync.db.approvals(sync.scope)).single.blocked, true);
    await reopen();
    expect(await sync.sendApproved(active: active), SendResult.held);
    expect((await ServerBook.load(phone)).total, 78500);
    expect(await api.queue.pending(), isEmpty);
    await sync.db.cancelApproval(conflict.id);
    expect(await sync.db.approvals(sync.scope), isEmpty);
    // Pause at the last read, before any POST. Reopen for a receipt-only
    // check and require explicit cancellation of the same reservation.
    await sync.pull(rule, active: active);
    final paused = entry('Jeda', -2600);
    await local.postApproved(paused, await target());
    var visible = true;
    expect(
      await sync.sendApproved(
        active: () => visible,
        exchange: (path, {body, key}) async {
          expect(body, isNull);
          if (path.endsWith('/receipt')) visible = false;
          return api.exchange(path, body: body, key: key);
        },
      ),
      SendResult.interrupted,
    );
    expect(visible, false);
    await reopen();
    await restoreDispatch(sync.db, api.queue);
    final reservation = (await api.queue.pending()).single;
    expect(reservation['local'], paused.id);
    expect(
      await api.queue.checkReceipts(
        api.exchange,
        link: (id, remote) => sync.db.confirm(sync.scope, id, remote),
      ),
      isEmpty,
    );
    expect(await sync.db.locked(paused.id), true);
    await api.queue.requestCancellation(reservation['key']);
    await reopen();
    await restoreDispatch(sync.db, api.queue);
    expect((await api.queue.pending()).single['cancel'], true);
    expect(
      await api.queue.drain(
        api.exchange,
        link: (id, remote) => sync.db.confirm(sync.scope, id, remote),
      ),
      ['cancelled'],
    );
    expect(await sync.db.locked(paused.id), false);
    expect(await sync.db.prepared(sync.scope), isNull);
    expect((await ServerBook.load(phone)).total, 78500);
    expect((await sync.available()).any((item) => item.id == paused.id), true);
    // Change the destination after the final client read, inside the
    // test transport just before handing the original POST to the API.
    final food = rule.mapping.keys.firstWhere((key) => rule.mapping[key] == 0);
    for (final renameAccount in [true, false]) {
      sync = await bridge();
      await sync.pull(rule, active: active);
      final attempt = entry(renameAccount ? 'Nasi' : 'Ayam', -3400);
      final reviewed = await target();
      await local.postApproved(attempt, reviewed);
      var raced = false;
      await expectLater(
        sync.sendApproved(
          active: active,
          exchange: (path, {body, key}) async {
            if (path == '/transactions/reviewed') {
              expect(body!['approval'], {
                'accountName': reviewed.name,
                'categoryName': reviewed.categoryNames[0],
                'categoryKey': 'food',
                'comparison': {
                  'since': rule.since,
                  'zone': 'WIB',
                  'linked': [],
                },
              });
              await phone.request(
                renameAccount ? '/accounts/$a' : '/categories/$food',
                method: 'PUT',
                body: {'name': renameAccount ? 'Baru' : 'Warung'},
              );
              raced = true;
            }
            return api.exchange(path, body: body, key: key);
          },
        ),
        throwsA(isA<Refusal>().having((e) => e.status, 'conflict', 409)),
      );
      expect(raced, true);
      await reopen();
      final waiting = (await api.queue.pending()).single;
      expect(waiting['local'], attempt.id);
      await expectLater(
        sync.deliver(),
        throwsA(isA<Refusal>().having((e) => e.status, 'retry', 409)),
      );
      expect((await ServerBook.load(phone)).total, 78500);
      expect((await sync.server.journal(search: attempt.title)), isEmpty);
      expect(await sync.db.locked(attempt.id), true);
      await api.queue.requestCancellation(waiting['key']);
      expect(await sync.deliver(), ['cancelled']);
      expect(await sync.db.locked(attempt.id), false);
    }
    sync = await bridge();
    await sync.pull(rule, active: active);
    final updated = await target();
    expect(updated.name, 'Baru');
    expect(updated.categoryNames[0], 'Warung');
    final renewed = entry('Sesudah diperiksa', -3000);
    await local.postApproved(renewed, updated);
    Json? accepted;
    expect(
      await sync.sendApproved(
        active: active,
        exchange: (path, {body, key}) async {
          if (path == '/transactions/reviewed') accepted = body;
          return api.exchange(path, body: body, key: key);
        },
      ),
      SendResult.sent,
    );
    await phone.request(
      '/accounts/$a',
      method: 'PUT',
      body: {'name': 'Sesudah'},
    );
    final receipt = await api.exchange(
      '/transactions/reviewed',
      body: accepted!,
      key: accepted!['command'],
    );
    expect(receipt['operation'], 'post');
    expect((await ServerBook.load(phone)).total, 75500);
    await reopen();
    expect((await sync.server.journal(search: renewed.title)).length, 1);
    // The same UUID cannot be used to replace the approved destination.
    await expectLater(
      api.exchange(
        '/transactions/reviewed',
        body: {
          ...accepted!,
          'approval': {
            ...accepted!['approval'] as Json,
            'accountName': 'Sesudah',
          },
        },
        key: accepted!['command'],
      ),
      throwsA(isA<Refusal>().having((e) => e.status, 'different intent', 409)),
    );
    await sync.pull(rule, active: active);
    final wage = Line(
      'Honor',
      12000,
      3,
      0,
      DateTime.now().toUtc(),
      'Transfer bank',
    );
    await local.postApproved(wage, await target());
    expect(
      await sync.sendApproved(
        active: active,
        exchange: (path, {body, key}) async {
          if (path == '/transactions/reviewed') {
            expect(body!['approval']['accountName'], 'Sesudah');
            expect(body['approval']['categoryKey'], 'income');
            // A new command with the same owned category but another key must
            // also fail, even if its balance and literal names are current.
            final otherKey = uuid.v4();
            await expectLater(
              api.exchange(
                path,
                body: {
                  ...body,
                  'command': otherKey,
                  'approval': {
                    ...body['approval'] as Json,
                    'categoryKey': 'food',
                    'comparison': {
                      'since': rule.since,
                      'zone': 'WIB',
                      'linked': [],
                    },
                  },
                },
                key: otherKey,
              ),
              throwsA(isA<Refusal>().having((e) => e.status, 'wrong key', 409)),
            );
          }
          return api.exchange(path, body: body, key: key);
        },
      ),
      SendResult.sent,
    );
    await reopen();
    expect((await ServerBook.load(phone)).total, 87500);
    expect((await sync.server.journal(search: wage.title)).length, 1);
    expect(await sync.pull(rule, active: active), (added: 0, review: 0));
    expect(await sync.db.approvals(sync.scope), isEmpty);
    await sync.db.close();
  });
}
