part of 'components.dart';

// The integer codes are stable persisted IDs. Never reuse a retired ID.
enum TileKind {
  wallet(1, 'Dompet', LucideIcons.wallet),
  flow(2, 'Arus kas', LucideIcons.chart_column),
  latest(3, 'Transaksi terbaru', LucideIcons.book_open),
  breakdown(4, 'Kategori & tren', LucideIcons.chart_pie),
  budget(5, 'Anggaran', LucideIcons.target);

  final int code;
  final String label;
  final IconData icon;
  const TileKind(this.code, this.label, this.icon);
  static int encode(List<TileKind> items) =>
      items.fold(0, (n, e) => n * 10 + e.code);
  static List<TileKind> decode(int? code) {
    final result = <TileKind>{};
    for (final s in (code ?? 1243).toString().split('')) {
      for (final t in values) {
        if (t.code.toString() == s) result.add(t);
      }
    }
    return result.isEmpty ? [wallet, flow, latest] : result.toList();
  }
}

class LayoutEditor extends StatefulWidget {
  final List<TileKind> layout;
  const LayoutEditor(this.layout, {super.key});
  @override
  State<LayoutEditor> createState() => _LayoutEditorState();
}

class _LayoutEditorState extends State<LayoutEditor> {
  late final items = widget.layout.toList();
  @override
  Widget build(BuildContext context) {
    final inactive = TileKind.values.where((e) => !items.contains(e));
    Widget row(TileKind t, bool active) {
      final pos = items.indexOf(t);
      return Row(
        key: ValueKey(t),
        children: [
          Icon(t.icon, color: active ? corn : muted, size: 18),
          gap(9),
          Expanded(child: txt(t.label, 13, active ? white : muted, 570)),
          if (active)
            for (final d in [-1, 1])
              if (pos + d >= 0 && pos + d < items.length)
                button(
                  '${d < 0 ? "Naikkan" : "Turunkan"} ${t.label}',
                  () => setState(() {
                    items.removeAt(pos);
                    items.insert(pos + d, t);
                  }),
                  disc(
                    d < 0 ? LucideIcons.chevron_up : LucideIcons.chevron_down,
                    size: 32,
                  ),
                  id: 'move-${t.code}-$d',
                )
              else
                gap(48),
          if (!active || items.length > 1)
            button(
              '${active ? "Lepas" : "Tambah"} ${t.label}',
              () => setState(() {
                if (active) {
                  items.remove(t);
                } else {
                  items.add(t);
                }
              }),
              disc(
                active ? LucideIcons.minus : LucideIcons.plus,
                size: 32,
                base: active ? raised : blue,
              ),
              id: 'tile-${t.code}',
            )
          else
            gap(48),
        ],
      );
    }

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        for (final t in items) row(t, true),
        if (inactive.isNotEmpty) ...[
          gap(16),
          txt('Tersedia', 12, muted, 600),
          gap(4),
          for (final t in inactive) row(t, false),
        ],
        gap(16),
        primary('Terapkan susunan', () => Navigator.pop(context, items)),
      ],
    );
  }
}

class Insights extends StatelessWidget {
  final Book book;
  final bool hidden;
  final int month;
  final VoidCallback open;
  const Insights(this.book, this.hidden, this.month, this.open, {super.key});
  @override
  Widget build(BuildContext context) {
    final amounts = List.generate(3, (i) => book.category(month, i));
    final total = book.flow(month).$2;
    final top = amounts.indexOf(amounts.reduce(math.max));
    final percent = total > 0 ? (amounts[top] * 100 / total).round() : 0;
    final flows = List.generate(6, (i) {
      final f = book.flow(i);
      return f.$1 - f.$2;
    });
    final up = math.max(0, flows.reduce(math.max)),
        down = math.max(0, -flows.reduce(math.min));
    final peak = math.max(1, up + down);
    final tone = flows[month] < 0 ? red : mint;
    Widget tile(
      String id,
      String title,
      String label,
      String value,
      Widget art,
    ) => Expanded(
      child: AspectRatio(
        aspectRatio: 1,
        child: button(
          '$title, $label, $value. Buka analisis',
          open,
          Container(
            key: ValueKey(id),
            padding: const EdgeInsets.all(12),
            decoration: fill(panel, 23),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                txt(title, 13, white, 605),
                gap(4),
                Expanded(child: Center(child: art)),
                gap(4),
                Center(child: figure(label, 12, muted)),
              ],
            ),
          ),
        ),
      ),
    );
    Widget lock() => disc(LucideIcons.eye_off);
    return Row(
      children: [
        tile(
          'square-category',
          'Porsi terbesar',
          hidden
              ? 'Tersembunyi'
              : total == 0
              ? 'Belum ada'
              : categories[top],
          hidden ? '' : '$percent%',
          hidden
              ? lock()
              : total == 0
              ? disc(LucideIcons.chart_pie)
              : AspectRatio(
                  aspectRatio: 1,
                  child: CustomPaint(
                    painter: _Dial(amounts, total, stroke: 7),
                    child: Center(child: txt('$percent%', 14, white, 680)),
                  ),
                ),
        ),
        gap(10),
        tile(
          'square-trend',
          'Arus bersih',
          hidden ? 'Tersembunyi' : book.period(month),
          hidden ? '' : rp(flows[month]),
          hidden
              ? lock()
              : Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    Center(child: figure(rp(flows[month]), 15, tone)),
                    gap(5),
                    Expanded(
                      child: LayoutBuilder(
                        builder: (_, box) => Stack(
                          children: [
                            Positioned(
                              top: (box.maxHeight - 1) * up / peak,
                              left: 0,
                              right: 0,
                              height: 1,
                              child: const ColoredBox(color: raised),
                            ),
                            for (int i = 0; i < 6; i++)
                              AnimatedPositioned(
                                duration: timing(context),
                                curve: Curves.easeOutCubic,
                                left: box.maxWidth * (i + .13) / 6,
                                top:
                                    (box.maxHeight - 1) *
                                    (up - math.max(0, flows[i])) /
                                    peak,
                                height:
                                    (box.maxHeight - 1) * flows[i].abs() / peak,
                                width: box.maxWidth * .74 / 6,
                                child: ClipRRect(
                                  borderRadius: BorderRadius.circular(5),
                                  child: ColoredBox(
                                    color: (flows[i] < 0 ? red : mint)
                                        .withValues(
                                          alpha: i == month ? 1 : .76,
                                        ),
                                    child: i == month
                                        ? Align(
                                            alignment: flows[i] < 0
                                                ? Alignment.bottomCenter
                                                : Alignment.topCenter,
                                            child: Container(
                                              height: 4,
                                              color: white,
                                            ),
                                          )
                                        : null,
                                  ),
                                ),
                              ),
                          ],
                        ),
                      ),
                    ),
                  ],
                ),
        ),
      ],
    );
  }
}
