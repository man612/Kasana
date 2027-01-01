part of 'components.dart';

class FlowCard extends StatefulWidget {
  final Book book;
  final int month;
  final ValueChanged<int> select;
  final bool hidden;
  const FlowCard({
    super.key,
    required this.book,
    required this.month,
    required this.select,
    required this.hidden,
  });

  @override
  State<FlowCard> createState() => _FlowCardState();
}

class _FlowCardState extends State<FlowCard> {
  bool incoming = false;
  @override
  Widget build(BuildContext context) {
    final month = widget.month;
    final flows = List.generate(6, widget.book.flow);
    final series = [for (final f in flows) incoming ? f.$1 : f.$2];
    final ceiling = series.fold(1, math.max);
    final tone = incoming ? mint : corn;
    final narrow = MediaQuery.sizeOf(context).width < 365;
    final inset = narrow ? 4.0 : 14.0;
    void pick(int n) {
      if (n == month) return;
      widget.select(n);
      HapticFeedback.selectionClick();
    }

    Widget metric(bool income) {
      final active = income == incoming;
      final label = income ? 'Masuk' : 'Keluar';
      final v = income ? flows[month].$1 : flows[month].$2;
      final amount = widget.hidden ? '••••••' : rp(v);
      final ink = active ? (income ? bg : white) : muted;
      return Expanded(
        child: button(
          '$label $amount, lihat grafik',
          () {
            setState(() => incoming = income);
          },
          Container(
            padding: EdgeInsets.symmetric(
              vertical: narrow ? 6 : 9,
              horizontal: narrow ? 10 : 14,
            ),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Icon(
                      income
                          ? LucideIcons.arrow_down_left
                          : LucideIcons.arrow_up_right,
                      size: 16,
                      color: active
                          ? ink
                          : income
                          ? mint
                          : corn,
                    ),
                    gap(5),
                    txt(label, 12, ink, 550),
                    const Spacer(),
                    if (active) Icon(LucideIcons.check, size: 15, color: ink),
                  ],
                ),
                gap(3),
                figure(amount, 16, active ? ink : white),
              ],
            ),
          ),
          id: income ? 'incoming' : 'outgoing',
          selected: active,
        ),
      );
    }

    return group([
      Padding(
        padding: EdgeInsets.symmetric(horizontal: 16 - inset),
        child: Row(
          children: [
            Expanded(child: txt('Arus kas', 15, white, 635)),
            button(
              'Pilih bulan, ${widget.book.period(month)}',
              () async {
                final i = await options(
                  context,
                  'Pilih bulan',
                  List.generate(6, widget.book.period),
                  month,
                );
                if (i != null && mounted) pick(i);
              },
              Container(
                padding: const EdgeInsets.symmetric(
                  horizontal: 11,
                  vertical: 8,
                ),
                decoration: fill(raised, 22),
                child: Row(
                  children: [
                    const Icon(
                      LucideIcons.calendar_days,
                      size: 15,
                      color: muted,
                    ),
                    gap(7),
                    txt(widget.book.period(month), 12, white, 540),
                    gap(5),
                    const Icon(
                      LucideIcons.chevron_down,
                      size: 14,
                      color: muted,
                    ),
                  ],
                ),
              ),
              id: 'month',
            ),
          ],
        ),
      ),
      Padding(
        padding: EdgeInsets.symmetric(horizontal: narrow ? 6 : 0),
        child: Container(
          padding: const EdgeInsets.all(3),
          decoration: fill(const Color(0xff131313), 21),
          child: LayoutBuilder(
            builder: (context, b) => Stack(
              children: [
                AnimatedPositioned(
                  duration: timing(context, 300),
                  curve: Curves.easeOutQuart,
                  left: incoming ? 0 : b.maxWidth / 2,
                  width: b.maxWidth / 2,
                  top: 0,
                  bottom: 0,
                  child: AnimatedContainer(
                    duration: timing(context, 220),
                    decoration: fill(incoming ? mint : blue, 18),
                  ),
                ),
                Row(children: [metric(true), metric(false)]),
              ],
            ),
          ),
        ),
      ),
      if (!widget.hidden) ...[
        gap(narrow ? 8 : 12),
        LayoutBuilder(
          builder: (c, box) {
            final height = narrow ? 61.0 : 88.0;
            final cell = box.maxWidth / 6;
            int slot(double dx) => (dx / cell).floor().clamp(0, 5);
            return GestureDetector(
              key: const ValueKey('flow'),
              behavior: HitTestBehavior.opaque,
              onHorizontalDragUpdate: (d) => pick(slot(d.localPosition.dx)),
              onTapUp: (d) => pick(slot(d.localPosition.dx)),
              child: Stack(
                children: [
                  AnimatedPositioned(
                    duration: timing(context, 155),
                    curve: Curves.easeOutCubic,
                    bottom: 0,
                    left: cell * (month + .5) - 21,
                    width: 42,
                    height: 24,
                    child: DecoratedBox(decoration: fill(white)),
                  ),
                  Row(
                    children: [
                      for (int i = 0; i < 6; i++)
                        Expanded(
                          child: Semantics(
                            button: true,
                            selected: i == month,
                            onTap: () => pick(i),
                            label:
                                '${widget.book.period(i)}, masuk ${rp(flows[i].$1)}, keluar ${rp(flows[i].$2)}',
                            child: ExcludeSemantics(
                              child: Column(
                                children: [
                                  SizedBox(
                                    width: math.min(38, cell * .64),
                                    height: height,
                                    child: TweenAnimationBuilder<double>(
                                      duration: timing(c, 335 + i * 24),
                                      curve: Curves.easeOutQuart,
                                      tween: Tween(
                                        begin: 0,
                                        end: series[i] / ceiling,
                                      ),
                                      builder: (c, h, _) => CustomPaint(
                                        painter: _Pillar(h, i == month, tone),
                                      ),
                                    ),
                                  ),
                                  gap(6),
                                  SizedBox(
                                    height: 24,
                                    child: Center(
                                      child: txt(
                                        widget.book.period(i).substring(0, 3),
                                        12,
                                        i == month ? bg : muted,
                                        i == month ? 700 : 490,
                                      ),
                                    ),
                                  ),
                                ],
                              ),
                            ),
                          ),
                        ),
                    ],
                  ),
                ],
              ),
            );
          },
        ),
      ],
      gap(6),
    ], pad: inset);
  }
}

