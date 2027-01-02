part of 'server.dart';

extension _BudgetReview on _ServerPageState {
  Future<void> reviewBudgetTotal(
    String plan,
    String period,
    int generation,
  ) async {
    final current = book;
    final total = await current.budgetTotal(plan, period);
    if (!mounted || !active(generation)) return;
    final link = bridge;
    final choice = await sheet<bool>(
      context,
      'Batas total periode',
      (c) => [
        info('Anggaran', total.name),
        info('Bulan buku', '${_billDate(dayOf(total.month))} · ${total.zone}'),
        info('Batas server', _totalLimitLabel(total.value)),
        gap(12),
        LajurAction('Atur batas server', () => Navigator.pop(c, false)),
        if (link != null)
          TextButton(
            onPressed: () => Navigator.pop(c, true),
            child: const Text('Selaraskan batas total'),
          ),
      ],
    );
    if (choice == null || !mounted || !active(generation)) return;
    if (!choice) {
      final fields = await _form(context, 'Atur batas server', {
        'total': _Field(
          'Batas total (Rp)',
          numeric: true,
          allowZero: true,
          initial: '${total.value}',
        ),
      });
      if (fields == null || !mounted || !active(generation)) return;
      final value = int.parse(fields['total']!);
      if (value == total.value) return warn('Batas total belum berubah.');
      if (!await _review(context, 'Periksa batas total', [
            info('Batas sebelumnya', _totalLimitLabel(total.value)),
            info('Batas baru', _totalLimitLabel(value)),
          ]) ||
          !mounted ||
          !active(generation)) {
        return;
      }
      return changeView(() async {
        await current.writeBudgetTotal(total, value);
        notice = 'Batas total periode tersimpan.';
      });
    }
    if (link == null) return;
    try {
      final seen = await link.reviewTotal(total);
      if (!mounted || !active(generation)) return;
      if (seen.local == total.value) {
        return warn('Batas total kedua buku sudah sama.');
      }
      final direction = await options(context, 'Pilih arah penyalinan', [
        'Ke server',
        'Ke perangkat',
      ], -1);
      if (direction == null || !mounted || !active(generation)) return;
      final upload = direction == 0;
      final target = upload ? 'Server' : 'Perangkat';
      if (!await _review(context, 'Periksa penyalinan batas total', [
            info('Tujuan', target),
            info('Batas server', _totalLimitLabel(total.value)),
            info('Batas perangkat', _totalLimitLabel(seen.local)),
            info(
              'Batas di tujuan setelah salin',
              _totalLimitLabel(upload ? seen.local : total.value),
            ),
          ]) ||
          !mounted ||
          !active(generation)) {
        return;
      }
      await changeView(() async {
        await link.applyTotal(
          seen,
          upload: upload,
          active: () => active(generation),
        );
        if (!upload) {
          widget.onLimits?.call({limitKey(total.month): total.value});
        }
        notice = 'Batas total periode disalin.';
      });
    } on FormatException catch (error) {
      if (active(generation)) warn(error.message);
    }
  }

  String _totalLimitLabel(int amount) =>
      amount == 0 ? 'Tanpa batas' : rp(amount);

  Future<void> reviewLimits(String plan, String period) async {
    final generation = _generation;
    final link = bridge!;
    try {
      final seen = await link.reviewBudget(plan, period);
      if (!mounted || !active(generation)) return;
      final choice = await sheet<({bool upload, Set<int> selected})>(
        context,
        'Selaraskan batas',
        (c) => [
          _LimitReview(
            seen,
            [for (final id in seen.accounts) sources[id]!].join(', '),
          ),
        ],
      );
      if (choice == null || !active(generation)) return;
      final (:upload, :selected) = choice;
      await changeView(() async {
        try {
          await link.applyBudget(
            seen,
            upload: upload,
            active: () => active(generation),
            selected: selected,
          );
          if (!upload) {
            widget.onLimits?.call({
              for (final p in seen.changes(false, selected: selected))
                limitKey(seen.month, p.category): p.remote,
            });
          }
          notice = upload
              ? 'Batas periode pilihan diperbarui di server.'
              : 'Batas periode pilihan diperbarui di perangkat.';
        } on Refusal catch (e) {
          if (e.status != 409) rethrow;
          notice = 'Batas atau pasangan berubah. Buka kembali anggaran dan periksa nilainya.';
        }
      });
    } on FormatException catch (e) {
      if (active(generation)) warn(e.message);
    }
  }
}

class _LimitReview extends StatefulWidget {
  final BudgetReview review;
  final String accounts;
  const _LimitReview(this.review, this.accounts);
  @override
  State<_LimitReview> createState() => _LimitReviewState();
}

