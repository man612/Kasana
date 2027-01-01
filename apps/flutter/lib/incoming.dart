part of 'server.dart';

extension _IncomingSettings on _ServerPageState {
  Future<void> scanIncoming(BookBridge link, bool Function() current) async {
    final rules = await link.db.rules(link.scope);
    if (!current() || rules.isEmpty) return;
    bool visible() =>
        current() && !busy && !picking && ready && billCheck == null;
    var added = 0, review = 0, failed = 0;
    final held = <IncomingMatch>[];
    for (final rule in rules) {
      if (!visible()) {
        failed++;
        continue;
      }
      try {
        final result = await link.pull(
          rule,
          active: visible,
          onHeld: held.addAll,
        );
        added += result.added;
        review += result.review;
      } catch (e) {
        if (e is Refusal && e.status == 401) rethrow;
        failed++;
      }
    }
    if (!mounted || !current()) return;
    final fresh = added > 0 && !planned ? await link.compare(rows) : null;
    if (!mounted || !current()) return;
    if (fresh != null) copies = fresh;
    heldEntries = List.unmodifiable(
      held..sort((a, b) => b.line.at.compareTo(a.line.at)),
    );
    review -= heldEntries.length;
    warnIncoming(
      [
        if (added > 0) '$added disalin ke perangkat',
        if (review > 0) '$review perlu ditinjau di jurnal',
        if (failed > 0) 'Cek tertunda di $failed rekening',
        if (added + review + failed == 0) 'Aktif · ${rules.length} rekening',
      ].join(' · '),
    );
  }

  Future<void> incomingSettings() async {
    final link = bridge!;
    final generation = _generation;
    final owner = link.scope;
    final seen = link.book;
    bool current() =>
        active(generation) && owner == link.scope && identical(seen, link.book);
    final rules = await link.db.rules(owner);
    if (!mounted || !current()) return;
    final available = {...sources}
      ..removeWhere((id, _) => rules.any((r) => r.source == id));
    final banks = {
      for (final (i, name) in seen.banks.indexed)
        if (!rules.any((r) => r.bank == i)) '$i': name,
    };
    final canAdd =
        available.isNotEmpty &&
        banks.isNotEmpty &&
        link.incomingCategories.isNotEmpty;
    if (rules.isNotEmpty) {
      final result = await sheet<String>(
        context,
        'Salin otomatis',
        (c) => [
          txt('Dari server ke perangkat', 13, muted),
          gap(12),
          group([
            for (final r in rules)
              ListTile(
                contentPadding: EdgeInsets.zero,
                title: txt(
                  sources[r.source] ?? 'Rekening tidak aktif',
                  15,
                  white,
                  600,
                ),
                subtitle: txt('Ke ${seen.banks[r.bank]}', 13, muted),
                trailing: TextButton(
                  style: TextButton.styleFrom(minimumSize: const Size(64, 48)),
                  onPressed: () => Navigator.pop(c, r.revision),
                  child: const Text('Matikan'),
                ),
              ),
          ], color: raised),
          gap(12),
          txt(
            'Mematikan izin membatalkan antrean yang belum diproses. Salinan tetap ada. Izin baru berlaku sejak diaktifkan.',
            13,
            muted,
          ),
          if (canAdd) ...[
            gap(14),
            LajurAction('Tambah rekening', () => Navigator.pop(c, 'add')),
          ],
        ],
      );
      if (!mounted || result == null || !current()) return;
      if (result != 'add') {
        final rule = rules.singleWhere((r) => r.revision == result);
        await run(() async {
          await link.db.revoke(rule);
          notice = 'Izin dimatikan. Salinan tetap tersimpan.';
        });
        return;
      }
    }
    if (!canAdd) {
      return warn(
        'Perlu rekening aktif di kedua buku dan kategori yang cocok.',
      );
    }
    if (!mounted) return;
    final fields = await _form(
      context,
      'Salin otomatis',
      {
        'source': _Field('Dari server', choices: available),
        'bank': _Field('Ke perangkat', choices: banks),
      },
      hint: 'Pilih rekening yang sama di kedua buku. Saldo awal tidak ikut disalin.',
    );
    if (!mounted || fields == null || !current()) return;
    final source = fields['source']!;
    final bank = int.parse(fields['bank']!);
    final labels = link.incomingCategories.values
        .toSet()
        .map((i) => categories[i])
        .join(', ');
    final ok = await _review(context, 'Izinkan salinan?', [
      group([
        info('Server', available[source]!),
        info('Perangkat', seen.banks[bank]),
        info('Saldo lokal', rp(seen.balance(bank))),
      ], color: raised),
      gap(14),
      txt('Mulai sekarang', 15, white, 630),
      gap(6),
      txt(
        'Saat Buku server dibuka atau dimuat ulang, transaksi baru akan mengubah saldo lokal. Termasuk catatan bertanggal mundur.',
        14,
      ),
      gap(12),
      txt(labels, 14, corn, 580),
      gap(6),
      txt(
        'Hanya transaksi biasa. Entri yang mirip perlu diperiksa. Koreksi dan pengiriman tetap manual.',
        13,
        muted,
      ),
      gap(10),
      txt(
        'Buku terhubung ke pengguna ${api.owner.actor} di ${api.origin.host}. Izin bisa dimatikan di sini.',
        13,
        muted,
      ),
    ], action: 'Izinkan salinan otomatis');
    if (!ok || !current()) return;
    await run(() async {
      await link.enableIncoming(source, bank, active: current);
      notice = 'Salinan otomatis diaktifkan.';
    });
  }
}

/// Device owner can withdraw permission before reconnecting or signing in.
/// Never display server identities or balances without an authenticated session.
class StopIncoming extends StatefulWidget {
  final Ledger store;
  const StopIncoming(this.store, {super.key});
  @override
  State<StopIncoming> createState() => _StopIncomingState();
}

class _StopIncomingState extends State<StopIncoming> {
  late final permissions = widget.store.incomingPermissions();
  bool busy = false;
  String? status;
  Future<void> stop(List<String> ids) async {
    if (busy) return;
    setState(() => busy = true);
    try {
      final ok = await _review(context, 'Matikan salinan?', [
        txt(
          'Hentikan salinan masuk dan batalkan pengiriman yang belum diproses. Transaksi tersimpan tetap ada. Perintah yang menunggu bukti tetap perlu diperiksa di Buku server.',
          14,
        ),
      ], action: 'Matikan semua izin');
      if (!mounted || !ok) return;
      await widget.store.stopIncoming(ids);
      status = 'Salinan otomatis dimatikan.';
    } catch (_) {
      status = 'Izin belum dapat diubah. Buka ulang pengaturan.';
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => FutureBuilder(
    future: permissions,
    builder: (context, snapshot) {
      if (snapshot.hasError) {
        return txt('Izin salin belum bisa dibaca.', 13, muted);
      }
      final ids = snapshot.data;
      if (ids == null || ids.isEmpty) return const SizedBox.shrink();
      if (status != null) {
        return Semantics(liveRegion: true, child: txt(status!, 14));
      }
      return TextButton.icon(
        style: TextButton.styleFrom(minimumSize: const Size(0, 48)),
        icon: const Icon(LucideIcons.pause, size: 18),
        onPressed: busy ? null : () => stop(ids),
        label: const Text('Matikan salinan otomatis'),
      );
    },
  );
}
