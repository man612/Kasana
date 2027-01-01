// Run against the isolated localhost API from scripts/mobile-dev.sh.

import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/book.dart' show timeLabel;
import 'package:lajur/data/loans.dart';
import 'package:lajur/data/reviewed.dart';
import 'package:lajur/data/server_book.dart';
import 'package:lajur/data/session.dart';
import 'package:uuid/uuid.dart';

import '../test/reviewed_test.dart' show Memory;
import 'server_test.dart' show Loopback;

void main() {
  test(
    // Keep the same loan and source so both kinds of payment share the ledger.
    'Tautkan pokok lama dan pisahkan bunga dari impor tanpa mengubah kas',
    () async {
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
      final api = connect();
      final email = '${uuid.v4()}@example.test', pass = uuid.v4();
      await api.login(email, pass, name: 'Uji cicilan');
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
      final other = connect(Memory()), second = connect(Memory());
      await second.login(email, pass);
      await other.login('${uuid.v4()}@example.test', uuid.v4(), name: 'Lain');
      Future<void> spend(int n, String note) async {
        await book.submit(
          book.entry(
            source: source,
            delta: -n,
            note: note,
            category: book.categories.first['id'],
          ),
        );
        book = await ServerBook.load(api);
      }

      await spend(1000, 'Bunga');
      await spend(20000, 'Pokok');
      final loan = await book.loanDetail(id);
      final original = (await book.journal()).firstWhere(
        (t) => t['note'] == 'Pokok',
      );
      final cmd = book.principalCommand(loan, original, unlink: false);
      final parallel = book.principalCommand(loan, original, unlink: false);
      Future<int> send(ServerSession session, Json c) async {
        try {
          await session.exchange('/transactions/reviewed', body: c['body']);
          return 200;
        } on Refusal catch (e) {
          return e.status;
        }
      }

      expect(await send(other, cmd), isIn([403, 404]));
      Json altered(String field, Object value) {
        final copy = book.principalCommand(loan, original, unlink: false);
        copy['body']['payload'][field] = value;
        return copy;
      }

      expect(await send(api, altered('principal', 21000)), 409);
      expect(await send(api, altered('loanName', 'Lain')), 409);
      final results = await Future.wait([
        send(api, cmd),
        send(second, parallel),
      ]);
      expect(results, unorderedEquals([200, 409]));
      final winner = results.first == 200 ? cmd : parallel;
      expect(await book.submit(winner), ['linkPrincipal']);
      book = await ServerBook.load(api);
      final after = await book.loanDetail(id);
      expect(after['currentBalance'], -80000);
      expect(book.account(source)['currentBalance'], 179000);
      final linked = rowsOf((await book.installments(after))['items']).single;
      expect(linked['linked'], true);
      expect(linked['interest'], 0);
      expect(linked['principal'], 20000);
      expect(linked['rows'][0]['id'], original['id']);
      expect(
        () => book.changeInstallment(after, linked),
        throwsA(isA<Refusal>()),
      );
      final voided = book.principalCommand(after, linked, unlink: true);
      voided['body']['operation'] = 'voidInstallment';
      voided['body']['payload'] = {'original': linked['original']};
      expect(await send(second, voided), 409);
      final unlink = book.principalCommand(after, linked, unlink: true);
      final stale = book.principalCommand(after, linked, unlink: true);
      expect(await book.submit(unlink), ['unlinkPrincipal']);
      expect(await send(second, stale), 409);
      expect(await send(second, winner), 200);
      book = await ServerBook.load(api);
      final restored = await book.loanDetail(id);
      expect(restored['currentBalance'], -100000);
      expect(book.account(source)['currentBalance'], 179000);
      expect((await book.installments(restored))['items'], isEmpty);
      final journal = await book.journal();
      expect(journal, hasLength(2));
      final expense = journal.singleWhere((r) => r['id'] == original['id']);
      for (final key in [
        'categoryId',
        'time',
        'amount',
        'accountId',
        'note',
        'transferNature',
      ]) {
        expect(expense[key], original[key]);
      }
      expect(journal.singleWhere((t) => t['note'] == 'Bunga')['amount'], 1000);
      expect(await send(api, results.first == 200 ? parallel : cmd), 409);
      // Simulate the process stopping after commit but before acknowledging.
      final retry = book.principalCommand(restored, expense, unlink: false);
      await api.queue.enqueue(retry);
      expect(await send(api, retry), 200);
      api.close();
      final reopened = connect();
      expect(await reopened.restore(), isTrue);
      expect(await reopened.queue.checkReceipts(reopened.exchange), [
        'linkPrincipal',
      ]);
      expect(await reopened.queue.pending(), isEmpty);
      final finalBook = await ServerBook.load(reopened);
      expect(finalBook.account(source)['currentBalance'], 179000);
      expect(finalBook.account(id)['currentBalance'], -80000);
      final finalLoan = await finalBook.loanDetail(id);
      expect((await finalBook.installments(finalLoan))['items'], hasLength(1));
      // An imported final payment may exceed the principal by its interest.
      final category = finalBook.categories.first['id'] as String;
      final importedAt = finalBook.now;
      final importLines = finalBook.statement(
        'CICILAN-1;${dayOf(importedAt)} ${timeLabel(importedAt)};-81000;Cicilan akhir',
      );
      await finalBook.submit(
        finalBook.draft('import', source, payload: importLines),
      );
      book = await ServerBook.load(reopened);
      var combined = (await book.journal()).singleWhere(
        (t) => t['note'] == 'Cicilan akhir',
      );
      expect(book.principalCandidate(finalLoan, combined), isFalse);
      expect(book.principalCandidate(finalLoan, combined, mixed: true), isTrue);
      Json split() => book.principalCommand(
        finalLoan,
        combined,
        unlink: false,
        interest: 1000,
        category: category,
      );
      final beforeEdit = split();
      final editing = await ServerBook.load(second);
      await editing.submit(
        editing.draft(
          'edit',
          source,
          row: combined,
          payload: {'amount': 81000, 'note': 'Cicilan akhir dari mutasi'},
        ),
      );
      expect(await send(reopened, beforeEdit), 409);
      book = await ServerBook.load(reopened);
      expect(book.account(source)['currentBalance'], 98000);
      expect(book.account(id)['currentBalance'], -80000);
      expect((await book.installments(finalLoan))['items'], hasLength(1));
      combined = (await book.journal()).singleWhere(
        (r) => r['id'] == combined['id'],
      );
      expect(combined['note'], 'Cicilan akhir dari mutasi');
      final bad = split();
      bad['body']['payload']['interest'] = 999;
      expect(await send(second, bad), 409);
      bad['body']['payload']['interest'] = 1000;
      bad['body']['payload']['categoryId'] = uuid.v4();
      expect(await send(second, bad), 409);
      expect(await send(other, split()), isIn([403, 404]));
      final one = split(), two = split();
      final states = await Future.wait([
        send(reopened, one),
        send(second, two),
      ]);
      expect(states, unorderedEquals([200, 409]));
      expect(await book.submit(states.first == 200 ? one : two), [
        'linkPrincipal',
      ]);
      book = await ServerBook.load(reopened);
      expect(book.account(source)['currentBalance'], 98000);
      final paid = await book.loanDetail(id);
      expect(paid['currentBalance'], 0);
      final item = rowsOf((await book.installments(paid))['items'])
          .singleWhere((r) => r['interest'] == 1000);
      expect(item['principal'], 80000);
      expect(item['rows'][0]['id'], combined['id']);
      final feeId = item['rows'][2]['id'];
      final fee = (await book.journal()).singleWhere((r) => r['id'] == feeId);
      expect(fee['installmentPart'], true);
      expect(fee['amount'], 1000);
      final remove = book.principalCommand(paid, item, unlink: true);
      final partial = book.principalCommand(paid, item, unlink: true);
      partial['body']['rows'] = rowsOf(item['rows']).take(2).toList();
      partial['body']['payload'].remove('interest');
      expect(await send(second, partial), 409);
      expect(await book.submit(remove), ['unlinkPrincipal']);
      book = await ServerBook.load(reopened);
      expect(book.account(source)['currentBalance'], 98000);
      expect(book.account(id)['currentBalance'], -80000);
      expect(
        await send(second, book.draft('import', source, payload: importLines)),
        409,
      );
      expect(
        (await ServerBook.load(second)).account(source)['currentBalance'],
        98000,
      );
      final separate = (await book.journal()).where(
        (r) => [feeId, combined['id']].contains(r['id']),
      );
      expect(separate.map((t) => t['amount']), unorderedEquals([1000, 80000]));
      expect(
        separate.every(
          (t) =>
              t['transferNature'] == 'not_transfer' &&
              t['installmentPart'] != true,
        ),
        isTrue,
      );
      for (final session in [reopened, second, other]) {
        await session.logout();
      }
    },
    timeout: const Timeout(Duration(minutes: 2)),
  );
}
