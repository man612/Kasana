part of 'planner.dart';

extension _GoalActions on _PlannerState {
  Widget progress(String label, int value, int total, Color color) => Padding(
    padding: const EdgeInsets.symmetric(vertical: 10),
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        txt(label, 14, white, 630),
        gap(7),
        figure(rp(value), 18, color),
        if (total > 0) ...[
          gap(8),
          LinearProgressIndicator(
            value: (value / total).clamp(0, 1),
            backgroundColor: raised,
            color: color,
            minHeight: 7,
            borderRadius: BorderRadius.circular(8),
          ),
          gap(7),
          txt('Dari ${rp(total)}', 12, muted),
        ] else
          txt('Belum ada batas', 12, muted),
      ],
    ),
  );

  List<int> caps(DateTime date) => [
    for (int i = 0; i < 3; i++) widget.limits[limitKey(date, i)] ?? 0,
  ];
  Future<void> editLimits(Book book, {bool copy = false}) async {
    final date = book.start(month);
    final values = caps(book.start(copy ? month - 1 : month));
    if (!copy) {
      final ok = await sheet<bool>(
        context,
        'Batas ${book.period(month)}',
        (c) => [
          txt('Kosongkan atau isi 0 untuk melepas batas kategori.', 13, muted),
          for (int i = 0; i < 3; i++)
            _number(
              categories[i],
              values[i] == 0 ? '' : '${values[i]}',
              (v) => values[i] = int.tryParse(v) ?? 0,
            ),
          gap(16),
          LajurAction('Periksa batas', () => Navigator.pop(c, true)),
        ],
      );
      if (ok != true || !mounted) return;
    }
    final total = values.reduce((a, b) => a + b);
    final cap = widget.limits[limitKey(date)] ?? 0;
    if (await review(copy ? 'Salin batas bulan lalu?' : 'Periksa anggaran', [
      info('Untuk', book.period(month)),
      for (final (i, v) in values.indexed)
        info(categories[i], v == 0 ? 'Tanpa batas' : rp(v)),
      info('Jumlah batas', rp(total)),
      if (cap > 0 && total > cap)
        txt(
          'Jumlah batas kategori melebihi batas bulanan ${rp(cap)}.',
          13,
          lemon,
        ),
      txt(
        'Mengganti tiga batas kategori untuk bulan ini. Batas total dasbor tetap.',
        13,
        muted,
      ),
    ], 'Simpan anggaran')) {
      await apply(() async {
        await controller.setLimits(date, values);
        for (final (i, v) in values.indexed) {
          widget.limits[limitKey(date, i)] = v;
        }
      });
    }
  }

  Widget monthPicker(Book book) => Padding(
    padding: const EdgeInsets.symmetric(horizontal: 14),
    child: Row(
      children: [
        IconButton(
          tooltip: 'Bulan sebelumnya',
          onPressed: month == 0 ? null : () => selectMonth(month - 1),
          icon: const Icon(LucideIcons.chevron_left),
        ),
        Expanded(child: Center(child: txt(book.period(month), 15, white, 660))),
        IconButton(
          tooltip: 'Bulan berikutnya',
          onPressed: month >= today + 12 ? null : () => selectMonth(month + 1),
          icon: const Icon(LucideIcons.chevron_right),
        ),
      ],
    ),
  );

  List<Widget> budgets(Book book) {
    final values = caps(book.start(month));
    final pending = book.pendingForMonth(month);
    final estimated = pending[0] + pending[1] + pending[2];
    final recorded = [
      for (int i = 0; i < 3; i++) month > today ? 0 : book.category(month, i),
    ];
    final total = recorded.reduce((a, b) => a + b);
    final limit = widget.limits[limitKey(book.start(month))] ?? 0;
    return [
      gap(10),
      group([
        progress(
          'Total pengeluaran',
          total,
          limit,
          limit > 0 && total > limit ? red : white,
        ),
        if (estimated > 0 || pending[3] > 0) ...[
          info('Rencana masuk', rp(pending[3])),
          info('Rencana keluar', rp(estimated)),
          info('Keluar jika dicatat', rp(total + estimated)),
          txt(
            'Sesuai jatuh tempo yang belum dicatat. Transfer dan tunggakan bulan lain tidak dihitung.',
            12,
            muted,
          ),
          gap(8),
        ],
        const Divider(color: raised),
        for (final (i, v) in values.indexed) ...[
          progress(
            categories[i],
            recorded[i],
            v,
            v > 0 && recorded[i] > v ? red : tones[i],
          ),
          if (pending[i] > 0) ...[
            txt('Terjadwal ${rp(pending[i])}', 12, muted),
            if (v > 0 && recorded[i] <= v && recorded[i] + pending[i] > v)
              txt(
                'Berpotensi melebihi ${rp(recorded[i] + pending[i] - v)}',
                12,
                lemon,
              ),
            gap(4),
          ],
          if (v > 0)
            txt(
              recorded[i] > v
                  ? 'Melebihi ${rp(recorded[i] - v)}'
                  : 'Tersisa ${rp(v - recorded[i])}',
              13,
              recorded[i] > v ? red : mint,
            ),
          gap(6),
        ],
        gap(12),
        LajurAction('Atur batas kategori', () => editLimits(book)),
        if (caps(book.start(month - 1)).any((v) => v > 0))
          TextButton(
            onPressed: () => editLimits(book, copy: true),
            child: const Text('Salin dari bulan lalu'),
          ),
        gap(10),
      ]),
    ];
  }

  Future<void> editGoal(Book book, [SavingsGoal? old]) async {
    String name = old?.name ?? '', message = '';
    var value = old?.target ?? 0;
    final portions = {...?old?.shares};
    final next = await sheet<SavingsGoal>(
      context,
      old == null ? 'Target baru' : 'Ubah target',
      (c) => [
        TextFormField(
          key: const ValueKey('goal-name'),
          initialValue: name,
          maxLength: 48,
          decoration: const InputDecoration(labelText: 'Nama target'),
          onChanged: (s) => name = s.trim(),
        ),
        _number(
          'Target tabungan',
          value == 0 ? '' : '$value',
          (s) => value = int.tryParse(s) ?? 0,
        ),
        gap(16),
        txt('Porsi saldo tiap rekening', 15, white, 630),
        gap(5),
        txt(
          'Masukkan persentase bulat 1–100. Kosongkan rekening yang tidak digunakan. Saldo negatif dihitung nol.',
          12,
          muted,
        ),
        for (final (i, a) in book.accounts.indexed)
          _number(
            a.name,
            portions[i]?.toString() ?? '',
            (v) {
              final n = int.tryParse(v) ?? 0;
              if (n == 0) {
                portions.remove(i);
              } else {
                portions[i] = n;
              }
            },
            percent: true,
            fieldId: 'goal-bank-$i',
          ),
        gap(16),
        StatefulBuilder(
          builder: (c, update) => Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              if (message.isNotEmpty)
                Padding(
                  padding: const EdgeInsets.only(bottom: 10),
                  child: txt(message, 13, lemon),
                ),
              LajurAction('Periksa target', () {
                final draft = SavingsGoal(
                  name,
                  value,
                  portions,
                  id: old?.id,
                  revision: (old?.revision ?? -1) + 1,
                );
                try {
                  draft.check(book);
                  Navigator.pop(c, draft);
                } on ArgumentError catch (e) {
                  update(() => message = e.message.toString());
                }
              }),
            ],
          ),
        ),
      ],
    );
    if (next == null || !mounted) return;
    if (await review('Periksa target', [
      info('Nama', next.name),
      info('Target', rp(next.target)),
      for (final e in next.shares.entries)
        info(
          '${e.value}% rekening',
          '${book.banks[e.key]} · ${rp(next.portion(book, e.key))}',
        ),
      info('Terkumpul', rp(next.saved(book))),
      txt(
        'Mengikuti saldo rekening. Dana tidak dipindahkan atau dikunci.',
        13,
        muted,
      ),
    ], 'Simpan target')) {
      await apply(() => controller.goal(book, old, next));
    }
  }

  Future<void> inspectGoal(Book book, SavingsGoal goal) async {
    final choice = await sheet<String>(
      context,
      goal.name,
      (c) => [
        progress('Terkumpul', goal.saved(book), goal.target, mint),
        for (final e in goal.shares.entries)
          info(
            '${e.value}% rekening',
            '${book.banks[e.key]} · ${rp(goal.portion(book, e.key))}',
          ),
        gap(12),
        LajurAction('Ubah target', () => Navigator.pop(c, 'edit')),
        TextButton(
          onPressed: () => Navigator.pop(c, 'remove'),
          child: txt('Hapus target', 14, red),
        ),
      ],
    );
    if (choice == null || !mounted) return;
    if (choice == 'edit') return editGoal(book, goal);
    if (await review('Hapus target?', [
      txt(goal.name, 16),
      gap(8),
      txt(
        'Porsi rekening akan tersedia untuk target lain. Saldo tidak berubah.',
        13,
        muted,
      ),
    ], 'Hapus')) {
      await apply(() => controller.goal(book, goal, null));
    }
  }

  List<Widget> goals(Book book) => [
    group([
      gap(12),
      txt('Target tabungan', 17, white, 650),
      gap(6),
      txt(
        'Gabungkan porsi dari beberapa rekening. Setiap rekening bisa dibagi sampai 100% di semua target.',
        13,
        muted,
      ),
      gap(14),
      LajurAction('Buat target', () => editGoal(book)),
      gap(10),
    ]),
    for (final g in book.goals) ...[
      gap(12),
      group([
        progress(g.name, g.saved(book), g.target, mint),
        txt(
          g.saved(book) >= g.target
              ? 'Target tercapai'
              : 'Kurang ${rp(g.target - g.saved(book))}',
          13,
          g.saved(book) >= g.target ? mint : muted,
        ),
        TextButton(
          onPressed: () => inspectGoal(book, g),
          child: const Text('Lihat porsi'),
        ),
      ]),
    ],
  ];
}
