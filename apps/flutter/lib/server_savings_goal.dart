part of 'server.dart';

extension _ServerSavingsGoal on _ServerPageState {
  Future<void> saveSavingsGoal({Json? existing}) async {
    final generation = _generation;
    final owner = api.owner;
    final goalId = existing?['id'] as String?;
    final prior = {
      for (final a in rowsOf(existing?['accounts'] ?? const []))
        a['accountId'] as String: reportCents(a['sharePercent']),
    };
    final eligible = {
      for (final a in book.accounts)
        if (a['type'] == 'system' &&
            const {
              'general',
              'cash',
              'current-account',
              'saving',
              'investment',
              'crypto',
            }.contains(a['accountCategory']))
          a['id'] as String: a['name'] as String,
    };
    if (eligible.isEmpty) return warn('Perlu rekening IDR aktif untuk target.');
    final held = heldGoalShares(
      rowsOf(await api.request('/goals')),
      except: goalId,
    );
    if (!mounted || !active(generation) || api.owner.scope != owner.scope) {
      return;
    }
    final free = {
      for (final id in eligible.keys)
        if ((held[id] ?? 0) < goalPercentLimit)
          id: goalPercentLimit - (held[id] ?? 0),
    };
    if (free.isEmpty) {
      return warn('Seluruh persentase rekening sudah teralokasi.');
    }
    final fields = await _form(
      context,
      existing == null ? 'Tambah target tabungan' : 'Ubah pembagian rekening',
      {
        if (existing == null) ...{
          'name': _Field(
            'Nama',
            validate: (value) =>
                value.length > 100 ? 'Nama maksimal 100 karakter.' : null,
          ),
          'amount': const _Field('Target (Rp)', numeric: true),
        },
        for (final MapEntry(key: id, value: capacity) in free.entries)
          'share-$id': _Field(
            '${eligible[id]} (maks. ${goalPercentText(capacity)}%)',
            optional: true,
            keyboard: const TextInputType.numberWithOptions(decimal: true),
            initial: prior.containsKey(id)
                ? goalPercentText(prior[id]!)
                : existing == null && free.length == 1
                ? goalPercentText(capacity)
                : '',
            validate: (value) {
              if (value.isEmpty) return null;
              final share = parseGoalPercent(value);
              return share == null || share > capacity
                  ? 'Isi hingga ${goalPercentText(capacity)}% dengan maksimal dua desimal.'
                  : null;
            },
          ),
      },
      hint: 'Isi persentase pada rekening yang ingin dipakai.',
    );
    if (fields == null || !mounted || !active(generation)) return;
    final accounts = {
      for (final id in free.keys) id: ?parseGoalPercent(fields['share-$id']!),
    };
    if (accounts.isEmpty) {
      return warn('Isi persentase setidaknya satu rekening.');
    }
    final ids = {...prior.keys, ...accounts.keys};
    final changed = ids.where((id) => accounts[id] != prior[id]);
    if (changed.isEmpty) return warn('Pembagian rekening belum diubah.');
    final amount = existing == null ? int.parse(fields['amount']!) : null;
    if (!await _review(
          context,
          existing == null
              ? 'Periksa target tabungan'
              : 'Periksa pembagian rekening',
          [
            info('Nama', existing?['name'] ?? fields['name']!),
            info(
              'Target',
              amount != null
                  ? rp(amount)
                  : reportRupiah(reportCents(existing!['targetAmount'])),
            ),
            for (final id in changed)
              info(
                eligible[id] ?? 'Rekening tidak aktif',
                existing == null
                    ? '${goalPercentText(accounts[id]!)}%'
                    : '${goalPercentText(prior[id] ?? 0)}% → ${goalPercentText(accounts[id] ?? 0)}%',
              ),
          ],
        ) ||
        !mounted ||
        !active(generation) ||
        api.owner.scope != owner.scope) {
      return;
    }
    await run(() async {
      try {
        final result = await api.request(
          goalId == null ? '/goals' : '/goals/$goalId',
          method: goalId == null ? 'POST' : 'PATCH',
          body: {
            if (existing == null) ...{
              'name': fields['name'],
              'currencyCode': 'IDR',
              'targetAmount': amount,
            } else
              'shareReview': {
                'updatedAt': existing['updatedAt'],
                'before': _goalShares(prior),
              },
            'accounts': _goalShares(accounts),
          },
        );
        if (result is! Json || result['id'] is! String) {
          throw const Refusal(502);
        }
        notice = existing == null
            ? 'Target tabungan tersimpan.'
            : 'Pembagian rekening tersimpan.';
      } on Refusal catch (error) {
        if (error.status != 409) rethrow;
        notice = 'Alokasi rekening berubah. Buka kembali target untuk memeriksa jatah.';
      }
    });
  }

  List<Json> _goalShares(Map<String, int> accounts) => [
    for (final MapEntry(key: id, value: value) in accounts.entries)
      {'accountId': id, 'sharePercent': value / 100},
  ];

