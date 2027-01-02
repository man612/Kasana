part of 'server.dart';

String _billDate(String? day) =>
    day == null ? 'Tanpa jadwal' : dateLabel(DateTime.parse("${day}T00:00Z"));

DueTiming? _due(Json? period, DateTime today) {
  if (period == null ||
      !const {'upcoming', 'overdue'}.contains(period['status'])) {
    return null;
  }
  return DueTiming.compare(
    DateTime.parse("${period['dueDate']}T00:00:00Z"),
    today,
  );
}

Color _dueInk(DueTiming? timing) => switch (timing) {
  DueTiming.late => lemon,
  DueTiming.today => corn,
  _ => muted,
};

extension _Bills on _ServerPageState {
  Widget billLine(Json row, DateTime day, {VoidCallback? select}) {
    final active = row['isActive'] == true;
    final period = row['currentPeriod'] as Json?;
    final timing = active ? _due(period, day) : null;
    final state = row['completedAt'] != null
        ? 'Jadwal selesai'
        : active
        ? (timing?.label ?? 'Aktif')
        : book.canResumeBill(row) || row['autoRecord'] == true
        ? 'Nonaktif · Kelola jadwal'
        : 'Nonaktif · Lihat riwayat';
    final due = _billDate(period?['dueDate']);
    final amount = row['expectedAmount'] == null
        ? ''
        : rp(rupiah(row['expectedAmount']) * (select == null ? -1 : 1));
    final content = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        txt(row['name'], 15, white, 620),
        gap(4),
        txt(state, 13, _dueInk(timing), 560),
        gap(6),
        Wrap(
          spacing: 10,
          runSpacing: 4,
          children: [
            txt(due, 13, muted),
            if (amount.isNotEmpty) txt(amount, 14, white, 600),
          ],
        ),
      ],
    );
    if (select == null) {
      return Padding(
        padding: const EdgeInsets.symmetric(vertical: 9),
        child: content,
      );
    }
    return button(
      "${row['name']}, $state, $due, $amount",
      select,
      Padding(
        padding: const EdgeInsets.symmetric(vertical: 12, horizontal: 4),
        child: Row(
          children: [
            Expanded(child: content),
            gap(8),
            const Icon(LucideIcons.chevron_right, size: 18, color: muted),
          ],
        ),
      ),
    );
  }

  Widget billList(BuildContext c, Iterable<Json> items) => BookDay(
    zone: book.zone,
    clock: widget.clock,
    builder: (day) {
      return Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          gap(18),
          txt('Hari ini · ${dateLabel(day)} ${zones[book.zone]}', 13, muted),
          gap(8),
          if (items.isNotEmpty)
            group(
              [
                for (final item in items)
                  billLine(item, day, select: () => Navigator.pop(c, item)),
              ],
              color: raised,
              pad: 12,
            ),
        ],
      );
    },
  );

  Widget billSummary({
    required String name,
    required String? source,
    required String frequency,
    required String? due,
    required int? amount,
    required String state,
    required Color tone,
    int? maxOccurrences,
    int? paidPeriods,
  }) {
    return group([
      gap(9),
      Row(
        children: [
          disc(LucideIcons.calendar_days, base: panel, ink: tone, size: 40),
          gap(12),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                txt(state, 13, tone, 650),
                gap(2),
                txt(name, 15, white, 600),
              ],
            ),
          ),
        ],
      ),
      if (amount != null) ...[gap(14), figure(rp(amount), 25)],
      gap(10),
      info('Jatuh tempo', _billDate(due)),
      info('Frekuensi', billFrequencies[frequency] ?? 'Lainnya'),
      if (maxOccurrences != null) info('Jumlah periode', '$maxOccurrences'),
      if (paidPeriods != null) info('Terbayar', '$paidPeriods periode'),
      if (source != null) info('Rekening', sources[source] ?? 'Tidak aktif'),
    ], color: raised);
  }

  Future<void> addBill(Map<String, String> values) async {
    final name = values['name']!,
        source = values['account']!,
        due = values['date']!,
        frequency = values['frequency']!;
    if (name.length > 200) return warn('Nama tagihan maksimal 200 karakter.');
    final amount = int.parse(values['amount']!);
    final count = int.tryParse(values['occurrences'] ?? '');
    final command = book.createBill(
      source: source,
      name: name,
      amount: amount,
      frequency: frequency,
      due: due,
      maxOccurrences: count,
    );
    if (!await _review(context, 'Periksa jadwal', [
          billSummary(
            name: name,
            source: source,
            frequency: frequency,
            due: due,
            amount: amount,
            state: 'Jadwal baru',
            tone: corn,
            maxOccurrences: count,
          ),
          gap(14),
          txt(
            count == null
                ? 'Saldo tetap. Setiap pembayaran perlu kamu konfirmasi.'
                : 'Jadwal berakhir setelah $count periode. Periode terbayar dan yang dilewati sama-sama dihitung.',
            14,
            muted,
          ),
        ], action: 'Buat jadwal') ||
        !mounted ||
        hidden) {
      return;
    }
    await run(() async {
      await book.submit(command);
      notice = 'Jadwal tagihan dibuat.';
    });
  }

  Future<void> bill(Json row) async {
    final period = row['currentPeriod'];
    final id = row['accountId'];
    final active = row['isActive'] == true;
    final automatic = row['autoRecord'] == true;
    final autoAction = automatic
        ? 'Matikan catat otomatis'
        : 'Aktifkan catat otomatis';

    final payable =
        active &&
        billCheck == null &&
        const {'upcoming', 'overdue'}.contains(period?['status']) &&
        sources.containsKey(id) &&
        row['expectedAmount'] != null &&
        row['expectedCurrencyCode'] == 'IDR' &&
        !automatic &&
        row['autoRecord'] == false &&
        row['transactionType'] == 'expense';
    final summary = BookDay(
      zone: book.zone,
      clock: widget.clock,
      builder: (day) {
        final timing = active ? _due(period, day) : null;
        return billSummary(
          name: row['name'],
          source: id,
          frequency: row['frequency'],
          due: period?['dueDate'],
          amount: row['expectedAmount'] == null
              ? null
              : rupiah(row['expectedAmount']),
          state: row['completedAt'] != null
              ? 'Jadwal selesai'
              : !active
              ? 'Nonaktif'
              : '${timing?.label ?? "Aktif"} · ${zones[book.zone]}',
          tone: active ? _dueInk(timing) : muted,
          maxOccurrences: row['maxOccurrences'] as int?,
          paidPeriods: row['maxOccurrences'] == null
              ? null
              : row['paidPeriodsCount'] as int?,
        );
      },
    );
    final action = await sheet<String>(
      context,
      'Detail tagihan',
      (c) => [
        summary,
        gap(16),
        if (automatic) txt('Pencatatan otomatis aktif', 14, mint),
        if (billCheck != null)
          txt('Periksa hasil tagihan sebelumnya di Buku server.', 13, lemon),
        if (payable) LajurAction('Bayar', () => Navigator.pop(c, 'Bayar')),
        if (!active && billCheck == null && book.canResumeBill(row))
          LajurAction('Aktifkan lagi', () => Navigator.pop(c, 'Aktifkan lagi')),
        if (billCheck == null && pending.isEmpty)
          BookDay(
            zone: book.zone,
            clock: widget.clock,
            builder: (day) => book.canSetBillAuto(row, today: day)
                ? TextButton(
                    onPressed: () => Navigator.pop(c, autoAction),
                    child: Text(autoAction),
                  )
                : const SizedBox.shrink(),
          ),
        gap(6),
        for (final label in [
          if (billCheck == null && pending.isEmpty && book.canEditBill(row))
            'Ubah jadwal',
          if (payable && book.canCorrectBill(row)) 'Tautkan pengeluaran',
          'Riwayat periode',
          if (payable) 'Lewati',
          if (active && billCheck == null) 'Hentikan',
        ])
          TextButton(
            style: TextButton.styleFrom(
              minimumSize: const Size(48, 48),
              foregroundColor: label == 'Hentikan' ? red : white,
            ),
            onPressed: () => Navigator.pop(c, label),
            child: Text(label),
          ),
      ],
    );
    if (action == null || !mounted || hidden) return;
    if (action == 'Riwayat periode') return periods(row);
    if (action == 'Tautkan pengeluaran') return chooseExpense(row);
    if (action == 'Ubah jadwal') return editBill(row);
    final pay = action == 'Bayar';
    final resume = action == 'Aktifkan lagi';
    final autoChange = action == autoAction;
    final change = resume || action == 'Hentikan' || autoChange;
    if (!await _review(context, change ? 'Periksa jadwal' : action, [
          summary,
          if (pay)
            info(
              'Saldo akhir',
              rp(
                rupiah(book.account(id)['currentBalance']) -
                    rupiah(row['expectedAmount']),
              ),
            )
          else
            gap(14),
          txt(
            switch (action) {
              'Bayar' => 'Catat pengeluaran di buku server. Tidak ada transfer ke penyedia layanan.',
              'Lewati' => 'Lewati satu periode tanpa mencatat pengeluaran.',
              'Aktifkan lagi' => 'Lanjutkan dari periode yang sama. Tidak ada pembayaran otomatis.',
              'Aktifkan catat otomatis' => 'Buku server akan mencatat pengeluaran saat jatuh tempo, mulai dari periode ini. Ini tidak membayar penyedia layanan.',
              'Matikan catat otomatis' => 'Pembayaran berikutnya perlu dikonfirmasi. Pengeluaran yang sudah tercatat tetap ada.',
              _ => 'Nonaktifkan jadwal ini di LAJUR. Riwayat tetap ada dan langganan di penyedia layanan tetap berjalan.',
            },
            14,
            muted,
          ),
        ], action: action) ||
        !mounted ||
        hidden) {
      return;
    }
    await run(() async {
      if (change) {
        await book.submit(
          autoChange
              ? book.setBillAuto(row)
              : book.setBillActive(row, active: resume),
        );
        notice = switch (action) {
          'Aktifkan catat otomatis' => 'Pencatatan otomatis aktif.',
          'Matikan catat otomatis' => 'Pencatatan otomatis dimatikan.',
          'Aktifkan lagi' => 'Jadwal diaktifkan lagi.',
          _ => 'Jadwal dihentikan.',
        };
        return;
      }
      await BillCheck.submit(book, row, pay: pay);
      notice = pay
          ? 'Pembayaran tercatat di buku server.'
          : 'Periode dilewati.';
    });
  }

  Future<void> editBill(Json row) async {
    final generation = _generation;
    final today = localTime(widget.clock(), book.zone);
    final originalDue = row['currentPeriod']['dueDate'] as String;
    final originalAmount = rupiah(row['expectedAmount']);
    final originalTotal = row['maxOccurrences'] as int?;
    final used = row['consumedPeriodsCount'];
    final current = book;
    final fields = await _form(context, 'Ubah jadwal tagihan', {
      'name': _Field(
        'Nama tagihan',
        initial: row['name'],
        validate: (name) =>
            name.length > 200 ? 'Nama maksimal 200 karakter.' : null,
      ),
      'amount': _Field(
        'Nominal (Rp)',
        initial: '$originalAmount',
        numeric: true,
      ),
      'frequency': _Field(
        'Frekuensi',
        initial: row['frequency'],
        choices: billFrequencies,
      ),
      if (row['type'] == 'installment' && originalTotal != null && used is int)
        'total': _Field(
          'Jumlah periode total',
          initial: '$originalTotal',
          numeric: true,
          validate: (value) {
            final total = int.tryParse(value);
            if (total == null || total <= used || total > billOccurrenceLimit) {
              return 'Isi minimal ${used + 1} periode (terpakai $used).';
            }
            return null;
          },
        ),
      'due': _Field(
        'Jatuh tempo berikutnya',
        initial: originalDue,
        validate: (value) {
          final date = parseCalendarDate(value);
          if (date == null) return 'Gunakan format YYYY-MM-DD.';
          if (value != originalDue && value.compareTo(dayOf(today)) < 0) {
            return 'Pilih hari ini atau tanggal mendatang.';
          }
          return null;
        },
      ),
    }, submit: 'Periksa perubahan');
    if (fields == null || !mounted || !active(generation)) return;
    final name = fields['name']!,
        frequency = fields['frequency']!,
        due = fields['due']!;
    final amount = int.parse(fields['amount']!);
    final total = int.tryParse(fields['total'] ?? '') ?? originalTotal;
    if (name == row['name'] &&
        amount == originalAmount &&
        frequency == row['frequency'] &&
        due == originalDue &&
        total == originalTotal) {
      warn('Jadwal belum diubah.');
      return;
    }
    final command = current.editBill(
      row,
      name: name,
      amount: amount,
      frequency: frequency,
      due: due,
      maxOccurrences: total == originalTotal ? null : total,
    );
    await submit(command, 'Periksa perubahan jadwal', [
      billSummary(
        name: name,
        source: row['accountId'],
        frequency: frequency,
        due: due,
        amount: amount,
        state: zones[current.zone],
        tone: corn,
        maxOccurrences: total,
        paidPeriods: row['maxOccurrences'] == null
            ? null
            : row['paidPeriodsCount'] as int?,
      ),
      if (amount != originalAmount)
        info('Nominal sebelumnya', rp(originalAmount)),
      if (due != originalDue)
        info('Jatuh tempo sebelumnya', _billDate(originalDue)),
      if (total != originalTotal && total != null && used is int) ...[
        info('Jumlah sebelumnya', '$originalTotal periode'),
        info('Sudah terpakai', '$used periode'),
        info('Sisa periode', '${total - used} periode'),
      ],
      txt('Perubahan berlaku mulai periode yang terbuka.', 13, muted),
    ]);
  }

  String expenseTime(Json tx) {
    final local = localTime(DateTime.parse(tx['time']), book.zone);
    return '${dateLabel(local)} · ${timeLabel(local)} ${zones[book.zone]}';
  }

  String expenseTitle(Json tx) {
    final note = (tx['note'] as String?)?.trim();
    if (note != null && note.isNotEmpty) return note;
    return book.categories
            .where((c) => c['id'] == tx['categoryId'])
            .firstOrNull?['name'] ??
        'Pengeluaran';
  }

  Future<void> chooseExpense(Json bill) async {
    final generation = _generation;
    int offset = 0;
    while (active(generation)) {
      final page = await book.candidates(bill, offset);
      if (!mounted || !active(generation)) return;
      final selected = await sheet<int>(
        context,
        'Pilih pengeluaran',
        (c) => [
          group([
            txt(bill['name'], 15, white, 600),
            gap(5),
            figure(rp(rupiah(bill['expectedAmount'])), 24),
            gap(6),
            txt(
              '${sources[bill['accountId']]} · ${_billDate(bill['currentPeriod']['dueDate'])}',
              14,
              muted,
            ),
          ], color: raised),
          gap(14),
          if (page.rows.isEmpty)
            txt(
              page.more || offset > 0 ? 'Tidak ada yang cocok di halaman ini.' : 'Belum ada pengeluaran yang bisa ditautkan dengan nominal dan rekening ini.',
              14,
              muted,
            )
          else ...[
            txt('Pilih pembayaran yang sudah tercatat.', 14, muted),
            gap(8),
            for (final (i, tx) in page.rows.indexed)
              button(
                '${expenseTitle(tx)}, ${expenseTime(tx)}, ${rp(rupiah(tx['amount']))}',
                () => Navigator.pop(c, i),
                Padding(
                  padding: const EdgeInsets.symmetric(vertical: 11),
                  child: Row(
                    children: [
                      disc(
                        LucideIcons.receipt,
                        base: raised,
                        ink: corn,
                        size: 38,
                      ),
                      gap(12),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            txt(expenseTitle(tx), 15, white, 600),
                            gap(4),
                            txt(expenseTime(tx), 13, muted),
                          ],
                        ),
                      ),
                      gap(6),
                      const Icon(
                        LucideIcons.chevron_right,
                        size: 18,
                        color: muted,
                      ),
                    ],
                  ),
                ),
              ),
          ],
          if (offset > 0)
            TextButton(
              onPressed: () => Navigator.pop(c, -1),
              child: const Text('Lebih baru'),
            ),
          if (page.more)
            TextButton(
              onPressed: () => Navigator.pop(c, -2),
              child: const Text('Lebih lama'),
            ),
        ],
      );
      if (selected == null || !active(generation)) return;
      if (selected >= 0) {
        return reviewPeriod(bill, expense: page.rows[selected]);
      }
      offset += selected == -1 ? -pageSize : pageSize;
    }
  }

  Future<void> reviewPeriod(Json bill, {Json? settled, Json? expense}) async {
    final generation = _generation;
    final link = settled == null;
    final current = bill['currentPeriod'];
    final tx = link ? expense : await book.attachedExpense(bill, settled);
    if (!mounted || !active(generation)) return;
    final command = book.correctPeriod(bill, settled: settled, expense: tx);
    final source = bill['accountId'];
    if (!await _review(
          context,
          link ? 'Tautkan pembayaran?' : 'Buka ulang periode?',
          [
            group([
              txt(bill['name'], 16, white, 650),
              gap(6),
              figure(rp(rupiah(bill['expectedAmount'])), 25),
              gap(8),
              info(
                'Jatuh tempo',
                _billDate((settled ?? current)['dueDate']),
                inset: 6,
              ),
              info('Rekening', sources[source]!, inset: 6),
              if (!link && current != null)
                info('Jadwal diganti', _billDate(current['dueDate']), inset: 6),
              if (!link && current == null)
                info('Jadwal', 'Aktif kembali', inset: 6),
            ], color: raised),
            if (tx != null) ...[
              gap(10),
              group([
                txt(expenseTitle(tx), 15, white, 600),
                gap(4),
                txt(expenseTime(tx), 14, muted),
                if (!link)
                  info('Pengeluaran', rp(rupiah(tx['amount'])), inset: 6),
              ], color: raised),
            ],
            info(
              'Saldo tetap',
              rp(rupiah(book.account(source)['currentBalance'])),
              ink: mint,
            ),
            txt(
              link
                  ? 'Periode ini akan ditandai lunas tanpa mencatat pengeluaran baru.'
                  : tx == null
                  ? 'Periode ini kembali belum dibayar. Jadwal berikutnya dibuat lagi setelah periode ini selesai.'
                  : 'Pengeluaran tetap di jurnal. Tautkan kembali jika sudah dibayar. Jadwal berikutnya akan dibuat lagi saat periode ini selesai.',
              14,
              muted,
            ),
          ],
          action: link ? 'Tautkan' : 'Buka ulang',
        ) ||
        !active(generation)) {
      return;
    }
    await run(() async {
      await book.submit(command);
      notice = link
          ? 'Pembayaran ditautkan. Saldo tetap.'
          : 'Periode dibuka ulang. Saldo tetap.';
    });
  }

  Future<void> extendBill(Json row) async {
    final generation = _generation;
    final current = book;
    final used = row['consumedPeriodsCount'] as int;
    final due = row['extensionDueDate'] as String;
    final fields = await _form(context, 'Tambah periode cicilan', {
      'additional': _Field(
        'Periode tambahan',
        initial: '1',
        numeric: true,
        validate: (value) {
          final count = int.tryParse(value);
          if (count == null ||
              count < 1 ||
              count > billOccurrenceLimit - used) {
            return 'Isi 1 sampai ${billOccurrenceLimit - used} periode.';
          }
          return null;
        },
      ),
    }, submit: 'Periksa perpanjangan');
    if (fields == null || !mounted || !active(generation)) return;
    final additional = int.parse(fields['additional']!);
    final command = current.extendBill(row, used + additional);
    if (!await _review(context, 'Periksa perpanjangan cicilan', [
          info('Cicilan', row['name']),
          info('Rekening', sources[row['accountId']]!),
          info('Sudah terpakai', '$used periode'),
          info('Jumlah periode baru', '${used + additional} periode'),
          info('Sisa periode', '$additional periode'),
          info(
            'Jatuh tempo berikutnya',
            '${_billDate(due)} ${zones[current.zone]}',
          ),
          txt('Jadwal aktif kembali. Saldo tetap.', 13, muted),
        ], action: 'Perpanjang') ||
        !mounted ||
        !active(generation)) {
      return;
    }
    await run(() async {
      await current.submit(command);
      notice = 'Cicilan diperpanjang. Saldo tetap.';
    });
  }

  Future<void> periods(Json row) async {
    final generation = _generation;
    int start = 0;
    while (mounted && !hidden) {
      final page = await billHistory(api, row['id'], start);
      if (!mounted || !active(generation)) return;
      final canChange = start == 0 && billCheck == null && pending.isEmpty;
      final correction = canChange
          ? book.reopenablePeriod(row, page.periods)
          : null;
      final canExtend = canChange && book.canExtendBill(row);
      final next = await sheet<int>(
        context,
        'Riwayat periode',
        (c) => [
          txt(row['name'], 16, white, 650),
          if (canExtend)
            TextButton(
              onPressed: () => Navigator.pop(c, -2),
              child: const Text('Tambah periode'),
            ),
          if (page.periods.isEmpty) txt('Tidak ada periode di halaman ini.'),
          BookDay(
            zone: book.zone,
            clock: widget.clock,
            builder: (day) => Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                gap(4),
                txt(
                  'Hari ini · ${dateLabel(day)} ${zones[book.zone]}',
                  13,
                  muted,
                ),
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
                      'upcoming' || 'overdue' when row['isActive'] != true =>
                        'Jadwal nonaktif',
                      'upcoming' || 'overdue' => switch (_due(p, day)) {
                        DueTiming.later => 'Belum dibayar',
                        final timing? => timing.label,
                        null => 'Status belum diketahui',
                      },
                      _ => 'Status belum diketahui',
                    },
                    14,
                    p['transactionInTrash'] == true
                        ? lemon
                        : row['isActive'] == true
                        ? _dueInk(_due(p, day))
                        : muted,
                  ),
                  if (p == correction)
                    TextButton.icon(
                      style: TextButton.styleFrom(
                        minimumSize: const Size(48, 48),
                      ),
                      onPressed: () => Navigator.pop(c, -1),
                      icon: const Icon(LucideIcons.undo_2, size: 18),
                      label: const Text('Buka ulang periode'),
                    ),
                ],
              ],
            ),
          ),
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
      if (next == null || !active(generation)) return;
      if (next == -1 && correction != null) {
        return reviewPeriod(row, settled: correction);
      }
      if (next == -2 && canExtend) return extendBill(row);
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

