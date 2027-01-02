part of 'server.dart';

enum _CashAction { dates, export }

extension _ServerCashComparison on _ServerPageState {
  Future<void> showCashComparison() async {
    final generation = _generation;
    final current = book;
    final today = localTime(widget.clock(), current.zone);
    var window = CashWindow.monthToDate(today);
    var report = await CashComparison.load(current, window);
    int net(CashAmounts amount) => amount.income - amount.expenses;
    String dates(CashWindow window) =>
        '${dateLabel(window.start)} – ${dateLabel(window.end)}';

    Widget period(String title, CashWindow range, CashAmounts amounts) => group(
      [
        txt('$title · ${dates(range)}', 12, muted),
        gap(8),
        figure(
          reportRupiah(net(amounts)),
          25,
          net(amounts) < 0
              ? red
              : net(amounts) > 0
              ? mint
              : white,
        ),
        info('Pemasukan', reportRupiah(amounts.income), inset: 6),
        info('Pengeluaran', reportRupiah(amounts.expenses), inset: 6),
      ],
      color: raised,
      pad: 12,
    );

    while (active(generation)) {
      if (!mounted) return;
      final delta = net(report.recent) - net(report.previous);
      final action = await sheet<_CashAction>(
        context,
        'Perbandingan arus kas',
        (c) => [
          txt(
            'Buku server · ${report.zone} · ${window.days} hari per periode',
            13,
            muted,
          ),
          Wrap(
            spacing: 6,
            children: [
              TextButton(
                onPressed: () => Navigator.pop(c, _CashAction.dates),
                child: const Text('Ubah rentang'),
              ),
              TextButton(
                onPressed: () => Navigator.pop(c, _CashAction.export),
                child: const Text('Ekspor ringkasan CSV'),
              ),
            ],
          ),
          period('Dipilih', window, report.recent),
          gap(8),
          period('Sebelumnya', window.previous, report.previous),
          info('Perubahan arus bersih', reportRupiah(delta), inset: 10),
          if (report.categories.isNotEmpty) ...[
            gap(6),
            txt('Arus bersih per kategori', 14, white, 650),
            for (final category in report.categories)
              group([
                txt(category.label, 13),
                info('Dipilih', reportRupiah(net(category.recent)), inset: 5),
                info(
                  'Sebelumnya',
                  reportRupiah(net(category.previous)),
                  inset: 5,
                ),
              ], pad: 10),
          ],
        ],
      );
      if (!mounted || !active(generation) || action == null) return;
      if (action == _CashAction.export) {
        final destination = await sheet<CsvDestination>(
          context,
          'Ekspor arus kas server',
          (c) => [
            txt('Ringkasan dua periode · ${report.zone}', 14),
            txt('Aplikasi lain dapat membaca papan klip.', 13, muted),
            gap(12),
            ...csvDestinations(c),
          ],
        );
        if (!mounted || !active(generation)) return;
        if (destination != null) {
          final message = await saveCsv(
            report.csv,
            CsvName.serverComparison,
            destination,
          );
          if (mounted && message != null) warn(message);
          return;
        }
        continue;
      }
      final fields = await _form(
        context,
        'Rentang arus kas',
        {
          'from': _Field('Tanggal awal', initial: dayOf(window.start)),
          'to': _Field('Tanggal akhir', initial: dayOf(window.end)),
        },
        submit: 'Terapkan rentang',
        hint: 'Gunakan YYYY-MM-DD. Maksimal 183 hari.',
      );
      if (!mounted || !active(generation)) return;
      if (fields != null) {
        try {
          window = CashWindow.parse(fields['from']!, fields['to']!, today);
          report = await CashComparison.load(current, window);
        } on FormatException catch (error) {
          if (!mounted || !active(generation)) return;
          await sheet<void>(
            context,
            'Rentang arus kas',
            (c) => [txt(error.message, 14, lemon)],
          );
        }
      }
    }
  }
}
