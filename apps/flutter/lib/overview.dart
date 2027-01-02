part of 'server.dart';

extension _ServerOverview on _ServerPageState {
  Future<void> showOverview() async {
    final current = await ServerBook.load(api);
    final data = await ServerOverview.load(current);
    if (!mounted || hidden) return;
    final points = data.points;
    final last = points.lastOrNull;
    final peak = points.fold<int>(1, (n, e) {
      final magnitude = reportCents(e['netWorth']).abs();
      return n > magnitude ? n : magnitude;
    });
    Widget card(String title, IconData icon, List<Widget> children) => Padding(
      padding: const EdgeInsets.only(top: 12),
      child: group(
        [
          gap(8),
          Row(
            children: [
              Icon(icon, size: 17, color: corn),
              gap(9),
              Expanded(child: txt(title, 14, white, 650)),
            ],
          ),
          gap(10),
          ...children,
          gap(8),
        ],
        color: raised,
        pad: 12,
      ),
    );
    Widget item(String name, String when, int? value) => Padding(
      padding: const EdgeInsets.symmetric(vertical: 6),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          txt(name, 14),
          gap(3),
          Row(
            children: [
              Expanded(child: txt(when, 12, muted)),
              gap(6),
              Flexible(
                child: figure(
                  value == null ? '—' : rp(value),
                  14,
                  value != null && value > 0 ? mint : white,
                ),
              ),
            ],
          ),
        ],
      ),
    );
    await sheet<void>(
      context,
      'Ringkasan server',
      (c) => [
        txt(
          'Buku IDR · ${zones[current.zone]} · Saldo perangkat terpisah',
          12,
          muted,
        ),
        if (data.degraded)
          txt(
            'Sebagian acuan harga tidak tersedia. Nilai aset dan kekayaan mungkin belum lengkap.',
            13,
            lemon,
          ),
        card('Kekayaan bersih', LucideIcons.chart_column, [
          if (last == null)
            txt('Belum ada riwayat.', 13, muted)
          else ...[
            figure(reportRupiah(reportCents(last['netWorth'])), 24, mint),
            txt('Per ${last['date']}', 12, muted),
            gap(10),
            for (final point in points.reversed) ...[
              Row(
                children: [
                  txt(dateLabel(DateTime.parse(point['date'])), 11, muted),
                  gap(6),
                  Expanded(
                    child: Align(
                      alignment: Alignment.centerRight,
                      child: figure(
                        reportRupiah(reportCents(point['netWorth'])),
                        13,
                      ),
                    ),
                  ),
                ],
              ),
              gap(4),
              ExcludeSemantics(
                child: LinearProgressIndicator(
                  value: reportCents(point['netWorth']).abs() / peak,
                  color: reportCents(point['netWorth']) < 0 ? red : corn,
                  backgroundColor: panel,
                ),
              ),
              gap(8),
            ],
          ],
        ]),
        card('Aset dan kewajiban', LucideIcons.wallet, [
          if (last == null)
            txt('Belum ada riwayat.', 13, muted)
          else ...[
            info('Aset', reportRupiah(reportCents(last['assetsTotal']))),
            info(
              'Kewajiban',
              reportRupiah(reportCents(last['liabilitiesTotal'])),
            ),
            txt('Nilai bertanda mengikuti laporan server.', 12, muted),
          ],
        ]),
        card('Rekening tunai', LucideIcons.banknote, [
          if (data.cash.isEmpty)
            txt('Belum ada rekening tunai yang dihitung.', 13, muted)
          else ...[
            figure(rp(data.cashTotal), 20),
            for (final a in data.cash)
              item(a['name'], 'Tunai', rupiah(a['currentBalance'])),
          ],
        ]),
        card('Rencana', LucideIcons.book_open, [
          txt(
            'Maksimal lima dari halaman pertama. Belum masuk saldo.',
            12,
            muted,
          ),
          if (data.planned.isEmpty)
            txt('Tidak ada rencana pribadi di halaman ini.'),
          for (final r in data.planned)
            item(
              r['note'] ?? 'Rencana',
              dateLabel(localTime(DateTime.parse(r['time']), current.zone)),
              rupiah(r['amount']) *
                  (r['transactionType'] == 'expense' ? -1 : 1),
            ),
        ]),
        card('Tagihan aktif', LucideIcons.target, [
          txt('Maksimal lima tanggal jatuh tempo terdekat.', 12, muted),
          if (data.bills.isEmpty) txt('Belum ada tagihan terjadwal.'),
          if (data.bills.isNotEmpty)
            BookDay(
              zone: current.zone,
              clock: widget.clock,
              builder: (day) => Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [for (final b in data.bills) billLine(b, day)],
              ),
            ),
        ]),
        gap(12),
        LajurAction('Tutup', () => Navigator.pop(c)),
      ],
    );
  }
}
