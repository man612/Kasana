// Run only through tool/recovery.sh with its in-process synthetic inbox.
import 'dart:io';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/data/reviewed.dart';
import 'package:lajur/data/session.dart';
import 'package:uuid/uuid.dart';

import '../test/reviewed_test.dart' show Memory;
import 'server_test.dart' show Loopback;

class _MailApi extends Loopback {
  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) {
    expect(options.followRedirects, isFalse);
    expect(options.uri.origin, 'https://synthetic.invalid');
    options.baseUrl = 'http://127.0.0.1:8092/api/v1';
    return delegate.fetch(options, requestStream, cancelFuture);
  }
}

void main() {
  final host = Uri.parse('https://synthetic.invalid');
  test('Email nonaktif tidak mengirim permintaan', () async {
    final api = ServerSession(host, Memory(), adapter: Loopback());
    addTearDown(api.close);
    expect(await api.emailEnabled(), isFalse);
    await expectLater(
      api.requestEmail('uji@example.invalid', verify: false),
      throwsFormatException,
    );
  });
  test(
    'Pemulihan sekali pakai mencabut kedua sesi dan menolak sandi lama',
    () async {
      final inbox = Platform.environment['LAJUR_TEST_MAIL']!;
      final email = 'reset-${const Uuid().v4()}@example.invalid';
      final verifyFile = File('$inbox/$email-verify-email');
      final resetFile = File('$inbox/$email-reset-password');
      ServerSession session() {
        final client = ServerSession(host, Memory(), adapter: _MailApi());
        addTearDown(client.close);
        return client;
      }

      final reset = session(), a = session(), b = session();
      const old = 'Uji-baru-01', next = 'Uji-baru-02';
      await expectLater(
        reset.login(email, old, name: 'Penguji'),
        throwsA(isA<VerificationPending>()),
      );
      expect(await reset.cachedOwner(), isNull);
      await reset.requestEmail(email, verify: true);
      expect(await verifyFile.exists(), isTrue);
      Future<void> change(String password) async {
        await reset.requestEmail(email, verify: false);
        for (var i = 0; i < 40 && !await resetFile.exists(); i++) {
          await Future<void>.delayed(const Duration(milliseconds: 50));
        }
        final link = await resetFile.readAsString();
        await resetFile.delete();
        await reset.resetPassword(link, password);
        await expectLater(
          reset.resetPassword(link, old),
          throwsA(isA<Refusal>().having((e) => e.status, 'status', 400)),
        );
      }

      await change(old);
      await a.login(email, old);
      await b.login(email, old);
      expect(a.owner.actor, b.owner.actor);
      await change(next);
      for (final s in [a, b]) {
        await expectLater(
          s.exchange('/user'),
          throwsA(isA<Refusal>().having((e) => e.status, 'status', 401)),
        );
      }
      await expectLater(reset.login(email, old), throwsA(isA<Refusal>()));
      await reset.login(email, next);
      expect(reset.owner.actor, a.owner.actor);
    },
    skip: Platform.environment["LAJUR_TEST_MAIL"] == null
        ? "Jalankan bash tool/recovery.sh"
        : false,
  );
}
