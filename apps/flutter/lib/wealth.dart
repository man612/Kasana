part of 'server.dart';

enum _WealthAction { range, drivers, history, reconcile, export }

extension _Wealth on _ServerPageState {
  Future<void> showWealth() async {
    final generation = _generation;
    DateTime today() => localTime(widget.clock(), book.zone);
    var range = WealthRange.recent(today());
    var view = _WealthAction.history;
    while (active(generation)) {
      final current = book;
      final history = view == _WealthAction.history
          ? await WealthHistory.load(current, range)
          : null;
      final report = view == _WealthAction.drivers
          ? await WealthDrivers.load(current, range)
          : null;
      final reconciliation = view == _WealthAction.reconcile
          ? await WealthReconciliation.load(current, range)
          : null;
      if (!mounted || !active(generation)) return;
      final warning =
          history?.warning ?? report?.warning ?? reconciliation!.warning;
      final action = await sheet<_WealthAction>(
        context,
        switch (view) {
          _WealthAction.drivers => 'Pendorong kekayaan',
          _WealthAction.reconcile => 'Rekonsiliasi kekayaan',
          _ => 'Kekayaan bersih',
        },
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
              for (final (item, label) in [
                (_WealthAction.history, 'Lihat histori'),
                (_WealthAction.drivers, 'Lihat pendorong'),
                (_WealthAction.reconcile, 'Rekonsiliasi'),
              ])
                if (item != view)
                  TextButton(
                    onPressed: () => Navigator.pop(c, item),
                    child: Text(label),
                  ),
              if (reconciliation != null)
                TextButton(
                  onPressed: () => Navigator.pop(c, _WealthAction.export),
                  child: const Text('Ekspor ringkasan CSV'),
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
          if (reconciliation != null) ...[
            txt(
              'Saldo penutupan, arus kas tersimpan dan perubahan nilai · ${zones[current.zone]}',
              13,
              muted,
            ),
            for (final period in reconciliation.periods.reversed) ...[
              gap(14),
              group(
                [
                  txt(
                    '${dateLabel(period.from)} – ${dateLabel(period.to)}',
                    12,
                    muted,
                  ),
                  gap(8),
                  txt('Kekayaan akhir', 13, muted),
                  figure(reportRupiah(period.closing), 26),
                  info('Kekayaan awal', reportRupiah(period.opening), inset: 6),
                  info(
                    'Perubahan',
                    reportRupiah(period.closing - period.opening),
                    inset: 6,
                  ),
                  gap(8),
                  info('Arus kas bersih', reportRupiah(period.cash), inset: 6),
                  info('Pemasukan', reportRupiah(period.income), inset: 6),
                  info('Pengeluaran', reportRupiah(period.expenses), inset: 6),
                  info(
                    'Hasil portofolio',
                    reportRupiah(period.portfolio),
                    inset: 6,
                  ),
                  info(
                    'Perubahan nilai privat',
                    reportRupiah(period.privateValue),
                    inset: 6,
                  ),
                  info(
                    'Mutasi privat tertaut',
                    reportRupiah(period.privateCash),
                    inset: 6,
                  ),
                  info(
                    'Perubahan nilai kendaraan',
                    reportRupiah(period.vehicles),
                    inset: 6,
                  ),
                  info(
                    'Perubahan kewajiban',
                    reportRupiah(period.liabilities),
                    inset: 6,
                  ),
                  info(
                    'Sisa perubahan',
                    reportRupiah(period.difference),
                    inset: 6,
                    ink: period.difference == 0 ? mint : lemon,
                  ),
                  if (period.difference != 0)
                    txt(
                      'Sisa dapat mencakup saldo awal, penyesuaian atau pergerakan di luar rincian ini.',
                      12,
                      muted,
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
      if (action == _WealthAction.export && reconciliation != null) {
        final zone = zones[current.zone];
        final destination = await sheet<CsvDestination>(
          context,
          'Ekspor rekonsiliasi kekayaan',
          (c) => [
            txt('Ringkasan kekayaan, arus kas dan selisih per periode.', 14),
            info(
              'Rentang',
              '${dateLabel(range.from)} – ${dateLabel(range.to)}',
              inset: 6,
            ),
            info('Zona buku', zone, inset: 6),
            info(
              'Periode dalam CSV',
              '${reconciliation.periods.length}',
              inset: 6,
            ),
            txt('Aplikasi lain dapat membaca papan klip.', 13, muted),
            gap(12),
            ...csvDestinations(c),
          ],
        );
        if (!mounted || !active(generation)) return;
        if (destination == null) continue;
        final message = await saveCsv(
          wealthReconciliationCsv(reconciliation, zone),
          CsvName.wealthReconciliation,
          destination,
        );
        if (!mounted || !active(generation)) return;
        if (message == null) continue;
        warn(message);
        return;
      } else if (action == _WealthAction.range) {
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
        view = action;
      }
    }
  }
}
