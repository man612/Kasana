part of 'server.dart';

extension _Organizer on _ServerPageState {
  Future<void> organize(Collection section) async {
    final all = await section.load(api);
    if (!mounted) return;
    final choice = await sheet<Json>(
      context,
      section.title,
      (c) => [
        LajurAction('Tambah', () => Navigator.pop(c, <String, dynamic>{})),
        if (section == Collection.rules && all.length > 1)
          TextButton(
            onPressed: () => Navigator.pop(c, {'reorder': true}),
            child: const Text('Susun aturan'),
          ),
        if (all.isEmpty) ...[gap(16), txt('Belum ada data.', 13, muted)],
        if (section == Collection.payees && all.length == 200)
          txt('Menampilkan 200 penerima pertama.', 13, muted),
        if (section == Collection.deals)
          txt('Hanya investasi dalam IDR.', 13, muted),
        for (final (index, row) in all.indexed)
          ListTile(
            contentPadding: EdgeInsets.zero,
            title: Text(row['name']),
            subtitle: Text(switch (section) {
              Collection.payees =>
                "${row['stats']?['transactionCount'] ?? 0} transaksi",
              Collection.groups => "${row['transactionCount']} transaksi",
              Collection.trackers =>
                row['limitAmount'] == null
                    ? 'Tanpa batas'
                    : "Batas ${rp(rupiah(row['limitAmount']))}",
              Collection.rules =>
                "Urutan ${index + 1} · ${row['isEnabled'] == true ? 'Aktif' : 'Nonaktif'}",
              Collection.platforms => 'Lihat platform',
              Collection.deals =>
                "${row['investmentDate']} · ${_principal(row)}",
            }),
            onTap: () => Navigator.pop(c, row),
          ),
      ],
    );
    if (!mounted || choice == null) return;
    if (section == Collection.rules && choice['reorder'] == true) {
      return reorderRules(all);
    }
    if (choice.isEmpty) return createItem(section);
    final path = '${section.path}/${choice['id']}';
    final name = choice['name'] as String;
    switch (section) {
      case Collection.rules:
        await previewRule(choice, path: path);
      case Collection.groups:
        final detail = await api.exchange(path);
        if (!mounted) return;
        final tx = rowsOf(detail['transactions']);
        await sheet<void>(
          context,
          name,
          (c) => [
            info('Anggota', '${tx.length} transaksi'),
            if (detail['netRefAmount'] != null)
              info('Arus bersih', rp(rupiah(detail['netRefAmount']))),
            ...tx.map(_movement),
          ],
        );
      case Collection.trackers:
        await showTracker(path);
      case Collection.payees:
        await showPayee(choice['id']);
      case Collection.platforms:
        final edit = await _form(context, section.title, {
          'name': _Field('Nama', initial: name),
        }, submit: 'Periksa nama');
        if (edit == null || !mounted || edit['name'] == name) return;
        await confirmItem(path, edit, [
          info('Semula', name),
          info('Nama baru', edit['name']!),
        ], method: 'PUT');
      case Collection.deals:
        await showVentureDeal(choice['id']);
    }
  }

