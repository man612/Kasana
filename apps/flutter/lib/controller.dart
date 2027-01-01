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

  Future<void> post(Line line) => _enqueue(() async {
    final next = state.refresh(workspace.clock()).post(line);
    await workspace.store?.record(line);
    state = next;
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
    final next = Book(
      accounts: state.accounts,
      lines: lines,
      zone: state.zone,
      now: workspace.clock(),
    );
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
