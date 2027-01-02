part of 'server.dart';

class _Field {
  final String label, initial;
  final DateTime? calendar;
  final String? Function(String)? validate;
  final Map<String, String>? choices;
  final TextInputType? keyboard;
  final bool numeric, optional, multiline, allowZero;
  const _Field(
    this.label, {
    this.initial = '',
    this.calendar,
    this.validate,
    this.choices,
    this.keyboard,
    this.numeric = false,
    this.allowZero = false,
    this.optional = false,
    this.multiline = false,
  });
}

Future<Map<String, String>?> _form(
  BuildContext context,
  String title,
  Map<String, _Field> fields, {
  String submit = 'Periksa',
  String? hint,
  String? featuredAmount,
}) {
  final values = {
    for (final e in fields.entries)
      e.key: e.value.initial.isEmpty && e.value.choices != null
          ? e.value.choices!.keys.first
          : e.value.initial,
  };
  final key = GlobalKey<FormState>();
  return sheet(
    context,
    title,
    (c) => [
      if (hint != null) txt(hint, 13, muted),
      Form(
        key: key,
        child: StatefulBuilder(
          builder: (c, set) => Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              for (final MapEntry(key: id, value: f) in fields.entries) ...[
                gap(10),
                if (f.calendar case final now?)
                  button(
                    '${f.label}, ${_billDate(values[id])}',
                    () async {
                      final date = await _pickBillDay(c, values[id]!, now);
                      if (!c.mounted || date == null) return;
                      set(() => values[id] = date);
                    },
                    Row(
                      children: [
                        const Icon(
                          LucideIcons.calendar_days,
                          size: 18,
                          color: corn,
                        ),
                        gap(10),
                        Expanded(child: info(f.label, _billDate(values[id]))),
                      ],
                    ),
                  )
                else if (f.choices case final choices?)
                  button(
                    '${f.label}, ${choices[values[id]] ?? 'Pilih'}',
                    () async {
                      final keys = choices.keys.toList();
                      final i = await options(
                        c,
                        f.label,
                        choices.values.toList(),
                        keys.indexOf(values[id]!),
                      );
                      if (c.mounted && i != null) {
                        set(() => values[id] = keys[i]);
                      }
                    },
                    info(f.label, choices[values[id]] ?? 'Pilih'),
                  )
                else
                  TextFormField(
                    key: ValueKey('remote-$id'),
                    initialValue: f.initial,
                    maxLines: f.multiline ? 6 : 1,
                    maxLength: f.multiline ? 5500 : null,
                    style: id == featuredAmount ? face(28, w: 620) : null,
                    decoration: InputDecoration(
                      labelText: f.label,
                      filled: true,
                      fillColor: raised,
                      prefixText: id == featuredAmount ? 'Rp ' : null,
                      prefixStyle: id == featuredAmount
                          ? face(23, c: muted)
                          : null,
                    ),
                    keyboardType:
                        f.keyboard ?? (f.numeric ? TextInputType.number : null),
                    inputFormatters: f.numeric
                        ? [
                            FilteringTextInputFormatter.digitsOnly,
                            LengthLimitingTextInputFormatter(12),
                          ]
                        : null,
                    validator: (v) =>
                        !f.optional &&
                            (v == null ||
                                v.trim().isEmpty ||
                                (f.numeric &&
                                    !f.allowZero &&
                                    int.tryParse(v) == 0))
                        ? 'Periksa ${f.label.toLowerCase()}'
                        : f.validate?.call(v?.trim() ?? ''),
                    onChanged: (v) => values[id] = v.trim(),
                  ),
              ],
              gap(18),
              LajurAction(submit, () {
                if (key.currentState!.validate()) Navigator.pop(c, values);
              }),
            ],
          ),
        ),
      ),
    ],
  );
}

