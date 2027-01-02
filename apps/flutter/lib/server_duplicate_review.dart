part of 'server.dart';

extension _ServerDuplicates on _ServerPageState {
  Future<void> compareServerDuplicate(Json base) async {
    final generation = _generation;
    final current = book;
    final source = base['accountId'] as String;
    final day = current.duplicateDay(base);
    final amount = rupiah(base['amount']);
    String name(Json row) => (row['note'] as String?)?.trim().isNotEmpty == true
        ? row['note']
        : 'Tanpa catatan';
    String time(Json row) =>
        '${timeLabel(localTime(DateTime.parse(row['time']), current.zone))} ${zones[current.zone]}';
    try {
      for (var offset = 0; active(generation); offset += pageSize) {
        final page = await current.journal(
          bank: source,
          day: day,
          search: '$amount',
          offset: offset,
        );
        if (!mounted || !active(generation)) return;
        final candidates = page.where(
          (row) => current.matchesDuplicate(base, row),
        );
        final other = await sheet<Json>(
          context,
          'Catatan serupa',
          (c) => [
            info('Rekening', sources[source]!),
            info('Tanggal · ${zones[current.zone]}', dateLabel(day)),
            info(
              base['transactionType'] == 'expense'
                  ? 'Pengeluaran'
                  : 'Pemasukan',
              rp(amount),
            ),
            if (candidates.isEmpty)
              txt('Belum ada catatan yang cocok pada halaman ini.', 13, muted),
            for (final row in candidates)
              ListTile(
                contentPadding: EdgeInsets.zero,
                title: txt(name(row), 14),
                subtitle: txt(time(row), 12, muted),
                trailing: const Icon(LucideIcons.chevron_right, size: 16),
                onTap: () => Navigator.pop(c, row),
              ),
            if (page.length == pageSize)
              TextButton(
                onPressed: () => Navigator.pop(c, <String, dynamic>{}),
                child: const Text('Berikutnya'),
              ),
          ],
        );
        if (other == null || !mounted || !active(generation)) return;
        if (other.isEmpty) continue;
        final keep = await sheet<Json>(
          context,
          'Bandingkan dua catatan',
          (c) => [
            txt('Pilih catatan yang ingin dipertahankan.', 13, muted),
            for (final (label, row) in [
              ('Pilihan awal', base),
              ('Pembanding', other),
            ]) ...[
              gap(10),
              group(
                [
                  txt(label, 12, muted),
                  txt(name(row), 15, white, 650),
                  info('Waktu', time(row), inset: 5),
                  TextButton(
                    onPressed: () => Navigator.pop(c, row),
                    child: Text('Pertahankan ${label.toLowerCase()}'),
                  ),
                ],
                color: raised,
                pad: 12,
              ),
            ],
          ],
        );
        if (keep == null || !mounted || !active(generation)) return;
        final remove = keep['id'] == base['id'] ? other : base;
        final balance = rupiah(current.account(source)['currentBalance']);
        await submit(
          current.removeDuplicate(keep, remove),
          'Periksa pemindahan catatan',
          [
            info('Dipertahankan', name(keep)),
            info('Pindah ke Sampah', name(remove)),
            info(
              'Saldo setelahnya',
              rp(
                balance +
                    (base['transactionType'] == 'expense' ? amount : -amount),
              ),
            ),
            txt('Catatan bisa dipulihkan dari Sampah buku server.', 13, muted),
          ],
        );
        return;
      }
    } catch (e) {
      if (active(generation)) warn(explain(e));
    }
  }
}
