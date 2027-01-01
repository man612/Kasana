part of 'server.dart';

extension _Exchange on _ServerPageState {
  BookBridge? get bridge => widget.local?.workspace.store == null
      ? null
      : BookBridge(widget.local!, book);
  String get pairing =>
      'Satu kali salin ke buku pilihan. Perubahan selanjutnya tetap terpisah. Buku lokal akan terkait dengan pengguna ${api.owner.actor} di ${api.origin.host}.';

  Future<void> sendLocal() async {
    final link = bridge!;
    try {
      final items = await link.available();
      if (!mounted || hidden) return;
      if (items.isEmpty) return warn('Tidak ada transaksi lokal baru.');
      final local = link.book;
      final line = await sheet<Line>(
        context,
        'Kirim dari buku lokal',
        (c) => [
          txt('Pilih transaksi. Saldo awal rekening tidak dikirim.', 13, muted),
          SizedBox(
            height: MediaQuery.sizeOf(c).height * .45,
            child: ListView.builder(
              itemCount: items.length,
              itemBuilder: (_, i) {
                final item = items[i];
                return ListTile(
                  contentPadding: EdgeInsets.zero,
                  title: txt(item.title, 14),
                  subtitle: txt(
                    '${local.date(item)} · ${local.banks[item.bank]}\n${item.signed}',
                    13,
                    muted,
                  ),
                  onTap: () => Navigator.pop(c, item),
                );
              },
            ),
          ),
        ],
      );
      if (!mounted || line == null) return;
      if (line.transfer && sources.length < 2) {
        return warn('Perlu dua rekening server aktif.');
      }
      final category = book.categories
          .where(
            (c) =>
                c['key'] ==
                [
                  'food',
                  'transportation',
                  'shopping',
                  'income',
                  '',
                ][line.category],
          )
          .firstOrNull;
      final fields = await _form(context, 'Pilih tujuan server', {
        'source': _Field('Rekening server', choices: sources),
        if (line.transfer)
          'destination': _Field(
            'Tujuan transfer',
            choices: sources,
            initial: sources.keys.last,
          )
        else
          'category': _Field(
            'Kategori server',
            choices: labels,
            initial: category?['id'] ?? '',
          ),
      }, hint: '${line.title} · ${line.signed} · ${local.banks[line.bank]}');
      if (!mounted || fields == null) return;
      final source = fields['source']!, destination = fields['destination'];
      if (source == destination) return warn('Pilih dua rekening berbeda.');
      final start = rupiah(book.account(source)['currentBalance']);
      if (!await _review(context, 'Kirim ke server?', [
            txt(line.title, 16),
            figure(line.signed, 24),
            info('Tanggal', local.date(line)),
            info('Pembayaran', line.via),
            if (!line.transfer) info('Kategori', labels[fields['category']]!),
            info('Rekening', sources[source]!),
            info('Saldo sebelum', rp(start)),
            info('Saldo sesudah', rp(start + line.value)),
            if (destination != null) ...[
              info('Tujuan', sources[destination]!),
              info(
                'Saldo tujuan akhir',
                rp(
                  rupiah(book.account(destination)['currentBalance']) -
                      line.value,
                ),
              ),
            ],
            txt(pairing, 12, muted),
          ], action: 'Kirim transaksi') ||
          !mounted) {
        return;
      }
      await run(() async {
        await link.send(
          line,
          source,
          destination: destination,
          category: fields['category'],
        );
        notice = 'Bukti diterima. Saldo lokal tetap.';
      });
    } catch (e) {
      if (mounted) {
        warn(
          e is StateError
              ? 'Periksa akun yang terkait dengan buku lokal.'
              : explain(e),
        );
      }
    }
  }

  Future<void> receiveRemote(Json row) async {
    final link = bridge!, local = link.book;
    if (local.accounts.isEmpty) return warn('Tambahkan rekening lokal dahulu.');
    final income = row['transactionType'] == 'income';
    final fields = await _form(context, 'Tujuan di perangkat', {
      'bank': _Field(
        'Rekening lokal',
        choices: {for (final (i, name) in local.banks.indexed) '$i': name},
      ),
      if (!income)
        'category': _Field(
          'Kategori lokal',
          choices: {for (int i = 0; i < 3; i++) '$i': categories[i]},
        ),
    });
    if (!mounted || fields == null) return;
    final target = int.parse(fields['bank']!),
        cat = income ? 3 : int.parse(fields['category']!);
    final delta = (income ? 1 : -1) * rupiah(row['amount']);
    final start = local.balance(target);
    if (!await _review(context, 'Salin transaksi?', [
          figure(rp(delta), 22),
          info('Catatan', row['note'] ?? '—'),
          info('Tanggal', dateLabel(local.local(DateTime.parse(row['time'])))),
          info('Dari', sources[row['accountId']]!),
          info('Rekening lokal', local.banks[target]),
          info('Kategori', categories[cat]),
          info('Saldo lokal awal', rp(start)),
          info('Saldo lokal akhir', rp(start + delta)),
          txt('$pairing Salinan tetap di perangkat setelah keluar.', 12, muted),
        ], action: 'Salin transaksi') ||
        !mounted) {
      return;
    }
    await run(() async {
      try {
        await link.receive(row, target, cat, start);
        notice = 'Tercatat di buku lokal.';
      } on Refusal {
        rethrow;
      } catch (_) {
        notice =
            'Tidak disalin. Periksa riwayat, akun terkait dan saldo lokal.';
      }
    });
  }
}
