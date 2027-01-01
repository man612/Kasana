// Run against the isolated localhost API from scripts/mobile-dev.sh.
import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/data/loans.dart';
import 'package:lajur/data/reviewed.dart';
import 'package:lajur/data/server_book.dart';
import 'package:lajur/data/session.dart';
import 'package:uuid/uuid.dart';

import '../test/reviewed_test.dart' show Memory;
import 'server_test.dart' show Loopback;

void main() {
  test('Cicilan IDR atomik, konflik, pemulihan, akses dan pelunasan', () async {
    final vault = Memory();
    ServerSession connect() {
      final client = ServerSession(
        Uri.parse('https://synthetic.invalid'),
        vault,
        adapter: Loopback(),
      );
      addTearDown(client.close);
      return client;
    }

    const uuid = Uuid();
    var api = connect();
    await api.login(
      '${uuid.v4()}@example.test',
      uuid.v4(),
      name: 'Uji cicilan',
    );
    final source =
        (await api.exchange(
              '/accounts',
              body: {
                'name': 'Bank',
                'initialBalance': 200000,
                'currencyCode': 'IDR',
                'accountCategory': 'cash',
              },
            ))['id']
            as String;
    await api.request(
      '/loans',
      body: {
        'name': 'Motor',
        'loanType': 'personal',
        'currencyCode': 'IDR',
        'originalPrincipal': 100000,
        'initialBalance': 100000,
        'interestRate': 12,
        'startDate': dayOf(DateTime.now().toUtc()),
        'termMonths': 12,
      },
    );
    final id = rowsOf(await api.request('/loans')).single['id'] as String;
    var book = await ServerBook.load(api);
    final category =
        book.categories.firstWhere(
              (c) => c['key'] == 'financial-expenses',
            )['id']
            as String;
    expect(
      (await book.loanDetail(id))['projection']['warning'],
      'no_planned_payment',
    );
    Future<void> plan(int? amount) async {
      final cmd = book.loanPlan(await book.loanDetail(id), amount);
      expect(await book.submit(cmd), ['loanPlan']);
    }

    final stalePlan = book.loanPlan(await book.loanDetail(id), 15000);
    await plan(1000);
    expect(
      (await book.loanDetail(id))['projection']['warning'],
      'payment_below_interest',
    );
    await expectLater(
      api.exchange('/transactions/reviewed', body: stalePlan['body']),
      throwsA(isA<Refusal>().having((e) => e.status, 'status', 409)),
    );
    await plan(null);
    expect(
      (await book.loanDetail(id))['loanDetails']['plannedPayment'],
      isNull,
    );
    await plan(21000);
    final loan = await book.loanDetail(id);
    expect(loan['projection']['monthlyInterest'], 1000);
    expect(loan['projection']['monthlyPrincipal'], 20000);
    expect((await book.loanHistory(loan)).last['amount'], -100000);
    Json command() => book.installment(
      loan: loan,
      source: source,
      total: 21000,
      interest: 1000,
      category: category,
      note: 'Motor',
    );
    final first = command();
    final stale = command();
    final invalid = command();
    invalid['body']['payload']['categoryId'] = uuid.v4();
    Future<Json> post(Json cmd) => api.exchange(
      '/transactions/reviewed',
      body: cmd['body'],
      key: cmd['key'],
    );
    final conflict = throwsA(
      isA<Refusal>().having((e) => e.status, 'status', 409),
    );
    final missing = throwsA(
      isA<Refusal>().having((e) => e.status, 'status', 404),
    );
    // Interest insertion fails after both principal legs, so both must roll back.
    await expectLater(post(invalid), missing);
    final unchanged = await ServerBook.load(api);
    expect(unchanged.account(source)['currentBalance'], 200000);
    expect(unchanged.account(id)['currentBalance'], -100000);
    expect(await unchanged.journal(), isEmpty);
    final over = command();
    over['body']['payload']['principal'] = 100001;
    await expectLater(post(over), conflict);
    final wrong = command();
    wrong['body']['accounts'] = [...wrong['body']['accounts'].reversed];
    await expectLater(post(wrong), conflict);
    final cancelled = command();
    await api.queue.enqueue(cancelled);
    await api.queue.requestCancellation(cancelled['key']);
    expect(await api.queue.drain(api.exchange), ['cancelled']);
    await expectLater(post(cancelled), conflict);
    await api.queue.enqueue(first);
    // Concurrent delivery, then simulate losing the response before removing the durable command.
    final proofs = await Future.wait([post(first), post(first)]);
    expect(proofs[0]['ids'], proofs[1]['ids']);
    expect((proofs.first['ids'] as List).toSet(), hasLength(3));
    api.close();
    api = connect();
    expect(await api.restore(), isTrue);
    expect(await api.queue.checkReceipts(api.exchange), ['installment']);
    expect(await api.queue.pending(), isEmpty);
    await expectLater(post(stale), conflict);
    final modified = jsonDecode(jsonEncode(first)) as Json;
    modified['body']['payload']['interest'] = 999;
    await expectLater(post(modified), conflict);
    book = await ServerBook.load(api);
    expect(book.account(source)['currentBalance'], 179000);
    expect(book.total, 99000);
    final updated = await book.loanDetail(id);
    expect(updated['paymentsCount'], 1);
    expect(updated['currentBalance'], -80000);
    expect((await book.loanHistory(updated)).last['amount'], -80000);
    final entries = await book.journal();
    final expense = entries.singleWhere(
      (r) => r['transferNature'] == 'not_transfer',
    );
    expect(expense['amount'], 1000);
    expect(expense['categoryId'], category);
    expect(expense['accountId'], source);
    final other = connect();
    await other.login(
      '${uuid.v4()}@example.test',
      uuid.v4(),
      name: 'Pengguna lain',
    );
    await expectLater(other.request('/loans/$id/balance-history'), missing);
    await expectLater(
      other.exchange('/transactions/reviewed', body: stale['body']),
      missing,
    );
    final payoff = book.installment(
      loan: updated,
      source: source,
      total: 80800,
      interest: 800,
      category: category,
      note: 'Lunas',
    );
    expect(await book.submit(payoff), ['installment']);
    book = await ServerBook.load(api);
    expect(book.account(source)['currentBalance'], 98200);
    final settled = await book.loanDetail(id);
    expect(settled['projection']['isPaidOff'], true);
    expect((await book.loanHistory(settled)).last['amount'], 0);
    await other.logout();
    await api.logout();
  }, timeout: const Timeout(Duration(minutes: 2)));
}
