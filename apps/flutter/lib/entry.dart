part of 'components.dart';

Widget info(
  String label,
  String value, {
  double inset = 13,
  Color ink = white,
}) => Padding(
  padding: EdgeInsets.symmetric(vertical: inset),
  child: Row(
    children: [
      txt(label, 12, muted),
      gap(14),
      Expanded(
        child: Text(
          value,
          textAlign: TextAlign.end,
          style: face(13, w: 580, c: ink),
        ),
      ),
    ],
  ),
);
Future<T?> sheet<T>(
  BuildContext context,
  String title,
  List<Widget> Function(BuildContext) body,
) => showModalBottomSheet<T>(
  context: context,
  isScrollControlled: true,
  useSafeArea: true,
  backgroundColor: panel,
  shape: const RoundedRectangleBorder(
    borderRadius: BorderRadius.vertical(top: Radius.circular(28)),
  ),
  builder: (c) => SafeArea(
    top: false,
    child: SingleChildScrollView(
      padding: EdgeInsets.fromLTRB(
        20,
        10,
        20,
        22 + MediaQuery.viewInsetsOf(c).bottom,
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Center(
            child: Container(
              width: 32,
              height: 4,
              decoration: fill(const Color(0xff535353)),
            ),
          ),
          gap(6),
          Row(
            children: [
              Expanded(child: txt(title, 16, white, 650)),
              button(
                'Tutup',
                () => Navigator.pop(c),
                disc(LucideIcons.x, size: 32),
              ),
            ],
          ),
          gap(10),
          ...body(c),
        ],
      ),
    ),
  ),
);
Future<int?> options(
  BuildContext context,
  String title,
  List<String> choices,
  int current,
) => sheet<int>(
  context,
  title,
  (c) => [
    for (int i = 0; i < choices.length; i++)
      button(
        choices[i],
        () => Navigator.pop(c, i),
        Container(
          constraints: const BoxConstraints(minHeight: 50),
          padding: const EdgeInsets.symmetric(horizontal: 14),
          decoration: fill(i == current ? raised : panel, 16),
          child: Row(
            children: [
              Expanded(child: txt(choices[i], 14)),
              if (i == current)
                const Icon(LucideIcons.check, size: 19, color: corn),
            ],
          ),
        ),
        selected: i == current,
      ),
  ],
);

class EntrySheet extends StatefulWidget {
  const EntrySheet({
    super.key,
    required this.book,
    this.submit,
    this.targets = const [],
    this.serverActor,
    this.approve,
    this.schedule,
    this.original,
    required this.initialBank,
    required this.showPipit,
    this.preview = false,
  }) : assert((submit == null) != (schedule == null)),
       assert(schedule == null || original == null);
  final int initialBank;
  final bool showPipit, preview;
  final Book book;
  final Future<void> Function(Line)? submit;
  final List<SendTarget> targets;
  final String? serverActor;
  final Future<void> Function(Line, SendTarget)? approve;
  final Future<void> Function(Line, IntervalPlan)? schedule;
  final Line? original;
  @override
  State<EntrySheet> createState() => _EntrySheetState();
}

class _EntrySheetState extends State<EntrySheet> {
  bool get planning => widget.schedule != null;
  IntervalPlan interval = IntervalPlan.once;
  late int bank = widget.initialBank;
  List<String> get banks => widget.book.banks;
  late int destination = (bank + 1) % banks.length;
  late DateTime stamp = widget.book.current;
  bool busy = false;
  String? error;
  String get when => planning
      ? dateLabel(stamp)
      : '${dateLabel(stamp)} · ${timeLabel(stamp)} ${zones[widget.book.zone]}';
  Future<void> changeDate() async {
    FocusScope.of(context).unfocus();
    final result = await sheet<DateTime>(
      context,
      planning ? 'Jatuh tempo pertama' : 'Tanggal dan waktu',
      (c) => [Calendar(widget.book.current, stamp, futureDays: planning)],
    );
    if (result != null && mounted) setState(() => stamp = result);
  }

