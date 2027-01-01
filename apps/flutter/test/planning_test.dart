import 'dart:io';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/book.dart';
import 'package:lajur/controller.dart';
import 'package:lajur/data/ledger.dart';
import 'package:lajur/data/protected.dart';
import 'package:lajur/journal_actions.dart';

import 'reviewed_test.dart' show Memory;

void main() {
  test(
    'Semua frekuensi menambatkan tanggal semula, termasuk tahun kabisat',
    () {
      final start = DateTime.utc(2028, 1, 31);
      final dates = [
        start,
        DateTime.utc(2028, 2, 7),
        DateTime.utc(2028, 2, 14),
        DateTime.utc(2028, 2, 29),
        DateTime.utc(2028, 4, 30),
        DateTime.utc(2028, 7, 31),
        DateTime.utc(2029, 1, 31),
      ];
      for (final (i, frequency) in IntervalPlan.values.indexed) {
        expect(frequency.date(start, i == 0 ? 0 : 1), dates[i]);
      }
      expect(IntervalPlan.monthly.date(start, 2), DateTime.utc(2028, 3, 31));
      expect(
        IntervalPlan.yearly.date(DateTime.utc(2028, 2, 29), 4),
        DateTime.utc(2032, 2, 29),
      );
    },
  );

  test(
    'CSV melindungi sel pengguna dan mengecualikan transfer dari arus bersih',
    () {
      final at = DateTime.utc(2028, 2, 29, 16);
      final book =
          Book(
            accounts: const [Account('=tes', 30000, 0), Account('B', 0, 1)],
            now: at,
            zone: 1,
          ).post(
            Line(
              ' @akun;"\ntes',
              -1020,
              4,
              0,
              at,
              'Transfer bank',
              destination: 1,
            ),
          );
      final masked = localCsv(book, book.lines, notes: false);
      expect(masked, contains('2028-03-01 00:00'));
      expect(masked, contains("'=tes"));
      expect(masked, endsWith(';-1020;0'));
      expect(masked, isNot(contains('@akun')));
      final full = localCsv(book, book.lines, notes: true);
      expect(full, contains("' @akun;"));
      expect(full.split('\n'), hasLength(2));
    },
  );

  test(
    'Proyeksi lintas bulan memisahkan periode tertunda, transfer dan realisasi',
    () {
      final start = DateTime.utc(2028, 1, 31);
      Schedule plan(IntervalPlan kind, int category) => Schedule(
        Line(
          'Rencana',
          category == 3 ? 1000 : -1000,
          category,
          0,
          start,
          'Tunai',
          destination: category == 4 ? 1 : null,
        ),
        kind,
      );
      final weekly = plan(IntervalPlan.weekly, 1);
      final monthly = plan(IntervalPlan.monthly, 2);
      final once = plan(IntervalPlan.once, 0);
      final quarter = plan(IntervalPlan.quarter, 3);
      final book = Book(
        now: start,
        schedules: [
          weekly,
          monthly,
          once,
          quarter,
          plan(IntervalPlan.monthly, 4),
        ],
      );
      expect(book.pendingForMonth(today), [1000, 1000, 1000, 1000]);
      expect(book.pendingForMonth(today + 1), [0, 4000, 1000, 0]);
      expect(book.pendingForMonth(today + 3), [0, 4000, 1000, 1000]);
      expect(monthly.advance(start, null, stop: false).countIn(start), 0);
      expect(weekly.advance(start, null, stop: true).countIn(start), 0);
      expect(once.advance(start, null, stop: false).countIn(start), 0);
      expect(book.flow(today), (0, 0));
    },
  );
  late Directory dir;
  late Ledger db;
  late ProviderContainer scope;
  late BookController ctl;
  late DateTime now;
  late File file;
  late Memory memory;
  Future<void> load() async {
    final w = Workspace(
      await db.read(now: now),
      store: db,
      prefs: await db.preferences(),
      clock: () => now,
    );
    scope = ProviderContainer(
      overrides: [workspaceProvider.overrideWithValue(w)],
    );
    ctl = scope.read(bookProvider.notifier);
  }

  Future<void> reopen() async {
    scope.dispose();
    await db.close();
    db = await openProtected(file, memory);
    await load();
  }

  group('SQLCipher dan buku lokal', () {
    setUp(() async {
      dir = await Directory.systemTemp.createTemp();
      file = File('${dir.path}/planner.db');
      memory = Memory();
      db = await openProtected(file, memory);
      now = DateTime.utc(2028, 1, 30, 17);
      await db.account(0, const Account('Bank', 200000, 0));
      await db.account(1, const Account('Tunai', 50000, 1));
      await load();
    });
    tearDown(() async {
      scope.dispose();
      await db.close();
      await dir.delete(recursive: true);
    });

    test(
      'Migrasi v3 mempertahankan saldo, preferensi dan salinan terkunci',
      () async {
        final old = Line('Gaji', 100000, 3, 0, now, 'Tunai');
        await db.receive('asal', 'abc', old, 'rekening');
        await db.configure('budget-2028-1', 30000);
        for (final table in [
          'local_changes',
          'discarded',
          'allocations',
          'goals',
          'occurrences',
          'schedules',
        ]) {
          await db.customStatement('DROP TABLE $table');
        }
        await db.customStatement('PRAGMA user_version=3');
        await reopen();
        expect(ctl.current.total, 350000);
        expect(ctl.workspace.prefs[limitKey(ctl.current.current)], 30000);
        expect(await db.linked('asal'), {old.id});
        expect(await db.locked(old.id), isTrue);
        await expectLater(
          ctl.revise(ctl.current, ctl.current.lines.single),
          throwsStateError,
        );
        expect((await db.read()).total, 350000);
      },
    );

    test(
      'Satu periode, dua ketukan, rollback saat gagal, riwayat dan tutup',
      () async {
        final plan = Line(
          'Listrik',
          -25000,
          2,
          0,
          DateTime.utc(2028, 1, 31),
          'Autodebit',
        );
        await ctl.schedule(plan, IntervalPlan.monthly);
        await reopen();
        final initial = ctl.current;
        final jan = initial.schedules.single;
        expect(initial.total, 250000);
        expect(initial.lines, isEmpty);
        await db.customStatement(
          "CREATE TRIGGER fail BEFORE INSERT ON occurrences BEGIN SELECT RAISE(ABORT,'uji'); END",
        );
        await expectLater(
          ctl.resolve(initial, jan, amount: 20000),
          throwsA(anything),
        );
        expect(ctl.current.total, 250000);
        expect((await db.read()).lines, isEmpty);
        expect((await db.read()).schedules.single.history, isEmpty);
        await db.customStatement('DROP TRIGGER fail');
        final first = ctl.resolve(initial, jan, amount: 20000);
        final second = ctl.resolve(initial, jan, amount: 20000);
        await first;
        await expectLater(second, throwsStateError);
        await reopen();
        expect(ctl.current.total, 230000);
        expect(ctl.current.category(today, 2), 20000);
        expect(ctl.current.schedules.single.history.single.value, -20000);
        expect(ctl.current.schedules.single.due, DateTime.utc(2028, 2, 29));
        await expectLater(
          ctl.revise(ctl.current, ctl.current.lines.single),
          throwsStateError,
        );
        await expectLater(
          ctl.resolve(ctl.current, ctl.current.schedules.single),
          throwsStateError,
        );
        now = DateTime.utc(2028, 2, 28, 17);
        await ctl.resolve(ctl.current, ctl.current.schedules.single);
        expect(ctl.current.schedules.single.due, DateTime.utc(2028, 3, 31));
        await ctl.resolve(
          ctl.current,
          ctl.current.schedules.single,
          stop: true,
        );
        await reopen();
        final closed = ctl.current.schedules.single;
        expect(closed.stopped, isTrue);
        expect(closed.history.last.entry, isNull);
        expect(closed.history, hasLength(2));
        expect(ctl.current.total, 230000);
      },
    );

    test(
      'WIT, pemasukan dan transfer sekali, tanpa debit sebelum konfirmasi',
      () async {
        final date = DateTime.utc(2028, 2, 1);
        await ctl.schedule(
          Line('Pindah', -50000, 4, 0, date, 'Transfer bank', destination: 1),
          IntervalPlan.once,
        );
        await ctl.schedule(
          Line('Gaji', 5000, 3, 1, date, 'Tunai'),
          IntervalPlan.once,
        );
        now = DateTime.utc(2028, 1, 31, 15);
        await ctl.resume();
        expect(ctl.current.schedules.first.ready(ctl.current), isFalse);
        await ctl.setPref('zone', 2);
        await ctl.resolve(
          ctl.current,
          ctl.current.schedules.first,
          amount: 50000,
        );
        expect(ctl.current.total, 250000);
        expect(ctl.current.flow(today), (0, 0));
        await ctl.resolve(
          ctl.current,
          ctl.current.schedules.last,
          amount: 5000,
        );
        await reopen();
        expect(ctl.current.balances, [150000, 105000]);
        expect(ctl.current.flow(today), (5000, 0));
        expect(ctl.current.schedules.every((s) => s.finished), isTrue);
        await expectLater(
          ctl.resolve(ctl.current, ctl.current.schedules.first, amount: 1),
          throwsStateError,
        );
      },
    );

    test(
      'Porsi target, koreksi transfer, sampah dan pemulihan dua sisi',
      () async {
        final goal = SavingsGoal('Dana darurat', 300000, {0: 50, 1: 100});
        await ctl.goal(ctl.current, null, goal);
        await expectLater(
          ctl.goal(ctl.current, null, SavingsGoal('Lain', 100000, {0: 51})),
          throwsArgumentError,
        );
        final old = Line(
          'Transfer',
          -30000,
          4,
          0,
          now,
          'Transfer bank',
          destination: 1,
        );
        await ctl.post(old);
        expect(goal.saved(ctl.current), 165000);
        final updated = Line(
          'Ralat',
          -40000,
          4,
          1,
          now,
          'Transfer bank',
          id: old.id,
          destination: 0,
        );
        await ctl.revise(ctl.current, old, replacement: updated);
        expect(ctl.current.balances, [240000, 10000]);
        expect(goal.saved(ctl.current), 130000);
        await expectLater(
          db.reserve('u', old.id, 'a', expected: old),
          throwsStateError,
        );
        await ctl.revise(ctl.current, updated);
        expect(ctl.current.balances, [200000, 50000]);
        await expectLater(
          db.reserve('u', old.id, 'a', expected: updated),
          throwsStateError,
        );
        await reopen();
        expect(ctl.current.lines, isEmpty);
        final trashed = ctl.current.trash.single;
        expect(trashed.id, old.id);
        await ctl.revise(ctl.current, trashed, restore: true);
        await expectLater(
          ctl.revise(ctl.current, trashed, restore: true),
          throwsStateError,
        );
        await reopen();
        expect(ctl.current.balances, [240000, 10000]);
        expect(ctl.current.goals.single.saved(ctl.current), 130000);
        expect(ctl.current.flow(today), (0, 0));
        expect((await db.localHistory(old.id)).map((e) => e.action), [
          'Dipulihkan',
          'Dibuang',
          'Diubah',
        ]);
        final replacement = SavingsGoal(
          'Baru',
          120000,
          {1: 30},
          id: goal.id,
          revision: 1,
        );
        await ctl.goal(ctl.current, ctl.current.goals.single, replacement);
        await reopen();
        expect(ctl.current.goals.single.saved(ctl.current), 3000);
        await ctl.goal(ctl.current, ctl.current.goals.single, null);
        expect((await db.read()).goals, isEmpty);
      },
    );

    test(
      'Reservasi aktif, koreksi kedaluwarsa dan anggaran lintas bulan',
      () async {
        final old = Line('Kopi', -5000, 0, 0, now, 'QRIS');
        await ctl.post(old);
        final seen = ctl.current;
        await db.reserve('u', old.id, 'a', expected: old);
        await expectLater(ctl.revise(seen, old), throwsStateError);
        await db.confirm('u', old.id, null);
        await ctl.post(Line('Baru', -5000, 0, 0, now, 'QRIS'));
        await expectLater(ctl.revise(seen, old), throwsStateError);
        await ctl.setLimits(DateTime.utc(2027, 12), [10000, 0, 9000]);
        await ctl.setLimits(DateTime.utc(2028, 1), [20000, 0, 0]);
        await reopen();
        expect(ctl.workspace.prefs['budget-2027-12-0'], 10000);
        expect(ctl.workspace.prefs['budget-2028-1-0'], 20000);
        expect(ctl.current.category(today, 0), 10000);
      },
    );
  });
}
