part of 'components.dart';

/// A small, versioned LAJUR preset. No financial fields or remote styles.
class DesignPreset {
  final int radius, padding, motion;
  final bool light;
  const DesignPreset({
    this.radius = 24,
    this.padding = 16,
    this.motion = 340,
    this.light = false,
  });
  Color get accent => light ? white : blue;
  Color get ink => light ? bg : white;
  Duration get duration => Duration(milliseconds: motion);
  int get code =>
      (radius * 100 + padding) * 10000 + motion * 10 + (light ? 1 : 0);
  String get json => jsonEncode({
    'lajur': 1,
    'radius': radius,
    'padding': padding,
    'motionMs': motion,
    'accent': light ? 'white' : 'blue',
  });
  static DesignPreset? decode(int? value) {
    if (value == null || value <= 0 || value % 10 > 1) return null;
    final r = value ~/ 1000000,
        p = value ~/ 10000 % 100,
        m = value ~/ 10 % 1000;
    if (r < 8 || r > 32 || p < 10 || p > 20 || m < 180 || m > 540) return null;
    return DesignPreset(radius: r, padding: p, motion: m, light: value.isOdd);
  }

  factory DesignPreset.parse(String raw) {
    if (raw.length <= 300) {
      final data = jsonDecode(raw);
      if (data
          case {
            'lajur': 1,
            'radius': int r,
            'padding': int p,
            'motionMs': int m,
            'accent': String a,
          }
          when data.length == 5 &&
              (a == 'white' || a == 'blue') &&
              r >= 8 &&
              r <= 32 &&
              p >= 10 &&
              p <= 20 &&
              m >= 180 &&
              m <= 540) {
        return DesignPreset(
          radius: r,
          padding: p,
          motion: m,
          light: a == 'white',
        );
      }
    }
    throw const FormatException('Preset tidak valid');
  }
}

class DesignScope extends InheritedWidget {
  final DesignPreset? preset;
  const DesignScope({super.key, required this.preset, required super.child});
  static DesignPreset? of(BuildContext c) =>
      c.dependOnInheritedWidgetOfExactType<DesignScope>()?.preset;
  @override
  bool updateShouldNotify(DesignScope oldWidget) =>
      preset?.code != oldWidget.preset?.code;
}

class LajurCard extends StatelessWidget {
  final Widget child;
  final Color color;
  final EdgeInsets padding;
  final double radius;
  const LajurCard({
    super.key,
    required this.child,
    required this.color,
    required this.padding,
    this.radius = 24,
  });
  @override
  Widget build(BuildContext context) {
    final style = DesignScope.of(context);
    if (style == null) {
      return Container(
        decoration: fill(color, radius),
        padding: padding,
        child: child,
      );
    }
    return mix.Box(
      style: mix.BoxStyler()
          .color(color)
          .borderRadius(.circular(style.radius.toDouble()))
          .padding(
            .only(
              left: style.padding.toDouble(),
              right: style.padding.toDouble(),
              top: padding.top,
              bottom: padding.bottom,
            ),
          ),
      child: child,
    );
  }
}

class LajurAction extends StatelessWidget {
  final String label;
  final VoidCallback? action;
  const LajurAction(this.label, this.action, {super.key});
  @override
  Widget build(BuildContext context) {
    final p = DesignScope.of(context);
    if (p == null) return primary(label, action);
    return RemixButton(
      label: label,
      onPressed: action,
      enabled: action != null,
      style: ButtonStyler()
          .color(action == null ? raised : p.accent)
          .minHeight(50)
          .padding(.symmetric(horizontal: 10, vertical: 12))
          .borderRadius(.circular(p.radius.toDouble()))
          .mainAxisSize(MainAxisSize.max)
          .mainAxisAlignment(MainAxisAlignment.center)
          .label(
            mix.TextStyler()
                .fontSize(14)
                .fontWeight(FontWeight.w600)
                .color(action == null ? muted : p.ink),
          ),
    );
  }
}

class LajurPill extends StatelessWidget {
  final double left, width;
  final bool dragging;
  const LajurPill({
    super.key,
    required this.left,
    required this.width,
    required this.dragging,
  });
  @override
  Widget build(BuildContext context) {
    final style = DesignScope.of(context);
    if (style == null) {
      return AnimatedPositioned(
        left: left,
        top: 0,
        bottom: 0,
        width: width,
        curve: Curves.easeOutCubic,
        duration: dragging ? Duration.zero : timing(context),
        child: DecoratedBox(decoration: fill(white, 30)),
      );
    }
    return MotionPositioned(
      left: left,
      top: 0,
      bottom: 0,
      width: width,
      motion: dragging || MediaQuery.disableAnimationsOf(context)
          ? const Motion.instant()
          : Motion.snappySpring(duration: style.duration),
      child: DecoratedBox(
        decoration: fill(style.accent, style.radius.toDouble()),
      ),
    );
  }
}

