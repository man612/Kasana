part of 'server.dart';

enum _Family {
  bills('Tagihan', '/subscriptions'),
  debts('Pinjaman', '/loans'),
  goals('Target tabungan', '/goals'),
  investments('Portofolio', '/investments/portfolios'),
  vehicles('Kendaraan', '/vehicles'),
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
      final now = book.now;
      final query = switch (kind) {
        _Family.bills => '?isActive=true&sortBy=dueDate',
        _Family.wealth =>
          '?from=${dayOf(DateTime.utc(now.year, now.month - 5))}&to=${dayOf(now)}&granularity=monthly',
        _ => '',
      };
      final data = await api.request(kind.path + query);
      if (!mounted || hidden) return;
      if (kind == _Family.wealth) {
        final points = rowsOf((data as Json)['points']);
        await sheet<void>(
          context,
          kind.title,
          (c) => [
            if (data['degraded'] == true)
              txt('Sebagian harga acuan belum tersedia.', 13, lemon),
            if (points.isEmpty) txt('Belum ada histori.'),
            for (final point in points.reversed) ...[
              gap(14),
              txt(dayOf(DateTime.parse(point['date'])), 12, muted),
              figure(rp(rupiah(point['netWorth'])), 22),
              info('Aset', rp(rupiah(point['assetsTotal']))),
              info('Kewajiban', rp(rupiah(point['liabilitiesTotal']))),
            ],
          ],
        );
        return;
      }
      final items = rowsOf(data is Json ? data['data'] : data);
      final selected = await sheet<Json>(
        context,
        kind.title,
        (c) => [
          if (kind != _Family.trash)
            LajurAction('Tambah', () => Navigator.pop(c, <String, dynamic>{})),
          if (items.isEmpty) ...[gap(16), txt('Belum ada data.', 13, muted)],
          for (final row in items)
            ListTile(
              contentPadding: EdgeInsets.zero,
              title: txt(switch (kind) {
                _Family.categories => _category(row),
                _Family.vehicles => '${row['make']} ${row['model']}',
                _Family.trash => row['transactions'][0]['note'] ?? 'Transaksi',
                _ => row['name'],
              }, 14),
              subtitle: txt(
                switch (kind) {
                  _Family.debts =>
                    'Sisa ${rp(-rupiah(row['currentBalance']))} · ${row['loanDetails']['interestRate']}% per tahun',
                  _Family.bills =>
                    '${row['currentPeriod']?['dueDate'] ?? 'Tanpa jadwal'} · ${row['expectedAmount'] == null ? '—' : rp(rupiah(row['expectedAmount']))}',
                  _Family.goals =>
                    '${row['insights'] == null ? '—' : rp(rupiah(row['insights']['currentValue']))} dari ${rp(rupiah(row['targetAmount']))}',
                  _Family.vehicles =>
                    '${row['year']} · ${row['currentMileage'] ?? 0} km',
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
              onTap: kind == _Family.goals ? null : () => Navigator.pop(c, row),
            ),
        ],
      );
      if (!mounted || selected == null) return;
      if (selected.isEmpty) return await createResource(kind);
      final path = '${kind.path}/${selected['id']}';
      switch (kind) {
        case _Family.debts:
          if (rupiah(selected['currentBalance']) < 0) {
            await compose(loan: selected);
          }
        case _Family.bills:
          await bill(selected, path);
        case _Family.trash:
          await restoreRow(selected);
        case _Family.investments:
          await positions(path);
        case _Family.budgets:
          await budgetLines(path);
        case _Family.categories || _Family.tags || _Family.vehicles:
          final car = kind == _Family.vehicles;
          final edit = await _form(context, kind.title, {
            'value': _Field(
              car ? 'Odometer (km)' : 'Nama',
              numeric: car,
              initial: car
                  ? '${selected['currentMileage'] ?? 0}'
                  : selected['name'],
            ),
          }, submit: 'Simpan perubahan');
          if (edit != null) {
            await run(() async {
              await api.request(
                path,
                method: car ? 'PATCH' : 'PUT',
                body: car
                    ? {'currentMileage': int.parse(edit['value']!)}
                    : {'name': edit['value']},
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
          choices: {'motorcycle': 'Motor', 'car': 'Mobil'},
        ),
      },
      if (kind == _Family.bills)
        'frequency': const _Field(
          'Frekuensi',
          choices: {
            'monthly': 'Bulanan',
            'weekly': 'Mingguan',
            'annual': 'Tahunan',
          },
        ),
      if (const [_Family.bills, _Family.debts, _Family.vehicles].contains(kind))
        'date': _Field(
          kind == _Family.bills
              ? 'Jatuh tempo (YYYY-MM-DD)'
              : 'Tanggal (YYYY-MM-DD)',
          initial: day,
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
    final rate = double.tryParse((v['rate'] ?? '0').replaceAll(',', '.'));
    if (rate == null || !rate.isFinite || rate < 0 || rate > 100) {
      return warn('Periksa suku bunga.');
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
    final Json body = {
      'name': v['name'],
      ...switch (kind) {
        _Family.categories || _Family.tags => {'color': '#7597FF'},
        _Family.debts => {
          'currencyCode': 'IDR',
          'loanType': 'personal',
          'originalPrincipal': amount,
          'initialBalance': amount,
          'interestRate': rate,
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
        _Family.bills => {
          'expectedAmount': amount,
          'expectedCurrencyCode': 'IDR',
          'frequency': v['frequency'],
          'accountId': v['account'],
          'startDate': date,
          'dueDate': date,
          'autoRecord': false,
          'notifyEmail': false,
        },
        _Family.vehicles => {
          'currencyCode': 'IDR',
          'make': v['make'],
          'model': v['model'],
          'year': int.parse(v['year']!),
          'vehicleClass': v['type'],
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

  Future<void> bill(Json row, String path) async {
    final period = row['currentPeriod'];
    final id = row['accountId'];
    final payable =
        period != null &&
        sources.containsKey(id) &&
        row['expectedAmount'] != null &&
        row['expectedCurrencyCode'] == 'IDR' &&
        row['autoRecord'] == false &&
        row['transactionType'] == 'expense';
    final actions = [
      if (payable) ...['Bayar', 'Lewati'],
      'Hentikan',
    ];
    final index = await options(context, row['name'], actions, -1);
    if (index == null || !mounted) return;
    final action = actions[index], pay = action == 'Bayar';
    if (!await _review(context, action, [
      info('Tagihan', row['name']),
      if (period != null) info('Jatuh tempo', period['dueDate']),
      if (pay) ...[
        info(sources[id]!, rp(rupiah(row['expectedAmount']))),
        info(
          'Saldo akhir',
          rp(
            rupiah(book.account(id)['currentBalance']) -
                rupiah(row['expectedAmount']),
          ),
        ),
      ],
    ], action: action)) {
      return;
    }
    await run(() async {
      if (action == 'Hentikan') {
        await api.request(
          '$path/toggle-active',
          method: 'PATCH',
          body: {'isActive': false},
        );
        return;
      }
      final result = await api.exchange(
        "$path/periods/${period['id']}/${pay ? 'pay' : 'skip'}",
        body: {
          if (pay) 'createTransaction': true,
          'review': {
            'dueDate': period['dueDate'],
            'paymentVersion': row['paymentVersion'],
            if (pay) ...{
              'accountId': id,
              'balance': book.account(id)['currentBalance'],
              'amount': row['expectedAmount'],
            },
          },
        },
      );
      if (result['id'] != period['id'] ||
          result['status'] != (pay ? 'paid' : 'skipped') ||
          (pay && result['transactionId'] == null)) {
        throw const Refusal(502);
      }
    });
  }

  Future<void> restoreRow(Json item) async {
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

  Future<void> positions(String root) async {
    final path = '$root/positions';
    final rows = rowsOf(await api.request(path));
    if (!mounted) return;
    final i = await options(context, 'Posisi · harga manual', [
      'Tambah posisi',
      for (final row in rows)
        '${row['symbol']} · ${rp(rupiah(row['value']))} · Ubah harga',
    ], -1);
    if (!mounted || i == null) return;
    final prior = i == 0 ? null : rows[i - 1];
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

  Future<void> budgetLines(String path) async {
    final periods = rowsOf(await api.request('$path/periods'));
    if (!mounted) return;
    final i = await options(context, 'Periode', [
      for (final p in periods) p['startDate'],
    ], -1);
    if (!mounted || i == null) return;
    final base = '$path/periods/${periods[i]['id']}';
    final lines = rowsOf((await api.exchange(base))['lines']);
    if (!mounted) return;
    final pick = await options(context, 'Sisa anggaran', [
      'Tambah kategori',
      for (final line in lines)
        '${line['name']} · ${rp(rupiah(line['available']))}',
    ], -1);
    if (!mounted || pick == null) return;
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
      final line = lines[pick - 1];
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
}
