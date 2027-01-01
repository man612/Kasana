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