  int type = 0, category = 0, method = 0;
  final note = TextEditingController(), input = TextEditingController();
  bool review = false;
  SendTarget? approved;
  SendTarget? get target =>
      planning ||
          widget.preview ||
          widget.original != null ||
          type == 2 ||
          widget.approve == null ||
          widget.serverActor == null
      ? null
      : widget.targets
            .where((t) => t.bank == bank && t.categories.containsKey(kind))
            .firstOrNull;

  Future<void> chooseSend(SendTarget option) async {
    if (approved != null) {
      setState(() => approved = null);
      return;
    }
    final ok = await sheet<bool>(
      context,
      'Kirim saat terhubung?',
      (c) => [
        figure(rp(signed), 24),
        gap(8),
        txt('${categories[kind]} · $via', 14),
        txt(when, 13, muted),
        if (note.text.trim().isNotEmpty) txt(note.text.trim(), 14),
        gap(12),
        group([
          info('Dari perangkat', banks[bank], inset: 8),
          info('Tujuan server', option.name, inset: 8),
          info('Kategori server', option.categoryNames[kind]!, inset: 8),
          info('Saldo acuan', rp(option.balance), inset: 8),
          info('Setelah kirim', rp(option.balance + signed), inset: 8),
        ], color: raised),
        gap(12),
        txt(widget.serverActor!, 13, corn, 600),
        gap(6),
        txt(
          'Setelah disimpan, transaksi ini beserta catatannya dikirim saat Buku server dibuka atau dimuat ulang. Saldo acuan mencakup antrean sebelumnya. Bila data berbeda, pengiriman ditahan.',
          13,
          muted,
        ),
        gap(14),
        LajurAction('Izinkan satu transaksi', () => Navigator.pop(c, true)),
        TextButton(
          onPressed: () => Navigator.pop(c, false),
          child: const Text('Tetap di perangkat'),
        ),
      ],
    );
    if (mounted && ok == true && review && identical(option, target)) {
      setState(() => approved = option);
    }
  }

  int impulses = 0;
  final modes = ['Keluar', 'Masuk', 'Transfer'];
  final methods = [
    'QRIS',
    'Debit',
    'Transfer bank',
    'Tunai',
    'E-wallet',
    'Virtual account',
    'Kartu e-money',
    'PayLater',
    'Kredit',
    'Autodebit',
  ];
  int get n => int.tryParse(input.text.replaceAll('.', '')) ?? 0;
  int get signed => type == 1 ? n : -n;
  int get kind => type == 2
      ? 4
      : type == 1
      ? 3
      : category;
  String get via => type == 2 ? 'Transfer bank' : methods[method];
  int balanceWithoutOriginal(int index) {
    final old = widget.original;
    return widget.book.balance(index) -
        (old == null
            ? 0
            : old.bank == index
            ? old.value
            : old.destination == index
            ? -old.value
            : 0);
  }

  int get before => balanceWithoutOriginal(bank);

  @override
  void initState() {
    super.initState();
    final old = widget.original;
    if (old == null) return;
    bank = old.bank;
    destination = old.destination ?? (bank + 1) % banks.length;
    type = old.transfer
        ? 2
        : old.value > 0
        ? 1
        : 0;
    if (type == 0) category = old.category;
    stamp = widget.book.local(old.at);
    if (!methods.contains(old.via)) methods.add(old.via);
    method = methods.indexOf(old.via);
    input.text = amount(old.value);
    note.text = old.title;
  }

  @override
  void dispose() {
    note.dispose();
    input.dispose();
    super.dispose();
  }

  void edit() {
    FocusScope.of(context).unfocus();
    setState(() {
      review = !review;
      approved = null;
    });
  }