Future<bool> _review(
  BuildContext context,
  String title,
  List<Widget> details, {
  String action = 'Simpan',
}) async =>
    await sheet<bool>(
      context,
      title,
      (c) => [
        ...details,
        gap(16),
        LajurAction(action, () => Navigator.pop(c, true)),
        TextButton(
          onPressed: () => Navigator.pop(c, false),
          child: const Text('Kembali'),
        ),
      ],
    ) ??
    false;

String _category(Json row) =>
    const {
      'food': 'Makan & minum',
      'shopping': 'Belanja',
      'income': 'Pendapatan',
      'transportation': 'Transportasi',
      'housing': 'Rumah',
      'vehicle': 'Kendaraan',
      'life': 'Gaya hidup',
      'communication': 'Komunikasi',
      'financial-expenses': 'Biaya keuangan',
      'investments': 'Investasi',
      'other': 'Lainnya',
    }[row['key']] ??
    row['name'];

extension _Transactions on _ServerPageState {
  Map<String, String> get sources => {
    for (final a in book.usable) a['id']: a['name'],
  };
  Map<String, String> get labels => {
    for (final c in book.categories)
      if (c['parentId'] == null) c['id']: _category(c),
  };
  Future<void> submit(Json command, String title, List<Widget> details) async {
    if (!await _review(context, title, details) || !mounted) return;
    await run(() async {
      await book.submit(command);
      notice = 'Dikonfirmasi server.';
    });
  }

  Future<void> addAccount() async {
    final form = await _form(context, 'Tambah rekening', {
      'name': const _Field('Nama rekening'),
      'kind': const _Field(
        'Jenis',
        choices: {
          'cash': 'Tunai',
          'current-account': 'Bank',
          'digital-wallet': 'Dompet digital',
          'saving': 'Tabungan',
        },
      ),
      'opening': const _Field(
        'Saldo awal (Rp)',
        numeric: true,
        initial: '0',
        optional: true,
      ),
    });
    if (!mounted || form == null) return;
    final value = int.tryParse(form['opening']!) ?? 0;
    if (await _review(context, 'Periksa rekening', [
      info('Nama', form['name']!),
      info('Saldo awal', rp(value)),
    ])) {
      await run(() async {
        await api.request(
          '/accounts',
          body: {
            'name': form['name'],
            'initialBalance': value,
            'currencyCode': 'IDR',
            'accountCategory': form['kind'],
          },
        );
      });
    }
  }

