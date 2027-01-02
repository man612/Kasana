part of 'server.dart';

const _inventoryAmountKeyboard = TextInputType.numberWithOptions(decimal: true);

int? _inventoryCents(String value) {
  final match = RegExp(r'^(\d{1,12})(?:[,.](\d{1,2}))?$').firstMatch(value);
  if (match == null) return null;
  return int.parse(match[1]!) * 100 +
      int.parse((match[2] ?? '').padRight(2, '0'));
}

extension _ServerInventory on _ServerPageState {
  Future<void> showInventory() async {
    final generation = _generation;
    final cursors = [0];
    while (active(generation)) {
      final page = await api.exchange('/inventory?offset=${cursors.last}');
      if (!mounted || !active(generation)) return;
      final items = rowsOf(page['items']);
      final next = page['next'] as int?;
      final choice = await sheet<Json>(
        context,
        'Inventaris barang',
        (c) => [
          LajurAction(
            'Tambah barang',
            () => Navigator.pop(c, <String, dynamic>{}),
          ),
          if (items.isEmpty) ...[
            gap(14),
            txt('Belum ada barang tercatat.', 13, muted),
          ],
          for (final item in items)
            ListTile(
              contentPadding: EdgeInsets.zero,
              title: txt(item['name'], 14, white, 630),
              subtitle: txt(
                reportRupiah(reportCents(item['value'])),
                13,
                muted,
              ),
              onTap: () => Navigator.pop(c, item),
            ),
          if (cursors.length > 1)
            TextButton(
              onPressed: () =>
                  Navigator.pop(c, {'page': cursors[cursors.length - 2]}),
              child: const Text('Lebih baru'),
            ),
          if (next != null)
            TextButton(
              onPressed: () => Navigator.pop(c, {'page': next}),
              child: const Text('Lebih lama'),
            ),
        ],
      );
      if (choice == null || !active(generation)) return;
      if (choice.isEmpty) return addInventoryItem(generation);
      if (choice['page'] case final int offset) {
        if (offset < cursors.last) {
          cursors.removeLast();
        } else {
          cursors.add(offset);
        }
      } else {
        return showInventoryItemHistory(choice['id'], generation);
      }
    }
  }

  Future<void> addInventoryItem(int generation) async {
    final day = dayOf(localTime(widget.clock(), book.zone));
    final fields = await _form(context, 'Tambah barang', {
      'name': _Field(
        'Nama barang',
        validate: (input) =>
            input.length <= 100 ? null : 'Nama maksimal 100 karakter.',
      ),
      'date': _Field(
        'Tanggal beli (YYYY-MM-DD)',
        initial: day,
        validate: (input) =>
            parseCalendarDate(input) == null || input.compareTo(day) > 0
            ? 'Pilih hari ini atau tanggal sebelumnya.'
            : null,
      ),
      'price': _Field(
        'Harga beli (Rp)',
        keyboard: _inventoryAmountKeyboard,
        validate: (input) =>
            _inventoryCents(input) == null ? 'Periksa nominal.' : null,
      ),
    });
    if (fields == null || !mounted || !active(generation)) return;
    final price = _inventoryCents(fields['price']!)!;
    if (!await _review(context, 'Periksa barang', [
          info('Nama barang', fields['name']!),
          info('Tanggal beli', _billDate(fields['date'])),
          info('Harga beli', reportRupiah(price)),
          info('Nilai awal', reportRupiah(price)),
        ]) ||
        !mounted ||
        !active(generation)) {
      return;
    }
    final id = const Uuid().v4();
    await saveInventory('/inventory', 'POST', generation, id, {
      'id': id,
      'name': fields['name'],
      'purchaseDate': fields['date'],
      'purchasePrice': price / 100,
    }, 'Barang ditambahkan.');
  }

