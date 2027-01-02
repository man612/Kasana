part of 'server.dart';

extension _ServerSavingsGoal on _ServerPageState {
  Future<void> createSavingsGoal() async {
    final generation = _generation;
    final owner = api.owner;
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
    final held = heldGoalShares(rowsOf(await api.request('/goals')));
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
    final fields = await _form(context, 'Tambah target tabungan', {
      'name': _Field(
        'Nama',
        validate: (value) =>
            value.length > 100 ? 'Nama maksimal 100 karakter.' : null,
      ),
      'amount': const _Field('Target (Rp)', numeric: true),
      for (final MapEntry(key: id, value: capacity) in free.entries)
        'share-$id': _Field(
          '${eligible[id]} (maks. ${goalPercentText(capacity)}%)',
          optional: true,
          keyboard: const TextInputType.numberWithOptions(decimal: true),
          initial: free.length == 1 ? goalPercentText(capacity) : '',
          validate: (value) {
            if (value.isEmpty) return null;
            final share = parseGoalPercent(value);
            return share == null || share > capacity
                ? 'Isi hingga ${goalPercentText(capacity)}% dengan maksimal dua desimal.'
                : null;
          },
        ),
    }, hint: 'Isi persentase pada rekening yang ingin dipakai.');
    if (fields == null || !mounted || !active(generation)) return;
    final accounts = {
      for (final id in free.keys) id: ?parseGoalPercent(fields['share-$id']!),
    };
    if (accounts.isEmpty) {
      return warn('Isi persentase setidaknya satu rekening.');
    }
    final amount = int.parse(fields['amount']!);
    if (!await _review(context, 'Periksa target tabungan', [
          info('Nama', fields['name']!),
          info('Target', rp(amount)),
          for (final MapEntry(key: id, value: value) in accounts.entries)
            info(eligible[id]!, '${goalPercentText(value)}%'),
        ]) ||
        !mounted ||
        !active(generation) ||
        api.owner.scope != owner.scope) {
      return;
    }
    await run(() async {
      try {
        await api.exchange(
          '/goals',
          body: {
            'name': fields['name'],
            'currencyCode': 'IDR',
            'targetAmount': amount,
            'accounts': [
              for (final MapEntry(key: id, value: value) in accounts.entries)
                {'accountId': id, 'sharePercent': value / 100},
            ],
          },
        );
        notice = 'Target tabungan tersimpan.';
      } on Refusal catch (error) {
        if (error.status != 409) rethrow;
        notice = 'Alokasi rekening berubah. Buka kembali target untuk memeriksa jatah.';
      }
    });
  }

  Future<void> showSavingsGoal(String path, int generation) async {
    final goal = await api.exchange(path);
    if (!mounted || !active(generation)) return;
    if (goal['currencyCode'] != 'IDR') throw const Refusal(502);
    final target = reportCents(goal['targetAmount']);
    final current = goalCurrentCents(goal);
    final months = goalHistory(goal);
    final allocations = rowsOf(goal['accounts'] ?? const []);
    await sheet<void>(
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
  }
}
