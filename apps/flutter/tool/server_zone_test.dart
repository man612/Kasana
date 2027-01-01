import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/data/reviewed.dart';
import 'package:lajur/data/server_book.dart';
import 'package:lajur/data/session.dart';
import 'package:uuid/uuid.dart';

import '../test/reviewed_test.dart' show Memory;
import 'server_test.dart' show Loopback;

class _LostReply extends Loopback {
  int changes = 0;
  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    final reply = await super.fetch(options, requestStream, cancelFuture);
    if (options.path != '/user/settings/timezone') return reply;
    changes++;
    expect(reply.statusCode, 200);
    await reply.stream.drain<void>();
    return ResponseBody.fromString('{}', 503);
  }
}

void main() {
  test(
    'Zona buku, sesi bersamaan, batas tahun, pemulihan dan isolasi',
    () async {
      const uuid = Uuid();
      final email = '${uuid.v4()}@example.test', secret = uuid.v4();
      final vault = Memory();
      ServerSession open({Memory? storage, Loopback? adapter}) {
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          storage ?? Memory(),
          adapter: adapter ?? Loopback(),
        );
        addTearDown(api.close);
        return api;
      }

      final a = open(), b = open(), other = open();
      await a.login(email, secret, name: 'Zona A');
      await b.login(email, secret);
      await other.login('${uuid.v4()}@example.test', uuid.v4(), name: 'Zona B');
      final account =
          (await a.exchange(
                '/accounts',
                body: {
                  'name': 'Kas',
                  'currencyCode': 'IDR',
                  'accountCategory': 'cash',
                  'initialBalance': 60000,
                },
              ))['id']
              as String;
      final initial = await ServerBook.load(a);
      final cmd = initial.entry(
        source: account,
        delta: -6000,
        note: 'Batas tahun',
        category: initial.categories.first['id'],
      );
      cmd['body']['payload']['time'] = '2025-12-31T16:30:00.000Z';
      await initial.submit(cmd);
      final first = await ServerBook.load(a), second = await ServerBook.load(b);
      expect(first.zone, 0);
      final original = await first.journal();
      expect(original, hasLength(1));
      final december = DateTime.utc(2025, 12), january = DateTime.utc(2026);
      expect(await first.journal(month: december), original);
      expect(await first.journal(month: january), isEmpty);
      Future<int> attempt(ServerBook book, int target) async {
        try {
          await book.changeZone(target);
          return 200;
        } on Refusal catch (e) {
          return e.status;
        }
      }

      final replies = await Future.wait([
        attempt(first, 1),
        attempt(second, 2),
      ]);
      expect(replies, unorderedEquals([200, 409]));
      final fresh = await ServerBook.load(b);
      expect(fresh.zone, replies.indexOf(200) + 1);
      expect(await fresh.journal(month: december), isEmpty);
      expect(await fresh.journal(month: january), original);
      expect(fresh.total, 54000);
      expect((await ServerBook.load(other)).zone, 0);
      expect(await attempt(first, 2), 409);
      await expectLater(
        a.request(
          '/user/settings/timezone',
          method: 'PATCH',
          body: {'before': 'WIB', 'after': 'UTC'},
        ),
        throwsA(isA<Refusal>()),
      );
      final wire = _LostReply();
      final interrupted = open(storage: vault, adapter: wire);
      await interrupted.login(email, secret);
      final seen = await ServerBook.load(interrupted);
      expect(await attempt(seen, 0), 503);
      expect(wire.changes, 1);
      interrupted.close();
      final restored = open(storage: vault);
      expect(await restored.restore(), isTrue);
      final book = await ServerBook.load(restored);
      expect(book.zone, 0);
      expect(book.total, 54000);
      expect(await book.journal(month: december), original);
      expect(await book.journal(month: january), isEmpty);
      expect(await restored.queue.pending(), isEmpty);
      expect(wire.changes, 1);
      // The original Expo contract still works.
      await b.request(
        '/user/settings',
        method: 'PATCH',
        body: {'timezone': 'WITA'},
      );
      expect((await ServerBook.load(a)).zone, 1);
      for (final api in [a, b, other, restored]) {
        await api.logout();
      }
    },
    timeout: const Timeout(Duration(minutes: 2)),
  );
}
