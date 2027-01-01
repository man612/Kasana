import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'book.dart';
import 'data/ledger.dart';

class Workspace {
  final Book initial;
  final Ledger? store;
  final Map<String, int> prefs;
  final DateTime Function() clock;
  Workspace(
    this.initial, {
    this.store,
    this.prefs = const {},
    this.clock = DateTime.now,
  });
  static Future<Workspace> load(Ledger db) async =>
      Workspace(await db.read(), store: db, prefs: await db.preferences());
}

final workspaceProvider = Provider<Workspace>(
  (_) => throw StateError('Buku belum dibuka'),
);
final bookProvider = NotifierProvider<BookController, Book>(BookController.new);

class BookController extends Notifier<Book> {
  late Workspace workspace;
  Book get current => state;
  @override
  Book build() {
    workspace = ref.watch(workspaceProvider);
    return workspace.initial;
  }

  // Never publish a balance before SQLite accepts its journal entry.
  Future<void> _tail = Future.value();
  Future<void> _enqueue(Future<void> Function() action) {
    final result = _tail.then((_) => action());
    _tail = result.catchError((Object _) {});
    return result;
  }

  Future<void> invest(Portfolio seen, List<Trade> entries) {
    final rows = List<Trade>.unmodifiable(entries);
    return _enqueue(() async {
      if (state.portfolio != seen) throw StateError('Portofolio sudah berubah');
      final fresh = state.refresh(workspace.clock());
      final next = seen.append(rows, fresh.current);
      await workspace.store?.saveTrades(seen, rows);
      state = fresh.copy(portfolio: next);
    });
  }

  Future<void> cancelInvestment(Portfolio seen, Trade trade) => _enqueue(
    () async {
      if (state.portfolio != seen) throw StateError('Portofolio sudah berubah');
      final next = seen.cancel(trade);
      await workspace.store?.cancelTrade(seen, trade);
      state = state.copy(portfolio: next);
    },
  );

  Future<void> post(Line line) => _enqueue(() async {
    final next = state.refresh(workspace.clock()).post(line);
    await workspace.store?.record(line);
    state = next;
  });
  Future<void> postApproved(Line line, SendTarget target) => _enqueue(() async {
    final next = state.refresh(workspace.clock()).post(line);
    await workspace.store!.recordApproved(line, target);
    state = next;
  });

  void _checkReview(Book seen) {
    if (state.zone != seen.zone ||
        state.accounts.length != seen.accounts.length ||
        state.accounts.indexed.any(
          (e) =>
              seen.accounts[e.$1] != e.$2 ||
              state.balance(e.$1) != seen.balance(e.$1),
        )) {
      throw StateError('Saldo atau rekening sudah berubah');
    }
  }

  Future<void> schedule(Line line, IntervalPlan interval) => _enqueue(() async {
    final fresh = state.refresh(workspace.clock());
    final day = dayOfMonth(line.at);
    if (day.isBefore(dayOfMonth(fresh.current)) ||
        state.schedules.any((s) => s.id == line.id)) {
      throw StateError('Periksa tanggal atau jadwal ganda');
    }
    fresh.validateLine(line, scheduled: true);
    final schedule = Schedule(
      Line(
        line.title,
        line.value,
        line.category,
        line.bank,
        day,
        line.via,
        destination: line.destination,
        id: line.id,
      ),
      interval,
    );
    await workspace.store?.addSchedule(schedule);
    state = fresh.copy(schedules: [...fresh.schedules, schedule]);
  });

  Future<void> resolve(
    Book seen,
    Schedule schedule, {
    int? amount,
    bool stop = false,
  }) => _enqueue(() async {
    _checkReview(seen);
    var next = state.refresh(workspace.clock());
    final index = next.schedules.indexOf(schedule);
    if (index < 0 || (!stop && !schedule.ready(next))) {
      throw StateError('Periode belum jatuh tempo atau sudah ditangani');
    }
    final entry = amount == null ? null : schedule.payment(next.now, amount);
    final advanced = schedule.advance(next.now, entry, stop: stop);
    if (entry != null) next = next.post(entry);
    final schedules = next.schedules.toList()..[index] = advanced;
    await workspace.store?.resolve(schedule, advanced, entry);
    state = next.copy(schedules: schedules);
  });

  Future<void> goal(Book seen, SavingsGoal? before, SavingsGoal? after) =>
      _enqueue(() async {
        _checkReview(seen);
        if ((before == null &&
                (after == null ||
                    after.revision != 0 ||
                    state.goals.any((g) => g.id == after.id))) ||
            (before != null &&
                (!state.goals.contains(before) ||
                    (after != null &&
                        (before.id != after.id ||
                            after.revision != before.revision + 1))))) {
          throw StateError('Target berubah');
        }
        after?.check(state);
        final next = state.goals.toList()..remove(before);
        if (after != null) next.add(after);
        await workspace.store?.changeGoal(before, after);
        state = state.copy(goals: next);
      });