  Future<void> save() async {
    if (busy) return;
    setState(() {
      busy = true;
      error = null;
    });
    final row = Line(
      note.text.trim().isEmpty ? categories[kind] : note.text.trim(),
      signed,
      kind,
      bank,
      planning ? dayOfMonth(stamp) : instantOf(stamp, widget.book.zone),
      via,
      id: widget.original?.id,
      destination: type == 2 ? destination : null,
    );
    try {
      if (planning) {
        await widget.schedule!(row, interval);
      } else if (approved case final choice?) {
        if (!identical(choice, target)) throw StateError('Periksa tujuan lagi');
        await widget.approve!(row, choice);
      } else {
        await widget.submit!(row);
      }
      if (mounted) Navigator.pop(context, row);
    } catch (_) {
      if (mounted) {
        setState(() {
          busy = false;
          error = 'Transaksi belum tersimpan. Periksa isian dan coba lagi.';
        });
      }
    }
  }

  Widget pick(
    String label,
    IconData icon,
    List<String> items,
    int selected,
    ValueChanged<int> select,
  ) => button(
    '$label, ${items[selected]}',
    () async {
      FocusScope.of(context).unfocus();
      final next = await options(context, label, items, selected);
      if (next != null && mounted) setState(() => select(next));
    },
    Row(
      children: [
        Icon(icon, color: muted, size: 17),
        gap(9),
        txt(label, 12, muted),
        gap(7),
        Expanded(
          child: Text(
            items[selected],
            style: face(13, w: 570),
            textAlign: TextAlign.right,
          ),
        ),
        gap(6),
        const Icon(LucideIcons.chevron_down, size: 15, color: muted),
      ],
    ),
    id: label,
  );
  Widget form() => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      Container(
        padding: const EdgeInsets.all(3),
        decoration: fill(panel, 28),
        child: LayoutBuilder(
          builder: (c, b) => Stack(
            children: [
              AnimatedPositioned(
                duration: timing(c),
                curve: Curves.easeOutCubic,
                left: type * b.maxWidth / 3,
                width: b.maxWidth / 3,
                height: 48,
                child: DecoratedBox(decoration: fill(white, 28)),
              ),
              Row(
                children: [
                  for (int i = 0; i < 3; i++)
                    Expanded(
                      child: button(
                        modes[i],
                        () => setState(() {
                          type = i;
                          method = i == 1 ? 2 : 0;
                        }),
                        txt(modes[i], 13, i == type ? bg : muted, 560),
                        selected: i == type,
                      ),
                    ),
                ],
              ),
            ],
          ),
        ),
      ),
      gap(12),
      Container(
        padding: const EdgeInsets.fromLTRB(14, 6, 14, 12),
        decoration: fill(blue),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            SizedBox(
              height: widget.showPipit ? 51 : 34,
              child: Row(
                children: [
                  txt('Nominal', 14, white, 620),
                  const Spacer(),
                  if (widget.showPipit)
                    SizedBox(
                      width: 72,
                      height: 51,
                      child: Pipit(
                        cue: impulses > 0 ? Cue.edit : Cue.peek,
                        event: impulses,
                        direction: impulses.isOdd ? -1 : 1,
                      ),
                    ),
                ],
              ),
            ),
            LajurCard(
              color: white,
              radius: 26,
              padding: const EdgeInsets.symmetric(horizontal: 15),
              child: Row(
                children: [
                  txt('Rp', 16, blue, 670),
                  gap(7),
                  Expanded(
                    child: TextField(
                      key: const ValueKey('amount'),
                      controller: input,
                      onChanged: (_) => setState(() {
                        impulses++;
                      }),
                      keyboardType: TextInputType.number,
                      textInputAction: TextInputAction.done,
                      inputFormatters: [
                        FilteringTextInputFormatter.digitsOnly,
                        LengthLimitingTextInputFormatter(12),
                        TextInputFormatter.withFunction((old, v) {
                          if (v.text.isEmpty) return v;
                          final label = amount(int.parse(v.text));
                          return TextEditingValue(
                            text: label,
                            selection: TextSelection.collapsed(
                              offset: label.length,
                            ),
                          );
                        }),
                      ],
                      style: face(23, c: bg, w: 680),
                      cursorColor: blue,
                      decoration: const InputDecoration(
                        hintText: '0',
                        hintStyle: TextStyle(color: Color(0xff535861)),
                        border: InputBorder.none,
                        contentPadding: EdgeInsets.zero,
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
      gap(10),
      group([
        button(
          'Tanggal, $when',
          changeDate,
          Row(
            children: [
              const Icon(LucideIcons.calendar_days, color: muted, size: 17),
              gap(9),
              Expanded(child: txt(when, 13, white, 570)),
              const Icon(LucideIcons.chevron_down, color: muted, size: 15),
            ],
          ),
          id: 'date',
        ),
        if (planning)
          pick(
            'Ulangi',
            LucideIcons.calendar_days,
            [for (final p in IntervalPlan.values) p.label],
            interval.index,
            (i) => interval = IntervalPlan.values[i],
          ),
        pick(type == 2 ? 'Dari' : 'Rekening', LucideIcons.wallet, banks, bank, (
          i,
        ) {
          if (i == destination) destination = bank;
          bank = i;
        }),
        if (type == 2 && banks.length < 2)
          const Padding(
            padding: EdgeInsets.symmetric(vertical: 12),
            child: Text('Tambahkan rekening kedua di Akun untuk transfer.'),
          )
        else if (type == 2)
          pick('Ke', LucideIcons.arrow_down_left, banks, destination, (i) {
            if (i == bank) bank = destination;
            destination = i;
          })
        else if (type == 0)
          pick(
            'Kategori',
            symbols[kind],
            categories.take(3).toList(),
            category,
            (i) => category = i,
          )
        else
          info('Kategori', categories[kind]),
        if (planning) ...[
          txt(
            'Saldo berubah hanya saat kamu mencatat periode yang sudah jatuh tempo.',
            12,
            muted,
          ),
          gap(12),
        ] else
          info('Saldo sesudahnya', rp(before + signed)),
        if (type == 2 && banks.length > 1)
          button(
            'Tukar rekening',
            () => setState(() {
              final from = bank;
              bank = destination;
              destination = from;
            }),
            Row(
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                const Icon(LucideIcons.arrow_left_right, color: corn, size: 16),
                gap(8),
                txt('Tukar rekening', 13, corn, 600),
              ],
            ),
            id: 'swap',
          ),
      ]),
      gap(10),
      group([
        if (type != 2)
          pick(
            'Pembayaran',
            LucideIcons.credit_card,
            methods,
            method,
            (i) => method = i,
          )
        else
          info('Pembayaran', via),
        TextField(
          controller: note,
          style: face(13),
          maxLength: 60,
          decoration: InputDecoration(
            border: InputBorder.none,
            counterText: '',
            prefixIconConstraints: const BoxConstraints(minWidth: 26),
            prefixIcon: const Align(
              widthFactor: 1,
              alignment: Alignment.centerLeft,
              child: Icon(LucideIcons.notebook_pen, color: muted, size: 17),
            ),
            hintStyle: face(12, c: muted),
            hintText: 'Catatan opsional',
          ),
        ),
      ]),
    ],
  );
  Widget receipt() {
    final paired = target != null;
    Widget detail(String label, String value) =>
        info(label, value, inset: paired ? 8 : 13);
    return ClipPath(
      clipper: _Tear(),
      child: LajurCard(
        color: panel,
        padding: const EdgeInsets.fromLTRB(16, 20, 16, 32),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              children: [
                if (widget.showPipit)
                  SizedBox(
                    width: 62,
                    height: 50,
                    child: Pipit(cue: Cue.review, event: impulses),
                  )
                else
                  disc(symbols[kind], ink: tones[kind], size: 40),
                gap(10),
                Expanded(
                  child: txt(
                    type == 0
                        ? 'Pengeluaran'
                        : type == 1
                        ? 'Pemasukan'
                        : 'Transfer',
                    13,
                  ),
                ),
                Container(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 10,
                    vertical: 5,
                  ),
                  decoration: fill(raised),
                  child: txt('Draf', 12, white, 580),
                ),
              ],
            ),
            if (error != null) txt(error!, 13, red),
            gap(paired ? 10 : 18),
            figure(
              type == 2 ? rp(n) : '${signed > 0 ? "+" : ""}${rp(signed)}',
              24,
            ),
            gap(5),
            txt(when, 13, muted),
            gap(paired ? 10 : 16),
            const Divider(color: raised, height: 1),
            if (planning) detail('Ulangi', interval.label),
            if (widget.original case final old?) ...[
              detail('Sebelumnya', old.signed),
              detail('Rekening lama', banks[old.bank]),
              if (old.transfer) detail('Tujuan lama', banks[old.destination!]),
            ],
            detail(type == 2 ? 'Dari' : 'Rekening', banks[bank]),
            if (type == 2)
              detail('Ke', banks[destination])
            else
              detail('Kategori', categories[kind]),
            detail('Pembayaran', via),
            if (note.text.trim().isNotEmpty)
              detail('Catatan', note.text.trim()),
            if (target case final option?)
              Padding(
                padding: const EdgeInsets.only(top: 6),
                child: Material(
                  color: raised,
                  borderRadius: BorderRadius.circular(18),
                  clipBehavior: Clip.antiAlias,
                  child: ListTile(
                    contentPadding: const EdgeInsets.symmetric(horizontal: 12),
                    title: txt(
                      approved == null ? 'Kirim ke server?' : 'Akan dikirim',
                      14,
                      approved == null ? white : mint,
                      620,
                    ),
                    subtitle: txt(
                      approved == null
                          ? 'Opsional · ${option.name}'
                          : '${option.name} · Ketuk untuk batal',
                      13,
                      muted,
                    ),
                    trailing: Icon(
                      approved == null
                          ? LucideIcons.arrow_up_right
                          : LucideIcons.check,
                      color: approved == null ? corn : mint,
                      size: 19,
                    ),
                    onTap: () => chooseSend(option),
                  ),
                ),
              ),
            gap(10),
            if (planning)
              txt(
                'Jadwal lokal tanpa debit otomatis. Saldo dan jurnal tetap.',
                13,
                mint,
              )
            else if (widget.original case final old?)
              group(
                [
                  gap(8),
                  txt('Saldo setelah koreksi', 13, mint),
                  for (final i in {
                    old.bank,
                    ?old.destination,
                    bank,
                    if (type == 2) destination,
                  })
                    Padding(
                      padding: const EdgeInsets.symmetric(vertical: 8),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          txt(banks[i], 12, muted),
                          figure(
                            rp(
                              balanceWithoutOriginal(i) +
                                  (i == bank
                                      ? signed
                                      : type == 2 && i == destination
                                      ? n
                                      : 0),
                            ),
                            15,
                          ),
                        ],
                      ),
                    ),
                ],
                color: raised,
                pad: 12,
              )
            else ...[
              group(
                [
                  detail('Saldo awal', rp(before)),
                  detail('Saldo akhir', rp(before + signed)),
                ],
                color: raised,
                pad: 12,
              ),
              if (type == 2)
                detail(
                  'Saldo tujuan',
                  rp(widget.book.balance(destination) + n),
                ),
            ],
          ],
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) => PopScope<Line>(
    canPop: !review && !busy,
    onPopInvokedWithResult: (popped, _) {
      if (!popped && review && !busy) edit();
    },
    child: Padding(
      padding: EdgeInsets.only(bottom: MediaQuery.viewInsetsOf(context).bottom),
      child: Container(
        decoration: const BoxDecoration(
          color: bg,
          borderRadius: BorderRadius.vertical(top: Radius.circular(32)),
        ),
        padding: const EdgeInsets.fromLTRB(16, 9, 16, 14),
        child: AbsorbPointer(
          absorbing: busy,
          child: SafeArea(
            top: false,
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Visibility(
                  visible: ModalRoute.isCurrentOf(context) ?? true,
                  replacement: const SizedBox(height: 4),
                  child: Center(
                    child: Container(
                      width: 32,
                      height: 4,
                      decoration: fill(raised),
                    ),
                  ),
                ),
                gap(5),
                Row(
                  children: [
                    gap(4),
                    Expanded(
                      child: txt(
                        review
                            ? 'Periksa transaksi'
                            : planning
                            ? 'Jadwal baru'
                            : widget.original != null
                            ? 'Ubah transaksi'
                            : 'Catat transaksi',
                        16,
                        white,
                        640,
                      ),
                    ),
                    button(
                      'Tutup',
                      () => Navigator.pop(context),
                      disc(LucideIcons.x, size: 32, glyph: 17),
                    ),
                  ],
                ),
                gap(8),
                Flexible(
                  child: SingleChildScrollView(
                    child: MediaQuery.disableAnimationsOf(context)
                        ? (review ? receipt() : form())
                        : AnimatedSize(
                            duration: timing(context),
                            curve: Curves.easeOutCubic,
                            alignment: Alignment.topCenter,
                            child: review
                                ? TweenAnimationBuilder<double>(
                                    duration:
                                        DesignScope.of(context)?.duration ??
                                        timing(context, 370),
                                    curve: Curves.easeOutCubic,
                                    tween: Tween(begin: 0, end: 1),
                                    builder: (c, t, child) => ClipRect(
                                      child: FractionalTranslation(
                                        translation: Offset(0, (t - 1) * .6),
                                        child: child,
                                      ),
                                    ),
                                    child: DesignScope.of(context) == null
                                        ? receipt()
                                        : effects.Animate(
                                            effects: [
                                              effects.FadeEffect(
                                                duration: DesignScope.of(
                                                  context,
                                                )!.duration,
                                              ),
                                            ],
                                            child: receipt(),
                                          ),
                                  )
                                : form(),
                          ),
                  ),
                ),
                gap(14),
                Row(
                  children: [
                    if (review) ...[
                      button(
                        'Ubah isian',
                        edit,
                        Container(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 15,
                            vertical: 16,
                          ),
                          decoration: fill(raised),
                          child: txt('Ubah isian', 13),
                        ),
                        id: 'edit',
                      ),
                      gap(8),
                    ],
                    Expanded(
                      child: KeyedSubtree(
                        key: ValueKey(review ? 'save' : 'review'),
                        child: LajurAction(
                          review
                              ? (widget.preview
                                    ? 'Tutup pratinjau'
                                    : planning
                                    ? 'Jadwalkan'
                                    : 'Simpan')
                              : 'Periksa transaksi',
                          busy
                              ? null
                              : review
                              ? (widget.preview
                                    ? () => Navigator.pop(context)
                                    : save)
                              : n == 0 || (type == 2 && banks.length < 2)
                              ? null
                              : edit,
                        ),
                      ),
                    ),
                  ],
                ),
              ],
            ),
          ),
        ),
      ),
    ),
  );
}

