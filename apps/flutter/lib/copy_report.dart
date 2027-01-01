part of 'server.dart';

extension _CopyReportPanel on _ServerPageState {
  Widget reportRow(CopyReport report) {
    final changed = report.changes.length;
    final missing = report.unavailable.length;
    final title = changed > 0
        ? '$changed salinan berbeda'
        : missing > 0
        ? '$missing salinan belum terverifikasi'
        : '${report.same} salinan cocok';
    return menuRow(
      title,
      changed + missing > 0 ? LucideIcons.arrow_left_right : LucideIcons.check,
      () => pick(() => showCopies(report)),
    );
  }

  Widget _count(String label, int count, IconData icon, Color ink) => Expanded(
    child: Column(
      children: [
        Icon(icon, color: ink, size: 19),
        gap(6),
        txt('$count', 19, white, 660),
        gap(2),
        txt(label, 13, muted),
      ],
    ),
  );

  Future<void> showCopies(CopyReport report) async {
    final local = bridge!.book;
    final changed = report.changes;
    final unavailable = report.unavailable;
    final count = changed.length + unavailable.length;
    var start = 0;
    const size = 10;
    while (mounted && !hidden && identical(report, copyReport)) {
      final choice = await sheet<int>(
        context,
        'Salinan di perangkat',
        (c) => [
          txt('Pemasukan dan pengeluaran tertaut · semua periode', 13, muted),
          gap(12),
          Container(
            decoration: fill(raised, 20),
            padding: const EdgeInsets.symmetric(vertical: 14),
            child: Row(
              children: [
                _count('Cocok', report.same, LucideIcons.check, mint),
                _count(
                  'Berbeda',
                  changed.length,
                  LucideIcons.arrow_left_right,
                  lemon,
                ),
                _count('Terbatas', unavailable.length, LucideIcons.lock, muted),
              ],
            ),
          ),
          gap(16),
          if (changed.isNotEmpty)
            txt('Pilih transaksi untuk meninjau koreksi.', 14, white, 580)
          else if (unavailable.isEmpty)
            txt('Semua nominal dan catatan cocok.', 14, white, 580),
          if (unavailable.isNotEmpty) ...[
            gap(8),
            txt(
              'Salinan terbatas belum bisa diverifikasi. Data lokal tetap disimpan.',
              13,
              lemon,
            ),
          ],
          for (var i = start; i < count && i < start + size; i++)
            if (i < changed.length)
              ListTile(
                contentPadding: EdgeInsets.zero,
                onTap: () => Navigator.pop(c, i),
                title: txt(changed[i].old.title, 15, white, 620),
                subtitle: txt(
                  '${local.date(changed[i].old)} · ${local.banks[changed[i].old.bank]}\n${changed[i].old.value == changed[i].value ? 'Catatan berubah' : '${changed[i].old.signed} → ${rp(changed[i].value)}'}',
                  13,
                  muted,
                ),
                trailing: const Icon(
                  LucideIcons.chevron_right,
                  color: corn,
                  size: 20,
                ),
              )
            else
              ListTile(
                contentPadding: EdgeInsets.zero,
                title: txt(unavailable[i - changed.length].title, 15),
                subtitle: txt(
                  '${local.date(unavailable[i - changed.length])} · Terbatas',
                  13,
                  lemon,
                ),
              ),
          if (count > size)
            Wrap(
              alignment: WrapAlignment.spaceBetween,
              children: [
                if (start > 0)
                  TextButton(
                    onPressed: () => Navigator.pop(c, -1),
                    child: const Text('Sebelumnya'),
                  ),
                if (start + size < count)
                  TextButton(
                    onPressed: () => Navigator.pop(c, -2),
                    child: const Text('Berikutnya'),
                  ),
              ],
            ),
        ],
      );
      if (choice == null ||
          !mounted ||
          hidden ||
          !identical(report, copyReport)) {
        return;
      }
      if (choice >= 0) {
        await reviewCopy(changed[choice]);
        return;
      }
      start += choice == -1 ? -size : size;
    }
  }
}
