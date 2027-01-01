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
    ServerSession connect([Memory? storage]) {
      final client = ServerSession(
        Uri.parse('https://synthetic.invalid'),
        storage ?? vault,
        adapter: Loopback(),
      );
      addTearDown(client.close);
      return client;
    }

    const uuid = Uuid();
    var api = connect();
    final email = '${uuid.v4()}@example.test', password = uuid.v4();
    await api.login(email, password, name: 'Uji cicilan');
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
    final other = connect(Memory());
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
    await expectLater(
      other.request('/transactions/reviewed/installments?loanId=$id'),
      missing,
    );
    expect(expense['installmentPart'], true);
    Future<Json> findPayment(String note) async {
      final page = await book.installments(await book.loanDetail(id));
      expect(page['unavailable'], 0);
      return rowsOf(page['items']).singleWhere((r) => r['note'] == note);
    }

    final paid = await findPayment('Lunas');
    expect(paid['interest'], 800);
    final undo = book.changeInstallment(settled, paid);
    final old = book.changeInstallment(settled, paid);
    Json change() => book.changeInstallment(settled, paid)['body'];
    for (final body in [
      change()..['rows'].removeLast(),
      change()..['rows'] = [...paid['rows'].reversed],
      change()..['payload']['original'] = first['key'],
      change()..['rows'][0]['version'] = uuid.v4(),
      change()..['accounts'][0]['balance'] = 98199,
    ]) {
      await expectLater(
        api.exchange('/transactions/reviewed', body: body),
        conflict,
      );
    }
    await expectLater(
      other.exchange('/transactions/reviewed', body: undo['body']),
      missing,
    );
    final fee = paid['rows'].last;
    Future<Json> lone(String operation) => api.exchange(
      '/transactions/reviewed',
      body: {
        'command': uuid.v4(),
        'operation': operation,
        'rows': [fee],
        'accounts': [
          {'id': source, 'balance': book.account(source)['currentBalance']},
        ],
      },
    );
    await expectLater(lone('trash'), conflict);
    await api.queue.enqueue(undo);
    final replies = await Future.wait([post(undo), post(undo)]);
    expect(replies.first['ids'], replies.last['ids']);
    api.close();
    api = connect();
    expect(await api.restore(), isTrue);
    expect(await api.queue.checkReceipts(api.exchange), ['voidInstallment']);
    expect(await api.queue.pending(), isEmpty);
    book = await ServerBook.load(api);
    final reopened = await book.loanDetail(id);
    expect(reopened['paymentsCount'], 1);
    expect(reopened['currentBalance'], -80000);
    expect(book.account(source)['currentBalance'], 179000);
    expect((await book.loanHistory(reopened)).last['amount'], -80000);
    final cancelledPayoff = await findPayment('Lunas');
    expect(cancelledPayoff['cancelled'], true);
    final trash = rowsOf(await api.request('/transactions/trash'));
    expect(
      trash.where((entry) => entry['installmentPart'] == true),
      hasLength(2),
    );
    for (final row in [fee, paid['rows'].first]) {
      await expectLater(
        api.exchange(
          '/transactions/trash/restore',
          body: {
            'transactionIds': [row['id']],
          },
        ),
        conflict,
      );
    }
    await expectLater(
      api.exchange(
        '/transactions/trash/delete',
        body: {
          'transactionIds': [fee['id']],
        },
      ),
      conflict,
    );
    final zero = book.installment(
      loan: reopened,
      source: source,
      total: 80000,
      interest: 0,
      note: 'Pokok saja',
    );
    await book.submit(zero);
    book = await ServerBook.load(api);
    final done = await book.loanDetail(id);
    expect(done['currentBalance'], 0);
    expect(
      () => book.changeInstallment(done, cancelledPayoff),
      throwsA(isA<Refusal>()),
    );
    final plain = await findPayment('Pokok saja');
    expect(plain['rows'], hasLength(2));
    final unpay = book.changeInstallment(done, plain);
    final tooMuch = book.changeInstallment(done, plain);
    tooMuch['body']['operation'] = 'restoreInstallment';
    tooMuch['body']['rows'] = cancelledPayoff['rows'];
    tooMuch['body']['payload']['original'] = cancelledPayoff['original'];
    await expectLater(post(tooMuch), conflict);
    expect(await book.submit(unpay), ['voidInstallment']);
    book = await ServerBook.load(api);
    final back = book.changeInstallment(
      await book.loanDetail(id),
      await findPayment('Pokok saja'),
    );
    expect(await book.submit(back), ['restoreInstallment']);
    book = await ServerBook.load(api);
    expect(book.account(source)['currentBalance'], 99000);
    final paidLoan = await book.loanDetail(id);
    expect(paidLoan['currentBalance'], 0);

    final second = connect(Memory());
    await second.login(email, password);
    final note = book.loanNote(paidLoan, ' Bukti pelunasan diterima ');
    final secondNote = book.loanNote(paidLoan, ' Hubungi pemberi pinjaman ');
    await expectLater(
      other.exchange(
        '/transactions/reviewed',
        body: note['body'],
        key: note['key'],
      ),
      missing,
    );
    await api.queue.enqueue(note);
    final receipts = await Future.wait([
      post(note),
      second.exchange(
        '/transactions/reviewed',
        body: note['body'],
        key: note['key'],
      ),
      second.exchange(
        '/transactions/reviewed',
        body: secondNote['body'],
        key: secondNote['key'],
      ),
    ]);
    expect(receipts[0], receipts[1]);
    api.close();
    api = connect();
    expect(await api.restore(), isTrue);
    expect(await api.queue.checkReceipts(api.exchange), ['loanNote']);
    expect(await api.queue.pending(), isEmpty);
    book = await ServerBook.load(api);
    final withNotes = await book.loanDetail(id);
    expect(withNotes['currentBalance'], 0);
    expect(book.account(source)['currentBalance'], 99000);
    final events = rowsOf(withNotes['loanDetails']['events']);
    expect(events.any((event) => event['type'] == 'paid_off'), isTrue);
    expect(
      events.where((e) => e['type'] == 'note').map((e) => e['text']),
      unorderedEquals(['Bukti pelunasan diterima', 'Hubungi pemberi pinjaman']),
    );
    expect(
      await book.submit(
        book.changeInstallment(
          await book.loanDetail(id),
          await findPayment('Pokok saja'),
        ),
      ),
      ['voidInstallment'],
    );
    book = await ServerBook.load(api);
    final refresh = await book.loanDetail(id);
    final restore = book.changeInstallment(refresh, cancelledPayoff);
    expect(await book.submit(restore), ['restoreInstallment']);
    await expectLater(post(old), conflict);
    book = await ServerBook.load(api);
    expect(book.account(source)['currentBalance'], 98200);
    expect((await book.loanDetail(id))['paymentsCount'], 2);
    expect((await findPayment('Lunas'))['cancelled'], false);
    expect(
      (await book.journal())
          .where((r) => r['transferNature'] == 'not_transfer')
          .map((r) => r['amount']),
      unorderedEquals([1000, 800]),
    );
    await other.logout();
    await api.logout();
  }, timeout: const Timeout(Duration(minutes: 2)));
}
