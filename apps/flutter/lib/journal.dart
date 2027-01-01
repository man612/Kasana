part of 'components.dart';

class JournalView extends StatefulWidget {
  final Book book;
  final bool hidden;
  final ScrollController scroll;
  final double inset;
  final Widget Function(Line) transaction;
  final ValueChanged<List<Line>>? tools;
  const JournalView(
    this.book,
    this.hidden,
    this.scroll,
    this.inset,
    this.transaction, {
    super.key,
    this.tools,
  });
  @override
  State<JournalView> createState() => _JournalViewState();
}

class _JournalViewState extends State<JournalView> {
  int filter = 0;
  int? account, category;
  String? payment;
  int order = 0;
  DateTime? month;
  String query = '';
  Book get book => widget.book;
  bool get filtered =>
      category != null ||
      payment != null ||
      order != 0 ||
      query.isNotEmpty ||
      account != null ||
      month != null;
  void reset() {
    query = '';
    category = null;
    payment = null;
    order = 0;
    month = null;
    account = null;
  }

  @override
  void didUpdateWidget(JournalView oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (widget.hidden && !oldWidget.hidden) reset();
  }

  Future<void> refine() async {
    final periods = {
      for (final row in book.lines)
        DateTime.utc(book.local(row.at).year, book.local(row.at).month),
    }.toList();
    String term = query;
    final methods = ['Semua', ...book.lines.map((e) => e.via).toSet()];
    final kinds = ['Semua', ...categories];
    final orders = [
      'Terbaru',
      'Terlama',
      if (!widget.hidden) ...['Terbesar', 'Terkecil'],
    ];
    int kind = (category ?? -1) + 1,
        method = payment == null
            ? 0
            : methods.indexOf(payment!).clamp(0, methods.length - 1),
        sort = order;
    int bank = (account ?? -1) + 1,
        period = month == null ? 0 : periods.indexOf(month!) + 1;
    final accepted = await sheet<bool>(
      context,
      'Cari transaksi',
      (c) => [
        TextFormField(
          key: const ValueKey('journal-search'),
          initialValue: term,
          decoration: InputDecoration(
            labelText: widget.hidden
                ? 'Catatan atau kategori'
                : 'Catatan, kategori atau nominal',
          ),
          onChanged: (v) => term = v.trim(),
        ),
        StatefulBuilder(
          builder: (c, refresh) {
            final banks = ['Semua', ...book.banks];
            final dates = [
              'Semua waktu',
              for (final d in periods) '${months[d.month - 1]} ${d.year}',
            ];
            return Column(
              children: [
                button('Kategori', () async {
                  final index = await options(c, 'Kategori', kinds, kind);
                  if (index != null && c.mounted) refresh(() => kind = index);
                }, info('Kategori', kinds[kind])),
                button('Pembayaran', () async {
                  final index = await options(c, 'Pembayaran', methods, method);
                  if (index != null && c.mounted) refresh(() => method = index);
                }, info('Pembayaran', methods[method])),
                button('Urutkan', () async {
                  final index = await options(c, 'Urutkan', orders, sort);
                  if (index != null && c.mounted) refresh(() => sort = index);
                }, info('Urutkan', orders[sort])),
                button('Rekening', () async {
                  final index = await options(c, 'Rekening', banks, bank);
                  if (index != null && c.mounted) refresh(() => bank = index);
                }, info('Rekening', banks[bank])),
                button('Periode', () async {
                  final index = await options(c, 'Periode', dates, period);
                  if (index != null && c.mounted) refresh(() => period = index);
                }, info('Periode', dates[period])),
              ],
            );
          },
        ),
        LajurAction('Terapkan', () => Navigator.pop(c, true)),
      ],
    );
    if (!mounted || accepted != true) return;
    setState(() {
      category = kind == 0 ? null : kind - 1;
      payment = method == 0 ? null : methods[method];
      order = sort;
      account = bank == 0 ? null : bank - 1;
      month = period == 0 ? null : periods[period - 1];
      query = term.toLowerCase();
    });
  }

