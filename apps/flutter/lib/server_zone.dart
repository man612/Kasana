part of 'server.dart';

extension _ServerZone on _ServerPageState {
  Widget zoneButton() => button(
    'Zona buku server, ${zones[book.zone]}',
    () => pick(chooseServerZone),
    Container(
      decoration: fill(raised),
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 9),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          const Icon(LucideIcons.clock_3, color: corn, size: 16),
          gap(7),
          txt(zones[book.zone], 13, white, 620),
          gap(5),
          const Icon(LucideIcons.chevron_down, color: muted, size: 14),
        ],
      ),
    ),
    id: 'server-zone',
  );

  Future<void> chooseServerZone() async {
    final generation = _generation;
    final initial = book;
    final stamp = widget.clock();
    final selected = await sheet<int>(
      context,
      'Zona buku server',
      (c) => [
        txt(
          'Berlaku di semua perangkat untuk akun ini. Zona buku lokal tetap.',
          14,
          muted,
        ),
        gap(16),
        group(
          [
            for (final (i, zone) in zones.indexed)
              Builder(
                builder: (context) {
                  final time = localTime(stamp, i);
                  final current = i == initial.zone;
                  final date = '${dateLabel(time)} · ${timeLabel(time)}';
                  return button(
                    '$zone, UTC+${7 + i}, $date',
                    () => Navigator.pop(c, i),
                    Container(
                      decoration: fill(current ? raised : panel, 18),
                      padding: const EdgeInsets.symmetric(
                        vertical: 13,
                        horizontal: 14,
                      ),
                      child: Row(
                        children: [
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Row(
                                  children: [
                                    txt(zone, 16, white, 650),
                                    gap(8),
                                    txt('UTC+${7 + i}', 13, muted),
                                  ],
                                ),
                                gap(4),
                                txt(date, 14, muted),
                              ],
                            ),
                          ),
                          if (current)
                            const Icon(
                              LucideIcons.check,
                              color: mint,
                              size: 20,
                            ),
                        ],
                      ),
                    ),
                    selected: current,
                    id: 'zone-$zone',
                  );
                },
              ),
          ],
          pad: 5,
          color: panel,
        ),
        gap(10),
        txt('Tanggal dan jam saat pilihan dibuka.', 13, muted),
      ],
    );
    if (selected == null ||
        selected == initial.zone ||
        !mounted ||
        !active(generation)) {
      return;
    }
    if (!await _review(context, 'Ganti zona server?', [
          group([
            info('Saat ini', zones[initial.zone]),
            info('Zona baru', zones[selected], ink: mint),
          ], color: raised),
          gap(14),
          txt(
            'Tanggal transaksi dan isi laporan per bulan bisa berubah. Saldo, waktu transaksi asli, dan tanggal jatuh tempo tetap.',
            14,
            muted,
          ),
        ], action: 'Simpan zona') ||
        !active(generation)) {
      return;
    }
    await changeView(() async {
      offset = 0;
      try {
        await initial.changeZone(selected);
        notice = 'Zona buku server disimpan.';
      } on Refusal catch (error) {
        if (error.status == 409) {
          notice =
              'Zona sudah berubah. Periksa pilihan terbaru sebelum mengganti.';
        } else if (const {0, 408, 502, 503, 504}.contains(error.status)) {
          notice =
              'Hasil penyimpanan belum pasti. Periksa zona yang dimuat ulang.';
        } else {
          rethrow;
        }
      }
    });
  }
}