  Future<void> showVentureDeal(String id) async {
    final generation = _generation;
    final deal = await VentureDealView.load(book, id);
    if (!mounted || !active(generation)) return;
    final edit = await sheet<String>(
      context,
      deal.name,
      (c) => [
        group([
          info(deal.platform, dateLabel(deal.date), inset: 2),
          gap(12),
          txt('Nilai tercatat', 13, muted),
          figure(deal.value, 34),
          if (!deal.valued)
            txt('Estimasi dari biaya perolehan dan distribusi.', 13, lemon),
          gap(12),
          info(
            'Laba atau rugi',
            deal.result,
            inset: 6,
            ink: deal.result.startsWith('−') ? red : white,
          ),
          info('Distribusi bersih', deal.distributions, inset: 6),
        ], color: raised),
        gap(12),
        info('Biaya perolehan', deal.cost, inset: 6),
        info('Modal awal', deal.principal, inset: 6),
        if (deal.editable &&
            pending.isEmpty &&
            deal.events.isEmpty &&
            deal.cost != 'Rp0') ...[
          gap(12),
          LajurAction('Catat investasi awal', () => Navigator.pop(c, 'value')),
        ],
        if (deal.editable && pending.isEmpty && deal.events.isNotEmpty) ...[
          gap(12),
          LajurAction('Catat arus investasi', () => Navigator.pop(c, 'cash')),
          TextButton(
            onPressed: () => Navigator.pop(c, 'value'),
            child: const Text('Catat valuasi'),
          ),
        ],
        gap(14),
        txt('Peristiwa investasi', 16, white, 650),
        if (deal.events.isEmpty) txt('Belum ada peristiwa.', 13, muted),
        for (final event in deal.events.reversed) ...[
          gap(10),
          group(
            [
              txt(ventureKind(event.kind), 14, white, 620),
              gap(4),
              txt(
                '${dateLabel(event.date)} · ${switch (event.mode) {
                  'linked' => 'Tertaut ke jurnal',
                  'out_of_wallet' => 'Di luar buku',
                  _ => 'Tanpa arus kas',
                }}',
                12,
                muted,
              ),
              if (event.gross case final gross?) info('Bruto', gross, inset: 6),
              if (event.net case final net?) info('Bersih', net, inset: 6),
              if (event.value case final value?)
                info('Nilai setelah peristiwa', value, inset: 6),
              if (event.notes case final notes? when notes.isNotEmpty)
                txt(notes),
              if (pending.isEmpty && deal.revision != null) ...[
                if (event.mode == 'out_of_wallet' &&
                    event.wholeNet != null &&
                    event.transactions.isEmpty)
                  TextButton(
                    onPressed: () => Navigator.pop(c, 'link:${event.id}'),
                    child: const Text('Tautkan mutasi jurnal'),
                  ),
                if (event.mode == 'linked') ...[
                  txt('${event.transactions.length} mutasi tertaut', 12, muted),
                  if (event.transactions.length == 1)
                    TextButton(
                      onPressed: () => Navigator.pop(c, 'unlink:${event.id}'),
                      child: const Text('Periksa tautan jurnal'),
                    ),
                ],
              ],
            ],
            color: raised,
            pad: 12,
          ),
        ],
      ],
    );
    if (edit == null || !mounted || !active(generation)) return;
    if (edit == 'cash') return _ventureCash(deal, generation);
    if (edit != 'value') {
      final [action, eventId] = edit.split(':');
      final event = deal.events.singleWhere((row) => row.id == eventId);
      return _reconcileVenture(
        deal,
        event,
        generation,
        unlink: action == 'unlink',
      );
    }
    if (deal.events.isEmpty) {
      await submit(deal.command(), 'Periksa investasi awal', [
        info('Investasi', deal.name),
        info('Biaya perolehan', deal.cost),
        info('Tanggal', dateLabel(deal.date)),
        txt('Modal dicatat di luar buku kas.', 13, muted),
      ]);
      return;
    }
    final today = localTime(widget.clock(), book.zone);
    final fields = await _form(
      context,
      'Catat valuasi',
      {
        'amount': _Field(
          'Nilai terbaru (Rp)',
          numeric: true,
          optional: true,
          validate: (s) =>
              int.tryParse(s) == null ? 'Isi nilai terbaru.' : null,
        ),
        'date': _Field(
          'Tanggal valuasi (YYYY-MM-DD)',
          initial: dayOf(today),
          validate: (s) {
            final date = parseCalendarDate(s);
            if (date == null) return 'Gunakan format YYYY-MM-DD.';
            if (date.isAfter(today)) return 'Tanggal belum tiba.';
            if (date.isBefore(deal.events.last.date)) {
              return 'Pilih tanggal sejak peristiwa terakhir.';
            }
            return null;
          },
        ),
      },
      submit: 'Periksa valuasi',
      featuredAmount: 'amount',
    );
    if (fields == null || !mounted || !active(generation)) return;
    final amount = int.parse(fields['amount']!);
    final date = parseCalendarDate(fields['date'])!;
    await submit(deal.command(amount: amount, when: date), 'Periksa valuasi', [
      _ventureReview(deal, 'Nilai terbaru', rp(amount), [
        info('Nilai sebelumnya', deal.value),
        info('Tanggal', dateLabel(date)),
      ]),
      txt('Valuasi dicatat tanpa arus kas.', 13, muted),
    ]);
  }

  Widget _ventureReview(
    VentureDealView deal,
    String label,
    String amount,
    List<Widget> details,
  ) => group([
    txt(deal.name, 15, corn, 660),
    gap(12),
    txt(label, 13, muted),
    figure(amount, 33),
    gap(10),
    ...details,
  ], color: raised);

  Future<Json?> _pickVentureJournal(
    String kind,
    DateTime date,
    int amount,
    int generation,
  ) async {
    for (var offset = 0; mounted && active(generation); offset += pageSize) {
      final rows = await book.journal(
        search: '$amount',
        day: date,
        offset: offset,
      );
      if (!mounted || !active(generation)) return null;
      final candidates = rows.where(
        (r) => VentureDealView.candidate(book, r, kind, date, amount),
      );
      final chosen = await sheet<Json>(
        context,
        'Pilih mutasi jurnal',
        (c) => [
          info('Tanggal · ${zones[book.zone]}', dateLabel(date)),
          info(ventureInflow(kind) ? 'Pemasukan' : 'Pengeluaran', rp(amount)),
          if (candidates.isEmpty)
            txt('Belum ada mutasi yang cocok di halaman ini.', 13, muted),
          for (final row in candidates)
            InkWell(onTap: () => Navigator.pop(c, row), child: _movement(row)),
          if (rows.length == pageSize)
            TextButton(
              onPressed: () => Navigator.pop(c, <String, dynamic>{}),
              child: const Text('Halaman berikutnya'),
            ),
        ],
      );
      if (chosen == null || chosen.isNotEmpty) return chosen;
    }
    return null;
  }

  Future<void> _reconcileVenture(
    VentureDealView deal,
    VentureEvent event,
    int generation, {
    required bool unlink,
  }) async {
    final row = unlink
        ? await VentureDealView.journalRow(book, event.transactions.single)
        : await _pickVentureJournal(
            event.kind,
            event.date,
            event.wholeNet!,
            generation,
          );
    if (row == null || !mounted || !active(generation)) return;
    await submit(
      deal.reconcile(book, event, row, unlink: unlink),
      unlink ? 'Periksa pelepasan tautan' : 'Periksa tautan jurnal',
      [
        info('Investasi', deal.name),
        info('Peristiwa', ventureKind(event.kind)),
        _movement(row),
        txt(
          unlink
              ? 'Mutasi kembali ke klasifikasi jurnal semula. Peristiwa tersimpan di luar buku kas dan saldo rekening tetap.'
              : 'Mutasi yang sudah tercatat akan menjadi arus investasi. Saldo rekening tetap.',
          13,
          muted,
        ),
      ],
    );
  }

  Future<void> _ventureCash(VentureDealView deal, int generation) async {
    final kind = await sheet<String>(
      context,
      'Catat arus investasi',
      (c) => [
        for (final entry in ventureCashKinds.entries)
          ListTile(
            contentPadding: EdgeInsets.zero,
            leading: Icon(
              ventureInflow(entry.key)
                  ? LucideIcons.arrow_down_left
                  : LucideIcons.arrow_up_right,
              color: ventureInflow(entry.key) ? mint : corn,
              size: 20,
            ),
            title: Text(entry.value),
            onTap: () => Navigator.pop(c, entry.key),
          ),
      ],
    );
    if (kind == null || !mounted || !active(generation)) return;
    final today = localTime(widget.clock(), book.zone);
    final carries = kind == 'distribution' || kind == 'exit';
    String? positive(String text) =>
        (int.tryParse(text) ?? 0) > 0 ? null : 'Isi rupiah lebih dari nol.';
    final fields = await _form(
      context,
      ventureKind(kind),
      {
        'gross': _Field(
          carries ? 'Bruto (Rp)' : 'Nominal (Rp)',
          numeric: true,
          validate: positive,
        ),
        if (carries)
          'net': _Field(
            'Bersih diterima (Rp)',
            numeric: true,
            validate: positive,
          ),
        if (kind == 'exit')
          'value': _Field(
            'Nilai tersisa (Rp)',
            numeric: true,
            optional: true,
            validate: (s) =>
                int.tryParse(s) == null ? 'Isi nilai, termasuk nol.' : null,
          ),
        'date': _Field(
          'Tanggal (YYYY-MM-DD)',
          initial: dayOf(today),
          validate: (s) {
            final date = parseCalendarDate(s);
            if (date == null) return 'Gunakan format YYYY-MM-DD.';
            if (date.isAfter(today)) return 'Tanggal belum tiba.';
            if (date.isBefore(deal.events.last.date)) {
              return 'Pilih tanggal sejak peristiwa terakhir.';
            }
            return null;
          },
        ),
        'mode': _Field(
          'Sumber pencatatan',
          choices: {
            if (book.usable.isNotEmpty) 'linked': 'Mutasi jurnal',
            'outside': 'Di luar buku kas',
          },
        ),
      },
      hint: carries
          ? 'Isi nilai bersih sesuai bukti pembayaran. Server memeriksa perhitungan bagi hasil.'
          : null,
      featuredAmount: 'gross',
    );
    if (fields == null || !mounted || !active(generation)) return;
    final gross = int.parse(fields['gross']!);
    final net = carries ? int.parse(fields['net']!) : gross;
    if (net > gross) {
      warn('Nominal bersih melebihi bruto.');
      return;
    }
    final date = parseCalendarDate(fields['date'])!;
    final linked = fields['mode'] == 'linked';
    final row = linked
        ? await _pickVentureJournal(kind, date, net, generation)
        : null;
    if ((linked && row == null) || !mounted || !active(generation)) return;
    final value = int.tryParse(fields['value'] ?? '');
    await submit(
      deal.cash(
        book,
        kind: kind,
        date: date,
        gross: gross,
        net: net,
        value: value,
        row: row,
      ),
      'Periksa ${ventureKind(kind).toLowerCase()}',
      [
        _ventureReview(deal, carries ? 'Bersih diterima' : 'Nominal', rp(net), [
          info('Tanggal · ${zones[book.zone]}', dateLabel(date)),
          if (carries) info('Bruto', rp(gross)),
          if (value != null) info('Nilai tersisa', rp(value)),
        ]),
        if (row != null)
          _movement(row)
        else
          txt('Dicatat di luar buku kas.', 13, muted),
        txt('Saldo rekening tetap.', 13, muted),
      ],
    );
  }

  String _principal(Json row) {
    final amount = principalOf(row['principal']);
    return amount == null ? 'Rp${row["principal"]}' : rp(amount);
  }

  Future<void> createItem(Collection section) async {
    final platforms = section == Collection.deals
        ? await Collection.platforms.load(api)
        : <Json>[];
    if (!mounted) return;
    if (section == Collection.deals && platforms.isEmpty) {
      warn('Tambahkan platform investasi privat dahulu.');
      return;
    }
    if (section == Collection.rules && labels.isEmpty) {
      warn('Tambahkan kategori dahulu.');
      return;
    }
    final form = await _form(context, section.title, {
      'name': const _Field('Nama'),
      if (section == Collection.trackers) ...{
        'limit': const _Field('Batas pengeluaran (Rp)', numeric: true),
        ..._trackerPeriodFields(),
      },
      if (section == Collection.rules) ...{
        'keyword': const _Field('Catatan pengeluaran mengandung'),
        'category': _Field('Kategori tujuan', choices: labels),
      },
      if (section == Collection.deals) ...{
        'platform': _Field(
          'Platform',
          choices: {for (final p in platforms) p['id']: p['name']},
        ),
        'principal': const _Field('Modal awal (Rp)', numeric: true),
      },
    }, submit: section == Collection.groups ? 'Pilih transaksi' : 'Periksa');
    if (form == null || !mounted) return;
    final name = form['name']!;
    final body = <String, dynamic>{'name': name};
    final review = [info(section.title, name)];
    switch (section) {
      case Collection.groups:
        return selectMembers(name, section.path, group: true);
      case Collection.rules:
        return previewRule(
          categoryRule(name, form['keyword']!, form['category']!),
        );
      case Collection.trackers:
        final amount = int.parse(form['limit']!);
        final start = form['start']!, end = form['end']!;
        if (!_orderedTrackerDays(start, end)) {
          return warn('Tanggal selesai harus pada atau setelah tanggal mulai.');
        }
        final zone = book.zone;
        body.addAll({
          'limitAmount': amount,
          'rulesEnabled': false,
          if (parseCalendarDate(start) case final day?)
            'startDate': instantOf(day, zone).toIso8601String(),
          if (parseCalendarDate(end) case final day?)
            'endDate': instantOf(
              day.add(const Duration(days: 1)),
              zone,
            ).subtract(const Duration(milliseconds: 1)).toIso8601String(),
        });
        review.addAll([
          info('Batas', rp(amount)),
          if (start.isNotEmpty) info('Mulai', _billDate(start)),
          if (end.isNotEmpty) info('Selesai', _billDate(end)),
          if (start.isNotEmpty || end.isNotEmpty)
            info('Zona buku', zones[zone]),
          txt(
            'Pilih transaksi secara manual setelah pelacak dibuat.',
            13,
            muted,
          ),
        ]);
      case Collection.deals:
        final id = form['platform']!;
        body.addAll(privateDeal(name, form['principal']!, id, book.now));
        review.addAll([
          info('Platform', platforms.firstWhere((p) => p['id'] == id)['name']),
          info('Modal', _principal(body)),
          info('Tanggal', body['investmentDate']),
          txt('Pencatatan ini tidak mendebit rekening.', 13, muted),
        ]);
      case Collection.payees || Collection.platforms:
        break;
    }
    await confirmItem(section.path, body, review);
  }

  Future<void> confirmItem(
    String path,
    Json body,
    List<Widget> review, {
    String method = 'POST',
    String action = 'Simpan',
  }) async {
    if (!await _review(context, 'Periksa perubahan', review, action: action) ||
        !mounted) {
      return;
    }
    await run(() async {
      await api.request(path, method: method, body: body);
      notice = 'Perubahan dikonfirmasi server.';
    });
  }

  Future<void> reorderRules(List<Json> rows) async {
    final generation = _generation;
    final draft = [...rows];
    final before = rows.map((row) => row['id']).toList();
    final confirm = await sheet<bool>(
      context,
      'Susun aturan',
      (c) => [
        StatefulBuilder(
          builder: (c, set) {
            void move(int old, int next) =>
                set(() => draft.insert(next, draft.removeAt(old)));
            final changed = draft.indexed.any(
              (entry) => entry.$2['id'] != before[entry.$1],
            );
            return Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                for (final (i, row) in draft.indexed)
                  Row(
                    children: [
                      Expanded(child: txt('${i + 1}. ${row['name']}', 14)),
                      IconButton(
                        tooltip: 'Naikkan ${row['name']}',
                        onPressed: i > 0 ? () => move(i, i - 1) : null,
                        icon: const Icon(LucideIcons.chevron_up),
                      ),
                      IconButton(
                        tooltip: 'Turunkan ${row['name']}',
                        onPressed: i + 1 < draft.length
                            ? () => move(i, i + 1)
                            : null,
                        icon: const Icon(LucideIcons.chevron_down),
                      ),
                    ],
                  ),
                if (changed) ...[
                  gap(10),
                  LajurAction('Periksa urutan', () => Navigator.pop(c, true)),
                ],
              ],
            );
          },
        ),
      ],
    );
    if (confirm != true || !mounted || !active(generation)) return;
    final ids = draft.map((row) => row['id']).toList();
    final approved = await _review(context, 'Periksa urutan aturan', [
      for (final (i, row) in draft.indexed)
        if (row['id'] != before[i]) info('Urutan ${i + 1}', row['name']),
      txt('Aturan aktif akan diperiksa sesuai urutan ini.', 13, muted),
    ]);
    if (!approved || !mounted || !active(generation)) return;
    await run(() async {
      final saved = rowsOf(
        await api.request(
          '/automations/reorder',
          method: 'PUT',
          body: {'ids': ids, 'before': before},
        ),
      );
      if (saved.length != ids.length ||
          saved.indexed.any((entry) => entry.$2['id'] != ids[entry.$1])) {
        throw const Refusal(502);
      }
      notice = 'Urutan aturan disimpan.';
    });
  }

  Future<void> previewRule(Json rule, {String? path}) async {
    final keyword = ruleKeyword(rule);
    final category = keyword == null
        ? null
        : labels[rule['actions'][0]['categoryId']];
    if (category == null) {
      warn(
        'Aturan kompleks atau kategori belum didukung. Tidak ada perubahan.',
      );
      return;
    }
    final preview = await api.exchange(
      '/automations/preview',
      body: {'conditions': rule['conditions'], 'limit': 5},
    );
    if (!mounted) return;
    final active = rule['isEnabled'] == true;
    await confirmItem(
      path ?? '/automations',
      path == null ? rule : {'isEnabled': !active},
      [
        info('Aturan', rule['name']),
        info('Catatan berisi', keyword!),
        info('Kategori pengeluaran', category),
        info(
          'Cocok',
          "${preview['matchedCount']} dari ${preview['scannedCount']} diperiksa",
        ),
        txt(
          'Hanya transaksi impor atau integrasi yang memenuhi syarat. Entri manual dan riwayat tersimpan tetap sama.',
          13,
          muted,
        ),
        if (path == null)
          txt(
            'Aturan disimpan nonaktif. Buka lagi untuk mengaktifkan.',
            13,
            mint,
          ),
        for (final row in rowsOf(preview['matches'])) _movement(row),
      ],
      method: path == null ? 'POST' : 'PATCH',
      action: path == null
          ? 'Simpan nonaktif'
          : active
          ? 'Nonaktifkan'
          : 'Aktifkan',
    );
  }

  Widget _movement(Json row) {
    final time = localTime(DateTime.parse(row['time']), book.zone);
    final amount =
        rupiah(row['amount']) * (row['transactionType'] == 'expense' ? -1 : 1);
    return ListTile(
      contentPadding: EdgeInsets.zero,
      title: Text(row['note'] ?? 'Transaksi'),
      subtitle: Text(
        "${dateLabel(time)} · ${sources[row['accountId']] ?? 'Rekening terkait'}\n${rp(amount)}",
      ),
    );
  }

  Future<List<Json>> recentPersonal({DateTime? first, DateTime? last}) async =>
      (await book.journal(first: first, last: last))
          .where(
            (t) =>
                sources.containsKey(t['accountId']) &&
                t['transferNature'] == 'not_transfer' &&
                (first == null || !DateTime.parse(t['time']).isBefore(first)) &&
                (last == null || !DateTime.parse(t['time']).isAfter(last)),
          )
          .toList();

  Future<void> reviewMovements() async {
    final choice = await options(context, 'Periksa mutasi', [
      'Riwayat impor Flutter',
      for (final review in ReviewList.values) review.title,
    ], -1);
    if (!mounted || choice == null) return;
    if (choice == 0) return showImportHistory();
    final review = ReviewList.values[choice - 1];
    Json? base;
    if (review == ReviewList.transfers) {
      final recent = await recentPersonal();
      if (!mounted) return;
      base = await sheet<Json>(
        context,
        'Pilih transaksi',
        (c) => [
          txt('Halaman pertama jurnal pribadi, tanpa transfer.', 13, muted),
          if (recent.isEmpty) txt('Belum ada transaksi yang sesuai.'),
          for (final item in recent)
            InkWell(
              onTap: () => Navigator.pop(c, item),
              child: _movement(item),
            ),
        ],
      );
      if (!mounted || base == null) return;
    }
    final result = await review.load(api, transaction: base?['id']);
    if (!mounted) return;
    final items = review == ReviewList.transfers
        ? result.where((e) => sources.containsKey(e['accountId'])).toList()
        : result;
    await sheet<void>(
      context,
      review.title,
      (c) => [
        txt(
          'Hanya untuk pemeriksaan. Saldo dan catatan tidak berubah.',
          13,
          muted,
        ),
        if (base != null) ...[
          gap(16),
          txt('Transaksi pilihan', 13, mint),
          _movement(base),
          txt('Kemungkinan pasangan', 13, mint),
        ],
        if (review == ReviewList.imports)
          txt(
            'Maksimal 30 kelompok impor terakhir yang tercatat di server.',
            13,
            muted,
          ),
        if (items.isEmpty) ...[gap(14), txt('Belum ada data yang sesuai.')],
        if (items.length > 30)
          txt('Menampilkan 30 dari ${items.length} hasil.', 13, muted),
        for (final item in items.take(30)) ...[
          const Divider(),
          ...switch (review) {
            ReviewList.transfers => [
              _movement(item),
              info(
                'Selisih nominal',
                rp((rupiah(item['amount']) - rupiah(base!['amount'])).abs()),
              ),
            ],
            ReviewList.pending => [
              info('Tertunda', "${item['pendingDays']} hari"),
              _movement(item['transaction']),
              if (item['candidate'] != null) ...[
                txt('Kandidat', 13, mint),
                _movement(item['candidate']),
              ],
            ],
            ReviewList.history => [
              info(
                item['type'] == 'merge' ? 'Digabung' : 'Dikeluarkan',
                dateLabel(
                  localTime(DateTime.parse(item['removedAt']), book.zone),
                ),
              ),
              for (final row in rowsOf(item['transactions'])) _movement(row),
              if (item['survivor'] != null) ...[
                txt('Dipertahankan', 13, mint),
                _movement(item['survivor']),
              ],
            ],
            ReviewList.imports => [
              info(
                '${item['source']}',
                dateLabel(
                  localTime(DateTime.parse(item['importedAt']), book.zone),
                ),
              ),
              info('Transaksi', "${item['transactionCount']}"),
              info('Rekening baru', "${item['createdAccountCount']}"),
            ],
          },
        ],
      ],
    );
  }

  Future<void> selectMembers(
    String name,
    String path, {
    required bool group,
    DateTime? first,
    DateTime? last,
  }) async {
    final recent = await recentPersonal(first: first, last: last);
    if (!mounted) return;
    final minimum = group ? 2 : 1;
    final period = first != null || last != null;
    if (recent.length < minimum) {
      warn(
        period
            ? 'Belum ada transaksi pribadi yang dapat dipilih pada periode ini.'
            : 'Perlu minimal $minimum transaksi pribadi selain transfer pada halaman pertama jurnal.',
      );
      return;
    }
    final selected = <String>{};
    final check = await sheet<bool>(
      context,
      name,
      (c) => [
        txt(
          period
              ? 'Pilih transaksi pribadi pada periode pelacak.'
              : 'Pilih minimal $minimum transaksi dari halaman pertama jurnal. Transfer dikecualikan.',
          13,
          muted,
        ),
        StatefulBuilder(
          builder: (c, set) => Column(
            children: [
              for (final row in recent)
                CheckboxListTile(
                  contentPadding: EdgeInsets.zero,
                  title: _movement(row),
                  value: selected.contains(row['id']),
                  onChanged: (on) => set(() {
                    if (on == true) {
                      selected.add(row['id']);
                    } else {
                      selected.remove(row['id']);
                    }
                  }),
                ),
              FilledButton(
                onPressed: selected.length < minimum
                    ? null
                    : () => Navigator.pop(c, true),
                child: Text('Periksa (${selected.length})'),
              ),
            ],
          ),
        ),
      ],
    );
    if (check != true || !mounted) return;
    await confirmItem(
      path,
      {if (group) 'name': name, 'transactionIds': selected.toList()},
      [
        info(group ? 'Kelompok' : 'Pelacak', name),
        txt('Transaksi yang dipilih tidak dicatat ulang.', 13, muted),
        for (final row in recent)
          if (selected.contains(row['id'])) _movement(row),
      ],
    );
  }
}
