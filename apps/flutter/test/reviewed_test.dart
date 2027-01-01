import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/data/reviewed.dart';
import 'package:lajur/book.dart';

class Memory implements Vault {
  final data = <String, String?>{};
  @override
  Future<String?> read(String name) async => data[name];
  @override
  Future<void> write(String name, String? value) async {
    data[name] = value;
  }
}

void main() {
  final owner = Owner(Uri.parse('https://example.invalid'), 1, 'A');
  final coffee = Line('Kopi', -32500, 0, 0, DateTime.utc(2027, 1, 18), 'QRIS');
  final order = reviewCommand(
    coffee,
    source: 'account1',
    before: 734500,
    paymentType: 'qris',
    categoryId: 'food',
  );
  test(
    'Bukti koreksi wajib cocok dengan tagihan, periode dan baris asli',
    () async {
      for (final operation in ['linkBill', 'reopenBill']) {
        final queue = ReviewedQueue(owner, Memory());
        final draft = {
          'key': 'cmd',
          'transfer': false,
          'body': {
            'command': 'cmd',
            'operation': operation,
            'accounts': [
              {'id': 'bank', 'balance': 25000},
            ],
            'rows': [
              {'id': 'tx', 'version': 'v1'},
            ],
            'payload': {'bill': 'net', 'period': 'jan'},
          },
        };
        await queue.enqueue(draft);
        var posts = 0;
        var ids = ['net', 'jan', 'wrong'];
        Future<Json> send(String path, {Json? body, String? key}) async {
          if (path == '/user') return {'id': owner.actor};
          if (path.endsWith('/receipt')) {
            return {'command': 'cmd', 'operation': operation, 'ids': ids};
          }
          posts++;
          throw const Refusal(409);
        }

        for (final incorrect in [
          ['net', 'jan', 'wrong'],
          ['net', 'feb', 'tx'],
          ['other', 'jan', 'tx'],
          ['net', 'jan'],
        ]) {
          ids = incorrect;
          await expectLater(
            queue.checkReceipts(send),
            throwsA(isA<Refusal>().having((e) => e.status, 'status', 502)),
          );
          expect(await queue.pending(), hasLength(1));
        }
        await expectLater(queue.drain(send), throwsA(isA<Refusal>()));
        expect((await queue.pending()).single['conflict'], isTrue);
        await expectLater(queue.drain(send), throwsA(isA<Refusal>()));
        expect(posts, 1);
        ids = ['net', 'jan', 'tx'];
        expect(await queue.checkReceipts(send), [operation]);
        expect(await queue.pending(), isEmpty);
      }
    },
  );
  test(
    'Izin keluar lama hanya boleh memeriksa bukti atau membatalkan',
    () async {
      for (final (applied, labelled) in [
        (true, true),
        (true, false),
        (false, true),
        (false, false),
      ]) {
        final queue = ReviewedQueue(owner, Memory());
        await queue.enqueue({
          ...order,
          'local': coffee.id,
          'approvedName': 'Harian',
          if (labelled)
            'body': {
              ...order['body'] as Json,
              'approval': {
                'accountName': 'Harian',
                'categoryName': 'Makan',
                'categoryKey': 'food',
              },
            },
        });
        Future<Json> exchange(String path, {Json? body, String? key}) async {
          if (path == '/user') return {'id': 1};
          if (path.endsWith('/receipt')) {
            if (applied) {
              return {
                'command': coffee.id,
                'operation': 'post',
                'ids': ['tersimpan'],
              };
            }
            throw const Refusal(404);
          }
          expect(path, '/transactions/reviewed/settle');
          return {
            'command': coffee.id,
            'operation': 'cancelled',
            'ids': <String>[],
          };
        }

        var seen = false;
        Future<void> link(String id, String? remote) async {
          expect(id, coffee.id);
          expect(remote, applied ? 'tersimpan' : null);
          seen = true;
        }

        await expectLater(
          queue.drain(exchange, link: link),
          throwsA(isA<Refusal>()),
        );
        expect(
          await queue.checkReceipts(exchange, link: link),
          applied ? ['post'] : isEmpty,
        );
        if (!applied) {
          expect(seen, false);
          await queue.requestCancellation(coffee.id);
          expect(await queue.drain(exchange, link: link), ['cancelled']);
        }
        expect(seen, true);
        expect(await queue.pending(), isEmpty);
      }
    },
  );
  test(
    'Pemeriksaan hanya membaca bukti yang cocok, tidak mengubah pembatalan',
    () async {
      final queue = ReviewedQueue(owner, Memory());
      await queue.enqueue(order);
      var calls = 0;
      Json? receipt;
      Future<Json> read(String path, {Json? body, String? key}) async {
        calls++;
        expect(body, isNull);
        if (path == '/user') return {'id': 1};
        expect(path, '/transactions/reviewed/receipt');
        expect(key, coffee.id);
        if (receipt == null) throw const Refusal(404);
        return receipt;
      }

      expect(await queue.checkReceipts(read), isEmpty);
      final valid = {
        'command': coffee.id,
        'operation': 'post',
        'ids': ['row'],
      };
      for (final bad in [
        {...valid, 'command': 'other'},
        {...valid, 'operation': 'edit'},
        {...valid, 'ids': []},
      ]) {
        receipt = bad;
        await expectLater(queue.checkReceipts(read), throwsA(isA<Refusal>()));
        expect(await queue.pending(), hasLength(1));
      }
      await queue.requestCancellation(coffee.id);
      final before = calls;
      expect(await queue.checkReceipts(read), isEmpty);
      expect(calls, before);
      expect((await queue.pending()).single['cancel'], true);
    },
  );

  test(
    'Layar ditutup saat GET profil atau bukti, jadwal tidak melakukan POST',
    () async {
      final queue = ReviewedQueue(owner, Memory());
      await queue.enqueue(order);
      for (final pause in ['/user', '/transactions/reviewed/receipt']) {
        var active = true;
        final result = await queue.drain(
          (path, {body, key}) async {
            expect(active, isTrue);
            expect(body, isNull);
            if (path == pause) active = false;
            if (path == '/user') return {'id': 1};
            throw const Refusal(404);
          },
          retryKey: coffee.id,
          active: () => active,
        );
        expect(result, isEmpty);
        expect(await queue.pending(), hasLength(1));
      }
    },
  );

  test(
    'Bukti tiba sebelum jadwal, tautan lokal harus berhasil lebih dahulu',
    () async {
      final queue = ReviewedQueue(owner, Memory());
      await queue.enqueue({...order, 'local': 'local1'});
      Future<Json> read(String path, {Json? body, String? key}) async {
        expect(body, isNull);
        if (path == '/user') return {'id': 1};
        return {
          'command': key,
          'operation': 'post',
          'ids': ['remote1'],
        };
      }

      await expectLater(
        queue.checkReceipts(
          read,
          link: (id, remote) async => throw StateError('storage'),
        ),
        throwsStateError,
      );
      expect(await queue.pending(), hasLength(1));
      expect(
        await queue.drain(
          read,
          retryKey: coffee.id,
          link: (id, remote) async {
            expect([id, remote], ['local1', 'remote1']);
          },
        ),
        ['post'],
      );
      expect(await queue.pending(), isEmpty);
    },
  );
  test(
    'Jadwal lama tidak boleh mengirim perintah pengganti atau pembatalan',
    () async {
      final queue = ReviewedQueue(owner, Memory());
      await queue.enqueue(order);
      Future<Json> unexpected(String path, {Json? body, String? key}) async =>
          fail('Tidak boleh menghubungi server');
      await expectLater(
        queue.drain(unexpected, retryKey: 'beda'),
        throwsA(isA<Refusal>()),
      );
      await queue.requestCancellation(order['key']);
      await expectLater(
        queue.drain(unexpected, retryKey: order['key']),
        throwsA(isA<Refusal>()),
      );
      expect((await queue.pending()).single['cancel'], true);
    },
  );
  test(
    'Balasan hilang setelah simpan, buka ulang antrean, satu ID dan satu debit',
    () async {
      final storage = Memory();
      final sent = <String>{};
      var requests = 0;
      Future<Json> server(String path, {Json? body, String? key}) async {
        if (path == '/user') return {'id': 1};
        expect(path, '/transactions/reviewed');
        expect(body!['command'], key);
        expect(body['payload']['amount'], 32500);
        sent.add(key!);
        if (++requests == 1) throw TimeoutException('uji');
        return {
          'command': key,
          'operation': 'post',
          'ids': ['row1'],
        };
      }

      final q = ReviewedQueue(owner, storage);
      await q.enqueue(order);
      await expectLater(q.drain(server), throwsA(isA<TimeoutException>()));
      final again = ReviewedQueue(owner, storage);
      await again.enqueue(order);
      expect((await again.pending()).length, 1);
      expect(await again.drain(server), ['post']);
      expect(sent, {coffee.id});
      expect(requests, 2);
      expect(await again.pending(), isEmpty);
    },
  );
  test(
    'Akun, server dan buku lain terisolasi. Konflik tidak menghapus perintah',
    () async {
      final storage = Memory();
      final q = ReviewedQueue(owner, storage);
      await q.enqueue(order);
      for (final other in [
        Owner(owner.origin, 2, 'A'),
        Owner(owner.origin, 1, 'B'),
        Owner(Uri.parse('https://other.invalid'), 1, 'A'),
      ]) {
        expect(await ReviewedQueue(other, storage).pending(), isEmpty);
      }
      for (final code in [403, 409]) {
        await expectLater(
          q.drain((path, {body, key}) async {
            if (path == '/user') return {'id': code == 403 ? 2 : 1};
            throw const Refusal(409);
          }),
          throwsA(isA<Refusal>().having((e) => e.status, 'status', code)),
        );
        expect(await q.pending(), hasLength(1));
      }
      await q.requestCancellation(coffee.id);
      expect(
        await q.drain((path, {body, key}) async {
          if (path == '/user') return {'id': 1};
          expect(path, '/transactions/reviewed/settle');
          return {'command': body!['command'], 'operation': 'cancelled'};
        }),
        ['cancelled'],
      );
      expect(
        () => Owner(Uri.parse('http://example.invalid'), 1, 'A'),
        throwsArgumentError,
      );
      await expectLater(
        ReviewedApi.open(owner, storage),
        throwsA(isA<Refusal>()),
      );
    },
  );
  test('Transfer harus membuktikan nominal dan kedua rekening', () async {
    final q = ReviewedQueue(owner, Memory());
    final line = Line(
      'Transfer',
      -2000,
      4,
      0,
      coffee.at,
      'Transfer bank',
      destination: 1,
    );
    await q.enqueue(
      reviewCommand(
        line,
        source: 'A',
        before: 5000,
        paymentType: 'bankTransfer',
        destination: 'B',
        destinationBalance: 0,
      ),
    );
    String target = 'C';
    Future<Json> server(String path, {Json? body, String? key}) async {
      if (path == '/user') return {'id': 1};
      if (path == '/transactions/reviewed/transfer') return {};
      return {
        'command': key,
        'legs': [
          {'account': 'A', 'signedRupiah': -2000},
          {'account': target, 'signedRupiah': 2000},
        ],
      };
    }

    await expectLater(q.drain(server), throwsA(isA<Refusal>()));
    expect(await q.pending(), hasLength(1));
    target = 'B';
    expect(await q.drain(server), ['transfer']);
  });
}
