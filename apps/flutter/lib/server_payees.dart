part of 'server.dart';

extension _PayeeDetail on _ServerPageState {
  Future<void> showPayee(String id) async {
    final generation = _generation;
    final path = '/payees/$id';
    try {
      final data = await api.exchange(path);
      if (!mounted || !active(generation)) return;
      if (data['id'] != id || data['userId'] != api.owner.actor) {
        throw const Refusal(403);
      }
      final name = data['name'] as String;
      final stats = data['stats'] as Json?;
      final aliases = rowsOf(data['aliases'] ?? [])
          .where((row) => row['payeeId'] == id && row['isCanonical'] == false)
          .toList();
      final action = await sheet<int>(
        context,
        name,
        (c) => [
          if (stats != null) ...[
            txt('Arus bersih tercatat', 13, muted),
            figure(reportRupiah(reportCents(stats['netFlowRef'])), 25),
            info('Mutasi terkait', '${stats['transactionCount']}', inset: 6),
            gap(8),
            LajurAction('Lihat transaksi', () => Navigator.pop(c, -1)),
          ],
          Wrap(
            children: [
              TextButton(
                onPressed: () => Navigator.pop(c, -2),
                child: const Text('Ganti nama'),
              ),
              TextButton(
                onPressed: () => Navigator.pop(c, -3),
                child: const Text('Tambah alias'),
              ),
            ],
          ),
          if (aliases.isNotEmpty) ...[
            txt('Alias', 14, white, 650),
            for (final (i, alias) in aliases.indexed)
              ListTile(
                contentPadding: EdgeInsets.zero,
                title: txt(alias['rawName'], 14),
                trailing: TextButton(
                  onPressed: () => Navigator.pop(c, i),
                  child: const Text('Lepas'),
                ),
              ),
          ],
        ],
      );
      if (action == null || !mounted || !active(generation)) return;
      if (action == -1) {
        final rows = await book.journal(payee: id);
        if (!mounted || !active(generation)) return;
        final ids = book.accounts.map((account) => account['id']).toSet();
        final visible = rows.where(
          (row) => row['payeeId'] == id && ids.contains(row['accountId']),
        );
        await sheet<void>(
          context,
          'Transaksi · $name',
          (c) => [
            txt('Hingga 30 mutasi terbaru dari rekening IDR aktif.', 13, muted),
            if (visible.isEmpty)
              txt('Belum ada mutasi pada rekening ini.', 13, muted),
            for (final row in visible) _movement(row),
          ],
        );
      } else if (action == -2) {
        final value = await _form(context, 'Ganti nama penerima', {
          'name': _Field('Nama', initial: name),
        });
        if (value == null ||
            !mounted ||
            !active(generation) ||
            value['name'] == name) {
          return;
        }
        await confirmItem(path, value, [
          info('Semula', name),
          info('Nama baru', value['name']!),
        ], method: 'PATCH');
      } else if (action == -3) {
        final alias = await _form(context, 'Tambah alias', {
          'rawName': _Field(
            'Nama alias',
            validate: (value) =>
                value.length > 500 ? 'Nama alias maksimal 500 karakter.' : null,
          ),
        });
        if (alias == null || !mounted || !active(generation)) return;
        await confirmItem('$path/aliases', alias, [
          info('Penerima', name),
          info('Nama alias', alias['rawName']!),
        ]);
      } else {
        final alias = aliases[action];
        if (!await _review(context, 'Lepas alias?', [
              info('Penerima', name),
              info('Nama alias', alias['rawName']),
            ], action: 'Lepas alias') ||
            !mounted ||
            !active(generation)) {
          return;
        }
        await run(() async {
          await api.request('$path/aliases/${alias['id']}', method: 'DELETE');
          notice = 'Alias dilepas.';
        });
      }
    } catch (e) {
      if (active(generation)) warn(explain(e));
    }
  }
}
