import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/data/loans.dart';
import 'package:lajur/data/reviewed.dart';
import 'package:lajur/data/server_book.dart';
import 'package:lajur/data/session.dart';
import 'package:lajur/server.dart';
import 'package:material_ui/material_ui.dart';

import 'server_widget_test.dart' show page, capture;
import 'reviewed_test.dart' show Memory;

class _LoanSession extends ServerSession {
  _LoanSession() : super(Uri.parse('https://synthetic.invalid'), Memory());
  @override
  Owner get owner => Owner(origin, 1, 'IDR');
  @override
  Future<bool> restore() async => true;
  int remaining = 100000, cash = 200000;
  int? plan;
  bool reversed = false;
  final events = <Json>[];
  Json get payment => {
    'loanId': 'debt',
    'source': 'bank',
    'original': 'payoff',
    'time': '2027-01-02T20:00:00Z',
    'interest': 1000,
    'principal': 80000,
    'note': 'Pelunasan motor',
    'cancelled': reversed,
    'rows': [
      for (final id in ['out', 'in', 'fee'])
        {'id': id, 'version': reversed ? 'v2' : 'v1'},
    ],
  };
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
      'events': events,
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
      case '/transactions/reviewed/installments':
        return {
          'items': [
            if (sent.any((s) => s['operation'] == 'installment')) payment,
          ],
          'unavailable': 0,
          'hasNext': false,
        };
      case '/transactions/reviewed':
        final cmd = body as Json;
        final payload = cmd['payload'] as Json;
        final amount = payload['principal'] as int?;
        if (cmd['operation'] == 'voidInstallment' ||
            cmd['operation'] == 'restoreInstallment') {
          expect(cmd['rows'], payment['rows']);
          expect(payload['original'], 'payoff');
          expect(
            cmd['operation'],
            reversed ? 'restoreInstallment' : 'voidInstallment',
          );
          reversed = !reversed;
          remaining += reversed ? 80000 : -80000;
          cash += reversed ? 81000 : -81000;
          sent.add(cmd);
          return {
            'operation': cmd['operation'],
            'command': key,
            'ids': ['out', 'in', 'fee'],
          };
        }
        if (cmd['operation'] == 'loanPlan') {
          plan = payload['after'];
        } else if (cmd['operation'] == 'loanNote') {
          expect(cmd['accounts'], [
            {'id': 'debt', 'balance': -remaining},
          ]);
          expect(payload['name'], 'Motor');
          events.add({
            'type': 'note',
            'at': '2027-01-02T20:00:00Z',
            'text': payload['text'],
          });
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

class _PrincipalSession extends _LoanSession {
  bool linked = false;
  int interest = 0;
  @override
  Json get loan => {
    ...super.loan,
    'loanDetails': {
      ...super.loan['loanDetails'] as Json,
      'balanceAnchorDate': '2025-01-01',
    },
  };
  @override
  Future<Object?> request(
    String path, {
    Object? body,
    String? key,
    String? method,
  }) async {
    final tx = {
      ...account,
      'id': 'cash-out',
      'time': '2025-03-12T03:30:00Z',
      'transactionType': 'expense',
      'accountId': 'bank',
      'isPlanned': false,
      'amount': 20000,
      'note': 'Pokok motor',
      'transferNature': 'not_transfer',
      'reviewVersion': 'v1',
    };
    switch (path.split('?').first) {
      case '/transactions':
        return [
          if (!linked) tx,
          {...tx, 'id': 'refund', 'note': 'Pengembalian', 'refundLinked': true},
          {...tx, 'id': 'other', 'note': 'Rahasia', 'userId': 2},
        ];
      case '/transactions/reviewed/installments':
        return {
          'items': [
            if (linked)
              {
                ...payment,
                'linked': true,
                'original': sent.last['command'],
                'principal': 20000 - interest,
                'interest': interest,
                'note': tx['note'],
                'time': tx['time'],
                'rows': [
                  for (final id in [
                    'cash-out',
                    'in',
                    if (interest > 0) 'fee-out',
                  ])
                    {'id': id, 'version': 'v2'},
                ],
              },
          ],
          'unavailable': 0,
          'hasNext': false,
        };
      case '/transactions/reviewed':
        final cmd = body as Json;
        expect(cmd['operation'], linked ? 'unlinkPrincipal' : 'linkPrincipal');
        if (!linked) interest = cmd['payload']['interest'] ?? 0;
        expect(cmd['rows'], hasLength(linked ? (interest > 0 ? 3 : 2) : 1));
        expect(cmd['payload']['principal'], 20000 - interest);
        if (interest > 0 && !linked) {
          expect(cmd['payload']['categoryId'], 'fee');
        }
        linked = !linked;
        remaining = linked ? 80000 + interest : 100000;
        sent.add(cmd);
        return {
          'command': key,
          'operation': cmd['operation'],
          'ids': ['cash-out', if (linked) 'in', if (interest > 0) 'fee-out'],
        };
    }
    return super.request(path, body: body, key: key, method: method);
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

  TestWidgetsFlutterBinding.ensureInitialized();
  setUpAll(() async {
    for (final (font, src) in [
      ('Inter', 'assets/Inter.ttf'),
      (
        'packages/flutter_lucide/lucide',
        'packages/flutter_lucide/lib/fonts/lucide.ttf',
      ),
    ]) {
      await (FontLoader(font)..addFont(rootBundle.load(src))).load();
    }
  });
  test(
    'Bukti cicilan harus lengkap dan sesuai urutan yang diperiksa',
    () async {
      final api = _LoanSession();
      addTearDown(api.close);
      final book = await ServerBook.load(api);
      expect(
        () => book.draft(
          'trash',
          'bank',
          row: {
            'accountId': 'bank',
            'id': 'fee',
            'transferNature': 'not_transfer',
            'reviewVersion': 'v1',
            'installmentPart': true,
          },
        ),
        throwsA(isA<Refusal>()),
      );
      final cmd = book.changeInstallment(api.loan, api.payment);
      await api.queue.enqueue(cmd);
      Future<List<String>> check(List<String> ids) => api.queue.checkReceipts(
        (path, {key, body}) async => path == '/user'
            ? {'id': 1}
            : {'command': key, 'operation': 'voidInstallment', 'ids': ids},
      );
      for (final ids in [
        ['out', 'in'],
        ['in', 'out', 'fee'],
        ['out', 'in', 'fake'],
        ['out', 'in', 'fee', 'extra'],
      ]) {
        await expectLater(check(ids), throwsA(isA<Refusal>()));
        expect(await api.queue.pending(), hasLength(1));
      }
      expect(await check(['out', 'in', 'fee']), ['voidInstallment']);
      expect(await api.queue.pending(), isEmpty);
    },
  );
  for (final width in [320, 393]) {
    testWidgets('Tautkan dan lepaskan pokok, $width dp', (t) async {
      t.view.devicePixelRatio = 1;
      t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
      addTearDown(t.view.reset);
      final api = _PrincipalSession()..cash = 179000;
      final shot = GlobalKey();
      await t.pumpWidget(page(shot, ServerPage(api, hidden: false)));
      await t.pumpAndSettle();
      int frame = 0;
      Future<void> choose(String label, {int samples = 0}) async {
        final f = find.text(label).last;
        await t.ensureVisible(f);
        await t.pumpAndSettle();
        await t.tap(f);
        if (width == 320 && const bool.fromEnvironment('PRINCIPAL_MOTION')) {
          for (int j = 0; j < samples; j++) {
            await t.pump(const Duration(milliseconds: 40));
            await capture(
              t,
              shot,
              width,
              'frame-${(frame++).toString().padLeft(3, '0')}',
            );
          }
        }
        await t.pumpAndSettle();
      }

      Future<void> open() async {
        await choose('Rencana, aset dan pengaturan');
        await choose('Pinjaman');
        await choose('Motor');
      }

      await open();
      expect(
        t.getSize(find.widgetWithText(TextButton, 'Tautkan pokok lama')).height,
        greaterThanOrEqualTo(48),
      );
      await choose('Tautkan pokok lama');
      Finder candidate(String label) => find.descendant(
        of: find.byType(BottomSheet),
        matching: find.text(label),
      );
      expect(candidate('Pokok motor'), findsOneWidget);
      expect(candidate('Rahasia'), findsNothing);
      expect(candidate('Pengembalian'), findsNothing);
      await capture(t, shot, width, 'pilih');
      await choose('Pokok motor');
      await choose('Kembali');
      expect(api.sent, isEmpty);
      await open();
      await choose('Tautkan pokok lama', samples: 28);
      await choose('Pokok motor', samples: 38);
      expect(find.text('Rp80.000'), findsOneWidget);
      await capture(t, shot, width, 'tinjau');
      await choose('Tautkan pokok', samples: 26);
      expect(api.linked, isTrue);
      expect(api.remaining, 80000);
      await open();
      await choose('Kelola cicilan');
      expect(find.text('Batalkan cicilan'), findsNothing);
      await capture(t, shot, width, 'tertaut');
      await choose('Lepas tautan');
      await capture(t, shot, width, 'lepas');
      await choose('Lepas tautan');
      expect(api.sent, hasLength(2));
      expect(api.remaining, 100000);
      expect(api.cash, 179000);
      await open();
      await choose('Pisahkan pokok dan bunga');
      await choose('Pokok motor');
      await t.enterText(find.byType(TextFormField).last, '20000');
      await choose('Periksa');
      expect(find.text('Bunga harus lebih kecil dari total.'), findsOneWidget);
      await t.enterText(find.byType(TextFormField).last, '2000');
      await choose('Periksa');
      expect(find.text('Rp82.000'), findsOneWidget);
      expect(api.sent, hasLength(2));
      await capture(t, shot, width, 'campuran');
      await choose('Pisahkan dan tautkan');
      expect(api.remaining, 82000);
      await open();
      await choose('Kelola cicilan');
      await choose('Lepas tautan');
      await choose('Lepas tautan');
      expect(api.sent, hasLength(4));
      expect(api.remaining, 100000);
      expect(api.cash, 179000);
      expect(t.takeException(), isNull);
    });
    testWidgets(
      'Pinjaman $width dp, rencana, konfirmasi cicilan, riwayat dan lunas',
      (t) async {
        t.view.devicePixelRatio = 1;
        t.view.physicalSize = Size(width.toDouble(), width == 320 ? 640 : 852);
        addTearDown(t.view.reset);
        final api = _LoanSession();
        final shot = GlobalKey();
        await t.pumpWidget(page(shot, ServerPage(api, hidden: true)));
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
        await choose('Kelola cicilan');
        expect(find.textContaining('Belum ada cicilan'), findsOneWidget);
        await t.binding.handlePopRoute();
        await t.pumpAndSettle();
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
        await choose('Kelola cicilan');
        await capture(t, shot, width, 'tercatat');
        expect(
          t
              .getSize(find.widgetWithText(FilledButton, 'Batalkan cicilan'))
              .height,
          greaterThanOrEqualTo(48),
        );
        await choose('Batalkan cicilan');
        await capture(t, shot, width, 'periksa');
        expect(find.text('Rp179.000'), findsOneWidget);
        await choose('Kembali');
        expect(api.remaining, 0);
        await choose('Batalkan cicilan');
        await choose('Batalkan cicilan ini');
        expect(api.remaining, 80000);
        expect(api.cash, 179000);
        await details();
        await choose('Kelola cicilan');
        await capture(t, shot, width, 'dibatalkan');
        await choose('Pulihkan cicilan');
        await capture(t, shot, width, 'pulihkan');
        await choose('Pulihkan');
        expect(api.remaining, 0);
        expect(api.cash, 98000);
        await details();
        await choose('Peristiwa pinjaman');
        expect(find.text('Belum ada peristiwa.'), findsOneWidget);
        await choose('Tambah catatan');
        await enter('note', 'Bukti diterima');
        await choose('Periksa');
        expect(api.events, isEmpty);
        await choose('Simpan');
        expect(api.events, hasLength(1));
        expect(api.cash, 98000);
        await details();
        await choose('Peristiwa pinjaman');
        expect(find.text('Bukti diterima'), findsOneWidget);
        expect(t.takeException(), isNull);
      },
    );
  }
}