class DesignStudio extends StatefulWidget {
  final Book book;
  final DesignPreset? initial;
  final Future<void> Function(DesignPreset?)? apply;
  final bool hidden;
  const DesignStudio(
    this.book, {
    super.key,
    this.initial,
    this.apply,
    this.hidden = false,
  });
  @override
  State<DesignStudio> createState() => _DesignStudioState();
}

class _DesignStudioState extends State<DesignStudio> {
  late final base = widget.initial ?? const DesignPreset();
  late int r = base.radius, p = base.padding, m = base.motion;
  late bool light = base.light, hidden = widget.hidden;
  bool reduced = false, busy = false;
  int bank = 0, tab = 0;
  String message = '';
  DesignPreset get preset =>
      DesignPreset(radius: r, padding: p, motion: m, light: light);
  void update(DesignPreset style) => setState(() {
    r = style.radius;
    p = style.padding;
    m = style.motion;
    light = style.light;
    message = '';
  });
  Future<void> persist(DesignPreset? value) async {
    if (busy) return;
    setState(() => busy = true);
    try {
      await widget.apply!(value);
      if (mounted) Navigator.pop(context);
    } catch (_) {
      if (mounted) {
        setState(() {
          busy = false;
          message = 'Preset belum tersimpan.';
        });
      }
    }
  }

  Future<void> importStyle() async {
    String raw = '';
    final result = await sheet<String>(
      context,
      'Muat konfigurasi',
      (c) => [
        TextField(
          maxLines: 4,
          maxLength: 300,
          onChanged: (v) => raw = v,
          decoration: const InputDecoration(labelText: 'Tempel JSON LAJUR'),
        ),
        primary('Pratinjau', () => Navigator.pop(c, raw)),
      ],
    );
    if (result == null || !mounted) return;
    try {
      update(DesignPreset.parse(result));
    } on FormatException {
      setState(() => message = 'Periksa format dan rentang konfigurasi.');
    }
  }

