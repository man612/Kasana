part of 'components.dart';

class Welcome extends StatelessWidget {
  const Welcome({
    super.key,
    required this.add,
    required this.pipit,
    required this.tab,
  });
  final VoidCallback add;
  final bool pipit;
  final int tab;
  @override
  Widget build(BuildContext context) => ListView(
    padding: const EdgeInsets.fromLTRB(16, 16, 16, 92),
    children: [
      Container(
        decoration: fill(blue, 30),
        padding: const EdgeInsets.fromLTRB(20, 22, 20, 20),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              children: [
                Expanded(
                  child: txt(
                    [
                      'Buku baru',
                      'Belum ada rekening',
                      'Jurnal kosong',
                      'Belum ada arus kas',
                    ][tab],
                    21,
                    white,
                    680,
                  ),
                ),
                if (pipit)
                  const SizedBox(
                    width: 86,
                    height: 80,
                    child: Pipit(cue: Cue.peek, event: 0),
                  ),
              ],
            ),
            gap(12),
            txt(
              'Mulai dari satu rekening. Masukkan saldo awal sebelum mencatat transaksi.',
              14,
              white,
              510,
            ),
            gap(22),
            FilledButton.icon(
              key: const ValueKey('start'),
              onPressed: add,
              icon: const Icon(LucideIcons.plus, size: 18),
              label: const Text('Tambah rekening'),
              style: FilledButton.styleFrom(
                minimumSize: const Size(48, 50),
                backgroundColor: white,
                foregroundColor: bg,
                textStyle: face(14, w: 620),
              ),
            ),
          ],
        ),
      ),
      gap(14),
      group([
        info('Penyimpanan', 'Di perangkat ini'),
        txt(
          'Buku ini terpisah dari akun LAJUR lain. Gunakan data uji selama migrasi.',
          13,
          muted,
        ),
        gap(12),
      ]),
    ],
  );
}

class NewAccount extends StatefulWidget {
  final Book book;
  final Future<void> Function(Account) submit;
  final int? editing;
  const NewAccount(this.book, this.submit, {super.key, this.editing});
  @override
  State<NewAccount> createState() => _NewAccountState();
}

class _NewAccountState extends State<NewAccount> {
  late final TextEditingController input;
  @override
  void initState() {
    super.initState();
    if (widget.editing case final i?) {
      final previous = widget.book.accounts[i];
      art = previous.art;
      name = previous.name;
      opening = previous.opening.toString();
    }
    input = TextEditingController(text: name);
  }

  @override
  void dispose() {
    input.dispose();
    super.dispose();
  }

  int art = 0;
  String name = '', opening = '0';
  bool busy = false;
  String? error;
  Future<void> save() async {
    if (busy) return;
    setState(() => busy = true);
    try {
      await widget.submit(
        Account(name.trim(), int.tryParse(opening) ?? 0, art),
      );
      if (mounted) {
        Navigator.pop(context, widget.editing ?? widget.book.accounts.length);
      }
    } catch (e) {
      if (mounted) {
        setState(() {
          busy = false;
          error = e is ArgumentError
              ? 'Periksa nama dan saldo. Nama rekening harus unik.'
              : 'Rekening belum tersimpan. Coba lagi.';
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      group([
        TextField(
          key: const ValueKey('name'),
          controller: input,
          onChanged: (v) => setState(() => name = v),
          maxLength: 48,
          style: face(14),
          decoration: const InputDecoration(
            labelText: 'Nama rekening',
            counterText: '',
            border: InputBorder.none,
          ),
        ),
        if (widget.editing == null)
          TextField(
            key: const ValueKey('opening'),
            onChanged: (v) => setState(() => opening = v),
            keyboardType: TextInputType.number,
            inputFormatters: [
              FilteringTextInputFormatter.digitsOnly,
              LengthLimitingTextInputFormatter(12),
            ],
            style: face(16),
            decoration: const InputDecoration(
              labelText: 'Saldo awal',
              hintText: '0',
              prefixText: 'Rp ',
              border: InputBorder.none,
            ),
          ),
      ], color: raised),
      gap(16),
      txt('Kartu  ·  ${artNames[art]}', 13, muted),
      gap(8),
      SizedBox(
        height: 64,
        child: ListView.separated(
          scrollDirection: Axis.horizontal,
          itemCount: artwork.length,
          separatorBuilder: (_, _) => gap(8),
          itemBuilder: (_, i) => button(
            artNames[i],
            () => setState(() => art = i),
            Stack(
              children: [
                Container(
                  width: 100,
                  height: 60,
                  alignment: Alignment.topCenter,
                  clipBehavior: Clip.antiAlias,
                  decoration: fill(raised, 11),
                  child: Art(i, 100),
                ),
                if (i == art)
                  Positioned(
                    right: 6,
                    bottom: 4,
                    child: disc(
                      LucideIcons.check,
                      base: white,
                      ink: bg,
                      size: 22,
                      glyph: 14,
                    ),
                  ),
              ],
            ),
            selected: i == art,
          ),
        ),
      ),
      gap(12),
      info('Saldo awal', rp(int.tryParse(opening) ?? 0)),
      if (error != null) txt(error!, 13, red),
      primary('Simpan rekening', busy || name.trim().isEmpty ? null : save),
    ],
  );
}

class WorkspaceSwipe extends StatefulWidget {
  final int tab;
  final ValueChanged<int> go;
  final Widget child;
  const WorkspaceSwipe({
    super.key,
    required this.tab,
    required this.go,
    required this.child,
  });
  @override
  State<WorkspaceSwipe> createState() => _WorkspaceSwipeState();
}

class _WorkspaceSwipeState extends State<WorkspaceSwipe> {
  Offset? origin;
  Offset delta = Offset.zero;
  @override
  Widget build(BuildContext context) => Listener(
    onPointerCancel: (_) {
      origin = null;
      delta = Offset.zero;
    },
    child: GestureDetector(
      behavior: HitTestBehavior.translucent,
      dragStartBehavior: DragStartBehavior.down,
      onHorizontalDragDown: (d) {
        origin = d.localPosition;
        delta = Offset.zero;
      },
      onHorizontalDragUpdate: (d) {
        if (origin != null) delta = d.localPosition - origin!;
      },
      onHorizontalDragEnd: (_) {
        final x = origin?.dx ?? 0;
        if (x > 62 &&
            x <= context.size!.width - 24 &&
            delta.dx.abs() > 100 &&
            delta.dx.abs() >= 1.8 * delta.dy.abs()) {
          widget.go((widget.tab - delta.dx.sign.toInt()).clamp(0, 3));
        }
      },
      child: widget.child,
    ),
  );
}
