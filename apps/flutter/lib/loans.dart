part of 'server.dart';

extension _Loans on _ServerPageState {
  Future<void> showLoan(String id) async {
    final generation = _generation;
    final loan = await book.loanDetail(id);
    if (!mounted || !active(generation)) return;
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
          if (pending.isEmpty)
            TextButton.icon(
              style: TextButton.styleFrom(minimumSize: const Size(48, 48)),
              onPressed: () => Navigator.pop(c, 'link'),
              icon: const Icon(LucideIcons.link, size: 18),
              label: const Text('Tautkan pokok lama'),
            ),
          if (pending.isEmpty && labels.isNotEmpty)
            TextButton.icon(
              style: TextButton.styleFrom(minimumSize: const Size(48, 48)),
              onPressed: () => Navigator.pop(c, 'mixed'),
              icon: const Icon(LucideIcons.scissors, size: 18),
              label: const Text('Pisahkan pokok dan bunga'),
            ),
          gap(8),
        ],
        FilledButton.icon(
          style: FilledButton.styleFrom(
            minimumSize: const Size(48, 48),
            backgroundColor: raised,
            foregroundColor: white,
          ),
          onPressed: () => Navigator.pop(c, 'manage'),
          icon: const Icon(LucideIcons.receipt, size: 18),
          label: const Text('Kelola cicilan'),
        ),
        TextButton(
          onPressed: () => Navigator.pop(c, 'history'),
          child: const Text('Riwayat sisa pokok'),
        ),
        TextButton(
          onPressed: () => Navigator.pop(c, 'events'),
          child: const Text('Peristiwa pinjaman'),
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
    if (action == null || !mounted || !active(generation)) return;
    if (action == 'mixed') return choosePrincipal(loan, mixed: true);
    if (action == 'link') return choosePrincipal(loan);
    if (action == 'manage') return manageInstallments(loan);
    if (action == 'pay') return recordInstallment(loan);
    if (action == 'plan') return setLoanPlan(loan);
    if (action == 'events') return showLoanEvents(loan, generation);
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

  Future<void> showLoanEvents(Json loan, int generation) async {
    final events = rowsOf(loan['loanDetails']['events'] ?? []);
    String value(Object? n, String Function(num) format) =>
        n is num ? format(n) : 'Belum diatur';
    String money(num n) => rp(rupiah(n));
    String rate(num n) => '${'$n'.replaceAll('.', ',')}%';
    String months(num n) => '$n bulan';
    final add = await sheet<bool>(
      context,
      'Peristiwa pinjaman',
      (c) => [
        txt(loan['name'], 16, white, 650),
        gap(8),
        if (pending.isEmpty)
          LajurAction('Tambah catatan', () => Navigator.pop(c, true)),
        gap(8),
        if (events.isEmpty) txt('Belum ada peristiwa.', 14, muted),
        for (final event in events.reversed) ...[
          switch (event['type']) {
            'note' => txt(event['text'], 15),
            'paid_off' => txt('Lunas', 15, mint),
            'planned_payment_change' => info(
              'Rencana bulanan',
              '${value(event['from'], money)} → ${value(event['to'], money)}',
            ),
            'balance_correction' => info(
              'Koreksi sisa pokok',
              '${value(event['from'], money)} → ${value(event['to'], money)}',
            ),
            'rate_change' => info(
              'Bunga per tahun',
              '${value(event['from'], rate)} → ${value(event['to'], rate)}',
            ),
            'term_change' => info(
              'Tenor',
              '${value(event['from'], months)} → ${value(event['to'], months)}',
            ),
            _ => txt('Peristiwa pinjaman lain', 15),
          },
          if (DateTime.tryParse('${event['at']}') case final time?)
            txt(dateLabel(localTime(time, book.zone)), 13, muted),
          gap(14),
        ],
      ],
    );
    if (add != true || !mounted || !active(generation)) return;
    final form = await _form(context, 'Tambah catatan pinjaman', {
      'note': _Field(
        'Catatan',
        multiline: true,
        validate: (note) =>
            note.length > 2000 ? 'Maksimal 2.000 karakter' : null,
      ),
    });
    if (form == null || !mounted || !active(generation)) return;
    final note = form['note']!;
    await submit(book.loanNote(loan, note), 'Simpan catatan pinjaman', [
      info('Pinjaman', loan['name']),
      txt(note, 15),
      txt('Saldo tidak berubah.', 13, muted),
    ]);
  }

  Future<void> choosePrincipal(Json loan, {bool mixed = false}) async {
    final generation = _generation;
    int offset = 0;
    while (active(generation)) {
      final page = await book.journal(offset: offset);
      if (!mounted || !active(generation)) return;
      final choices = page
          .where((tx) => book.principalCandidate(loan, tx, mixed: mixed))
          .toList();
      final index = await sheet<int>(
        context,
        mixed ? 'Pisahkan pokok dan bunga' : 'Tautkan pokok lama',
        (c) => [
          txt(loan['name'], 16, white, 650),
          gap(4),
          txt("Sisa pokok ${rp(-rupiah(loan['currentBalance']))}", 14, muted),
          gap(14),
          txt(
            mixed
                ? 'Pilih satu pengeluaran yang mencakup pokok dan bunga saja.'
                : 'Pilih pengeluaran khusus pokok. Lewati pembayaran yang masih mencakup bunga atau biaya.',
            14,
          ),
          gap(12),
          if (choices.isEmpty)
            txt('Tidak ada pengeluaran yang sesuai di halaman ini.', 14, muted)
          else
            group(
              [
                for (final (i, tx) in choices.indexed)
                  button(
                    '${expenseTitle(tx)}, ${sources[tx['accountId']]}, ${expenseTime(tx)}, ${rp(tx['amount'])}',
                    () => Navigator.pop(c, i),
                    Padding(
                      padding: const EdgeInsets.symmetric(
                        vertical: 10,
                        horizontal: 4,
                      ),
                      child: Row(
                        children: [
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                txt(expenseTitle(tx), 15, white, 620),
                                gap(4),
                                txt(
                                  '${sources[tx['accountId']]} · ${expenseTime(tx)}',
                                  13,
                                  muted,
                                ),
                                gap(6),
                                figure(rp(rupiah(tx['amount'])), 19),
                              ],
                            ),
                          ),
                          gap(8),
                          const Icon(
                            LucideIcons.chevron_right,
                            color: muted,
                            size: 18,
                          ),
                        ],
                      ),
                    ),
                  ),
              ],
              color: raised,
              pad: 12,
            ),
          if (offset > 0)
            TextButton(
              onPressed: () => Navigator.pop(c, -1),
              child: const Text('Lebih baru'),
            ),
          if (page.length == pageSize)
            TextButton(
              onPressed: () => Navigator.pop(c, -2),
              child: const Text('Lebih lama'),
            ),
        ],
      );
      if (!mounted || index == null || !active(generation)) return;
      if (index >= 0) {
        final tx = choices[index];
        if (!mixed) return reviewPrincipal(loan, tx, unlink: false);
        final total = rupiah(tx['amount']);
        final due = -rupiah(loan['currentBalance']);
        final label = book.categories
            .where((c) => c['key'] == 'financial-expenses')
            .firstOrNull?['id'];
        final values = await _form(
          context,
          'Rincian cicilan lama',
          {
            'interest': _Field(
              'Bagian bunga (Rp)',
              numeric: true,
              validate: (text) {
                final n = int.tryParse(text) ?? 0;
                if (n >= total) return 'Bunga harus lebih kecil dari total.';
                if (total - n > due) return 'Pokok melebihi sisa pinjaman.';
                return null;
              },
            ),
            'category': _Field(
              'Kategori bunga',
              choices: {'': 'Pilih kategori', ...labels},
              initial: labels.containsKey(label) ? label : '',
            ),
          },
          hint:
              '${expenseTitle(tx)} · ${rp(total)}. Salin nominal bunga dari rincian pembayaran. Sisa pokok ${rp(due)}.',
        );
        if (values == null || !active(generation)) return;
        if (!labels.containsKey(values['category'])) {
          return warn('Pilih kategori bunga.');
        }
        return reviewPrincipal(
          loan,
          tx,
          unlink: false,
          interest: int.parse(values['interest']!),
          category: values['category'],
        );
      }
      offset += index == -1 ? -pageSize : pageSize;
    }
  }

  Future<void> reviewPrincipal(
    Json loan,
    Json row, {
    required bool unlink,
    int interest = 0,
    String? category,
  }) async {
    final generation = _generation;
    if (!active(generation)) return;
    final command = book.principalCommand(
      loan,
      row,
      unlink: unlink,
      interest: interest,
      category: category,
    );
    if (unlink) interest = rupiah(row['interest']);
    final value = unlink
        ? rupiah(row['principal'])
        : rupiah(row['amount']) - interest;
    final mixed = interest > 0;
    final inset = mixed ? 8.0 : 13.0;
    final source = book.account(row[unlink ? 'source' : 'accountId']);
    final before = -rupiah(loan['currentBalance']);
    final after = before + (unlink ? value : -value);
    if (!await _review(
          context,
          unlink
              ? 'Lepas tautan?'
              : mixed
              ? 'Pisahkan cicilan?'
              : 'Tautkan sebagai pokok?',
          [
            txt(expenseTitle(row), 16, white, 620),
            gap(4),
            figure(rp(value + interest), 28),
            gap(4),
            txt(expenseTime(row), 14, muted),
            gap(14),
            group([
              info('Pinjaman', loan['name'], inset: inset),
              if (mixed) ...[
                gap(6),
                SizedBox(
                  height: 9,
                  child: Row(
                    children: [
                      Expanded(
                        flex: value,
                        child: Container(decoration: fill(corn, 6)),
                      ),
                      gap(3),
                      Expanded(
                        flex: interest,
                        child: Container(decoration: fill(lemon, 6)),
                      ),
                    ],
                  ),
                ),
                gap(10),
                info('Pokok', rp(value), inset: inset, ink: corn),
                info('Bunga', rp(interest), inset: inset, ink: lemon),
                if (!unlink)
                  info('Kategori bunga', labels[category]!, inset: inset),
              ],
              info('Sisa saat ini', rp(before), inset: inset),
              info(
                'Sisa setelahnya',
                after == 0 ? 'Lunas' : rp(after),
                ink: unlink ? white : mint,
                inset: inset,
              ),
            ], color: raised),
            gap(12),
            txt(
              "Saldo ${source['name']} tetap ${rp(rupiah(source['currentBalance']))}.",
              14,
              white,
              600,
            ),
            gap(6),
            txt(
              mixed
                  ? (unlink
                        ? 'Pokok dan bunga tetap menjadi dua pengeluaran terpisah. Sisa pinjaman naik sebesar pokok.'
                        : 'Pokok mengurangi utang. Bunga tetap terpisah meski tautan dilepas.')
                  : unlink
                  ? 'Catatan kembali menjadi pengeluaran biasa. Tidak ada uang yang dikembalikan.'
                  : 'Seluruh nominal mengurangi pokok dan keluar dari total belanja. Pastikan bunga sudah terpisah.',
              14,
              muted,
            ),
          ],
          action: unlink
              ? 'Lepas tautan'
              : mixed
              ? 'Pisahkan dan tautkan'
              : 'Tautkan pokok',
        ) ||
        !active(generation)) {
      return;
    }
    await run(() async {
      await book.submit(command);
      notice = unlink
          ? 'Tautan dilepas. Pengeluaran tetap di jurnal.'
          : 'Pokok tertaut. Saldo sumber tetap.';
    });
  }

  Future<void> manageInstallments(Json loan) async {
    var offset = 0;
    while (mounted && !hidden) {
      final page = await book.installments(loan, offset: offset);
      if (!mounted || hidden) return;
      final items = rowsOf(page['items']);
      final left = -rupiah(loan['currentBalance']);
      final index = await sheet<int>(
        context,
        'Kelola cicilan',
        (c) => [
          txt(loan['name'], 16, white, 650),
          gap(4),
          txt(
            items.any((item) => item['linked'] == true)
                ? 'Lepas tautan untuk mengembalikan pokok ke pengeluaran biasa. Bunga terpisah tetap tercatat.'
                : 'Pembayaran dengan bukti LAJUR. Pokok dan bunga selalu berubah bersama.',
            13,
            muted,
          ),
          if (items.isEmpty && page['unavailable'] == 0) ...[
            gap(16),
            txt('Belum ada cicilan yang bisa dikelola.', 14),
          ],
          if (page['unavailable'] > 0) ...[
            gap(12),
            txt(
              'Ada cicilan yang tidak lagi lengkap atau tidak dapat dipulihkan.',
              13,
              lemon,
            ),
          ],
          for (final (i, item) in items.indexed) ...[
            gap(12),
            installmentCard(item, left, () => Navigator.pop(c, i)),
          ],
          if (offset > 0)
            TextButton(
              onPressed: () => Navigator.pop(c, -1),
              child: const Text('Lebih baru'),
            ),
          if (page['hasNext'] == true)
            TextButton(
              onPressed: () => Navigator.pop(c, -2),
              child: const Text('Lebih lama'),
            ),
        ],
      );
      if (index == null || !mounted || hidden) return;
      if (index < 0) {
        offset += index == -1 ? -10 : 10;
        continue;
      }
      final item = items[index];
      if (item['linked'] == true) {
        return reviewPrincipal(loan, item, unlink: true);
      }
      final restore = item['cancelled'] == true;
      final source = item['source'] as String;
      final principal = rupiah(item['principal']),
          interest = rupiah(item['interest']);
      final delta = (principal + interest) * (restore ? -1 : 1);
      final after = rupiah(
        rupiah(book.account(source)['currentBalance']) + delta,
      );
      final due = left + (restore ? -principal : principal);
      final command = book.changeInstallment(loan, item);
      final approved = await _review(
        context,
        restore ? 'Pulihkan cicilan' : 'Batalkan cicilan',
        [
          txt('Perubahan saldo · ${sources[source]}', 14, muted),
          gap(4),
          figure(
            '${restore ? '−' : '+'}${rp(delta.abs())}',
            26,
            restore ? white : mint,
          ),
          gap(16),
          group([
            info('Pinjaman', loan['name']),
            info(
              'Pembayaran',
              dateLabel(localTime(DateTime.parse(item['time']), book.zone)),
            ),
            if (item['note'] != '') info('Catatan', item['note']),
            info('Pokok', rp(principal)),
            info('Bunga', rp(interest)),
          ], color: raised),
          info('Saldo akhir', rp(after)),
          info('Sisa pokok', due == 0 ? 'Lunas' : rp(due)),
          if (after < 0) txt('Saldo rekening akan negatif.', 13, lemon),
          txt(
            restore ? 'Cicilan kembali tercatat. Tidak ada transfer uang.' : 'Cicilan dipindahkan ke sampah. Tidak ada pengembalian uang dari bank.',
            13,
            muted,
          ),
        ],
        action: restore ? 'Pulihkan' : 'Batalkan cicilan ini',
      );
      if (!mounted || hidden) return;
      if (!approved) continue;
      await run(() async {
        await book.submit(command);
        notice = restore ? 'Cicilan dipulihkan.' : 'Cicilan dibatalkan.';
      });
      return;
    }
  }

  Widget installmentCard(Json item, int left, VoidCallback open) {
    final linked = item['linked'] == true;
    final restore = item['cancelled'] == true;
    final principal = rupiah(item['principal']),
        interest = rupiah(item['interest']);
    final day = dateLabel(localTime(DateTime.parse(item['time']), book.zone));
    final unavailable = restore && principal > left;
    return group([
      gap(8),
      Row(
        children: [
          disc(
            restore ? LucideIcons.rotate_ccw : LucideIcons.check,
            base: panel,
            ink: restore ? lemon : mint,
          ),
          gap(10),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                txt(
                  linked
                      ? 'Tertaut dari jurnal'
                      : restore
                      ? 'Dibatalkan'
                      : 'Tercatat',
                  13,
                  restore ? lemon : mint,
                  650,
                ),
                txt('$day · ${sources[item['source']]}', 13, muted),
              ],
            ),
          ),
        ],
      ),
      gap(12),
      figure(rp(principal + interest), 22),
      gap(4),
      txt(
        linked && interest == 0
            ? 'Pokok dari pengeluaran lama'
            : 'Pokok ${rp(principal)} · Bunga ${rp(interest)}',
        13,
        muted,
      ),
      if (item['note'] != '') ...[
        gap(6),
        Text(
          item['note'],
          maxLines: 2,
          overflow: TextOverflow.ellipsis,
          style: face(14),
        ),
      ],
      gap(12),
      if (unavailable)
        txt(
          'Pokok melebihi sisa pinjaman. Pemulihan tidak tersedia.',
          13,
          lemon,
        )
      else if (pending.isNotEmpty)
        txt('Selesaikan perintah tertunda dahulu.', 13, muted)
      else
        FilledButton(
          onPressed: open,
          style: FilledButton.styleFrom(
            minimumSize: const Size(48, 48),
            backgroundColor: restore ? blue : white,
            foregroundColor: restore ? white : bg,
          ),
          child: Text(
            linked
                ? 'Lepas tautan'
                : restore
                ? 'Pulihkan cicilan'
                : 'Batalkan cicilan',
            style: const TextStyle(fontSize: 14, fontWeight: FontWeight.w600),
          ),
        ),
      gap(8),
    ], color: raised);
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