  Future<void> setLimits(DateTime month, List<int> caps) => _enqueue(() async {
    if (caps.length != 3 || caps.any((v) => v < 0 || v > maxValue)) {
      throw ArgumentError('Batas kategori tidak valid');
    }
    final db = workspace.store;
    if (db != null) {
      await db.transaction(() async {
        for (final (index, cap) in caps.indexed) {
          await db.configure(limitKey(month, index), cap);
        }
      });
    }
  });

  Future<void> revise(
    Book seen,
    Line old, {
    Line? replacement,
    bool restore = false,
  }) => _enqueue(() async {
    _checkReview(seen);
    if (state.scheduledEntries.contains(old.id) ||
        (restore && replacement != null) ||
        !(restore ? state.trash : state.lines).contains(old) ||
        (replacement != null && replacement.id != old.id)) {
      throw StateError('Transaksi tidak bisa diubah');
    }
    final now = workspace.clock().toUtc();
    final active = state.lines.toList(), removed = state.trash.toList();
    if (restore) {
      removed.remove(old);
    } else {
      active.remove(old);
      if (replacement == null) removed.insert(0, old);
    }
    var next = state.copy(lines: active, trash: removed, now: now);
    if (restore || replacement != null) {
      next = next.post(restore ? old : replacement!);
    }
    await workspace.store?.revise(old, replacement, now, restore: restore);
    state = next;
  });

  Future<void> receiveBatch(
    Book seen,
    IncomingRule rule,
    List<IncomingEntry> rows,
    bool Function() active, {
    Set<String> holds = const {},
  }) => _enqueue(() async {
    if (!identical(state, seen) || !active()) throw StateError('Buku berubah');
    var next = state.refresh(workspace.clock());
    for (final row in rows) {
      next = next.post(row.line);
    }
    await workspace.store!.receiveBatch(rule, rows, active, holds: holds);
    if (rows.isNotEmpty) state = next;
  });

  Future<void> decideIncoming(
    Book seen,
    IncomingRule rule,
    IncomingEntry entry,
    Line? existing,
    bool Function() active,
  ) => _enqueue(() async {
    if (!identical(state, seen) || !active()) throw StateError('Buku berubah');
    final next = state.refresh(workspace.clock());
    next.validateLine(entry.line);
    if (existing != null &&
        (!seen.lines.contains(existing) ||
            seen.scheduledEntries.contains(existing.id) ||
            seen.date(existing) != seen.date(entry.line))) {
      throw StateError('Catatan berubah');
    }
    final result = existing == null ? next.post(entry.line) : next;
    await workspace.store!.decide(rule, entry, existing, active);
    state = result;
  });

  Future<void> receive(
    String scope,
    String remote,
    Line line,
    int before,
    String source,
  ) => _enqueue(() async {
    if (state.balance(line.bank) != before || workspace.store == null) {
      throw StateError('Saldo lokal berubah');
    }
    final next = state.refresh(workspace.clock()).post(line);
    await workspace.store!.receive(scope, remote, line, source);
    state = next;
  });
  Future<void> correct(
    String scope,
    String remote,
    String source,
    Line old,
    int before,
    String title,
    int value,
  ) => _enqueue(() async {
    final index = state.lines.indexOf(old);
    if (index < 0 ||
        state.scheduledEntries.contains(old.id) ||
        old.transfer ||
        value.sign != old.value.sign ||
        value.abs() > maxValue ||
        title.trim().isEmpty ||
        state.balance(old.bank) != before ||
        workspace.store == null) {
      throw StateError('Periksa kembali salinan lokal');
    }
    final lines = state.lines.toList();
    lines[index] = Line(
      title,
      value,
      old.category,
      old.bank,
      old.at,
      old.via,
      id: old.id,
    );
    final next = state.copy(lines: lines, now: workspace.clock());
    await workspace.store!.correct(
      scope,
      remote,
      source,
      old,
      title,
      value,
      next.now,
    );
    state = next;
  });
  Future<void> add(Account account) => _enqueue(() async {
    final next = state.addAccount(account);
    await workspace.store?.account(state.accounts.length, account);
    state = next;
  });
  Future<void> updateAccount(int index, Account account) => _enqueue(() async {
    final next = state.updateAccount(index, account.name, account.art);
    await workspace.store?.updateAccount(index, next.accounts[index]);
    state = next;
  });
  Future<void> setPref(String key, int value) => _enqueue(() async {
    if (key == 'zone') RangeError.checkValidIndex(value, zones);
    await workspace.store?.configure(key, value);
    if (key == 'zone') state = state.refresh(workspace.clock(), region: value);
  });
  Future<void> resume() => _enqueue(() async {
    state = state.refresh(workspace.clock());
  });
}