  Future<void> compose({Json? refund}) async {
    if (sources.isEmpty) return addAccount();
    final kinds = [
      'Pengeluaran',
      'Pemasukan',
      if (sources.length > 1) ...['Transfer', 'Dua sumber'],
      'Rencana keluar',
      'Rencana masuk',
      'Impor mutasi',
    ];
    final choice = refund != null
        ? 'Refund'
        : await options(
            context,
            'Catat di server',
            kinds,
            -1,
          ).then((i) => i == null ? null : kinds[i]);
    if (!mounted || choice == null) return;
    if (choice == 'Impor mutasi') return importRows();
    final transfer = choice == 'Transfer';
    final split = choice == 'Dua sumber';
    final planned = choice.startsWith('Rencana');
    final income =
        refund != null || choice == 'Pemasukan' || choice == 'Rencana masuk';
    final category = book.categories
        .where((c) => c['key'] == (income ? 'income' : 'food'))
        .firstOrNull;
    final values = await _form(context, choice, {
      'amount': _Field(
        'Nominal total (Rp)',
        numeric: true,
        initial: refund?['amount']?.toString() ?? '',
      ),
      if (planned)
        'day': _Field(
          'Tanggal (YYYY-MM-DD)',
          initial: dayOf(book.now.add(const Duration(days: 1))),
        ),
      if (refund == null)
        'from': _Field(
          'Rekening',
          choices: sources,
          initial: sources.containsKey(bank) ? bank! : '',
        ),
      if (transfer || split)
        'to': _Field(
          split ? 'Sumber kedua' : 'Tujuan',
          choices: sources,
          initial: sources.keys.last,
        ),
      if (split)
        'split': const _Field('Bagian sumber kedua (Rp)', numeric: true),
      if (!transfer && refund == null)
        'category': _Field(
          'Kategori',
          choices: labels,
          initial: category?['id'] ?? '',
        ),
      if (!transfer)
        'method': const _Field(
          'Pembayaran',
          choices: {
            'qris': 'QRIS',
            'cash': 'Tunai',
            'bankTransfer': 'Transfer bank',
            'debitCard': 'Debit',
            'creditCard': 'Kredit',
            'eWallet': 'E-wallet',
          },
        ),
      'note': _Field(
        'Catatan',
        initial: refund != null ? 'Refund ${refund['note'] ?? ''}' : '',
        optional: true,
      ),
    });
    if (!mounted || values == null) return;
    try {
      final source = (refund?['accountId'] ?? values['from']) as String;
      final target = values['to'];
      final delta = int.parse(values['amount']!) * (income ? 1 : -1);
      final portion = int.parse(values['split'] ?? '0');
      final day = planned
          ? DateTime.tryParse("${values['day']}T09:00:00Z")
          : null;
      if (planned && (day == null || dayOf(day) != values['day'])) {
        throw const Refusal(422);
      }
      final command = book.entry(
        source: source,
        delta: delta,
        category: refund?['categoryId'] ?? values['category'],
        note: values['note']!,
        payment: values['method'] ?? 'bankTransfer',
        planned: day == null ? null : instantOf(day, book.zone),
        destination: transfer ? target : null,
        refund: refund,
        second: split ? target : null,
        split: portion,
      );
      await submit(command, choice, [
        figure(rp(delta), 24, income ? mint : white),
        if (day != null)
          txt(
            '${dateLabel(day)} · 09.00 ${zones[book.zone]} · Saldo belum berubah',
            13,
            muted,
          ),
        info('Rekening', sources[source]!),
        if (!planned)
          info(
            'Saldo akhir',
            rp(
              rupiah(book.account(source)['currentBalance']) + delta + portion,
            ),
          ),
        if (target != null) ...[
          info(split ? 'Sumber kedua' : 'Tujuan', book.account(target)['name']),
          info(
            'Saldo akhir',
            rp(
              rupiah(book.account(target)['currentBalance']) +
                  (split ? -portion : -delta),
            ),
          ),
        ],
        if (values['category'] != null)
          info('Kategori', labels[values['category']]!),
        if (values['method'] != null) info('Metode', values['method']!),
        if (values['note']!.isNotEmpty) info('Catatan', values['note']!),
      ]);
    } on Refusal {
      if (mounted) warn('Periksa tanggal, nominal dan pasangan rekening.');
    }
  }

