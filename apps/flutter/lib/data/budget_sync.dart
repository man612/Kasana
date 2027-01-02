part of 'bridge.dart';

class LimitPair {
  final int remote;
  final String id, name, source;
  final Map<int, String> _ids;
  final Map<int, int> localLimits;
  LimitPair._(
    this.remote,
    this.id,
    this.name,
    this.source,
    this._ids,
    this.localLimits,
  );

  int get category => _ids.keys.first;
  int get local => localLimits.values.fold(0, (sum, limit) => sum + limit);
  bool get grouped => _ids.length > 1;
  bool get hasLocalLimits =>
      localLimits.values.every((value) => value > 0) && local <= maxValue;

  bool canCopy(bool upload) =>
      local != remote && (upload ? hasLocalLimits : !grouped && remote > 0);
  Json get _review => {
    'lineId': id,
    'name': name,
    if (grouped)
      'members': [
        for (final e in _ids.entries)
          {'categoryId': e.value, 'key': _supported[e.key]},
      ]
    else ...{
      'categoryId': _ids[category],
      'key': _supported[category],
    },
    'source': source,
    'before': remote,
    'amount': local,
  };
}

class BudgetReview {
  final String scope, planId, name, periodId, zone;
  final DateTime month;
  final List<LimitPair> pairs;
  final List<String> accounts;
  final int skipped;
  final Map<String, String> _rules;
  BudgetReview._(
    this.scope,
    this.planId,
    this.name,
    this.periodId,
    this.zone,
    this.month,
    this.pairs,
    this.accounts,
    this.skipped,
    this._rules,
  );
  String get base => '/budget-plans/$planId/periods/$periodId';
  List<LimitPair> changes(bool upload, {Set<int>? selected}) => pairs
      .where(
        (p) =>
            p.canCopy(upload) &&
            (selected == null || selected.contains(p.category)),
      )
      .toList();
  Json uploadBody({Set<int>? selected}) => {
    'name': name,
    'start': dayOf(month),
    'zone': zone,
    'accounts': accounts,
    'changes': [for (final p in changes(true, selected: selected)) p._review],
  };
}

extension BudgetSync on BookBridge {
  Future<BudgetReview> reviewBudget(String planId, String periodId) async {
    final owner = scope, api = server.session;
    final path = '/budget-plans/$planId';
    final detail = await api.exchange(path);
    final plan = detail['plan'] as Json;
    final accounts = (detail['accountIds'] as List).cast<String>().toList()
      ..sort();
    final zone = zones[book.zone];
    if (plan['id'] != planId ||
        plan['currencyCode'] != 'IDR' ||
        plan['type'] != 'category_caps' ||
        plan['cadence'] != 'months' ||
        plan['intervalN'] != 1 ||
        plan['zone'] != zone ||
        accounts.isEmpty) {
      throw const FormatException(
        'Pilih anggaran IDR satu bulan dengan zona yang sama seperti buku lokal.',
      );
    }
    final rules = (await db.rules(owner))
        .where((r) => accounts.contains(r.source))
        .toList();
    if (rules.length != accounts.length ||
        accounts.any(
          (id) =>
              !server.usable.any((a) => a['id'] == id) ||
              !rules.any((r) => r.source == id),
        )) {
      throw const FormatException(
        'Periksa pasangan rekening anggaran di Salin otomatis.',
      );
    }
    final view = await api.exchange('$path/periods/$periodId');
    final period = view['period'] as Json;
    final start = DateTime.parse(period['startDate']);
    final month = DateTime.utc(start.year, start.month);
    if (period['id'] != periodId ||
        period['startDate'] != dayOf(month) ||
        period['endDate'] != dayOf(DateTime.utc(start.year, start.month + 1))) {
      throw const FormatException('Periode harus satu bulan kalender penuh.');
    }
    final limits = await db.preferences();
    final pairs = <LimitPair>[];
    final lines = rowsOf(view['lines']);
    final mapping = incomingCategories;
    final used = <int>{};
    for (final row in lines) {
      final ids = row['categoryIds'] as List;
      final members = <int, String>{};
      for (final id in ids.cast<String>()) {
        final category = mapping[id];
        if (category != null &&
            category < 3 &&
            rules.every((r) => r.mapping[id] == category)) {
          members[category] = id;
        }
      }
      if (ids.isEmpty || members.length != ids.length) continue;
      final value = rupiah(row['assigned']);
      if (members.keys.any(used.contains) || value < 0 || value > maxValue) {
        throw const Refusal(409);
      }
      used.addAll(members.keys);
      final categories = members.keys.toList()..sort();
      pairs.add(
        LimitPair._(
          value,
          row['lineId'],
          row['name'],
          row['assignedSource'],
          Map.unmodifiable({
            for (final category in categories) category: members[category]!,
          }),
          Map.unmodifiable({
            for (final category in categories)
              category: limits[limitKey(month, category)] ?? 0,
          }),
        ),
      );
    }
    if (scope != owner || zones[book.zone] != zone) throw const Refusal(409);
    if (pairs.isEmpty) {
      throw const FormatException(
        'Tambahkan baris anggaran dengan kategori bawaan yang cocok.',
      );
    }
    pairs.sort((a, b) => a.category.compareTo(b.category));
    return BudgetReview._(
      owner,
      planId,
      plan['name'],
      periodId,
      zone,
      month,
      List.unmodifiable(pairs),
      List.unmodifiable(accounts),
      lines.length - pairs.length,
      {for (final r in rules) r.source: r.revision},
    );
  }

  Future<void> applyBudget(
    BudgetReview seen, {
    required bool upload,
    required bool Function() active,
    Set<int>? selected,
  }) async {
    final changes = seen.changes(upload, selected: selected);
    if (!active() ||
        scope != seen.scope ||
        changes.isEmpty ||
        (selected != null && changes.length != selected.length)) {
      throw const Refusal(409);
    }
    final current = await reviewBudget(seen.planId, seen.periodId);
    String stamp(BudgetReview r) => jsonEncode([
      r.scope,
      r.name,
      r.zone,
      r.month.toIso8601String(),
      r.accounts,
      r._rules,
      for (final pair in r.pairs)
        [pair._review, pair.localLimits.values.toList()],
    ]);
    if (stamp(seen) != stamp(current) || !active() || scope != seen.scope) {
      throw const Refusal(409);
    }
    if (upload) {
      final response = await server.session.request(
        '${seen.base}/review-limits',
        method: 'PUT',
        body: seen.uploadBody(selected: {for (final p in changes) p.category}),
      ) as Json;
      final lines = rowsOf(response['lines']);
      if (scope != seen.scope ||
          response['period']['id'] != seen.periodId ||
          changes.any(
            (p) => !lines.any(
              (r) =>
                  r['lineId'] == p.id &&
                  r['assigned'] == p.local &&
                  r['assignedSource'] == 'override',
            ),
          )) {
        throw const Refusal(502);
      }
    } else {
      await db.transaction(() async {
        final prefs = await db.preferences();
        final rules = await db.rules(seen.scope);
        if (!active() ||
            scope != seen.scope ||
            zones[book.zone] != seen.zone ||
            !seen._rules.entries.every(
              (e) =>
                  rules.any((r) => r.source == e.key && r.revision == e.value),
            ) ||
            changes.any(
              (p) => (prefs[limitKey(seen.month, p.category)] ?? 0) != p.local,
            )) {
          throw const Refusal(409);
        }
        for (final p in changes) {
          await db.configure(limitKey(seen.month, p.category), p.remote);
        }
      });
    }
  }
}
