part of 'server.dart';

extension _ImportHistoryScreen on _ServerPageState {
  Future<void> showImportHistory() async {
    final generation = _generation;
    final history = ImportHistory(book);
    final pages = [0];
    try {
      while (active(generation)) {
        final page = await history.page(pages.last);
        if (!mounted || !active(generation)) return;
        final choice = await sheet<int>(
          context,
          'Riwayat impor Flutter',
          (c) => [
            if (page.items.isEmpty)
              txt('Belum ada mutasi impor yang dapat dibuka.', 13, muted),
            for (final (index, batch) in page.items.indexed)
              ListTile(
                contentPadding: EdgeInsets.zero,
                title: txt(batch.account, 15, white, 650),
                subtitle: txt(
                  '${dateLabel(batch.date)} · ${batch.count} dari ${batch.originalCount} mutasi',
                  13,
                  muted,
                ),
                trailing: const Icon(LucideIcons.chevron_right, size: 16),
                onTap: () => Navigator.pop(c, index),
              ),
            if (page.next != null || pages.length > 1)
              Wrap(
                children: [
                  if (pages.length > 1)
                    TextButton(
                      onPressed: () => Navigator.pop(c, -1),
                      child: const Text('Sebelumnya'),
                    ),
                  if (page.next != null)
                    TextButton(
                      onPressed: () => Navigator.pop(c, -2),
                      child: const Text('Berikutnya'),
                    ),
                ],
              ),
          ],
        );
        if (choice == null || !mounted || !active(generation)) return;
        if (choice == -1) {
          pages.removeLast();
        } else if (choice == -2) {
          pages.add(page.next!);
        } else {
          final batch = page.items[choice];
          final entries = await history.entries(batch);
          if (!mounted || !active(generation)) return;
          final net = entries.fold(0, (total, row) => total + row.cents);
          final command = pending.isEmpty
              ? history.trash(batch, entries)
              : null;
          final trash = await sheet<bool>(
            context,
            batch.account,
            (c) => [
              group(
                [
                  txt('Arus bersih tercatat', 13, muted),
                  figure(reportRupiah(net), 28),
                  gap(6),
                  info(
                    'Dicatat · ${zones[book.zone]}',
                    dateLabel(batch.date),
                    inset: 5,
                  ),
                  info(
                    'Tersedia',
                    '${entries.length} dari ${batch.originalCount} mutasi',
                    inset: 5,
                  ),
                ],
                color: raised,
                pad: 12,
              ),
              for (final row in entries) ...[
                const Divider(),
                ListTile(
                  contentPadding: EdgeInsets.zero,
                  title: txt(row.note.isEmpty ? 'Mutasi impor' : row.note, 14),
                  subtitle: txt(dateLabel(row.date), 12, muted),
                  trailing: txt(reportRupiah(row.cents), 13, white, 650),
                ),
              ],
              if (command != null) ...[
                gap(10),
                TextButton(
                  onPressed: () => Navigator.pop(c, true),
                  child: const Text('Pindah kelompok ke Sampah'),
                ),
              ],
            ],
          );
          if (trash == true &&
              command != null &&
              mounted &&
              active(generation)) {
            final balance = command['body']['accounts'][0]['balance'] as int;
            final confirmed = await _review(
              context,
              'Periksa pemindahan impor',
              [
                info('Rekening', batch.account),
                info('Mutasi ke Sampah', '${entries.length}'),
                info('Saldo sekarang', rp(balance)),
                info('Saldo setelahnya', rp(balance - net ~/ 100)),
                txt('Mutasi dapat dipulihkan dari Sampah.', 13, muted),
              ],
              action: 'Pindahkan ke Sampah',
            );
            if (!mounted || !active(generation)) return;
            if (!confirmed) continue;
            await run(() async {
              await history.book.submit(command);
              notice = 'Kelompok impor dipindahkan ke Sampah.';
            });
            return;
          }
        }
      }
    } catch (e) {
      if (active(generation)) warn(explain(e));
    }
  }
}
