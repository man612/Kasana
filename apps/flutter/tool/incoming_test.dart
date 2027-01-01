import 'dart:io';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/book.dart';
import 'package:lajur/controller.dart';
import 'package:lajur/data/bridge.dart';
import 'package:lajur/data/ledger.dart';
import 'package:lajur/data/protected.dart';
import 'package:lajur/data/reviewed.dart';
import 'package:lajur/data/server_book.dart';
import 'package:lajur/data/session.dart';
import 'package:uuid/uuid.dart';

import '../test/reviewed_test.dart' show Memory;
import 'server_test.dart' show Loopback;

void main() {
  test(
    'Transaksi masuk dua perangkat, izin, tanggal mundur dan buka ulang',
    () async {
      final dir = await Directory.systemTemp.createTemp();
      addTearDown(() => dir.delete(recursive: true));
      final file = File('${dir.path}/test.db');
      final vault = Memory();
      const uuid = Uuid();
      ServerSession session(Memory store) {
        final api = ServerSession(
          Uri.parse('https://synthetic.invalid'),
          store,
          adapter: Loopback(),
        );
        addTearDown(api.close);
        return api;
      }

      Future<BookController> open() async {
        final db = await openProtected(file, vault);
        final workspace = await Workspace.load(db);
        final container = ProviderContainer(
          overrides: [workspaceProvider.overrideWithValue(workspace)],
        );
        addTearDown(container.dispose);
        return container.read(bookProvider.notifier);
      }

      var local = await open();
      await local.add(const Account('Saku', 100000, 0));
      await local.add(const Account('Kedua', 0, 1));
      var api = session(vault);
      final login = '${uuid.v4()}@example.test', pass = uuid.v4();
      await api.login(login, pass, name: 'Satu');
      Future<String> create(String name) async => (await api.exchange(
        '/accounts',
        body: {
          'name': name,
          'initialBalance': 100000,
          'currencyCode': 'IDR',
          'accountCategory': 'cash',
        },
      ))['id'];
      final a = await create('Kantong'), b = await create('Bank');
      Future<BookBridge> bridge() async =>
          BookBridge(local, await ServerBook.load(api));
      var sync = await bridge();
      final food = sync.server.categories.firstWhere(
        (c) => c['key'] == 'food',
      )['id'];
      final phone = session(Memory());
      await phone.login(login, pass);
      const route = '/transactions/reviewed/incoming';
      final outsider = session(Memory());
      await outsider.login(
        '${uuid.v4()}@example.test',
        uuid.v4(),
        name: 'Beda',
      );
      await expectLater(
        outsider.exchange('$route?accountId=$a'),
        throwsA(isA<Refusal>().having((e) => e.status, 'status', 404)),
      );
      Future<void> post(
        String source,
        String note, {
        int delta = -3000,
        bool yesterday = false,
      }) async {
        final book = await ServerBook.load(phone);
        final entry = book.entry(
          source: source,
          delta: delta,
          category: food,
          note: note,
        );
        if (yesterday) {
          entry['body']['payload']['time'] = DateTime.now()
              .toUtc()
              .subtract(const Duration(days: 1))
              .toIso8601String();
        }
        await book.submit(entry);
      }

      await post(a, 'Sebelum izin');
      expect(await sync.db.rules(sync.scope), isEmpty);
      bool active() => true;
      await sync.enableIncoming(a, 0, active: active);
      final rule = (await sync.db.rules(sync.scope)).single;
      expect(rule.mapping[food], 0);
      expect(await sync.db.rules(outsider.owner.scope), isEmpty);
      await expectLater(sync.db.linked(outsider.owner.scope), throwsStateError);
      await sync.db.close();
      api.close();
      await post(a, 'Roti kemarin', yesterday: true);
      await post(a, 'Kopi', delta: -9000);
      await post(b, 'Rekening lain');
      api = session(vault);
      expect(await api.restore(), true);
      local = await open();
      sync = await bridge();
      await local.post(
        Line('Kopi sendiri', -9000, 0, 0, DateTime.now().toUtc(), 'QRIS'),
      );
      final saved = (await sync.db.rules(sync.scope)).single;
      expect(saved.revision, rule.revision);
      expect(await sync.pull(saved, active: active), (added: 1, review: 1));
      expect(local.current.total, 88000);
      final bread = local.current.lines.singleWhere(
        (e) => e.title == 'Roti kemarin',
      );
      expect(await sync.pull(saved, active: active), (added: 0, review: 1));
      await expectLater(local.revise(local.current, bread), throwsStateError);
      expect(await sync.pull(saved, active: active), (added: 0, review: 1));
      expect(local.current.trash, isEmpty);
      await sync.db.revoke(saved);
      await post(a, 'Setelah dicabut');
      await expectLater(
        sync.pull(saved, active: active),
        throwsA(isA<Refusal>()),
      );
      await sync.enableIncoming(a, 0, active: active);
      expect(
        await sync.pull(
          (await sync.db.rules(sync.scope)).single,
          active: active,
        ),
        (added: 0, review: 0),
      );
      expect((await sync.db.read()).total, 88000);
      await sync.db.close();
    },
  );
}
