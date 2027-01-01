import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/data/loans.dart';
import 'package:lajur/data/reviewed.dart';
import 'package:lajur/data/server_book.dart';
import 'package:lajur/data/session.dart';
import 'package:lajur/server.dart';
import 'package:material_ui/material_ui.dart';

import 'reviewed_test.dart' show Memory;

class _LoanSession extends ServerSession {
  _LoanSession() : super(Uri.parse('https://synthetic.invalid'), Memory());
  @override
  Owner get owner => Owner(origin, 1, 'IDR');
  @override
  Future<bool> restore() async => true;
  int remaining = 100000, cash = 200000;
  int? plan;
  final sent = <Json>[];
  final account = {
    'userId': 1,
    'currencyCode': 'IDR',
    'type': 'system',
    'status': 'active',
  };
  Json get loan => {
    ...account,
    'id': 'debt',
    'name': 'Motor',
    'accountCategory': 'loan',
    'initialBalance': -100000,
    'currentBalance': -remaining,
    'paymentsCount': sent.where((c) => c['operation'] == 'installment').length,
    'loanDetails': {
      'interestRate': 12,
      'termMonths': 12,
      'startDate': '2027-01-01',
      'balanceAnchorDate': '2027-01-01',
      'originalPrincipal': 100000,
      'plannedPayment': plan,
    },
    'projection': {
      'isPaidOff': remaining == 0,
      'monthlyInterest': remaining * 0.01,
      'warning': plan == null ? 'no_planned_payment' : 'payment_below_interest',
    },
  };
  @override
  Future<Object?> request(
    String path, {
    Object? body,
    String? key,
    String? method,
  }) async {
    switch (path.split('?').first) {
      case '/user':
        return {'id': 1};
      case '/user/settings':
        return {'timezone': 'WIB'};
      case '/accounts':
        return [
          loan,
          {
            ...account,
            'id': 'bank',
            'name': 'Bank',
            'currentBalance': cash,
            'accountCategory': 'cash',
          },
        ];
      case '/categories':
        return [
          {'id': 'fee', 'key': 'financial-expenses', 'name': 'Biaya'},
        ];
      case '/loans':
        return [
          loan,
          {...loan, 'userId': 2, 'name': 'Rahasia'},
        ];
      case '/loans/debt':
        return loan;
      case '/loans/debt/balance-history':
        return [
          {'date': '2027-01-01', 'amount': -remaining},
        ];
      case '/transactions':
        return [];
      case '/transactions/reviewed':
        final cmd = body as Json;
        final payload = cmd['payload'] as Json;
        final amount = payload['principal'] as int?;
        if (cmd['operation'] == 'loanPlan') {
          plan = payload['after'];
        } else {
          expect(cmd['operation'], 'installment');
          expect(cmd['accounts'], [
            {'id': 'bank', 'balance': cash},
            {'id': 'debt', 'balance': -remaining},
          ]);
          expect(payload['interest'], 1000);
          expect(payload['categoryId'], 'fee');
          remaining -= amount!;
          cash -= amount + (payload['interest'] as int);
        }
        sent.add(cmd);
        return {
          'operation': cmd['operation'],
          'command': key,
          'ids': amount == null ? ['debt'] : ['out', 'in', 'fee'],
        };
      default:
        throw StateError(path);
    }
  }
}

void main() {
  test('Periksa nominal, saldo usang dan bukti tiga baris', () async {
    final api = _LoanSession();
    addTearDown(api.close);
    final book = await ServerBook.load(api);
    Json pay(int total, int interest) => book.installment(
      loan: api.loan,
      source: 'bank',
      total: total,
      interest: interest,
      category: 'fee',
      note: 'Motor',
    );
    expect(pay(5000, 0)['transfer'], isTrue);
    for (final (total, interest) in [
      (0, 0),
      (500, 500),
      (10, -1),
      (110000, 1000),
    ]) {
      expect(() => pay(total, interest), throwsA(isA<Refusal>()));
    }
    final cmd = pay(21000, 1000);
    await api.queue.enqueue(cmd);
    for (final ids in [
      ['debit', 'credit'],
      ['debit', 'credit', 'credit'],
    ]) {
      await expectLater(
        api.queue.drain(
          (path, {body, key}) async => path == '/user'
              ? {'id': 1}
              : {'command': key, 'operation': 'installment', 'ids': ids},
        ),
        throwsA(isA<Refusal>()),
      );
      expect(await api.queue.pending(), hasLength(1));
    }
    api.remaining = 80000;
    await expectLater(book.loanDetail('debt'), throwsA(isA<Refusal>()));
    expect(() => pay(21000, 1000), throwsA(isA<Refusal>()));
  });

  testWidgets(
    'Pinjaman 320 dp, rencana, konfirmasi cicilan, riwayat dan lunas',
    (t) async {
      t.view.devicePixelRatio = 1;
      t.view.physicalSize = const Size(320, 640);
      addTearDown(t.view.reset);
      final api = _LoanSession();
      await t.pumpWidget(MaterialApp(home: ServerPage(api, hidden: true)));
      await t.pumpAndSettle();
      Future<void> tap(Finder f) async {
        await t.ensureVisible(f.last);
        await t.pumpAndSettle();
        await t.tap(f.last);
        await t.pumpAndSettle();
      }

      Future<void> choose(String label) => tap(find.text(label));
      Future<void> details() async {
        await choose('Rencana, aset dan pengaturan');
        await choose('Pinjaman');
        expect(find.text('Rahasia'), findsNothing);
        await choose('Motor');
      }

      Future<void> enter(String key, String value) async {
        await t.enterText(find.byKey(ValueKey('remote-$key')), value);
        await t.pumpAndSettle();
      }

      Future<void> pay(String total) async {
        await choose('Catat cicilan');
        await enter('total', total);
        await enter('interest', '1000');
        await choose('Periksa');
      }

      expect(find.text('Rencana, aset dan pengaturan'), findsNothing);
      await tap(find.byTooltip('Buka nominal'));
      await details();
      await choose('Atur cicilan bulanan');
      await enter('plan', '1000');
      await choose('Periksa');
      expect(api.plan, isNull);
      await choose('Simpan');
      expect(api.plan, 1000);
      expect(api.cash, 200000);
      await details();
      expect(find.textContaining('Cicilan terlalu kecil'), findsOneWidget);
      await pay('21000');
      expect(find.text('Rp20.000'), findsOneWidget);
      expect(find.text('Rp80.000'), findsOneWidget);
      expect(find.text('Rp179.000'), findsOneWidget);
      await choose('Kembali');
      expect(api.sent, hasLength(1));
      await details();
      await pay('21000');
      await choose('Simpan');
      expect(api.cash, 179000);
      expect(api.remaining, 80000);
      await details();
      await choose('Riwayat sisa pokok');
      expect(find.text('Rp80.000'), findsOneWidget);
      await t.binding.handlePopRoute();
      await t.pumpAndSettle();
      await details();
      await pay('81000');
      await choose('Simpan');
      await details();
      expect(find.text('Lunas'), findsOneWidget);
      expect(find.text('Catat cicilan'), findsNothing);
      expect(t.takeException(), isNull);
    },
  );
}
