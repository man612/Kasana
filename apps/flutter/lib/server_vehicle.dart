part of 'server.dart';

extension _ServerVehicle on _ServerPageState {
  bool ownsInventoryItem(Json item) => switch (item['account']) {
    {
      'id': final String id,
      'userId': final owner,
      'status': 'active',
      'currencyCode': 'IDR',
      'accountCategory': 'vehicle',
    } =>
      item['accountId'] == id &&
          item['userId'] == owner &&
          owner == api.owner.actor,
    _ => false,
  };

  Future<void> showInventoryItem(String path, int generation) async {
    final item = await api.exchange(path);
    if (!mounted || !active(generation)) return;
    if (!ownsInventoryItem(item)) throw const Refusal(404);
    final account = item['account'] as Json;
    final purchase = parseCalendarDate(item['purchaseDate']);
    if (purchase == null) throw const Refusal(502);
    final balance = reportCents(account['currentBalance']);
    final query = Uri(
      queryParameters: {
        'accountIds': account['id'],
        'transferNatures': 'transfer_out_wallet',
        'isPlanned': 'false',
        'limit': '30',
        'order': 'DESC',
      },
    ).query;
    final movements = rowsOf(await api.request('/transactions?$query'));
    if (!mounted || !active(generation)) return;
    final changes = movements.where(
      (row) =>
          row['accountId'] == account['id'] &&
          row['currencyCode'] == 'IDR' &&
          row['isBalanceAdjustment'] == true,
    );
    final version = item['updatedAt'];
    final action = await sheet<String>(
      context,
      account['name'],
      (c) => [
        group(
          [
            txt(
              item['depreciationPreset'] == 'manual'
                  ? 'Nilai tercatat'
                  : 'Perkiraan nilai tercatat',
              13,
              muted,
            ),
            figure(reportRupiah(balance), 27),
            info(
              'Harga beli',
              reportRupiah(reportCents(item['purchasePrice'])),
              inset: 5,
            ),
            info('Tanggal beli', dateLabel(purchase), inset: 5),
            info(
              'Odometer',
              item['currentMileage'] == null
                  ? '—'
                  : '${amount(item['currentMileage'])} km',
              inset: 5,
            ),
          ],
          color: raised,
          pad: 12,
        ),
        if (pending.isEmpty)
          Wrap(
            spacing: 8,
            children: [
              if (version is String)
                TextButton(
                  onPressed: () => Navigator.pop(c, 'value'),
                  child: const Text('Ubah nilai'),
                ),
              TextButton(
                onPressed: () => Navigator.pop(c, 'odometer'),
                child: const Text('Ubah odometer'),
              ),
            ],
          ),
        gap(10),
        txt('Riwayat perubahan nilai', 15, white, 650),
        if (changes.isEmpty) txt('Belum ada penyesuaian nilai.', 13, muted),
        for (final row in changes)
          ListTile(
            contentPadding: EdgeInsets.zero,
            title: txt(row['note'] ?? 'Penyesuaian nilai', 13),
            subtitle: txt(
              dateLabel(localTime(DateTime.parse(row['time']), book.zone)),
              12,
              muted,
            ),
            trailing: SizedBox(
              width: 104,
              child: Align(
                alignment: Alignment.centerRight,
                child: figure(
                  reportRupiah(
                    reportCents(row['amount']) *
                        (row['transactionType'] == 'expense' ? -1 : 1),
                  ),
                  14,
                ),
              ),
            ),
          ),
      ],
    );
    if (!mounted || !active(generation) || action == null) return;
    if (action == 'odometer') {
      final form = await _form(context, 'Ubah odometer', {
        'km': _Field(
          'Odometer (km)',
          initial: '${item['currentMileage'] ?? ''}',
          numeric: true,
          allowZero: true,
          validate: (value) {
            final km = int.tryParse(value);
            return km == null || km < 0 || km > 2147483647
                ? 'Periksa kilometer.'
                : null;
          },
        ),
      }, submit: 'Simpan odometer');
      if (mounted && active(generation) && form != null) {
        await run(() async {
          await api.request(
            path,
            method: 'PATCH',
            body: {'currentMileage': int.parse(form['km']!)},
          );
        });
      }
    } else if (version is String) {
      await reviewVehicleValue(account, balance, version, generation);
    }
  }

  Future<void> reviewVehicleValue(
    Json account,
    int balance,
    String version,
    int generation,
  ) async {
    final form = await _form(context, 'Ubah nilai kendaraan', {
      'value': _Field(
        'Nilai baru (Rp)',
        numeric: true,
        allowZero: true,
        validate: (value) {
          final n = int.tryParse(value);
          return n == null || n < 0 || n > maxValue || n * 100 == balance
              ? 'Isi nilai rupiah utuh yang berbeda.'
              : null;
        },
      ),
    });
    if (!mounted || !active(generation) || form == null) return;
    final target = int.parse(form['value']!);
    final accepted = await _review(context, 'Tinjau perubahan nilai', [
      info('Kendaraan', account['name']),
      info('Nilai saat ini', reportRupiah(balance)),
      info('Nilai baru', rp(target)),
      info('Selisih', reportRupiah(target * 100 - balance)),
      txt(
        'Penyesuaian tercatat di jurnal kendaraan. Saldo kas tetap.',
        13,
        muted,
      ),
    ], action: 'Simpan perubahan nilai');
    if (!mounted || !active(generation) || !accepted) return;
    await run(() async {
      final id = account['id'];
      final result = await api.exchange(
        '/accounts/$id/balance-adjustment',
        body: {
          'targetBalance': target,
          'note': 'Penyesuaian nilai kendaraan',
          'review': {'balance': balance / 100, 'version': version},
        },
      );
      if (result['transaction']
          case {'isBalanceAdjustment': true, 'accountId': final savedId}
          when savedId == id) {
        notice = 'Perubahan nilai tercatat.';
      } else {
        throw const Refusal(502);
      }
    });
  }
}
