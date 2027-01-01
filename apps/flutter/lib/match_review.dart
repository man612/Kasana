part of 'server.dart';

extension _MatchReview on _ServerPageState {
  String _ref(String id) => id.length > 6 ? id.substring(id.length - 6) : id;
  String _when(Book seen, Line line) =>
      '${seen.date(line)} · ${timeLabel(seen.local(line.at))} ${zones[seen.zone]}';

  Future<void> reviewHeld() async {
    final entries = heldEntries;
    if (entries.length == 1) return compareHeld(entries.single);
    final generation = _generation;
    final seen = bridge!.book;
    final pick = await sheet<IncomingMatch>(
      context,
      'Transaksi mirip',
      (c) => [
        txt(
          'Belum memengaruhi saldo lokal. Pilih satu untuk dibandingkan.',
          14,
          muted,
        ),
        gap(14),
        SizedBox(
          height: MediaQuery.sizeOf(c).height * .5,
          child: ListView.separated(
            itemCount: entries.length,
            separatorBuilder: (_, _) => gap(8),
            itemBuilder: (_, i) {
              final e = entries[i];
              return Material(
                color: raised,
                borderRadius: BorderRadius.circular(20),
                clipBehavior: Clip.antiAlias,
                child: ListTile(
                  title: txt(e.line.title, 15, white, 610),
                  subtitle: txt(
                    '${sources[e.rule.source]} · ${e.line.signed} · #${_ref(e.remote)}\n${_when(seen, e.line)}',
                    13,
                    muted,
                  ),
                  trailing: const Icon(
                    LucideIcons.chevron_right,
                    color: corn,
                    size: 19,
                  ),
                  onTap: () => Navigator.pop(c, e),
                ),
              );
            },
          ),
        ),
      ],
    );
    if (pick != null && active(generation) && identical(entries, heldEntries)) {
      await compareHeld(pick);
    }
  }

