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
  for (final (zone, beforeConsent) in [
    for (var i = 0; i < zones.length; i++) ...[(i, false), (i, true)],
  ]) {
    test(
      beforeConsent
          ? 'Transaksi lama sebelum izin, hari ${zones[zone]}, saldo tetap'
          : 'Saldo sama, hari ${zones[zone]}, dua sesi dan transaksi tertaut',
      () async {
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
        await local.setPref('zone', zone);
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
        final start = instantOf(DateTime.utc(2025, 8, 18), zone);
        final next = start.add(const Duration(days: 1));
        const tick = Duration(milliseconds: 1);
        final expense = Line(
          'Sarapan',
          -12000,
          0,
          0,
          next.subtract(tick),
          'QRIS',
        );
        final stale = throwsA(
          isA<Refusal>().having((e) => e.status, 'conflict', 409),
        );
        Future<void> remote(String title, int value, DateTime when) async {
          final server = await ServerBook.load(phone);
          final command = server.entry(
            source: a,
            delta: value,
            note: title,
            category: sync.incomingCategories.keys.firstWhere(
              (id) => sync.incomingCategories[id] == (value < 0 ? 0 : 3),
            ),
          );
          command['body']['payload']['time'] = when.toIso8601String();
          // A second HTTP session (like the web app) must not share the
          // Flutter process-wide lock held by the first session's outbox.
          final receipt = await phone.exchange(
            '/transactions/reviewed',
            body: command['body'],
            key: command['key'],
          );
          expect(receipt['command'], command['key']);
          expect(receipt['operation'], 'post');
        }

        Future<void> reopen() async {
          await sync.db.close();
          api.close();
          api = session(vault);
          local = await open();
          expect(await api.restore(), true);
          sync = await bridge();
          await restoreDispatch(sync.db, api.queue);
        }

        if (beforeConsent) {
          await remote('Lama', -12000, start);
          await remote('Penyeimbang', 12000, start.add(tick));
        }
        await sync.enableIncoming(a, 0, active: active);
        final rule = (await sync.db.rules(sync.scope)).single;
        await sync.pull(rule, active: active);
        Future<SendTarget> target() async =>
            (await sync.db.targets(sync.scope)).single;
        if (beforeConsent) {
          // The feed remains scoped to consent. A server check at POST
          // rejects an earlier same-day match without copying old data.
          expect(local.current.lines, isEmpty);
          await local.postApproved(expense, await target());
          await expectLater(sync.sendApproved(active: active), stale);
          await reopen();
          final pending = (await api.queue.pending()).single;
          expect(pending['conflict'], true);
          expect((await sync.server.journal()), hasLength(2));
          expect(sync.server.total, 100000);
          expect(local.current.lines, hasLength(1));
          await expectLater(sync.pull(rule, active: active), stale);
          await api.queue.requestCancellation(pending['key']);
          expect(await sync.deliver(), ['cancelled']);
          expect(await sync.pull(rule, active: active), (added: 0, review: 0));
          expect(await sync.db.held(rule), isEmpty);
          expect(local.current.total, 88000);
          expect((await ServerBook.load(phone)).total, 100000);
          // An old ID from the journal is not a link made by the feed.
          final old = (await sync.server.journal()).singleWhere(
            (t) => t['note'] == 'Lama',
          );
          final body = pending['body'] as Json;
          final approval = body['approval'] as Json;
          final comparison = approval['comparison'] as Json;
          final rejected = uuid.v4();
          await expectLater(
            api.exchange(
              '/transactions/reviewed',
              body: {
                ...body,
                'command': rejected,
                'approval': {
                  ...approval,
                  'comparison': {
                    ...comparison,
                    'linked': [
                      {'id': old['id'], 'version': old['reviewVersion']},
                    ],
                  },
                },
              },
              key: rejected,
            ),
            stale,
          );
          // The next local day starts one millisecond later. This is a
          // separate purchase and must not be blocked by yesterday's one.
          final valid = uuid.v4();
          final proof = await api.exchange(
            '/transactions/reviewed',
            body: {
              ...body,
              'command': valid,
              'payload': {
                ...body['payload'] as Json,
                'time': next.toIso8601String(),
                'note': 'Hari berikutnya',
              },
            },
            key: valid,
          );
          expect(proof['command'], valid);
          expect((await ServerBook.load(phone)).total, 88000);
          // Two opposing transfers leave the reviewed balance unchanged.
          // Neither leg is an ordinary entry that the personal feed can link.
          final b = await create('Cadangan');
          final day = next.add(const Duration(days: 1));
          for (final (source, destination) in [(a, b), (b, a)]) {
            final latest = await ServerBook.load(phone);
            final move = latest.entry(
              source: source,
              delta: -12000,
              note: 'Pindah',
              destination: destination,
            );
            move['body']['payload']['time'] = day.toIso8601String();
            await latest.submit(move);
          }
          Future<void> rejectsMovement(DateTime when, String note) async {
            final before = await ServerBook.load(phone);
            expect(before.account(a)['currentBalance'], 88000);
            final journal = await before.journal(bank: a);
            final movement = journal.singleWhere(
              (r) => r['transactionType'] == 'expense' && r['note'] == note,
            );
            final feed = await api.exchange(
              Uri(
                path: '/transactions/reviewed/incoming',
                queryParameters: {'accountId': a, 'since': rule.since},
              ).toString(),
            );
            expect(
              rowsOf(feed['items']).map((r) => r['id']),
              isNot(contains(movement['id'])),
            );
            for (final claimed in [false, true]) {
              final key = uuid.v4();
              await expectLater(
                api.exchange(
                  '/transactions/reviewed',
                  body: {
                    ...body,
                    'command': key,
                    'accounts': [
                      {'id': a, 'balance': 88000},
                    ],
                    'payload': {
                      ...body['payload'] as Json,
                      'time': when.toIso8601String(),
                    },
                    'approval': {
                      ...approval,
                      'comparison': {
                        ...comparison,
                        'linked': [
                          if (claimed)
                            {
                              'id': movement['id'],
                              'version': movement['reviewVersion'],
                            },
                        ],
                      },
                    },
                  },
                  key: key,
                ),
                stale,
              );
              await expectLater(
                api.exchange('/transactions/reviewed/receipt', key: key),
                throwsA(isA<Refusal>().having((e) => e.status, 'receipt', 404)),
              );
            }
            final after = await ServerBook.load(api);
            expect(after.account(a)['currentBalance'], 88000);
            expect(await after.journal(bank: a), unorderedEquals(journal));
          }

          await rejectsMovement(day, 'Pindah');

          final adjustmentDay = day.add(const Duration(days: 1));
          for (final (balance, note) in [
            (76000, 'Kurangi saldo'),
            (88000, 'Kembalikan saldo'),
          ]) {
            final adjusted = await phone.exchange(
              '/accounts/$a/balance-adjustment',
              body: {
                'targetBalance': balance,
                'note': note,
                'time': adjustmentDay.toIso8601String(),
              },
            );
            expect(adjusted['newBalance'], balance);
            expect(adjusted['transaction']['isBalanceAdjustment'], true);
          }
          await rejectsMovement(adjustmentDay, 'Kurangi saldo');

          final writer = session(Memory());
          final writerEmail = '${uuid.v4()}@example.test';
          await writer.login(writerEmail, uuid.v4(), name: 'Penulis lain');
          final invite = await api.exchange(
            '/share/invitations',
            body: {
              'resourceId': a,
              'resourceType': 'account',
              'permission': 'write',
              'policy': {'transactionsWriteScope': 'own'},
              'inviteeEmail': writerEmail,
            },
          );
          expect(invite['emailOutcome'], 'skipped');
          final invitation = rowsOf(
            await writer.request('/share/invitations/received'),
          ).single;
          await writer.request(
            '/share/invitations/${invitation['token']}/accept',
            body: {},
          );
          final writerDay = adjustmentDay.add(const Duration(days: 1));
          for (final (type, note, category) in [
            ('expense', 'Belanja bersama', 0),
            ('income', 'Setoran bersama', 3),
          ]) {
            final row = rowsOf(
              await writer.request(
                '/transactions',
                body: {
                  'accountId': a,
                  'amount': 12000,
                  'categoryId': sync.incomingCategories.keys.firstWhere(
                    (id) => sync.incomingCategories[id] == category,
                  ),
                  'note': note,
                  'paymentType': 'qris',
                  'transactionType': type,
                  'transferNature': 'not_transfer',
                  'time': writerDay.toIso8601String(),
                },
              ),
            ).single;
            expect(row['userId'], writer.owner.actor);
          }
          await rejectsMovement(writerDay, 'Belanja bersama');
          expect(local.current.total, 88000);

          // Two separately confirmed manual expenses may look identical.
          final manualDay = writerDay.add(const Duration(days: 1));
          await remote('Pembelian manual', -12000, manualDay);
          await remote('Pembelian manual', -12000, manualDay);
          final manual = await ServerBook.load(api);
          expect(manual.account(a)['currentBalance'], 64000);
          final purchases = await manual.journal(
            bank: a,
            search: 'Pembelian manual',
          );
          expect(purchases.map((p) => p['id']).toSet(), hasLength(2));
          expect(local.current.total, 88000);
          await sync.db.close();
          return;
        }
        await local.postApproved(expense, await target());
        var attempts = 0;
        await expectLater(
          sync.sendApproved(
            active: active,
            exchange: (path, {body, key}) async {
              if (path == '/transactions/reviewed') {
                attempts++;
                expect(body!['approval']['comparison'], {
                  'since': rule.since,
                  'zone': zones[zone],
                  'linked': [],
                });
                // Post at precisely midnight on the phone's local day. A credit
                // offsets it before the first writer reaches the database.
                await remote('Dari sesi kedua', -12000, start);
                await remote('Honor', 12000, start.add(tick));
                expect((await ServerBook.load(phone)).total, 100000);
              }
              return api.exchange(path, body: body, key: key);
            },
          ),
          stale,
        );
        expect(attempts, 1);
        await reopen();
        final waiting = (await api.queue.pending()).single;
        expect(waiting['conflict'], true);
        expect((await sync.server.journal()).length, 2);
        expect(sync.server.total, 100000);
        expect(local.current.total, 88000);
        expect(
          await api.queue.checkReceipts(
            api.exchange,
            link: (id, remote) => sync.db.confirm(sync.scope, id, remote),
          ),
          isEmpty,
        );
        await expectLater(
          sync.deliver(
            exchange: (path, {body, key}) async {
              expect(body, isNull);
              return api.exchange(path, body: body, key: key);
            },
          ),
          stale,
        );
        await api.queue.requestCancellation(waiting['key']);
        await reopen();
        expect(await sync.deliver(), ['cancelled']);
        expect(await sync.db.locked(expense.id), false);
        final held = <IncomingMatch>[];
        expect(await sync.pull(rule, active: active, onHeld: held.addAll), (
          added: 1,
          review: 1,
        ));
        expect(local.current.total, 100000);
        final candidates = await sync.candidatesFor(held.single, local.current);
        expect(candidates.single.id, expense.id);
        await sync.resolveMatch(
          held.single,
          local.current,
          existing: candidates.single,
          active: active,
        );
        expect(local.current.total, 100000);
        await reopen();
        await sync.pull(rule, active: active);

        // An explicitly separate purchase is legitimate even with the same
        // amount and local date. Existing linked rows carry exact versions.
        final second = Line(
          'Kedua',
          -12000,
          0,
          0,
          start.add(const Duration(hours: 2)),
          'QRIS',
        );
        await local.postApproved(second, await target());
        expect(
          await sync.sendApproved(
            active: active,
            exchange: (path, {body, key}) async {
              if (path == '/transactions/reviewed') {
                final approval = body!['approval'] as Json;
                final comparison = approval['comparison'] as Json;
                final prior = (comparison['linked'] as List).single as Json;
                expect(prior['id'], held.single.remote);
                expect(prior['version'], isNotEmpty);
                // A changed version or a different UUID with the same count is stale.
                for (final changed in ['version', 'id']) {
                  final alternate = uuid.v4();
                  await expectLater(
                    api.exchange(
                      path,
                      body: {
                        ...body,
                        'command': alternate,
                        'approval': {
                          ...approval,
                          'comparison': {
                            ...comparison,
                            'linked': [
                              {...prior, changed: uuid.v4()},
                            ],
                          },
                        },
                      },
                      key: alternate,
                    ),
                    stale,
                  );
                }
                final previousFormat = uuid.v4();
                await expectLater(
                  api.exchange(
                    path,
                    body: {
                      ...body,
                      'command': previousFormat,
                      'approval': {...approval}..remove('comparison'),
                    },
                    key: previousFormat,
                  ),
                  stale,
                );
                // Neither adjacent day belongs to this selection. The incoming
                // amount on the same day is the opposite direction.
                await remote('Kemarin', -12000, start.subtract(tick));
                await remote('Besok', -12000, next);
                await remote(
                  'Masuk',
                  24000,
                  start.add(const Duration(hours: 1)),
                );
                // Concurrent delivery of the identical UUID from two sessions
                // must produce a single entry and the same historical receipt.
                final proofs = await Future.wait([
                  api.exchange(path, body: body, key: key),
                  phone.exchange(path, body: body, key: key),
                ]);
                expect(proofs.first, proofs.last);
                expect(proofs.first['command'], key);
                expect(proofs.first['ids'], hasLength(1));
                return proofs.first;
              }
              return api.exchange(path, body: body, key: key);
            },
          ),
          SendResult.sent,
        );
        await reopen();
        expect(sync.server.total, 88000);
        expect((await sync.server.journal()).length, 6);
        expect(await sync.pull(rule, active: active), (added: 3, review: 0));
        expect(await sync.pull(rule, active: active), (added: 0, review: 0));
        expect(local.current.total, 88000);
        expect(local.current.lines.length, 6);
        expect(await api.queue.pending(), isEmpty);
        expect(await sync.db.prepared(sync.scope), isNull);
        await sync.db.close();
      },
    );
  }
}
