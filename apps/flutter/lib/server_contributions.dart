part of 'server.dart';

extension _ServerContributions on _ServerPageState {
  Future<void> showContributions() async {
    final generation = _generation;
    final current = book;
    final today = localTime(widget.clock(), current.zone);
    var range = WealthRange.recent(today);
    var periods = await loadContributions(current, range);
    String dates(DateTime from, DateTime to) =>
        '${dateLabel(from)} – ${dateLabel(to)}';
    while (active(generation)) {
      if (!mounted) return;
      final net = periods.fold(0, (sum, row) => sum + row.total);
      final selection = await sheet<int>(
        context,
        'Kontribusi investasi',
        (c) => [
          txt('Buku server · ${zones[current.zone]}', 13, muted),
          gap(10),
          group(
            [
              txt(dates(range.from, range.to), 12, muted),
              gap(7),
              txt('Setoran bersih', 13, muted),
              figure(reportRupiah(net), 28),
              gap(6),
              txt('Dana masuk dikurangi penarikan portofolio.', 13, muted),
            ],
            color: raised,
            pad: 12,
          ),
          TextButton(
            onPressed: () => Navigator.pop(c, -1),
            child: const Text('Ubah rentang'),
          ),
          for (final (i, period) in periods.reversed.indexed)
            ListTile(
              contentPadding: EdgeInsets.zero,
              title: txt(dates(period.from, period.to), 14),
              trailing: txt(reportRupiah(period.total), 13, white, 650),
              onTap: () => Navigator.pop(c, periods.length - i - 1),
            ),
        ],
      );
      if (selection == null || !mounted || !active(generation)) return;
      if (selection == -1) {
        final form = await _form(
          context,
          'Rentang kontribusi',
          {
            'from': _Field('Tanggal awal', initial: dayOf(range.from)),
            'to': _Field('Tanggal akhir', initial: dayOf(range.to)),
          },
          submit: 'Terapkan rentang',
          hint: 'Gunakan YYYY-MM-DD. Maksimal 24 bulan.',
        );
        if (!mounted || !active(generation)) return;
        if (form == null) continue;
        try {
          range = WealthRange.parse(form['from']!, form['to']!, today);
          periods = await loadContributions(current, range);
        } on FormatException catch (error) {
          if (!mounted || !active(generation)) return;
          await sheet<void>(
            context,
            'Rentang kontribusi',
            (c) => [txt(error.message, 14, lemon)],
          );
        }
        continue;
      }
      final period = periods[selection];
      await sheet<void>(
        context,
        dates(period.from, period.to),
        (c) => [
          group(
            [
              txt('Setoran bersih', 13, muted),
              figure(reportRupiah(period.total), 25),
              info('Sisa pemasukan', reportRupiah(period.savings), inset: 6),
            ],
            color: raised,
            pad: 12,
          ),
          gap(8),
          if (period.portfolios.isEmpty)
            txt('Tidak ada setoran bersih per portofolio.', 13, muted),
          for (final row in period.portfolios)
            ListTile(
              contentPadding: EdgeInsets.zero,
              title: txt(row.name, 14),
              trailing: txt(reportRupiah(row.cents), 13, white, 650),
            ),
        ],
      );
    }
  }
}