  Widget _entryFacts(Book seen, String name, Line line, Color ink) => Padding(
    padding: const EdgeInsets.symmetric(vertical: 9),
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        txt(name, 13, ink, 600),
        gap(4),
        txt(line.title, 16, white, 650),
        gap(4),
        txt(_when(seen, line), 13, muted),
        txt('${categories[line.category]} · ${line.via}', 13, muted),
      ],
    ),
  );

  Future<void> compareHeld(IncomingMatch match) async {
    final link = bridge!;
    final generation = _generation;
    final seen = link.book;
    bool current() =>
        active(generation) &&
        identical(seen, link.book) &&
        heldEntries.contains(match);
    final possible = await link.candidatesFor(match, seen);
    if (!mounted || !current()) return;
    final bank = match.rule.bank;
    final incoming = match.line;
    final serverLabel =
        'Server · ${sources[match.rule.source]}${heldEntries.length > 1 ? ' · #${_ref(match.remote)}' : ''}';
    String localRef(Line item) =>
        possible.length > 1 ? ' · #${_ref(item.id)}' : '';
    final before = seen.balance(bank);
    int? step;
    final choices = await sheet<int>(
      context,
      'Bandingkan transaksi',
      (c) => [
        figure(incoming.signed, 26, incoming.value > 0 ? mint : white),
        gap(10),
        group([_entryFacts(seen, serverLabel, incoming, corn)], color: raised),
        gap(14),
        StatefulBuilder(
          builder: (ctx, set) {
            void choose(int? value) => set(() => step = value);
            final index = step;
            final existing = index == null || index < 0
                ? null
                : possible[index];
            final reduced = MediaQuery.disableAnimationsOf(ctx);
            final duration = reduced
                ? Duration.zero
                : const Duration(milliseconds: 190);
            return PopScope<int>(
              canPop: index == null,
              onPopInvokedWithResult: (didPop, _) {
                if (!didPop && index != null) choose(null);
              },
              child: AnimatedSize(
                duration: duration,
                alignment: Alignment.topCenter,
                curve: Curves.easeOutCubic,
                child: TweenAnimationBuilder<double>(
                  key: ValueKey(index),
                  tween: Tween(begin: reduced ? 1.0 : 0.0, end: 1.0),
                  duration: duration,
                  curve: Curves.easeOutCubic,
                  builder: (_, value, child) => IgnorePointer(
                    ignoring: value < .995,
                    child: Opacity(
                      opacity: value,
                      child: Transform.translate(
                        offset: Offset(0, 6 * (1 - value)),
                        child: child,
                      ),
                    ),
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      if (index == null) ...[
                        txt('Perangkat · ${seen.banks[bank]}', 14, white, 610),
                        gap(6),
                        if (possible.isEmpty)
                          txt(
                            'Tidak ada catatan aktif yang bisa ditautkan. Cek juga sampah, transfer dan jadwal sebelum menyalin.',
                            13,
                            muted,
                          )
                        else ...[
                          txt(
                            'Pilih catatan yang sama untuk mempertahankan saldo.',
                            13,
                            muted,
                          ),
                          gap(10),
                          SizedBox(
                            height: possible.length > 2
                                ? MediaQuery.sizeOf(c).height * .31
                                : null,
                            child: ListView.separated(
                              shrinkWrap: true,
                              physics: possible.length > 2
                                  ? null
                                  : const NeverScrollableScrollPhysics(),
                              itemCount: possible.length,
                              separatorBuilder: (_, _) => gap(8),
                              itemBuilder: (_, i) {
                                final item = possible[i];
                                return Material(
                                  borderRadius: BorderRadius.circular(20),
                                  clipBehavior: Clip.antiAlias,
                                  color: raised,
                                  child: InkWell(
                                    onTap: () => choose(i),
                                    child: Padding(
                                      padding: const EdgeInsets.symmetric(
                                        horizontal: 16,
                                        vertical: 4,
                                      ),
                                      child: Row(
                                        children: [
                                          Expanded(
                                            child: _entryFacts(
                                              seen,
                                              '${item.signed}${localRef(item)}',
                                              item,
                                              white,
                                            ),
                                          ),
                                          const Icon(
                                            LucideIcons.link,
                                            size: 18,
                                            color: white,
                                          ),
                                        ],
                                      ),
                                    ),
                                  ),
                                );
                              },
                            ),
                          ),
                        ],
                        gap(14),
                        TextButton(
                          style: TextButton.styleFrom(
                            minimumSize: const Size(0, 48),
                            backgroundColor: raised,
                          ),
                          onPressed: () => choose(-1),
                          child: txt('Ini transaksi berbeda', 14, white, 610),
                        ),
                      ] else ...[
                        Semantics(
                          liveRegion: true,
                          header: true,
                          child: txt(
                            existing == null
                                ? 'Salin terpisah?'
                                : 'Tautkan catatan?',
                            16,
                            white,
                            650,
                          ),
                        ),
                        if (existing != null)
                          _entryFacts(
                            seen,
                            'Perangkat · ${seen.banks[bank]}${localRef(existing)}',
                            existing,
                            mint,
                          ),
                        if (existing == null) ...[
                          info('Ke perangkat', seen.banks[bank]),
                          info('Saldo awal', rp(before)),
                          info('Saldo akhir', rp(before + incoming.value)),
                          txt(
                            'Catatan ini akan ditambahkan sebagai transaksi baru.',
                            14,
                            muted,
                          ),
                        ] else ...[
                          info('Saldo tetap', rp(before)),
                          txt(
                            'Isi lokal dipertahankan. Setelah tertaut, koreksi perlu diperiksa lewat Buku server. Catatan lokal ini tidak bisa dihapus sendiri.',
                            13,
                            muted,
                          ),
                        ],

                        gap(14),
                        LajurAction(
                          existing == null
                              ? 'Salin sebagai transaksi baru'
                              : 'Tautkan tanpa menyalin',
                          () => Navigator.pop(c, index),
                        ),
                        TextButton(
                          onPressed: () => choose(null),
                          style: TextButton.styleFrom(
                            minimumSize: const Size(0, 48),
                          ),
                          child: const Text('Kembali'),
                        ),
                      ],
                    ],
                  ),
                ),
              ),
            );
          },
        ),
      ],
    );
    if (!mounted || choices == null || !current()) return;
    final existing = choices < 0 ? null : possible[choices];
    // run clears the rendered list before doing I/O. The database still
    // checks the consent revision and hold inside its write transaction.
    await run(() async {
      await link.resolveMatch(
        match,
        seen,
        existing: existing,
        active: () => active(generation),
      );
      notice = existing == null
          ? 'Transaksi baru disalin.'
          : 'Catatan tertaut. Saldo lokal tetap.';
    });
  }
}