class _LimitReviewState extends State<_LimitReview> {
  bool upload = true;
  final excluded = {true: <int>{}, false: <int>{}};
  @override
  Widget build(BuildContext context) {
    final review = widget.review;
    final skipped = excluded[upload]!;
    final hasSelectable = review.pairs.any((p) => p.canCopy(upload));
    bool selected(LimitPair p) =>
        p.canCopy(upload) && !skipped.contains(p.category);
    final changes = review.pairs.where(selected).toList();
    int prior(LimitPair p) => upload ? p.remote : p.local;
    int after(LimitPair p) =>
        selected(p) ? (upload ? p.local : p.remote) : prior(p);
    final total = review.pairs.fold<int>(0, (n, p) => n + after(p));
    final positive = review.pairs.where((p) => after(p) > 0).toList();
    final direction = upload ? 'server' : 'perangkat';
    String cap(int n) => n == 0 ? '—' : rp(n);
    String pairLabel(LimitPair p) =>
        p.grouped ? p.name : categories[p.category];
    Widget segment(bool send, String label) => Expanded(
      child: Semantics(
        selected: upload == send,
        child: TextButton(
          style: TextButton.styleFrom(
            minimumSize: const Size(0, 48),
            foregroundColor: upload == send ? bg : muted,
            padding: EdgeInsets.zero,
          ),
          onPressed: () => setState(() => upload = send),
          child: Text(
            label,
            style: face(13, c: upload == send ? bg : muted, w: 630),
          ),
        ),
      ),
    );
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        txt(
          '${review.name} · ${months[review.month.month - 1]} ${review.month.year} · ${review.zone}',
          14,
          white,
          620,
        ),
        gap(4),
        txt(widget.accounts, 12, muted),
        gap(16),
        Container(
          decoration: fill(bg, 28),
          padding: const EdgeInsets.all(3),
          child: Stack(
            children: [
              AnimatedAlign(
                duration: timing(context, 220),
                curve: Curves.easeOutCubic,
                alignment: upload
                    ? Alignment.centerLeft
                    : Alignment.centerRight,
                child: FractionallySizedBox(
                  widthFactor: .5,
                  child: Container(height: 48, decoration: fill(white, 25)),
                ),
              ),
              Row(
                children: [
                  segment(true, 'Ke server'),
                  segment(false, 'Ke perangkat'),
                ],
              ),
            ],
          ),
        ),
        gap(14),
        group([
          gap(9),
          txt('Total batas yang ditinjau di $direction', 12, muted),
          gap(5),
          figure(rp(total), 30),
          gap(13),
          if (total > 0)
            SizedBox(
              height: 10,
              child: Row(
                children: [
                  for (final (i, p) in positive.indexed) ...[
                    if (i > 0) gap(3),
                    Expanded(
                      flex: after(p),
                      child: DecoratedBox(
                        decoration: fill(tones[p.category], 8),
                        child: const SizedBox.expand(),
                      ),
                    ),
                  ],
                ],
              ),
            ),
          gap(10),
        ], color: raised),
        gap(10),
        for (final p in review.pairs)
          Padding(
            padding: const EdgeInsets.symmetric(vertical: 9),
            child: Row(
              children: [
                if (p.canCopy(upload))
                  SizedBox.square(
                    dimension: 48,
                    child: Checkbox(
                      semanticLabel: 'Salin batas ${pairLabel(p)}',
                      key: ValueKey('limit-copy-${p.category}'),
                      value: selected(p),
                      onChanged: (copy) => setState(() {
                        if (copy == true) {
                          skipped.remove(p.category);
                        } else {
                          skipped.add(p.category);
                        }
                      }),
                    ),
                  )
                else if (hasSelectable)
                  gap(48),
                Container(
                  width: 36,
                  height: 36,
                  decoration: fill(
                    tones[p.category].withValues(alpha: .12),
                    18,
                  ),
                  child: Icon(
                    symbols[p.category],
                    size: 18,
                    color: tones[p.category],
                  ),
                ),
                gap(10),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      txt(pairLabel(p), 14, white, 610),
                      gap(2),
                      if (p.grouped)
                        txt(
                          p.localLimits.entries
                              .map(
                                (e) => '${categories[e.key]} ${cap(e.value)}',
                              )
                              .join(' · '),
                          12,
                          muted,
                        )
                      else
                        txt(p.name, 12, muted),
                    ],
                  ),
                ),
                gap(8),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.end,
                    children: [
                      figure(cap(after(p)), 15, selected(p) ? white : muted),
                      gap(2),
                      txt(
                        selected(p)
                            ? 'Dari ${cap(prior(p))}'
                            : p.grouped && !upload
                            ? 'Hanya ke server'
                            : 'Tetap',
                        11,
                        muted,
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        gap(6),
        if (review.skipped > 0)
          txt('${review.skipped} baris tanpa pasangan dilewati.', 12, lemon),
        if (upload && review.pairs.any((p) => p.grouped && !p.hasLocalLimits))
          txt(
            'Periksa batas lokal tiap kategori pada baris gabungan.',
            12,
            lemon,
          ),
        txt(
          'Batas kategori berlaku untuk periode di atas. Nilai kosong tidak menghapus batas. Saldo dan batas total tetap.',
          12,
          muted,
        ),
        gap(16),
        LajurAction(
          changes.isEmpty ? 'Tidak ada perubahan' : 'Terapkan ke $direction',
          changes.isEmpty
              ? null
              : () => Navigator.pop(context, (
                  upload: upload,
                  selected: {for (final p in changes) p.category},
                )),
        ),
      ],
    );
  }
}
