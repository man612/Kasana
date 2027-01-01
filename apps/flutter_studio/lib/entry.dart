part of 'main.dart';

Widget info(String label, String value) => Padding(
  padding: const EdgeInsets.symmetric(vertical: 13),
  child: Row(
    children: [
      txt(label, 12, muted),
      gap(14),
      Expanded(
        child: Text(value, textAlign: TextAlign.end, style: face(13, w: 580)),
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
      padding: const EdgeInsets.fromLTRB(20, 10, 20, 22),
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
          height: 50,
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
    required this.initialBank,
    required this.showPipit,
  });
  final int initialBank;
  final bool showPipit;
  final Book book;
  @override
  State<EntrySheet> createState() => _EntrySheetState();
}

class _EntrySheetState extends State<EntrySheet> {
  late int bank = widget.initialBank;
  int type = 0, category = 0, method = 0;
  final note = TextEditingController(), input = TextEditingController();
  bool review = false;
  int impulses = 0;
  final modes = ['Keluar', 'Masuk', 'Transfer'];
  final methods = ['QRIS', 'Debit', 'Transfer bank'];
  int get n => int.tryParse(input.text.replaceAll('.', '')) ?? 0;
  int get signed => type == 1 ? n : -n;
  int get kind => type == 2
      ? 4
      : type == 1
      ? 3
      : category;
  String get via => type == 2 ? 'Transfer bank' : methods[method];
  int get before => widget.book.balance(bank);

  @override
  void dispose() {
    note.dispose();
    input.dispose();
    super.dispose();
  }

  void edit() {
    FocusScope.of(context).unfocus();
    setState(() => review = !review);
  }

  void save() {
    final description = note.text.trim();
    Navigator.pop(
      context,
      Line(
        description.isEmpty ? categories[kind] : description,
        signed,
        kind,
        bank,
        18,
        via,
      ),
    );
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
              height: widget.showPipit ? 61 : 34,
              child: Row(
                children: [
                  Column(
                    mainAxisAlignment: MainAxisAlignment.center,
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      if (widget.showPipit) txt('Nominal', 12, white, 620),
                      gap(2),
                      txt('18 Jan 2027 · WIB', 12, white),
                    ],
                  ),
                  const Spacer(),
                  if (widget.showPipit)
                    SizedBox(
                      width: 84,
                      height: 61,
                      child: Pipit(
                        cue: impulses > 0 ? Cue.edit : Cue.peek,
                        event: impulses,
                        direction: impulses.isOdd ? -1 : 1,
                      ),
                    ),
                ],
              ),
            ),
            Container(
              decoration: fill(white, 26),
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
        pick(
          type == 2 ? 'Dari' : 'Rekening',
          LucideIcons.wallet,
          banks,
          bank,
          (i) => bank = i,
        ),
        if (type == 2)
          pick(
            'Ke',
            LucideIcons.arrow_down_left,
            banks,
            1 - bank,
            (i) => bank = 1 - i,
          )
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
        info('Saldo sesudahnya', rp(before + signed)),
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
  Widget receipt() => ClipPath(
    clipper: _Tear(),
    child: Container(
      decoration: fill(panel),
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
          gap(18),
          figure(
            type == 2 ? rp(n) : '${signed > 0 ? "+" : ""}${rp(signed)}',
            24,
          ),
          gap(5),
          txt('18 Januari 2027  ·  WIB', 12, muted),
          gap(16),
          const Divider(color: raised, height: 1),
          info(type == 2 ? 'Dari' : 'Rekening', banks[bank]),
          if (type == 2)
            info('Ke', banks[1 - bank])
          else
            info('Kategori', categories[kind]),
          info('Pembayaran', via),
          if (note.text.trim().isNotEmpty) info('Catatan', note.text.trim()),
          gap(10),
          group(
            [
              info('Saldo awal', rp(before)),
              info('Saldo akhir', rp(before + signed)),
            ],
            color: raised,
            pad: 12,
          ),
          if (type == 2)
            info('Saldo tujuan', rp(widget.book.balance(1 - bank) + n)),
        ],
      ),
    ),
  );
  @override
  Widget build(BuildContext context) => PopScope<Line>(
    canPop: !review,
    onPopInvokedWithResult: (popped, _) {
      if (!popped && review) edit();
    },
    child: Padding(
      padding: EdgeInsets.only(bottom: MediaQuery.viewInsetsOf(context).bottom),
      child: Container(
        decoration: const BoxDecoration(
          color: bg,
          borderRadius: BorderRadius.vertical(top: Radius.circular(32)),
        ),
        padding: const EdgeInsets.fromLTRB(16, 9, 16, 14),
        child: SafeArea(
          top: false,
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Center(
                child: Container(
                  width: 32,
                  height: 4,
                  decoration: fill(raised),
                ),
              ),
              gap(5),
              Row(
                children: [
                  gap(4),
                  Expanded(
                    child: txt(
                      review ? 'Periksa transaksi' : 'Catat transaksi',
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
                                  duration: timing(context, 370),
                                  curve: Curves.easeOutCubic,
                                  tween: Tween(begin: 0, end: 1),
                                  builder: (c, t, child) => ClipRect(
                                    child: FractionalTranslation(
                                      translation: Offset(0, (t - 1) * .6),
                                      child: child,
                                    ),
                                  ),
                                  child: receipt(),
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
                      child: primary(
                        review ? 'Simpan' : 'Periksa transaksi',
                        review
                            ? save
                            : n == 0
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
