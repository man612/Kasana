import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/data/reviewed.dart';
import 'package:lajur/data/session.dart';
import 'package:lajur/data/server_book.dart';
import 'package:lajur/server.dart';
import 'package:material_ui/material_ui.dart';

import 'reviewed_test.dart' show Memory;

class _Fixture implements HttpClientAdapter {
  int balance = 50000;
  int posts = 0;
  @override
  void close({bool force = false}) {}
  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    expect(options.followRedirects, isFalse);
    expect(options.uri.origin, 'https://synthetic.invalid');
    final path = options.path.split('?').first;
    if (path == '/auth/sign-in/email') {
      expect(options.headers['Cookie'], isNull);
      return ResponseBody.fromString(
        '{}',
        200,
        headers: {
          'set-cookie': ['bt_auth.session_token=fixture; Secure; HttpOnly'],
        },
      );
    }
    expect(options.headers['Cookie'], 'bt_auth.session_token=fixture');
    final Object? result;
    switch (path) {
      case '/user':
        result = {'id': 1};
      case '/user/settings':
        result = {'timezone': 'WIT'};
      case '/user/currencies/base':
        result = {'currencyCode': 'IDR'};
      case '/accounts':
        result = [
          for (final id in [1, 2])
            {
              'id': 'a$id',
              'userId': id,
              'status': 'active',
              'currencyCode': 'IDR',
              'type': 'system',
              'accountCategory': 'cash',
              'name': id == 1 ? 'Tunai' : 'Rahasia',
              'currentBalance': balance,
            },
        ];
      case '/categories':
        result = [
          {'name': 'Makan', 'id': 'c', 'key': 'food'},
        ];
      case '/transactions':
        result = [];
      case '/transactions/reviewed':
        final body = options.data as Json;
        expect(body['payload']['accountId'], 'a1');
        expect(body['accounts'][0]['balance'], 50000);
        expect(body['payload']['amount'], 2500);
        posts++;
        balance = 47500;
        result = {
          'command': body['command'],
          'operation': 'post',
          'ids': ['abc'],
        };
      case '/auth/sign-out':
        result = null;
      default:
        throw StateError(path);
    }
    return ResponseBody.fromString(
      jsonEncode({'status': 'success', 'response': result}),
      200,
      headers: {
        'content-type': ['application/json'],
      },
    );
  }
}

void main() {
  test('CSV menjaga batas WIT, tanda rupiah, kutipan, dan pilihan privasi', () {
    final rows = [
      <String, dynamic>{
        'time': '2026-12-31T15:00:00Z',
        'amount': 2500,
        'transactionType': 'expense',
        'accountId': 'a',
        'note': '=rumus;"halo"',
      },
    ];
    const names = {'a': 'Kas'};
    final csv = journalCsv(rows, 2, names, notes: true);
    expect(csv, contains('2027-01-01 00:00;"Kas";-2500;'));
    expect(csv, contains("'=rumus;"));
    expect(csv, contains('""halo""'));
    expect(journalCsv(rows, 2, names, notes: false), isNot(contains('rumus')));
  });
  testWidgets(
    'Buku server di layar sempit · privasi, tinjauan, saldo, keluar',
    (t) async {
      t.view.devicePixelRatio = 1;
      t.view.physicalSize = const Size(320, 690);
      addTearDown(t.view.reset);
      final fixture = _Fixture();
      final api = ServerSession(
        Uri.parse('https://synthetic.invalid'),
        Memory(),
        adapter: fixture,
      );
      await t.pumpWidget(MaterialApp(home: ServerPage(api, hidden: true)));
      await t.pumpAndSettle();
      Future<void> tap(Finder target) async {
        await t.ensureVisible(target);
        await t.pumpAndSettle();
        await t.tap(target);
        await t.pumpAndSettle();
      }

      await tap(find.text('Masuk'));
      expect(find.text('Rp50.000'), findsNothing);
      await tap(find.byTooltip('Buka nominal'));
      expect(find.text('Rahasia'), findsNothing);
      expect(find.text('Rp50.000'), findsWidgets);
      await tap(find.text('Catat di server'));
      await tap(find.text('Pengeluaran').last);
      await t.enterText(find.byKey(const ValueKey('remote-amount')), '2500');
      await t.pumpAndSettle();
      await tap(find.text('Periksa'));
      expect(fixture.posts, 0);
      await tap(find.text('Simpan'));
      expect(fixture.posts, 1);
      expect(find.text('Rp47.500'), findsWidgets);
      await tap(find.byTooltip('Keluar'));
      expect(find.text('Rp47.500'), findsNothing);
      expect(find.text('Masuk'), findsOneWidget);
    },
  );
}
