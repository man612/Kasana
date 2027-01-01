// Run only through tool/recovery.sh with its in-process synthetic inbox.
import 'dart:io';

import 'package:dio/io.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/data/reviewed.dart';
import 'package:lajur/data/session.dart';
import 'package:uuid/uuid.dart';

import '../test/reviewed_test.dart' show Memory;
import 'server_test.dart' show Loopback;

void main() {
  test('Email nonaktif tidak mengirim permintaan', () async {
    final api = ServerSession(
      Uri.parse('https://synthetic.invalid'),
      Memory(),
      adapter: Loopback(),
    );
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
      final origin = Uri.parse(Platform.environment['LAJUR_TEST_ORIGIN']!);
      expect(origin.origin, 'https://127.0.0.1:8092');
      final email = 'reset-${const Uuid().v4()}@example.invalid';
      final verifyFile = File('$inbox/$email-verify-email');
      final resetFile = File('$inbox/$email-reset-password');
      final trust = SecurityContext(withTrustedRoots: false)
        ..setTrustedCertificates('$inbox/cert.pem');
      ServerSession session() {
        final client = ServerSession(
          origin,
          Memory(),
          adapter: IOHttpClientAdapter(
            createHttpClient: () => HttpClient(context: trust),
          ),
        );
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

      final browser = Platform.environment['LAJUR_TEST_BROWSER'];
      if (browser == null || browser.isEmpty) {
        await change(old);
      } else {
        final link = Uri.parse(await verifyFile.readAsString());
        expect(link.origin, origin.origin);
        expect(link.path, '/api/v1/auth/verify-email');
        final pin = Platform.environment['LAJUR_TEST_CERT_PIN']!;
        final result = await Process.run('node', [
          '-e',
          r'''
const { chromium } = require('playwright');
const [executablePath, pin, link] = process.argv.slice(1);
(async () => {
  const browser = await chromium.launch({ executablePath, args: [`--ignore-certificate-errors-spki-list=${pin}`] });
  try {
    const page = await browser.newPage();
    const reply = page.waitForResponse(link, { timeout: 10000 });
    await page.goto(link, { waitUntil: 'commit', timeout: 10000 });
    if ((await reply).status() !== 302) process.exitCode = 1;
  } finally {
    await browser.close();
  }
})().catch(() => { process.exitCode = 1; });
''',
          browser,
          pin,
          link.toString(),
        ]);
        expect(result.exitCode, 0);
      }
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