// The two columns are day/name pairs, not a seven-day calendar squeezed
// below the touch minimum. Month navigation never changes the selection.
Future<String?> _pickBillDay(
  BuildContext context,
  String value,
  DateTime now,
) async {
  final initial = DateTime.parse(value);
  DateTime month = DateTime.utc(initial.year, initial.month);
  final current = dayOf(now);
  final selection = await sheet<String>(
    context,
    'Jatuh tempo',
    (c) => [
      StatefulBuilder(
        builder: (c, set) {
          final displayed = month;
          final count = DateTime.utc(
            displayed.year,
            displayed.month + 1,
            0,
          ).day;
          final first =
              month.year == initial.year && month.month == initial.month
              ? initial.day
              : 1;
          Widget cell(int day) {
            final d = DateTime.utc(displayed.year, displayed.month, day);
            final date = dayOf(d);
            final selected = value == date;
            final today = date == current;
            final weekday = days[d.weekday - 1];
            return button(
              '$weekday, ${dateLabel(d)}${today ? ', hari ini' : ''}',
              () => Navigator.pop(c, date),
              Container(
                height: 48,
                alignment: Alignment.center,
                decoration: BoxDecoration(
                  color: selected ? white : raised,
                  borderRadius: BorderRadius.circular(16),
                  border: today ? Border.all(color: corn, width: 2) : null,
                ),
                child: Row(
                  mainAxisAlignment: MainAxisAlignment.center,
                  children: [
                    txt('$day', 15, selected ? bg : white, 680),
                    gap(7),
                    txt(weekday, 13, selected ? bg : muted, 550),
                    if (selected) ...[
                      gap(5),
                      const Icon(LucideIcons.check, size: 15, color: bg),
                    ],
                  ],
                ),
              ),
              id: 'due-$date',
              selected: selected,
            );
          }

          return Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Row(
                children: [
                  if (month.year > 1 || month.month > 1)
                    button(
                      'Bulan sebelumnya',
                      () => set(
                        () => month = DateTime.utc(month.year, month.month - 1),
                      ),
                      disc(LucideIcons.chevron_left),
                    ),
                  Expanded(
                    child: Center(
                      child: Semantics(
                        liveRegion: true,
                        child: txt(
                          '${months[month.month - 1]} ${month.year}',
                          16,
                          white,
                          650,
                        ),
                      ),
                    ),
                  ),
                  if (month.year < 9999 || month.month < 12)
                    button(
                      'Bulan berikutnya',
                      () => set(
                        () => month = DateTime.utc(month.year, month.month + 1),
                      ),
                      disc(LucideIcons.chevron_right),
                    ),
                ],
              ),
              gap(8),
              SizedBox(
                height:
                    (MediaQuery.sizeOf(c).height * .46 ~/ 56).clamp(3, 7) *
                    56.0,
                child: AnimatedSwitcher(
                  duration: timing(c, 165),
                  child: _BillMonth(
                    key: ValueKey(month),
                    first: first,
                    count: count,
                    cell: cell,
                  ),
                ),
              ),
              gap(8),
              TextButton(
                style: TextButton.styleFrom(minimumSize: const Size(48, 48)),
                onPressed: () => Navigator.pop(c, current),
                child: Text('Hari ini · ${dateLabel(now)}'),
              ),
              TextButton(
                style: TextButton.styleFrom(
                  minimumSize: const Size(48, 48),
                  foregroundColor: white,
                ),
                onPressed: () => Navigator.pop(c, 'manual'),
                child: const Text('Ketik tanggal'),
              ),
            ],
          );
        },
      ),
    ],
  );
  if (selection != 'manual') return selection;
  if (!context.mounted) return null;
  final form = await _form(context, 'Ketik tanggal', {
    'date': _Field(
      'Tanggal (YYYY-MM-DD)',
      initial: value,
      validate: (day) {
        final date = DateTime.tryParse('${day}T00:00Z');
        return date != null &&
                date.year > 0 &&
                date.year <= 9999 &&
                dayOf(date) == day
            ? null
            : 'Tanggal tidak valid';
      },
    ),
  }, submit: 'Pilih tanggal');
  return form?['date'];
}

class _BillMonth extends StatefulWidget {
  final int first, count;
  final Widget Function(int) cell;
  const _BillMonth({
    required super.key,
    required this.first,
    required this.count,
    required this.cell,
  });
  @override
  State<_BillMonth> createState() => _BillMonthState();
}

class _BillMonthState extends State<_BillMonth> {
  late final _scroll = ScrollController(
    initialScrollOffset: ((widget.first - 1) ~/ 2 - 2).clamp(0, 13) * 56.0,
    keepScrollOffset: false,
  );
  @override
  void dispose() {
    _scroll.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Scrollbar(
    controller: _scroll,
    thumbVisibility: true,
    thickness: 3,
    interactive: false,
    child: ListView.builder(
      padding: const EdgeInsets.only(right: 9),
      controller: _scroll,
      itemExtent: 56,
      itemCount: (widget.count + 1) ~/ 2,
      itemBuilder: (c, i) => Row(
        children: [
          Expanded(child: widget.cell(i * 2 + 1)),
          gap(8),
          Expanded(
            child: i * 2 + 2 > widget.count
                ? const SizedBox.shrink()
                : widget.cell(i * 2 + 2),
          ),
        ],
      ),
    ),
  );
}
