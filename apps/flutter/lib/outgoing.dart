part of 'server.dart';

extension _ApprovedDelivery on _ServerPageState {
  Future<void> deliverApproved(int generation) async {
    final controller = widget.local!;
    final store = controller.workspace.store!;
    final scope = api.owner.scope;
    bool current() => active(generation) && api.owner.scope == scope;
    for (var n = 0; n < 3 && current(); n++) {
      final items = await store.approvals(scope);
      if (items.isEmpty || !current()) return;
      if (items.first.blocked) {
        notice = 'Pengiriman ditahan. Periksa transaksi dan saldo server.';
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
          notice = 'Pengiriman ditahan. Periksa transaksi dan saldo server.';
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
    final choice = await sheet<ApprovedPost>(
      context,
      'Pengiriman lokal',
      (c) => [
        txt(
          'Hingga tiga transaksi per pemuatan. Entri tertahan tidak dikirim otomatis. Batalkan izin lalu periksa jurnal sebelum mengirim manual.',
          13,
          muted,
        ),
        gap(12),
        SizedBox(
          height: MediaQuery.sizeOf(c).height * .48,
          child: ListView.separated(
            itemCount: outgoing.length,
            separatorBuilder: (_, _) => gap(8),
            itemBuilder: (_, i) {
              final item = outgoing[i];
              final line = records[item.id]!;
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
                info('Saldo acuan', rp(item.before)),
                if (choices[item.revision] case final account?)
                  info('Saldo server', rp(rupiah(account['currentBalance']))),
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
