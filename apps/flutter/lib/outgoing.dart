part of 'server.dart';

extension _ApprovedDelivery on _ServerPageState {
  ({String label, String value, int? prior})? approvalConflict(Json row) {
    if (!ready || row['approvedName'] == null) return null;
    final body = row['body'] as Json;
    final approved = body['approval'] as Json?;
    if (approved == null) return null;
    final payload = body['payload'] as Json;
    final account = book.usable
        .where((a) => a['id'] == payload['accountId'])
        .firstOrNull;
    final category = book.categories
        .where((c) => c['id'] == payload['categoryId'])
        .firstOrNull;
    if (account == null) {
      return (label: 'Rekening kini', value: 'Tidak tersedia', prior: null);
    }
    if (account['name'] != approved['accountName']) {
      return (
        label: 'Rekening kini',
        value: account['name'] as String,
        prior: null,
      );
    }
    if (category == null || category['key'] != approved['categoryKey']) {
      return (label: 'Kategori kini', value: 'Tidak tersedia', prior: null);
    }
    if (category['name'] != approved['categoryName']) {
      return (
        label: 'Kategori kini',
        value: category['name'] as String,
        prior: null,
      );
    }
    if (account['currentBalance'] != body['accounts'].single['balance']) {
      return (
        label: 'Saldo kini',
        value: rp(rupiah(account['currentBalance'])),
        prior: rupiah(body['accounts'].single['balance']),
      );
    }
    return null;
  }

  Future<void> deliverApproved(int generation) async {
    final controller = widget.local!;
    final store = controller.workspace.store!;
    final scope = api.owner.scope;
    bool current() => active(generation) && api.owner.scope == scope;
    for (var n = 0; n < 3 && current(); n++) {
      final items = await store.approvals(scope);
      if (items.isEmpty || !current()) return;
      if (items.first.blocked) {
        notice = 'Pengiriman ditahan. Periksa tujuan dan transaksi.';
        return;
      }
      final sessionBook = await ServerBook.load(api);
      final link = BookBridge(controller, sessionBook);
      final result = await link.sendApproved(active: current);
      if (!current()) return;
      switch (result) {
        case SendResult.sent:
          notice = '${n + 1} transaksi diterima server. Saldo lokal tetap.';
        case SendResult.held:
          notice = 'Pengiriman ditahan. Periksa tujuan dan transaksi.';
          return;
        case SendResult.empty:
        case SendResult.interrupted:
          return;
      }
    }
  }

  Future<void> remainingPosts() async {
    final link = bridge!;
    final generation = _generation;
    final seen = link.book;
    final records = {for (final line in seen.lines) line.id: line};
    final rules = await link.db.rules(link.scope);
    if (!mounted || !active(generation)) return;
    final accounts = {for (final a in book.usable) a['id']: a};
    final choices = {
      for (final rule in rules) rule.revision: accounts[rule.source],
    };
    final categoryNames = {for (final c in book.categories) c['id']: c['name']};
    final choice = await sheet<ApprovedPost>(
      context,
      'Pengiriman lokal',
      (c) => [
        txt(
          'Hingga tiga transaksi per pemuatan. Untuk entri tertahan, batalkan izin lalu periksa jurnal sebelum mengirim manual.',
          13,
          muted,
        ),
        gap(12),
        SizedBox(
          height: MediaQuery.sizeOf(c).height * .55,
          child: ListView.separated(
            itemCount: outgoing.length,
            separatorBuilder: (_, _) => gap(8),
            itemBuilder: (_, i) {
              final item = outgoing[i];
              final line = records[item.id]!;
              final account = choices[item.revision];
              final category = categoryNames[item.category];
              final renamed = account != null && item.name != account['name'];
              return group([
                gap(6),
                txt(
                  item.blocked ? 'Tertahan' : 'Menunggu',
                  13,
                  item.blocked ? lemon : corn,
                  600,
                ),
                gap(4),
                txt(line.title, 15, white, 620),
                figure(line.signed, 20),
                gap(4),
                txt('${seen.date(line)} · ${item.name}', 13, muted),
                if (account == null)
                  txt('Rekening tujuan tidak tersedia', 14, lemon)
                else if (renamed)
                  info('Nama sekarang', account['name'], inset: 7, ink: lemon),
                if (item.categoryName == null)
                  txt('Izin lama tanpa nama kategori server', 14, lemon)
                else ...[
                  info('Kategori tujuan', item.categoryName!, inset: 7),
                  if (category != item.categoryName)
                    info(
                      'Kategori kini',
                      category ?? 'Tidak tersedia',
                      inset: 7,
                      ink: lemon,
                    ),
                ],
                info('Saldo acuan', rp(item.before), inset: 7),
                if (account != null)
                  info(
                    'Saldo server',
                    rp(rupiah(account['currentBalance'])),
                    ink: account['currentBalance'] != item.before
                        ? lemon
                        : white,
                    inset: 7,
                  ),
                TextButton(
                  onPressed: () => Navigator.pop(c, item),
                  style: TextButton.styleFrom(minimumSize: const Size(0, 48)),
                  child: const Text('Batalkan izin kirim'),
                ),
              ], color: raised);
            },
          ),
        ),
      ],
    );
    if (choice == null || !active(generation)) return;
    await run(() async {
      await link.db.cancelApproval(choice.id);
      notice = 'Izin dibatalkan. Catatan lokal tetap ada.';
    });
  }
}
