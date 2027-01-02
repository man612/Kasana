part of 'server.dart';

enum _WealthAction { range, drivers, history }

extension _Wealth on _ServerPageState {
  Future<void> showWealth() async {
    final generation = _generation;
    DateTime today() => localTime(widget.clock(), book.zone);
    var range = WealthRange.recent(today());
    bool drivers = false;
    while (active(generation)) {
      final current = book;
      final history = drivers ? null : await WealthHistory.load(current, range);
      final report = drivers ? await WealthDrivers.load(current, range) : null;
      if (!mounted || !active(generation)) return;
      final warning = history?.warning ?? report!.warning;
      final action = await sheet<_WealthAction>(
        context,
        drivers ? 'Pendorong kekayaan' : 'Kekayaan bersih',
        (c) => [
          txt(
            '${dateLabel(range.from)} – ${dateLabel(range.to)} · Bulanan',
            13,
            muted,
          ),
          gap(6),
          Wrap(
            spacing: 6,
            children: [
              TextButton(
                onPressed: () => Navigator.pop(c, _WealthAction.range),
                child: const Text('Ubah rentang'),
              ),
              TextButton(
                onPressed: () => Navigator.pop(
                  c,
                  drivers ? _WealthAction.history : _WealthAction.drivers,
                ),
                child: Text(drivers ? 'Lihat histori' : 'Lihat pendorong'),
              ),
            ],
          ),
          if (warning.missingPrices)
            txt(
              'Aset tanpa harga acuan dihitung dengan nilai perolehan.',
              13,
              lemon,
            ),
          if (warning.fallbackRates)
            txt('Sebagian nominal memakai perkiraan kurs.', 13, lemon),
          if (history != null) ...[
            if (history.points.isEmpty)
              txt('Belum ada histori pada rentang ini.'),
            for (final point in history.points.reversed) ...[
              gap(14),
              txt(dateLabel(point.date), 12, muted),
              figure(reportRupiah(point.net), 24),
              info('Aset', reportRupiah(point.assets)),
              info('Kewajiban', reportRupiah(point.liabilities)),
            ],
          ],
          if (report != null) ...[
            if (report.periods.isEmpty)
              txt('Belum ada rincian pada rentang ini.'),
            for (final period in report.periods.reversed) ...[
              gap(14),
              group(
                [
                  txt(
                    '${dateLabel(period.from)} – ${dateLabel(period.to)}',
                    12,
                    muted,
                  ),
                  gap(12),
                  txt('Arus bersih', 13, muted),
                  figure(reportRupiah(period.savings), 24),
                  info('Pemasukan', reportRupiah(period.income), inset: 6),
                  info('Pengeluaran', reportRupiah(period.expenses), inset: 6),
                  gap(8),
                  info(
                    'Hasil investasi',
                    reportRupiah(period.growth),
                    ink: period.growth < 0 ? red : white,
                  ),
                  info(
                    'Perubahan harga',
                    reportRupiah(period.prices),
                    inset: 6,
                  ),
                  info(
                    'Dividen bruto',
                    reportRupiah(period.dividends),
                    inset: 6,
                  ),
                  info('Biaya dan pajak', reportRupiah(period.fees), inset: 6),
                  for (final slice in period.portfolios.entries)
                    Padding(
                      padding: const EdgeInsets.symmetric(vertical: 6),
                      child: Row(
                        children: [
                          Expanded(
                            child: txt(report.names[slice.key]!, 12, muted),
                          ),
                          gap(8),
                          Flexible(
                            child: figure(reportRupiah(slice.value), 13),
                          ),
                        ],
                      ),
                    ),
                ],
                color: raised,
                pad: 12,
              ),
            ],
          ],
        ],
      );
      if (action == null || !mounted || !active(generation)) return;
      if (action == _WealthAction.range) {
        final dates = await _form(
          context,
          'Rentang laporan',
          {
            'from': _Field('Tanggal awal', initial: dayOf(range.from)),
            'to': _Field('Tanggal akhir', initial: dayOf(range.to)),
          },
          submit: 'Terapkan rentang',
          hint: 'Gunakan YYYY-MM-DD. Maksimal 24 bulan.',
        );
        if (!mounted || !active(generation)) return;
        if (dates != null) {
          try {
            range = WealthRange.parse(dates['from']!, dates['to']!, today());
          } on FormatException catch (error) {
            await sheet<void>(
              context,
              'Rentang laporan',
              (c) => [txt(error.message, 14, lemon)],
            );
          }
        }
      } else {
        drivers = action == _WealthAction.drivers;
      }
    }
  }
}
