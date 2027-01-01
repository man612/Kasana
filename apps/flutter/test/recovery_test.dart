import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/data/reviewed.dart';
import 'package:lajur/data/session.dart';
import 'package:lajur/server.dart';
import 'package:material_ui/material_ui.dart';

import 'reviewed_test.dart' show Memory;

const _host = 'https://synthetic.invalid';
const _token = 'ABCdef012345ABCdef012345';
const _link =
    '$_host/api/v1/auth/reset-password/$_token?callbackURL=https%3A%2F%2Fsynthetic.invalid%2Freset-password';

class _Inbox implements HttpClientAdapter {
  final paths = <String>[];
  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? stream,
    Future<void>? cancelFuture,
  ) async {
    paths.add(options.path);
    expectSync(options.uri.origin, _host);
    expectSync(options.headers['Origin'], _host);
    expectSync(options.headers['Cookie'], isNull);
    expectSync(options.followRedirects, isFalse);
    expectSync(options.uri.query, isEmpty);
    final Json result;
    switch (options.path) {
      case '/auth/features':
        result = {
          'status': 'success',
          'response': {'emailEnabled': true},
        };
      case '/auth/request-password-reset':
        expectSync(options.data, {
          'email': 'uji@example.invalid',
          'redirectTo': '$_host/reset-password',
        });
        result = {'status': true};
      case '/auth/reset-password':
        expectSync(options.data, {
          'token': _token,
          'newPassword': 'Sandi-uji8',
        });
        result = {'status': true};
      default:
        fail('Permintaan tidak dikenal');
    }
    return ResponseBody.fromString(
      jsonEncode(result),
      200,
      headers: {
        'content-type': ['application/json'],
      },
    );
  }

  @override
  void close({bool force = false}) {}
}

void main() {
  late _Inbox inbox;
  late Memory store;
  late ServerSession api;
  setUp(() {
    inbox = _Inbox();
    store = Memory();
    api = ServerSession(Uri.parse(_host), store, adapter: inbox);
  });
  tearDown(() => api.close());
  test('Tolak tautan asing, parameter tambahan dan sandi terpotong sebelum jaringan', () async {
    for (final invalid in [
      _link.replaceFirst('https:', 'http:'),
      _link.replaceFirst(_host, '$_host.evil.invalid'),
      _link.replaceFirst(_host, '$_host@evil.invalid'),
      _link.replaceFirst('synthetic.invalid%2F', 'evil.invalid%2F'),
      '$_link#x',
      '$_link&callbackURL=',
      _link.replaceFirst(_token, 'x' * 23 + '/'),
    ]) {
      await expectLater(
        api.resetPassword(invalid, 'Sandi-uji8'),
        throwsFormatException,
      );
    }
    for (final bad in ['pendek', 'é' * 37]) {
      await expectLater(api.resetPassword(_link, bad), throwsFormatException);
    }
    expect(inbox.paths, isEmpty);
    expect(store.data, isEmpty);
  });
  for (final width in [320, 393]) {
    testWidgets(
      'Pulihkan akses tanpa sesi otomatis atau token tersimpan $width dp',
      (t) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
        addTearDown(t.view.reset);
        await t.pumpWidget(MaterialApp(home: ServerPage(api, hidden: false)));
        await t.pumpAndSettle();
        Future<void> tap(String label) async {
          final f = find.text(label);
          await t.ensureVisible(f);
          await t.pumpAndSettle();
          await t.tap(f);
          await t.pumpAndSettle();
        }

        final fields = find.byType(TextField);
        await t.enterText(fields.first, 'uji@example.invalid');
        await tap('Lupa sandi atau perlu verifikasi?');
        await tap('Kirim tautan pemulihan');
        expect(find.textContaining('Jika akun tersedia'), findsOneWidget);
        for (final f in t.widgetList<TextField>(fields)) {
          expect(f.obscureText, isTrue);
        }
        await t.enterText(fields.first, _link);
        await t.enterText(fields.at(1), 'Sandi-uji8');
        await tap('Ubah kata sandi');
        expect(find.textContaining('belum sama'), findsOneWidget);
        await t.enterText(fields.last, 'Sandi-uji8');
        await tap('Ubah kata sandi');
        expect(find.textContaining('Kata sandi diperbarui'), findsOneWidget);
        expect(inbox.paths, [
          '/auth/features',
          '/auth/request-password-reset',
          '/auth/reset-password',
        ]);
        expect(store.data, isEmpty);
        expect(await api.cachedOwner(), isNull);
      },
    );
  }
}