class _Pillar extends CustomPainter {
  final double fraction;
  final bool selected;
  final Color tone;
  _Pillar(this.fraction, this.selected, this.tone);
  @override
  void paint(Canvas canvas, Size size) {
    final w = size.width, h = size.height;
    const r = Radius.circular(11);
    final track = RRect.fromRectAndRadius(Offset.zero & size, r);
    canvas.drawRRect(track, Paint()..color = const Color(0xff2c2c2c));
    if (fraction <= 0) return;
    final value = RRect.fromRectAndRadius(
      Rect.fromLTRB(0, h * (1 - fraction), w, h),
      r,
    );
    final ink = selected ? tone : Color.lerp(panel, tone, .84)!;
    canvas.drawRRect(value, Paint()..color = ink);
    if (selected) {
      canvas.save();
      canvas.clipRRect(value);
      final p = Paint()
        ..strokeWidth = 2
        ..color = const Color(0x70ffffff);
      for (double y = 0; y <= h + w; y += 6) {
        canvas.drawLine(Offset(0, y), Offset(w, y - w), p);
      }
      canvas.restore();
    }
  }

  @override
  bool shouldRepaint(_Pillar old) =>
      fraction != old.fraction || selected != old.selected || tone != old.tone;
}

class Categories extends StatelessWidget {
  final Book book;
  final bool hidden;
  final int month;
  const Categories(this.book, this.hidden, this.month, {super.key});
  @override
  Widget build(BuildContext context) {
    final total = book.flow(month).$2;
    final values = List.generate(3, (i) => book.category(month, i));
    return group([
      gap(10),
      txt('Pengeluaran ${book.period(month)}', 14, white, 630),
      gap(14),
      if (hidden)
        txt('••••••', 20)
      else if (total == 0)
        txt('Belum ada pengeluaran.')
      else ...[
        Center(
          child: SizedBox.square(
            dimension: 158,
            child: CustomPaint(
              painter: _Dial(values, total),
              child: Center(
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    txt('Total', 12, muted),
                    gap(3),
                    SizedBox(
                      width: 112,
                      child: Center(child: figure(rp(total), 17)),
                    ),
                  ],
                ),
              ),
            ),
          ),
        ),
        gap(16),
        for (int i = 0; i < 3; i++)
          Padding(
            padding: const EdgeInsets.symmetric(vertical: 8),
            child: Row(
              children: [
                disc(
                  symbols[i],
                  base: tones[i].withValues(alpha: .13),
                  ink: tones[i],
                ),
                gap(12),
                Expanded(
                  child: Column(
                    children: [
                      Row(
                        children: [
                          Expanded(child: txt(categories[i], 12)),
                          gap(4),
                          ConstrainedBox(
                            constraints: const BoxConstraints(maxWidth: 118),
                            child: figure(rp(values[i]), 13),
                          ),
                        ],
                      ),
                      gap(7),
                      LinearProgressIndicator(
                        value: values[i] / total,
                        backgroundColor: raised,
                        color: tones[i],
                        minHeight: 5,
                        borderRadius: BorderRadius.circular(5),
                        semanticsLabel: categories[i],
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
      ],
      gap(10),
    ]);
  }
}

class _Dial extends CustomPainter {
  final List<int> values;
  final int total;
  final double stroke;
  _Dial(this.values, this.total, {this.stroke = 18});
  @override
  void paint(Canvas canvas, Size size) {
    final ring = (Offset.zero & size).deflate(stroke / 2 + 1);
    double start = -math.pi / 2;
    for (int i = 0; i < values.length; i++) {
      final angle = math.pi * 2 * values[i] / total;
      final gap = math.min(angle * .14, .045);
      canvas.drawArc(
        ring,
        start + gap / 2,
        angle - gap,
        false,
        Paint()
          ..color = tones[i]
          ..style = PaintingStyle.stroke
          ..strokeWidth = stroke,
      );
      start += angle;
    }
  }

  @override
  bool shouldRepaint(_Dial old) => true;
}