  @override
  Widget build(BuildContext context) {
    const filters = ['Semua', 'Keluar', 'Masuk', 'Transfer'];
    final value = widget.hidden
        ? null
        : int.tryParse(
            query
                .replaceFirst(RegExp(r'^[+−-]?(rp)?\s*'), '')
                .replaceAll('.', ''),
          );
    final rows = book.lines
        .where((line) {
          if (category != null && line.category != category) return false;
          if (payment != null && line.via != payment) return false;
          if (account != null && !line.involved(account!)) return false;
          if (month != null) {
            final d = book.local(line.at);
            if (d.year != month!.year || d.month != month!.month) return false;
          }
          if (query.isNotEmpty &&
              line.value.abs() != value &&
              !line.title.toLowerCase().contains(query) &&
              !categories[line.category].toLowerCase().contains(query)) {
            return false;
          }
          return switch (filter) {
            1 => line.value < 0 && !line.transfer,
            2 => line.value > 0,
            3 => line.transfer,
            _ => true,
          };
        })
        .toList(growable: false);
    if (order != 0) {
      rows.sort((a, b) {
        if (order == 1) return a.at.compareTo(b.at);
        final diff = a.value.abs().compareTo(b.value.abs());
        return diff == 0
            ? b.at.compareTo(a.at)
            : order == 2
            ? -diff
            : diff;
      });
    }
    return ListView.builder(
      controller: widget.scroll,
      padding: EdgeInsets.fromLTRB(widget.inset, 3, widget.inset, 94),
      itemCount: 2 + math.max(1, rows.length),
      itemBuilder: (context, index) {
        if (index == 0) {
          return Container(
            decoration: fill(panel, 28),
            padding: const EdgeInsets.all(4),
            child: Row(
              children: [
                for (int i = 0; i < filters.length; i++)
                  Expanded(
                    child: button(
                      filters[i],
                      () => setState(() => filter = i),
                      AnimatedContainer(
                        duration: timing(context, 160),
                        height: 48,
                        alignment: Alignment.center,
                        decoration: fill(i == filter ? white : panel, 24),
                        child: FittedBox(
                          child: txt(
                            filters[i],
                            12,
                            i == filter ? bg : muted,
                            550,
                          ),
                        ),
                      ),
                      selected: i == filter,
                      id: 'filter$i',
                    ),
                  ),
              ],
            ),
          );
        }
        if (index == 1) {
          return Row(
            children: [
              Expanded(child: txt('${rows.length} transaksi', 13, muted)),
              if (filtered)
                TextButton(
                  onPressed: () => setState(reset),
                  child: const Text('Reset'),
                ),
              if (!widget.hidden && widget.tools != null)
                IconButton(
                  tooltip: 'Ringkasan, ekspor dan sampah',
                  key: const ValueKey('journal-tools'),
                  onPressed: () => widget.tools!(rows),
                  icon: const Icon(LucideIcons.ellipsis, size: 20),
                ),
              IconButton(
                onPressed: refine,
                key: const ValueKey('journal-filter'),
                tooltip: 'Cari transaksi',
                icon: const Icon(LucideIcons.search, size: 20),
              ),
            ],
          );
        }
        if (rows.isEmpty) {
          return group([
            gap(20),
            Center(
              child: txt(
                filtered
                    ? 'Tidak ada yang cocok'
                    : filter == 3
                    ? 'Belum ada transfer'
                    : 'Belum ada transaksi',
                14,
              ),
            ),
            gap(18),
          ]);
        }
        final radius = const Radius.circular(22);
        return Container(
          decoration: BoxDecoration(
            color: panel,
            borderRadius: BorderRadius.vertical(
              top: index == 2 ? radius : Radius.zero,
              bottom: index == rows.length + 1 ? radius : Radius.zero,
            ),
          ),
          padding: const EdgeInsets.symmetric(horizontal: 14),
          child: widget.transaction(rows[index - 2]),
        );
      },
    );
  }
}
