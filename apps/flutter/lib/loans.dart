part of 'server.dart';

extension _Loans on _ServerPageState {
  Future<void> showLoan(String id) async {
    final loan = await book.loanDetail(id);
    if (!mounted || hidden) return;
    final details = loan['loanDetails'] as Json;
    final projection = loan['projection'] as Json;
    final left = -rupiah(loan['currentBalance']);
    final original = rupiah(details['originalPrincipal']);
    final paid = (original - left).clamp(0, original);
    final plan = details['plannedPayment'];
    final action = await sheet<String>(
      context,
      loan['name'],
      (c) => [
        txt(left == 0 ? 'Lunas' : 'Sisa pokok', 14, left == 0 ? mint : muted),
        figure(rp(left), 28),
        gap(10),
        LinearProgressIndicator(
          value: original == 0 ? 0 : paid / original,
          color: mint,
          backgroundColor: raised,
          minHeight: 6,
          semanticsLabel: 'Pokok terbayar',
        ),
        gap(8),
        txt(
          '${rp(paid)} dari ${rp(original)} · ${loan['paymentsCount']} pembayaran',
          13,
          muted,
        ),
        gap(16),
        if (left > 0) ...[
          LajurAction('Catat cicilan', () => Navigator.pop(c, 'pay')),
          gap(14),
        ],
        TextButton(
          onPressed: () => Navigator.pop(c, 'history'),
          child: const Text('Riwayat sisa pokok'),
        ),
        info('Sejak', dateLabel(DateTime.parse(details['startDate']))),
        if (details['termMonths'] != null)
          info('Tenor', "${details['termMonths']} bulan"),
        info(
          'Bunga per tahun',
          "${details['interestRate']}%".replaceAll('.', ','),
        ),
        if (left > 0)
          group(
            [
              gap(12),
              txt('Proyeksi server', 16, white, 650),
              if (plan != null) info('Cicilan per bulan', rp(rupiah(plan))),
              info(
                'Bunga bulan ini',
                rp((projection['monthlyInterest'] as num).round()),
              ),
              if (projection['warning'] == 'payment_below_interest')
                txt(
                  'Cicilan terlalu kecil untuk melunasi pinjaman dalam batas proyeksi. Naikkan rencana bulanan.',
                  13,
                  lemon,
                )
              else if (projection['warning'] == 'no_planned_payment')
                txt(
                  'Atur cicilan bulanan untuk memperkirakan waktu pelunasan.',
                  13,
                  muted,
                )
              else ...[
                info(
                  'Perkiraan lunas',
                  "${projection['monthsRemaining']} bulan lagi",
                ),
                info(
                  'Sisa bunga',
                  rp((projection['totalInterestRemaining'] as num).round()),
                ),
              ],
              gap(8),
              txt(
                'Perkiraan dibulatkan ke rupiah. Rencana tidak memotong saldo.',
                12,
                muted,
              ),
              TextButton(
                onPressed: () => Navigator.pop(c, 'plan'),
                child: const Text('Atur cicilan bulanan'),
              ),
            ],
            color: raised,
            pad: 12,
          ),
      ],
    );
    if (action == null || !mounted || hidden) return;
    if (action == 'pay') return recordInstallment(loan);
    if (action == 'plan') return setLoanPlan(loan);
    final history = await book.loanHistory(loan);
    if (!mounted || hidden) return;
    await sheet<void>(
      context,
      'Riwayat sisa pokok',
      (c) => [
        txt(loan['name'], 16, white, 650),
        gap(8),
        txt(
          'Saldo akhir hari saat pokok berubah, menurut tanggal UTC server. Pembayaran pada hari yang sama digabung.',
          13,
          muted,
        ),
        info('Saldo acuan', rp(-rupiah(loan['initialBalance']))),
        for (final point in history.reversed)
          info(
            dateLabel(DateTime.parse(point['date'])),
            rp(-rupiah(point['amount'])),
          ),
      ],
    );
  }

