part of 'server.dart';

extension _ServerSavingsGoal on _ServerPageState {
  Future<void> showSavingsGoal(String path, int generation) async {
    final goal = await api.exchange(path);
    if (!mounted || !active(generation)) return;
    if (goal['currencyCode'] != 'IDR') throw const Refusal(502);
    final target = reportCents(goal['targetAmount']);
    final current = goalCurrentCents(goal);
    final months = goalHistory(goal);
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