  void preview() {
    if (widget.book.accounts.isEmpty || hidden) return;
    showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      backgroundColor: Colors.transparent,
      builder: (c) => scope(
        c,
        EntrySheet(
          book: widget.book,
          initialBank: bank,
          showPipit: true,
          preview: true,
          submit: (_) async {},
        ),
      ),
    );
  }

  Widget scope(BuildContext c, Widget child) => DesignScope(
    preset: preset,
    child: MediaQuery(
      data: MediaQuery.of(c).copyWith(
        disableAnimations: reduced || MediaQuery.disableAnimationsOf(c),
      ),
      child: child,
    ),
  );
  bool boxWide(BuildContext c) => MediaQuery.sizeOf(c).width >= 960;
  Widget slider(
    String label,
    int value,
    int min,
    int max,
    ValueChanged<int> change, {
    String unit = 'dp',
  }) => Column(
    children: [
      info(label, '$value $unit'),
      Slider(
        value: value.toDouble(),
        min: min.toDouble(),
        max: max.toDouble(),
        divisions: max - min,
        activeColor: corn,
        onChanged: (v) => setState(() => change(v.round())),
      ),
    ],
  );
  @override
  Widget build(BuildContext context) {
    final book = widget.book;
    final canOpen = book.accounts.isNotEmpty && !hidden;
    final sample = scope(
      context,
      Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (book.accounts.isNotEmpty)
            Container(
              decoration: fill(blue, r.toDouble()),
              padding: EdgeInsets.all(p.toDouble()),
              child: WalletView(
                book: book,
                bank: bank,
                select: (i) => setState(() => bank = i),
                hidden: hidden,
                open: () => setState(() => tab = 1),
              ),
            )
          else
            txt(
              'Tambahkan rekening untuk mencoba dompet dan formulir.',
              13,
              muted,
            ),
          gap(10),
          Dock(tab, (i) => setState(() => tab = i), preview, 0, glassOn: false),
          gap(8),
          LajurAction('Coba formulir & struk', canOpen ? preview : null),
          gap(10),
          txt('Pratinjau ${names[tab]} · Transaksi tidak disimpan.', 12, muted),
          if (boxWide(context)) ...[
            gap(24),
            txt('Konfigurasi', 14, white, 630),
            gap(8),
            SelectableText(
              const JsonEncoder.withIndent('  ')
                  .convert(jsonDecode(preset.json)),
              style: face(13, c: muted),
            ),
          ],
        ],
      ),
    );
    final controls = Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Material(
          color: panel,
          borderRadius: BorderRadius.circular(24),
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 6),
            child: Column(
              children: [
                slider('Sudut', r, 8, 32, (v) => r = v),
                slider('Jarak internal', p, 10, 20, (v) => p = v),
                slider('Gerak', m, 180, 540, (v) => m = v, unit: 'ms'),
                SwitchListTile(
                  contentPadding: EdgeInsets.zero,
                  title: txt('Aksen putih'),
                  value: light,
                  onChanged: (v) => setState(() => light = v),
                ),
                SwitchListTile(
                  contentPadding: EdgeInsets.zero,
                  title: txt('Kurangi gerak'),
                  value: reduced,
                  onChanged: (v) => setState(() => reduced = v),
                ),
                if (!widget.hidden)
                  SwitchListTile(
                    contentPadding: EdgeInsets.zero,
                    title: txt('Samarkan nominal'),
                    value: hidden,
                    onChanged: (v) => setState(() => hidden = v),
                  ),
              ],
            ),
          ),
        ),
        gap(12),
        if (message.isNotEmpty) Text(message, style: face(13, c: corn)),
        Wrap(
          alignment: WrapAlignment.spaceBetween,
          children: [
            TextButton(
              onPressed: () async {
                try {
                  await Clipboard.setData(ClipboardData(text: preset.json));
                  if (mounted) setState(() => message = 'Konfigurasi disalin.');
                } catch (_) {
                  if (mounted) setState(() => message = preset.json);
                }
              },
              child: const Text('Salin JSON'),
            ),
            TextButton(onPressed: importStyle, child: const Text('Muat JSON')),
            TextButton(
              onPressed: () => update(const DesignPreset()),
              child: const Text('Atur ulang'),
            ),
          ],
        ),
        if (widget.apply != null) ...[
          primary('Terapkan desain', busy ? null : () => persist(preset)),
          TextButton(
            onPressed: busy ? null : () => persist(null),
            child: const Text('Gunakan tampilan bawaan'),
          ),
        ],
      ],
    );
    return Scaffold(
      backgroundColor: bg,
      appBar: AppBar(
        backgroundColor: bg,
        foregroundColor: white,
        title: txt('LAJUR Design Studio', 18, white, 680),
      ),
      body: SafeArea(
        child: LayoutBuilder(
          builder: (c, box) {
            Widget pane(Widget child) => SingleChildScrollView(
              padding: const EdgeInsets.all(14),
              child: child,
            );
            return Align(
              alignment: Alignment.topCenter,
              child: ConstrainedBox(
                constraints: const BoxConstraints(maxWidth: 960),
                child: box.maxWidth >= 740
                    ? Row(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Expanded(child: pane(sample)),
                          Expanded(child: pane(controls)),
                        ],
                      )
                    : pane(Column(children: [sample, gap(16), controls])),
              ),
            );
          },
        ),
      ),
    );
  }
}

class WalletButton extends StatelessWidget {
  final String label;
  final VoidCallback action;
  final Widget child;
  const WalletButton(this.label, this.action, this.child, {super.key});
  @override
  Widget build(BuildContext context) {
    final style = DesignScope.of(context);
    if (style == null) return button(label, action, child, id: 'open-account');
    return NakedButton(
      key: const ValueKey('open-account'),
      semanticLabel: label,
      onPressed: action,
      builder: (c, state, child) => MotionScale(
        scale: state.isPressed ? 0.96 : 1,
        motion: MediaQuery.disableAnimationsOf(c)
            ? const Motion.instant()
            : Motion.snappySpring(duration: style.duration),
        child: DecoratedBox(
          decoration: BoxDecoration(
            borderRadius: BorderRadius.circular(style.radius.toDouble()),
            border: Border.all(
              color: state.isFocused ? white : Colors.transparent,
              width: 2,
            ),
          ),
          child: child,
        ),
      ),
      child: ConstrainedBox(
        constraints: const BoxConstraints(minHeight: 48),
        child: child,
      ),
    );
  }
}