  Future<void> setLoanPlan(Json loan) async {
    final before = loan['loanDetails']['plannedPayment'];
    final v = await _form(
      context,
      'Atur cicilan bulanan',
      {
        'plan': _Field(
          'Total per bulan (Rp)',
          numeric: true,
          optional: true,
          initial: before == null ? '' : '${rupiah(before)}',
        ),
      },
      hint: 'Masukkan pokok dan bunga dalam satu nominal. Kosongkan untuk menghapus rencana.',
    );
    if (v == null || !mounted || hidden) return;
    final plan = int.tryParse(v['plan']!);
    if (plan == 0) {
      return warn('Masukkan nominal positif atau kosongkan rencana.');
    }
    if (plan == before) return;
    await submit(book.loanPlan(loan, plan), 'Rencana bulanan', [
      info('Pinjaman', loan['name']),
      info('Sebelumnya', before == null ? 'Belum diatur' : rp(rupiah(before))),
      info('Rencana baru', plan == null ? 'Hapus rencana' : rp(plan)),
      txt('Saldo tidak berubah.', 13, muted),
    ]);
  }

  Future<void> recordInstallment(Json loan) async {
    if (sources.isEmpty) return addAccount();
    final due = -rupiah(loan['currentBalance']);
    final labelId = book.categories
        .where((c) => c['key'] == 'financial-expenses')
        .firstOrNull?['id'];
    final v = await _form(
      context,
      'Catat cicilan',
      {
        'from': _Field(
          'Rekening',
          choices: sources,
          initial: sources.containsKey(bank) ? bank! : '',
        ),
        'total': const _Field('Total dibayar (Rp)', numeric: true),
        'interest': const _Field(
          'Bagian bunga (Rp)',
          numeric: true,
          optional: true,
        ),
        if (labels.isNotEmpty)
          'category': _Field(
            'Kategori bunga',
            choices: {'': 'Pilih kategori', ...labels},
            initial: labels.containsKey(labelId) ? labelId : '',
          ),
        'note': _Field('Catatan', initial: "Cicilan ${loan['name']}"),
      },
      hint:
          "${loan['name']} · Sisa pokok ${rp(due)}. Masukkan rincian pembayaran uji. Kosongkan bunga untuk membayar pokok saja.",
    );
    if (v == null || !mounted || hidden) return;
    final total = int.parse(v['total']!);
    final interest = int.tryParse(v['interest']!) ?? 0;
    final principal = total - interest;
    final source = v['from']!;
    if (principal <= 0) {
      return warn('Bunga harus lebih kecil dari total cicilan.');
    }
    if (principal > due) return warn('Pokok melebihi sisa pinjaman.');
    if (interest > 0 && !labels.containsKey(v['category'])) {
      return warn('Pilih kategori untuk mencatat bunga.');
    }
    if (v['note']!.length > 990) return warn('Catatan maksimal 990 karakter.');
    final after = rupiah(
      rupiah(book.account(source)['currentBalance']) - total,
    );
    final command = book.installment(
      loan: loan,
      source: source,
      total: total,
      interest: interest,
      category: v['category'],
      note: v['note']!,
    );
    await submit(command, 'Periksa cicilan', [
      figure(rp(-total), 26),
      info('Pinjaman', loan['name']),
      info('Pokok', rp(principal)),
      info('Bunga', rp(interest)),
      if (interest > 0) info('Kategori bunga', labels[v['category']]!),
      info('Rekening', sources[source]!),
      info('Saldo akhir', rp(after)),
      info('Sisa pokok', due == principal ? 'Lunas' : rp(due - principal)),
      info('Catatan', v['note']!),
      if (after < 0) txt('Saldo rekening akan negatif.', 13, lemon),
      txt(
        'Hanya mencatat di buku server. Tidak mengirim uang ke pemberi pinjaman.',
        13,
        muted,
      ),
    ]);
  }
}