  Future<void> showSavingsGoal(String path, int generation) async {
    final goal = await api.exchange(path);
    if (!mounted || !active(generation)) return;
    if (goal['currencyCode'] != 'IDR') throw const Refusal(502);
    final target = reportCents(goal['targetAmount']);
    final current = goalCurrentCents(goal);
    final months = goalHistory(goal);
    final allocations = rowsOf(goal['accounts'] ?? const []);
    final editable =
        const {'active', 'paused'}.contains(goal['status']) &&
        goal['updatedAt'] is String &&
        goal['id'] is String &&
        allocations.every((a) => a['sharePercent'] is num);
    final action = await sheet<String>(
      context,
      goal['name'],
      (c) => [
        group(
          [
            txt('Saldo teralokasi saat ini', 13, muted),
            figure(current == null ? '—' : reportRupiah(current), 27),
            info('Target', reportRupiah(target), inset: 5),
            if (current != null)
              info(
                'Sisa target',
                reportRupiah(current < target ? target - current : 0),
                inset: 5,
              ),
          ],
          color: raised,
          pad: 12,
        ),
        if (allocations.isNotEmpty) ...[
          gap(14),
          txt('Pembagian rekening', 15, white, 650),
          for (final allocation in allocations)
            info(
              book.accounts
                      .where((a) => a['id'] == allocation['accountId'])
                      .firstOrNull?['name'] ??
                  'Rekening tidak aktif',
              switch (allocation['sharePercent']) {
                final num percent =>
                  '${goalPercentText(reportCents(percent))}%',
                _ => reportRupiah(reportCents(allocation['fixedAmount'])),
              },
              inset: 6,
            ),
        ],
        if (editable)
          TextButton(
            onPressed: () => Navigator.pop(c, 'edit'),
            child: const Text('Ubah pembagian'),
          ),
        TextButton(
          onPressed: () => Navigator.pop(c, 'history'),
          child: const Text('Riwayat pembagian'),
        ),
        gap(16),
        txt('Riwayat akhir bulan', 15, white, 650),
        gap(6),
        if (months.isEmpty)
          txt('Riwayat akhir bulan belum tersedia.', 13, muted)
        else ...[
          txt(
            'Saldo akhir bulan server dihitung dengan pembagian rekening saat ini.',
            13,
            muted,
          ),
          gap(5),
          for (final month in months)
            ListTile(
              contentPadding: EdgeInsets.zero,
              title: txt(dateLabel(month.end), 14),
              subtitle: switch (month.change) {
                null => null,
                0 => txt('Tetap', 12, muted),
                final change => txt(
                  '${change > 0 ? 'Naik' : 'Turun'} ${reportRupiah(change.abs())}',
                  12,
                  muted,
                ),
              },
              trailing: SizedBox(
                width: 104,
                child: Align(
                  alignment: Alignment.centerRight,
                  child: figure(reportRupiah(month.cents), 14),
                ),
              ),
            ),
        ],
      ],
    );
    if (action == null || !mounted || !active(generation)) return;
    if (action == 'history') {
      return showGoalShareHistory(path, generation);
    }
    await saveSavingsGoal(existing: goal);
  }

  Future<void> showGoalShareHistory(String path, int generation) async {
    final cursors = <String?>[null];
    final zone = book.zone;
    while (active(generation)) {
      final cursor = cursors.last;
      final page = await api.exchange(
        '$path/share-changes${cursor == null ? '' : '?cursor=$cursor'}',
      );
      if (!mounted || !active(generation)) return;
      final changes = rowsOf(page['changes']);
      final next = page['next'] as String?;
      final older = await sheet<bool>(
        context,
        'Riwayat pembagian',
        (c) => [
          if (changes.isEmpty)
            txt('Belum ada perubahan yang tercatat.', 13, muted),
          for (final change in changes) goalShareChange(change, zone),
          if (cursors.length > 1)
            TextButton(
              onPressed: () => Navigator.pop(c, false),
              child: const Text('Lebih baru'),
            ),
          if (next != null)
            TextButton(
              onPressed: () => Navigator.pop(c, true),
              child: const Text('Lebih lama'),
            ),
        ],
      );
      if (older == null) return;
      if (older) {
        cursors.add(next!);
      } else {
        cursors.removeLast();
      }
    }
  }

  Widget goalShareChange(Json change, int zone) {
    final date = localTime(DateTime.parse(change['changedAt']), zone);
    final before = {
      for (final a in rowsOf(change['before'])) a['accountId']: a,
    };
    final after = {for (final a in rowsOf(change['after'])) a['accountId']: a};
    return Padding(
      padding: const EdgeInsets.only(bottom: 8),
      child: group(
        [
          txt(
            '${dateLabel(date)} · ${timeLabel(date)} ${zones[zone]}',
            13,
            white,
            630,
          ),
          for (final id in {...before.keys, ...after.keys})
            if (before[id]?['sharePercent'] != after[id]?['sharePercent'])
              info(
                after[id]?['accountName'] ??
                    before[id]?['accountName'] ??
                    'Rekening tidak aktif',
                '${goalPercentText(reportCents(before[id]?['sharePercent'] ?? 0))}%'
                ' → ${goalPercentText(reportCents(after[id]?['sharePercent'] ?? 0))}%',
                inset: 6,
              ),
        ],
        color: raised,
        pad: 12,
      ),
    );
  }
}