  Future<void> importRows() async {
    String? document;
    if (supportsCsvDocument) {
      final scope = book.scope;
      final source = await options(context, 'Sumber mutasi', [
        'Tempel mutasi',
        'Pilih berkas CSV atau teks',
      ], -1);
      if (!mounted || source == null) return;
      if (source == 1) {
        try {
          document = await openStatementDocument();
        } on FormatException {
          if (mounted) {
            warn('Gunakan berkas CSV atau teks UTF-8 hingga 5.500 karakter.');
          }
          return;
        } on PlatformException catch (error) {
          if (mounted) {
            warn(
              error.code == 'file_too_large'
                  ? 'Pilih berkas hingga 5.500 karakter.'
                  : 'Berkas belum dapat dibaca.',
            );
          }
          return;
        }
        if (!mounted || document == null) return;
        await WidgetsBinding.instance.endOfFrame;
        if (!active(_generation) || book.scope != scope) return;
      }
    }
    if (!mounted) return;
    final generation = _generation;
    final values = await _form(
      context,
      'Impor mutasi',
      {
        'bank': _Field('Rekening', choices: sources),
        'format': _Field(
          'Format',
          initial: document == null ? 'text' : ';',
          choices: const {
            'text': 'Teks mutasi',
            ',': 'CSV dengan koma',
            ';': 'CSV dengan titik koma',
            '\t': 'TSV dengan tab',
          },
        ),
        if (document == null)
          'input': const _Field('Tempel mutasi', multiline: true),
      },
      hint:
          'Maksimal 20 mutasi · ${zones[book.zone]}. Teks mutasi memakai referensi, waktu, rupiah bertanda dan catatan. Pisahkan dengan titik koma atau tab.',
    );
    if (!mounted || values == null || !active(generation)) return;
    try {
      final format = values['format']!;
      final input = document ?? values['input']!;
      final lines = format == 'text'
          ? book.statement(input)
          : await _mapStatement(StatementTable.parse(input, format));
      if (lines == null || !mounted || !active(generation)) return;
      final id = values['bank']!;
      final sum = lines.fold(0, (v, e) => v + rupiah(e['delta']));
      await submit(
        book.draft('import', id, payload: lines),
        'Impor ${lines.length} baris',
        [
          group([
            txt(sources[id]!, 15, corn, 660),
            gap(10),
            txt('Saldo setelah impor', 13, muted),
            figure(rp(rupiah(book.account(id)['currentBalance']) + sum), 30),
            info('Perubahan bersih', rp(sum), inset: 6),
          ], color: raised),
          gap(6),
          for (final e in lines)
            ListTile(
              contentPadding: EdgeInsets.zero,
              title: txt('${e['reference']} · ${e['note']}'),
              subtitle: txt(
                '${dayOf(localTime(DateTime.parse(e['time']), book.zone))} · ${labels[e['categoryId']]}',
                12,
                muted,
              ),
              trailing: txt(rp(e['delta'])),
            ),
        ],
      );
    } on FormatException catch (e) {
      warn(e.message);
    }
  }

  Future<List<Json>?> _mapStatement(StatementTable table) async {
    final columns = table.choices;
    final fields = await _form(
      context,
      'Petakan kolom mutasi',
      {
        'reference': _Field(
          'Referensi',
          choices: columns,
          initial: table.guess({'referensi', 'reference', 'id'}, 0),
        ),
        'date': _Field(
          'Waktu atau tanggal',
          choices: columns,
          initial: table.guess({'tanggal', 'waktu', 'date', 'time'}, 1),
        ),
        'amount': _Field(
          'Rupiah bertanda',
          choices: columns,
          initial: table.guess({'rupiah', 'nominal', 'amount'}, 2),
        ),
        'note': _Field(
          'Catatan',
          choices: columns,
          initial: table.guess({'catatan', 'note', 'description'}, 3),
        ),
      },
      hint:
          'Gunakan YYYY-MM-DD HH:mm atau YYYY-MM-DD untuk pukul 00:00 ${zones[book.zone]}. Rupiah utuh tanpa pemisah ribuan.',
    );
    if (fields == null || !mounted) return null;
    return book.statementRows(
      table.select([
        for (final key in ['reference', 'date', 'amount', 'note'])
          int.parse(fields[key]!),
      ]),
      dateOnly: true,
    );
  }

