part of 'server.dart';

String _billDate(String? day) =>
    day == null ? 'Tanpa jadwal' : dateLabel(DateTime.parse(day));

extension _Bills on _ServerPageState {
  Widget billSummary({
    required String name,
    required String? source,
    required String frequency,
    required String? due,
    required int? amount,
    required String state,
    required Color tone,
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
    final command = book.createBill(
      source: source,
      name: name,
      amount: amount,
      frequency: frequency,
      due: due,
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
          ),
          gap(14),
          txt(
            'Saldo tetap. Setiap pembayaran perlu kamu konfirmasi.',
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
    final overdue = period?['status'] == 'overdue';
    final payable =
        active &&
        billCheck == null &&
        period != null &&
        sources.containsKey(id) &&
        row['expectedAmount'] != null &&
        row['expectedCurrencyCode'] == 'IDR' &&
        row['autoRecord'] == false &&
        row['transactionType'] == 'expense';
    final summary = billSummary(
      name: row['name'],
      source: id,
      frequency: row['frequency'],
      due: period?['dueDate'],
      amount: row['expectedAmount'] == null
          ? null
          : rupiah(row['expectedAmount']),
      state: !active
          ? 'Nonaktif'
          : overdue
          ? 'Lewat jatuh tempo'
          : 'Aktif',
      tone: !active || overdue ? lemon : mint,
    );
    final action = await sheet<String>(
      context,
      'Detail tagihan',
      (c) => [
        summary,
        gap(16),
        if (billCheck != null)
          txt('Periksa hasil tagihan sebelumnya di Buku server.', 13, lemon),
        if (payable) LajurAction('Bayar', () => Navigator.pop(c, 'Bayar')),
        if (!active && billCheck == null && book.canResumeBill(row))
          LajurAction('Aktifkan lagi', () => Navigator.pop(c, 'Aktifkan lagi')),
        gap(6),
        for (final label in [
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
    final pay = action == 'Bayar';
    final resume = action == 'Aktifkan lagi';
    final change = resume || action == 'Hentikan';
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
        await book.submit(book.setBillActive(row, active: resume));
        notice = resume ? 'Jadwal diaktifkan lagi.' : 'Jadwal dihentikan.';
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
