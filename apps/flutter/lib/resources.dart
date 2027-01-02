part of 'server.dart';

enum _Family {
  bills('Tagihan', '/subscriptions'),
  debts('Pinjaman', '/loans'),
  goals('Target tabungan', '/goals'),
  investments('Portofolio', '/investments/portfolios'),
  vehicles('Kendaraan', '/vehicles'),
  cashFlow('Perbandingan arus kas', '/stats/cash-flow'),
  contributions('Kontribusi investasi', '/stats/investment-contributions'),
  wealth('Kekayaan bersih', '/stats/net-worth-history'),
  budgets('Anggaran kategori', '/budget-plans'),
  categories('Kategori', '/categories'),
  tags('Tag', '/tags'),
  trash('Sampah', '/transactions/trash');

  final String title, path;
  const _Family(this.title, this.path);
}

extension _Resources on _ServerPageState {
  Future<void> resources() async {
    final generation = _generation;
    final choice = await options(context, 'Kelola buku', [
      for (final family in _Family.values) family.title,
      for (final section in Collection.values) section.title,
      'Periksa mutasi',
    ], -1);
    if (!mounted || choice == null) return;
    if (choice == _Family.values.length + Collection.values.length) {
      return reviewMovements();
    }
    if (choice >= _Family.values.length) {
      return organize(Collection.values[choice - _Family.values.length]);
    }
    final kind = _Family.values[choice];
    try {
      if (kind == _Family.wealth) return await showWealth();
      if (kind == _Family.cashFlow) return await showCashComparison();
      if (kind == _Family.contributions) return await showContributions();
      final pathForList = switch (kind) {
        _Family.bills => '${kind.path}?sortBy=dueDate',
        _ => kind.path,
      };
      final data = await api.request(pathForList);
      if (!mounted || !active(generation)) return;
      final items = rowsOf(data is Json ? data['data'] : data).where(
        (row) => switch (kind) {
          _Family.debts => book.ownsLoan(row),
          _Family.goals => row['currencyCode'] == 'IDR',
          _Family.vehicles => ownsInventoryItem(row),
          _Family.bills =>
            row['userId'] == api.owner.actor &&
                row['isActive'] is bool &&
                (row['expectedAmount'] == null ||
                    row['expectedCurrencyCode'] == 'IDR'),
          _ => true,
        },
      );
      final selected = await sheet<Json>(
        context,
        kind.title,
        (c) => [
          if (kind != _Family.trash)
            LajurAction('Tambah', () => Navigator.pop(c, <String, dynamic>{})),
          if (items.isEmpty) ...[gap(16), txt('Belum ada data.', 13, muted)],
          if (kind == _Family.bills)
            billList(c, items)
          else
            for (final row in items)
              ListTile(
                contentPadding: EdgeInsets.zero,
                title: txt(switch (kind) {
                  _Family.categories => _category(row),
                  _Family.vehicles => row['account']['name'],
                  _Family.trash =>
                    row['transactions'][0]['note'] ?? 'Transaksi',
                  _ => row['name'],
                }, 14),
                subtitle: txt(
                  switch (kind) {
                    _Family.debts =>
                      'Sisa ${rp(-rupiah(row['currentBalance']))} · ${row['loanDetails']['interestRate']}% per tahun',
                    _Family.goals =>
                      '${switch (goalCurrentCents(row)) {
                        final cents? => reportRupiah(cents),
                        null => '—',
                      }} dari ${reportRupiah(reportCents(row['targetAmount']))}',
                    _Family.vehicles =>
                      '${row['make']} ${row['model']} · ${reportRupiah(reportCents(row['account']['currentBalance']))}',
                    _Family.trash =>
                      'Kedaluwarsa ${dayOf(DateTime.parse(row['expiresAt']))}',
                    _Family.budgets => 'Mulai ${row['anchorDate']}',
                    _Family.investments => 'Lihat posisi',
                    _Family.categories || _Family.tags => 'Ubah nama',
                    _ => '',
                  },
                  12,
                  muted,
                ),
                onTap: () => Navigator.pop(c, row),
              ),
        ],
      );
      if (!mounted || !active(generation) || selected == null) return;
      if (selected.isEmpty) return await createResource(kind);
      final path = '${kind.path}/${selected['id']}';
      switch (kind) {
        case _Family.goals:
          await showSavingsGoal(path, generation);
        case _Family.debts:
          await showLoan(selected['id']);
        case _Family.bills:
          if (selected['isActive'] == true ||
              selected['autoRecord'] == true ||
              book.canResumeBill(selected)) {
            await bill(selected);
          } else {
            await periods(selected);
          }
        case _Family.trash:
          await restoreRow(selected);
        case _Family.investments:
          await positions(path, selected);
        case _Family.budgets:
          await budgetLines(selected['id']);
        case _Family.vehicles:
          await showInventoryItem(path, generation);
        case _Family.categories || _Family.tags:
          final edit = await _form(context, kind.title, {
            'value': _Field('Nama', initial: selected['name']),
          }, submit: 'Simpan perubahan');
          if (edit != null) {
            await run(() async {
              await api.request(
                path,
                method: 'PUT',
                body: {'name': edit['value']},
              );
            });
          }
        default:
          break;
      }
    } catch (e) {
      if (mounted) {
        await run(() => Future.error(e));
      }
    }
  }

  Future<void> createResource(_Family kind) async {
    final day = dayOf(book.now);
    final needsBank = const [
      _Family.goals,
      _Family.bills,
      _Family.budgets,
    ].contains(kind);
    if (needsBank && sources.isEmpty) return addAccount();
    final fields = {
      'name': const _Field('Nama'),
      if (needsBank) 'account': _Field('Rekening', choices: sources),
      if (const [
        _Family.bills,
        _Family.debts,
        _Family.goals,
        _Family.vehicles,
      ].contains(kind))
        'amount': _Field(switch (kind) {
          _Family.goals => 'Target (Rp)',
          _Family.debts => 'Pokok awal (Rp)',
          _Family.vehicles => 'Harga beli (Rp)',
          _ => 'Nominal (Rp)',
        }, numeric: true),
      if (kind == _Family.debts) ...{
        'term': const _Field(
          'Jangka waktu (bulan)',
          initial: '12',
          numeric: true,
        ),
        'rate': const _Field('Bunga tahunan (%)', initial: '0'),
      },
      if (kind == _Family.vehicles) ...{
        'make': const _Field('Merek'),
        'model': const _Field('Model'),
        'year': _Field('Tahun', numeric: true, initial: '${book.now.year}'),
        'type': const _Field(
          'Jenis',
          choices: {
            'motorcycle': 'Motor',
            'sedan': 'Mobil sedan',
            'suv': 'SUV',
            'pickup': 'Pikap',
            'angkot': 'Angkot',
            'bicycle': 'Sepeda',
            'boat': 'Perahu',
            'heavyEquipment': 'Alat berat',
            'other': 'Kendaraan lain',
          },
        ),
      },
      if (kind == _Family.bills) ...{
        'frequency': const _Field('Frekuensi', choices: billFrequencies),
        'occurrences': _Field(
          'Jumlah periode (opsional)',
          numeric: true,
          optional: true,
          validate: (value) {
            if (value.isEmpty) return null;
            final count = int.tryParse(value);
            return count == null || count < 1 || count > billOccurrenceLimit
                ? 'Periksa jumlah periode'
                : null;
          },
        ),
      },
      if (const [_Family.bills, _Family.debts, _Family.vehicles].contains(kind))
        'date': _Field(
          kind == _Family.bills ? 'Jatuh tempo' : 'Tanggal (YYYY-MM-DD)',
          initial: day,
          calendar: kind == _Family.bills ? book.now : null,
        ),
    };
    final v = await _form(
      context,
      kind.title,
      fields,
      hint: kind == _Family.goals
          ? 'Target mengikuti 100% saldo rekening terpilih. Tidak ada dana yang dipindahkan.'
          : null,
    );
    if (v == null || !mounted) return;
    final amount = int.tryParse(v['amount'] ?? '');
    final rate = annualRate(v['rate'] ?? '0');
    if (rate == null) {
      return warn('Isi bunga tahunan antara 0 dan 99,9999%.');
    }
    if (kind == _Family.debts && int.parse(v['term']!) > 1200) {
      return warn('Jangka waktu maksimal 1.200 bulan.');
    }
    final date = v['date'];
    if (date != null) {
      final d = DateTime.tryParse('${date}T00:00Z');
      if (d == null ||
          dayOf(d) != date ||
          (kind != _Family.bills && d.isAfter(book.now))) {
        return warn('Periksa tanggal.');
      }
    }
    if (kind == _Family.bills) return addBill(v);
    final Json body = {
      'name': v['name'],
      ...switch (kind) {
        _Family.categories || _Family.tags => {'color': '#7597FF'},
        _Family.debts => {
          'currencyCode': 'IDR',
          'loanType': 'personal',
          'originalPrincipal': amount,
          'initialBalance': amount,
          'interestRate': rate / 10000,
          'termMonths': int.parse(v['term']!),
          'startDate': date,
        },
        _Family.goals => {
          'currencyCode': 'IDR',
          'targetAmount': amount,
          'accounts': [
            {'accountId': v['account'], 'sharePercent': 100},
          ],
        },
        _Family.investments => {'displayCurrencyCode': 'IDR'},
        _Family.vehicles => {
          'currencyCode': 'IDR',
          'make': v['make'],
          'model': v['model'],
          'year': int.parse(v['year']!),
          'vehicleType': v['type'],
          'vehicleClass': switch (v['type']) {
            'motorcycle' || 'sedan' || 'suv' => v['type'],
            'pickup' => 'truck',
            _ => 'other',
          },
          'purchasePrice': amount,
          'purchaseDate': date,
        },
        _Family.budgets => {
          'type': 'category_caps',
          'cadence': 'months',
          'intervalN': 1,
          'zone': zones[book.zone],
          'anchorDate': '${day.substring(0, 7)}-01',
          'accountIds': [v['account']],
        },
        _ => throw StateError('Tidak tersedia'),
      },
    };
    if (await _review(context, kind.title, [
      for (final e in fields.entries)
        info(e.value.label, e.value.choices?[v[e.key]] ?? v[e.key]!),
    ])) {
      await run(() async {
        await api.request(kind.path, body: body);
      });
    }
  }

  Future<void> restoreRow(Json item) async {
    if (item['installmentPart'] == true) {
      return warn(
        'Pulihkan pokok dan bunga bersama lewat Pinjaman → Kelola cicilan.',
      );
    }
    final rows = rowsOf(item['transactions']);
    if (rows.length != 1 ||
        rows.first['transferNature'] != 'not_transfer' ||
        !sources.containsKey(rows.first['accountId']) ||
        rows.first['refundLinked'] == true) {
      return warn(
        'Pemulihan hanya untuk transaksi tunggal tanpa tautan refund.',
      );
    }
    final row = rows.single;
    if (!await _review(context, 'Pulihkan transaksi', [
      info('Catatan', row['note'] ?? '—'),
      info(
        sources[row['accountId']]!,
        rp(
          rupiah(row['amount']) *
              (row['transactionType'] == 'expense' ? -1 : 1),
        ),
      ),
    ], action: 'Pulihkan')) {
      return;
    }
    await run(() async {
      final proof = await api.exchange(
        '/transactions/trash/restore',
        body: {
          'transactionIds': [row['id']],
        },
      );
      if (!(proof['restoredIds'] as List).contains(row['id'])) {
        throw const Refusal(502);
      }
    });
  }

  Future<void> positions(String root, Json portfolio) async {
    final generation = _generation;
    final path = '$root/positions';
    final rows = rowsOf(await api.request(path));
    if (!mounted || !active(generation)) return;
    final canCompare = widget.local != null;
    final i = await options(context, 'Posisi · harga manual', [
      'Tambah posisi',
      if (canCompare) 'Rekonsiliasi posisi',
      for (final row in rows)
        '${row['symbol']} · ${rp(rupiah(row['value']))} · Ubah harga',
    ], -1);
    if (!mounted || i == null || !active(generation)) return;
    if (canCompare && i == 1) {
      return comparePortfolio(portfolio['id'], portfolio['name']);
    }
    final prior = i == 0 ? null : rows[i - (canCompare ? 2 : 1)];
    final form = await _form(context, 'Posisi', {
      if (prior == null) ...{
        'symbol': const _Field('Kode'),
        'name': const _Field('Nama aset'),
        'units': const _Field('Unit (maks. 6 desimal)'),
        'cost': const _Field('Modal total (Rp)', numeric: true),
      },
      'price': const _Field('Harga per unit (Rp)', numeric: true),
    });
    if (!mounted || form == null) return;
    final raw = (form['units'] ?? '1').replaceAll(',', '.');
    if (!RegExp(r'^\d{1,8}(\.\d{1,6})?$').hasMatch(raw)) {
      return warn('Periksa jumlah unit.');
    }
    final parts = raw.split('.');
    final units =
        prior?['units'] ??
        int.parse(parts.first) * 1000000 +
            (parts.length == 1 ? 0 : int.parse(parts.last.padRight(6, '0')));
    final key = const Uuid().v4();
    final price = int.parse(form['price']!);
    final symbol = prior?['symbol'] ?? form['symbol']!.toUpperCase();
    if (!await _review(context, symbol, [
      info('Unit', prior == null ? raw : '${units / 1000000}'),
      info('Harga', rp(price)),
      info('Modal', rp(prior?['cost'] ?? int.parse(form['cost']!))),
    ])) {
      return;
    }
    await run(() async {
      final proof = await api.exchange(
        path,
        body: {
          'symbol': symbol,
          'name': prior?['name'] ?? form['name'],
          'price': price,
          'units': units,
          'cost': prior?['cost'] ?? int.parse(form['cost']!),
          'previous': prior?['version'],
          'version': key,
        },
      );
      if (proof['version'] != key) throw const Refusal(502);
    });
  }

  Future<void> budgetLines(String planId) async {
    final generation = _generation;
    final path = '/budget-plans/$planId';
    final periods = rowsOf(await api.request('$path/periods'));
    if (!mounted) return;
    final i = await options(context, 'Periode', [
      for (final p in periods) p['startDate'],
    ], -1);
    if (!mounted || i == null) return;
    final base = '$path/periods/${periods[i]['id']}';
    final lines = rowsOf((await api.exchange(base))['lines']);
    if (!mounted) return;
    final actions = [
      'Tambah kategori',
      'Tambah gabungan',
      if (bridge != null) 'Selaraskan batas',
    ];
    final pick = await options(context, 'Sisa anggaran', [
      ...actions,
      for (final line in lines)
        '${line['name']} · ${rp(rupiah(line['available']))}',
    ], -1);
    if (!mounted || pick == null || !active(generation)) return;
    if (pick == 0) {
      final v = await _form(context, 'Tambah kategori', {
        'id': _Field('Kategori', choices: labels),
      }, submit: 'Tambahkan');
      if (v != null) {
        await run(() async {
          await api.request(
            '$path/lines',
            body: {
              'name': labels[v['id']],
              'categoryIds': [v['id']],
            },
          );
        });
      }
    } else {
      if (pick == 1) {
        return addBudgetGroup(path, periods[i]['startDate'], generation);
      }
      if (pick < actions.length) {
        return reviewLimits(planId, periods[i]['id']);
      }
      final line = lines[pick - actions.length];
      final v = await _form(context, line['name'], {
        'value': const _Field('Batas periode (Rp)', numeric: true),
      }, submit: 'Simpan batas');
      if (v != null) {
        await run(() async {
          await api.request(
            "$base/lines/${line['lineId']}/assignment",
            method: 'PUT',
            body: {'scope': 'this_period', 'amount': int.parse(v['value']!)},
          );
        });
      }
    }
  }

  Future<void> addBudgetGroup(String path, String start, int generation) async {
    final choices = labels;
    final selected = <String>{};
    final ids = await sheet<List<String>>(
      context,
      'Kategori gabungan',
      (c) => [
        StatefulBuilder(
          builder: (context, update) => Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              for (final entry in choices.entries)
                CheckboxListTile(
                  title: txt(entry.value, 14),
                  value: selected.contains(entry.key),
                  onChanged: (checked) => update(() {
                    if (checked == true) {
                      selected.add(entry.key);
                    } else {
                      selected.remove(entry.key);
                    }
                  }),
                ),
              LajurAction(
                'Periksa gabungan',
                selected.length < 2
                    ? null
                    : () => Navigator.pop(c, selected.toList()),
              ),
            ],
          ),
        ),
      ],
    );
    if (!mounted || !active(generation) || ids == null) return;
    final form = await _form(
      context,
      'Tinjau gabungan',
      {
        'name': _Field(
          'Nama batas',
          validate: (name) =>
              name.length > 200 ? 'Nama maksimal 200 karakter.' : null,
        ),
      },
      hint:
          '${ids.map((id) => choices[id]!).join(' · ')}\nBerlaku mulai ${dateLabel(DateTime.parse(start))}.',
      submit: 'Simpan gabungan',
    );
    if (!mounted || !active(generation) || form == null) return;
    await run(() async {
      await api.request(
        '$path/lines',
        body: {'name': form['name'], 'categoryIds': ids, 'activeFrom': start},
      );
    });
  }
}