  Future<void> showInventoryItemHistory(String id, int generation) async {
    int offset = 0;
    while (active(generation)) {
      final page = await api.exchange('/inventory/$id?offset=$offset');
      if (!mounted || !active(generation)) return;
      final item = page['item'] as Json;
      if (item['id'] != id || item['currencyCode'] != 'IDR') {
        throw const Refusal(502);
      }
      final value = reportCents(item['value']);
      final history = rowsOf(page['history']);
      final zone = book.zone;
      final choice = await sheet<int>(
        context,
        item['name'],
        (c) => [
          group(
            [
              txt('Nilai tercatat', 13, muted),
              figure(reportRupiah(value), 27),
              info(
                'Harga beli',
                reportRupiah(reportCents(item['purchasePrice'])),
                inset: 5,
              ),
              info('Tanggal beli', _billDate(item['purchaseDate']), inset: 5),
            ],
            color: raised,
            pad: 12,
          ),
          if (offset == 0) ...[
            gap(12),
            TextButton(
              onPressed: () => Navigator.pop(c, -1),
              child: const Text('Ubah nilai barang'),
            ),
          ],
          gap(12),
          txt('Riwayat nilai', 15, white, 650),
          if (history.isEmpty) txt('Belum ada perubahan nilai.', 13, muted),
          for (final entry in history) _inventoryValuation(entry, zone),
          if (offset > 0)
            TextButton(
              onPressed: () => Navigator.pop(c, offset - 20),
              child: const Text('Lebih baru'),
            ),
          if (page['next'] case final int next)
            TextButton(
              onPressed: () => Navigator.pop(c, next),
              child: const Text('Lebih lama'),
            ),
        ],
      );
      if (choice == null || !active(generation)) return;
      if (choice == -1) return updateInventoryValue(item, value, generation);
      offset = choice;
    }
  }

  Widget _inventoryValuation(Json entry, int zone) {
    final day = localTime(DateTime.parse(entry['changedAt']), zone);
    final before = reportCents(entry['before']);
    final after = reportCents(entry['after']);
    return ListTile(
      contentPadding: EdgeInsets.zero,
      title: txt('${dateLabel(day)} · ${timeLabel(day)} ${zones[zone]}', 13),
      subtitle: txt(
        '${reportRupiah(before)} → ${reportRupiah(after)}',
        13,
        muted,
      ),
    );
  }

  Future<void> updateInventoryValue(
    Json item,
    int before,
    int generation,
  ) async {
    final cents = before % 100;
    final fields = await _form(context, 'Ubah nilai barang', {
      'value': _Field(
        'Nilai baru (Rp)',
        keyboard: _inventoryAmountKeyboard,
        initial:
            '${before ~/ 100}${cents == 0 ? '' : ',${cents.toString().padLeft(2, '0')}'}',
        validate: (input) {
          final amount = _inventoryCents(input);
          if (amount == null) return 'Periksa nominal.';
          return amount == before ? 'Nilai barang belum berubah.' : null;
        },
      ),
    });
    if (fields == null || !mounted || !active(generation)) return;
    final value = _inventoryCents(fields['value']!)!;
    if (!await _review(context, 'Periksa nilai barang', [
          info('Barang', item['name']),
          info('Nilai saat ini', reportRupiah(before)),
          info('Nilai baru', reportRupiah(value)),
          info('Selisih nilai', reportRupiah(value - before)),
        ]) ||
        !mounted ||
        !active(generation)) {
      return;
    }
    final command = const Uuid().v4();
    await saveInventory(
      '/inventory/${item['id']}/value',
      'PATCH',
      generation,
      command,
      {
        'command': command,
        'revision': item['revision'],
        'before': before / 100,
        'value': value / 100,
      },
      'Nilai barang tersimpan.',
    );
  }

  Future<void> saveInventory(
    String path,
    String method,
    int generation,
    String id,
    Json body,
    String success,
  ) async {
    final scope = api.owner.scope;
    await run(() async {
      Object? result;
      try {
        result = await api.request(path, method: method, body: body);
      } on Refusal catch (error) {
        if (!const {0, 408, 503, 504}.contains(error.status) ||
            !active(generation) ||
            api.owner.scope != scope) {
          rethrow;
        }
        result = await api.request(path, method: method, body: body);
      }
      if (result is! Json || result['id'] != id) throw const Refusal(502);
      notice = success;
    });
  }
}
