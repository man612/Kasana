part of 'server.dart';

String _billDate(String? day) =>
    day == null ? 'Tanpa jadwal' : dateLabel(DateTime.parse(day));

extension _Bills on _ServerPageState {
  Future<void> bill(Json row) async {
    final period = row['currentPeriod'];
    final id = row['accountId'];
    final payable =
        billCheck == null &&
        period != null &&
        sources.containsKey(id) &&
        row['expectedAmount'] != null &&
        row['expectedCurrencyCode'] == 'IDR' &&
        row['autoRecord'] == false &&
        row['transactionType'] == 'expense';
    final action = await sheet<String>(
      context,
      row['name'],
      (c) => [
        if (period != null) ...[
          txt(
            period['status'] == 'overdue' ? 'Lewat jatuh tempo' : 'Jatuh tempo',
            13,
            period['status'] == 'overdue' ? lemon : muted,
          ),
          txt(_billDate(period['dueDate']), 22, white, 650),
        ],
        if (row['expectedAmount'] != null)
          info('Tagihan', rp(rupiah(row['expectedAmount']))),
        if (sources.containsKey(id)) info('Rekening', sources[id]!),
        info('Frekuensi', billFrequencies[row['frequency']] ?? 'Lainnya'),
        if (billCheck != null)
          txt('Periksa hasil tagihan sebelumnya di Buku server.', 13, lemon),
        if (payable) LajurAction('Bayar', () => Navigator.pop(c, 'Bayar')),
        for (final label in [
          'Riwayat periode',
          if (payable) 'Lewati',
          if (billCheck == null) 'Hentikan',
        ])
          TextButton(
            onPressed: () => Navigator.pop(c, label),
            child: Text(label),
          ),
      ],
    );
    if (action == null || !mounted || hidden) return;
    if (action == 'Riwayat periode') return periods(row);
    final pay = action == 'Bayar';
    if (!await _review(context, action, [
      info('Tagihan', row['name']),
      if (period != null) info('Jatuh tempo', _billDate(period['dueDate'])),
      if (pay) ...[
        info('Rekening', sources[id]!),
        info('Nominal', rp(rupiah(row['expectedAmount']))),
        info(
          'Saldo akhir',
          rp(
            rupiah(book.account(id)['currentBalance']) -
                rupiah(row['expectedAmount']),
          ),
        ),
        txt(
          'Catat pengeluaran di buku server. Tidak ada transfer ke penyedia layanan.',
          13,
          muted,
        ),
      ] else
        txt(
          action == 'Lewati'
              ? 'Lewati satu periode tanpa mencatat pengeluaran.'
              : 'Nonaktifkan jadwal tagihan ini. Riwayat transaksi tetap tersimpan.',
          13,
          muted,
        ),
    ], action: action)) {
      return;
    }
    await run(() async {
      if (action == 'Hentikan') {
        await api.request(
          "/subscriptions/${row['id']}/toggle-active",
          method: 'PATCH',
          body: {'isActive': false},
        );
        return;
      }
      await BillCheck.submit(book, row, pay: pay);
      notice = pay
          ? 'Pembayaran tercatat di buku server.'
          : 'Periode dilewati.';
    });
  }

  Future<void> periods(Json row) async {
    int start = 0;
    while (mounted && !hidden) {
      final page = await billHistory(api, row['id'], start);
      if (!mounted || hidden) return;
      final next = await sheet<int>(
        context,
        'Riwayat periode',
        (c) => [
          txt(row['name'], 16, white, 650),
          if (page.periods.isEmpty) txt('Tidak ada periode di halaman ini.'),
          for (final p in page.periods) ...[
            gap(14),
            txt(_billDate(p['dueDate']), 14, white, 650),
            txt(
              switch (p['status']) {
                'paid' when p['transactionInTrash'] == true =>
                  'Transaksi di sampah',
                'paid' when p['transactionId'] == null =>
                  'Ditandai lunas tanpa transaksi',
                'paid' => 'Lunas',
                'skipped' => 'Dilewati',
                'upcoming' => 'Belum dibayar',
                'overdue' => 'Lewat jatuh tempo',
                _ => 'Status belum diketahui',
              },
              14,
              p['transactionInTrash'] == true || p['status'] == 'overdue'
                  ? lemon
                  : muted,
            ),
          ],
          gap(12),
          if (start > 0)
            TextButton(
              onPressed: () => Navigator.pop(c, start - billPageSize),
              child: const Text('Lebih baru'),
            ),
          if (start + page.periods.length < page.total &&
              page.periods.isNotEmpty)
            TextButton(
              onPressed: () => Navigator.pop(c, start + billPageSize),
              child: const Text('Lebih lama'),
            ),
        ],
      );
      if (next == null) return;
      start = next;
    }
  }

  Future<void> checkBill() async {
    final check = billCheck!;
    final result = await check.inspect(api);
    if (!mounted || hidden) return;
    if (!await _review(context, 'Hasil tagihan', [
      if (result.name != null) info('Tagihan', result.name!),
      info('Jatuh tempo', _billDate(check.due)),
      info('Tindakan', check.pay ? 'Bayar' : 'Lewati'),
      if (check.amount case final amount?) ...[
        info('Rekening', sources[check.account] ?? 'Tidak aktif'),
        info('Nominal diperiksa', rp(amount)),
      ],
      txt(
        result.matches
            ? (check.pay
                  ? 'Periode lunas dan pengeluaran cocok di server.'
                  : 'Periode sudah dilewati di server.')
            : 'Hasil belum cocok. Pilih Kembali lalu cek jurnal dan riwayat periode sebelum mencoba lagi.',
        14,
        result.matches ? mint : lemon,
      ),
      gap(8),
      txt(
        'Pengingat hanya dihapus dari perangkat ini. LAJUR tidak mengirim ulang permintaan.',
        13,
        muted,
      ),
    ], action: 'Tutup pengingat')) {
      return;
    }
    await run(() => check.dismiss(api));
  }
}