  Future<void> detail(Json row) async {
    final source = row['accountId'] as String;
    final copy = copies[row['id']];
    final held = heldEntries.where((e) => e.remote == row['id']).firstOrNull;
    final editable =
        row['installmentPart'] != true &&
        row['transferNature'] == 'not_transfer' &&
        row['reviewVersion'] != null &&
        sources.containsKey(source);
    final actions = [
      if (copy != null) 'Periksa salinan lokal',
      if (editable && planned) 'Konfirmasi rencana',
      if (editable && !planned) ...[
        if (copy == null && bridge?.eligible(row) == true)
          held == null ? 'Salin ke buku lokal' : 'Bandingkan di perangkat',
        'Koreksi',
        if (book.canCompareDuplicate(row)) 'Bandingkan catatan serupa',
        'Atur tag',
        if (row['transactionType'] == 'expense') 'Refund',
        row['excludeFromStats'] == true
            ? 'Masukkan ke statistik'
            : 'Keluarkan dari statistik',
        'Pindah ke sampah',
      ],
    ];
    final result = await sheet<String>(
      context,
      'Detail transaksi',
      (c) => [
        figure(reportRupiah(reportCents(row['amount'])), 24),
        info('Rekening', sources[source] ?? 'Rekening terkait'),
        info('Catatan', row['note'] ?? '—'),
        info(
          'Tanggal',
          dateLabel(localTime(DateTime.parse(row['time']), book.zone)),
        ),
        if (labels.containsKey(row['categoryId']))
          info('Kategori', labels[row['categoryId']]!),
        if (row['installmentPart'] == true)
          txt(
            'Buka Pinjaman lalu Kelola cicilan untuk mengubah pokok dan bunga bersama.',
            14,
            muted,
          ),
        if (row['tags'] is List && row['tags'].isNotEmpty)
          info('Tag', rowsOf(row['tags']).map((t) => t['name']).join(', ')),
        if (pending.isEmpty)
          for (final a in actions)
            TextButton(onPressed: () => Navigator.pop(c, a), child: Text(a)),
      ],
    );
    if (!mounted || result == null) return;
    if (result == 'Periksa salinan lokal' && copy != null) {
      return reviewCopy(copy);
    }
    if (result == 'Bandingkan di perangkat' && held != null) {
      return compareHeld(held);
    }
    if (result == 'Salin ke buku lokal') return receiveRemote(row);
    if (result == 'Bandingkan catatan serupa') {
      return compareServerDuplicate(row);
    }
    if (result == 'Atur tag') {
      try {
        final tags = rowsOf(await api.request('/tags'));
        if (!mounted) return;
        if (tags.isEmpty) return warn('Tambahkan tag di Kelola buku dahulu.');
        final prior = rowsOf(row['tags'] ?? []).map((t) => t['id']).toList();
        final choice = await options(context, 'Atur tag', [
          for (final t in tags)
            "${prior.contains(t['id']) ? 'Lepas' : 'Pasang'} · ${t['name']}",
        ], -1);
        if (!mounted || choice == null) return;
        final tag = tags[choice];
        final add = !prior.contains(tag['id']);
        await submit(
          book.draft(
            'tags',
            source,
            row: row,
            payload: {
              'tag': tag['id'],
              'name': tag['name'],
              'add': add,
              'prior': [prior],
            },
          ),
          add ? 'Pasang tag' : 'Lepas tag',
          [info('Tag', tag['name']), info('Catatan', row['note'] ?? '—')],
        );
      } catch (e) {
        if (mounted) {
          await run(() => Future.error(e));
        }
      }
      return;
    }
    if (result == 'Refund') return compose(refund: row);
    final edit = result == 'Koreksi', trash = result == 'Pindah ke sampah';
    final current = rupiah(row['amount']);
    final values = edit
        ? await _form(context, result, {
            'amount': _Field(
              'Nominal (Rp)',
              numeric: true,
              initial: '$current',
            ),
            'note': _Field(
              'Catatan',
              initial: row['note'] ?? '',
              optional: true,
            ),
          })
        : null;
    if (!mounted || (edit && values == null)) return;
    final n = edit ? int.parse(values!['amount']!) : current;
    final operation = edit
        ? 'edit'
        : planned
        ? 'confirm'
        : trash
        ? 'trash'
        : 'visibility';
    final note = values?['note'] ?? row['note'] ?? '';
    final change =
        (edit
            ? n - current
            : planned
            ? n
            : trash
            ? -current
            : 0) *
        (row['transactionType'] == 'expense' ? -1 : 1);
    await submit(
      book.draft(
        operation,
        source,
        row: row,
        payload: trash
            ? null
            : {
                'amount': n,
                'note': note,
                if (operation == 'visibility')
                  'exclude': row['excludeFromStats'] != true,
              },
      ),
      result,
      [
        info('Catatan', note),
        info('Nominal', rp(n)),
        info(
          sources[source]!,
          rp(rupiah(book.account(source)['currentBalance']) + change),
        ),
      ],
    );
  }
}