class _Tear extends CustomClipper<Path> {
  @override
  Path getClip(Size s) {
    final path = Path()
      ..lineTo(s.width, 0)
      ..lineTo(s.width, s.height - 5);
    final n = (s.width / 15).round();
    for (int i = n; i > 0; i--) {
      path.lineTo((i - .5) * s.width / n, s.height);
      path.lineTo((i - 1) * s.width / n, s.height - 5);
    }
    return path..close();
  }

  @override
  bool shouldReclip(_Tear old) => false;
}

class Calendar extends StatefulWidget {
  final DateTime now, selected;
  final bool futureDays;
  const Calendar(this.now, this.selected, {super.key, this.futureDays = false});
  @override
  State<Calendar> createState() => _CalendarState();
}

class _CalendarState extends State<Calendar> {
  late DateTime date = widget.selected;
  late DateTime month = DateTime.utc(date.year, date.month);
  late final scroll = ScrollController(
    initialScrollOffset: math.max(0, date.day - 2) * 52,
  );
  @override
  void dispose() {
    scroll.dispose();
    super.dispose();
  }

  bool same(DateTime a, DateTime b) =>
      a.day == b.day && a.month == b.month && a.year == b.year;
  void shift(int n) => setState(() {
    month = DateTime.utc(month.year, month.month + n);
    scroll.jumpTo(0);
  });
  void step(int n) => setState(() {
    final next = date.add(Duration(minutes: n));
    if (!next.isAfter(widget.now)) date = next;
    month = DateTime.utc(date.year, date.month);
  });
  @override
  Widget build(BuildContext context) {
    final next = DateTime.utc(month.year, month.month + 1);
    final earliest = dayOfMonth(widget.now);
    final latest = widget.futureDays
        ? DateTime.utc(widget.now.year + 10, widget.now.month, widget.now.day)
        : widget.now;
    final canAdvance = !next.isAfter(latest);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Row(
          children: [
            if (widget.futureDays && !month.isAfter(earliest))
              const SizedBox.square(dimension: 48)
            else
              button(
                'Bulan sebelumnya',
                () => shift(-1),
                disc(LucideIcons.chevron_left),
              ),
            Expanded(
              child: Center(
                child: txt(
                  '${months[month.month - 1]} ${month.year}',
                  15,
                  white,
                  630,
                ),
              ),
            ),
            if (canAdvance)
              button(
                'Bulan berikutnya',
                () => shift(1),
                disc(LucideIcons.chevron_right),
              )
            else
              const SizedBox.square(
                dimension: 48,
                child: Icon(
                  LucideIcons.chevron_right,
                  size: 18,
                  color: Color(0xff717171),
                ),
              ),
          ],
        ),
        SizedBox(
          height: math.min(260, MediaQuery.sizeOf(context).height * .34),
          child: ListView.builder(
            controller: scroll,
            itemCount: next.subtract(const Duration(days: 1)).day,
            itemExtent: 52,
            itemBuilder: (_, i) {
              final day = month.add(Duration(days: i));
              final active = same(day, date), current = same(day, widget.now);
              final label =
                  '${days[day.weekday - 1]}, ${day.day}${current ? " · Hari ini" : ""}';
              if (day.isAfter(latest) ||
                  (widget.futureDays && day.isBefore(earliest))) {
                return Semantics(
                  enabled: false,
                  child: Row(
                    children: [
                      gap(12),
                      txt(label, 14, const Color(0xff878787)),
                      const Spacer(),
                      const Icon(LucideIcons.lock, size: 15, color: muted),
                      gap(12),
                    ],
                  ),
                );
              }
              return button(
                label,
                () => setState(() {
                  final v = day.add(
                    Duration(hours: date.hour, minutes: date.minute),
                  );
                  date = widget.futureDays
                      ? day
                      : v.isAfter(widget.now)
                      ? widget.now
                      : v;
                }),
                Container(
                  height: 48,
                  padding: const EdgeInsets.symmetric(horizontal: 12),
                  decoration: fill(active ? white : panel, 20),
                  child: Row(
                    children: [
                      if (current) ...[
                        Icon(
                          LucideIcons.circle,
                          size: 14,
                          color: active ? blue : corn,
                        ),
                        gap(8),
                      ],
                      Expanded(child: txt(label, 14, active ? bg : white)),
                      if (active)
                        const Icon(LucideIcons.check, color: bg, size: 16),
                    ],
                  ),
                ),
                selected: active,
              );
            },
          ),
        ),
        gap(10),
        if (!widget.futureDays)
          Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              for (final n in [-60, -1, 0, 1, 60])
                if (n == 0)
                  txt(timeLabel(date), 17, white, 650)
                else if (date.add(Duration(minutes: n)).isAfter(widget.now))
                  SizedBox.square(
                    dimension: 48,
                    child: Center(
                      child: txt('+$n', 13, const Color(0xff828282)),
                    ),
                  )
                else
                  button(
                    '${n < 0 ? "Kurangi" : "Tambah"} ${n.abs()} menit',
                    () => step(n),
                    discText(n),
                  ),
            ],
          ),
        gap(12),
        primary('Pilih ${dateLabel(date)}', () => Navigator.pop(context, date)),
      ],
    );
  }

  Widget discText(int n) => Container(
    width: 44,
    height: 40,
    decoration: fill(raised),
    alignment: Alignment.center,
    child: txt('${n > 0 ? "+" : ""}$n', 13),
  );
}
