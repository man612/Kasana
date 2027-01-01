import 'package:flutter/services.dart';
import 'package:flutter_lucide/flutter_lucide.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import 'book.dart';
import 'components.dart';
import 'controller.dart';

String _gain(int n) => '${n > 0 ? '+' : ''}${rp(n)}';
Color _tone(int n) => n == 0
    ? muted
    : n > 0
    ? mint
    : red;

class PortfolioLink extends StatelessWidget {
  const PortfolioLink(this.data, {super.key});
  final Portfolio data;

  @override
  Widget build(BuildContext context) => group([
    button(
      'Portofolio investasi',
      () => Navigator.push(
        context,
        MaterialPageRoute<void>(builder: (_) => const PortfolioPage()),
      ),
      Padding(
        padding: const EdgeInsets.symmetric(vertical: 10),
        child: Row(
          children: [
            disc(LucideIcons.chart_column, ink: corn),
            gap(10),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  txt('Portofolio investasi', 15, white, 640),
                  gap(4),
                  if (data.holdings.isEmpty)
                    txt('Catat aset di buku lokal', 12, muted)
                  else
                    figure(rp(data.value), 17),
                ],
              ),
            ),
            const Icon(LucideIcons.chevron_right, color: muted, size: 18),
          ],
        ),
      ),
      id: 'portfolio',
    ),
  ]);
}

class PortfolioPage extends ConsumerStatefulWidget {
  const PortfolioPage({super.key});
  @override
  ConsumerState<PortfolioPage> createState() => _PortfolioState();
}

class _PortfolioState extends ConsumerState<PortfolioPage> {
  BookController get controller => ref.read(bookProvider.notifier);
  bool busy = false, history = false;
  String? selected;

  void notice(String message) {
    if (mounted) {
      ScaffoldMessenger.of(context)
          .showSnackBar(SnackBar(content: Text(message)));
    }
  }

  Future<void> commit(Future<void> Function() change) async {
    if (busy) return;
    setState(() => busy = true);
    try {
      await change();
      if (mounted) {
        setState(() {
          if (!controller.current.portfolio.holdings.containsKey(selected)) {
            selected = null;
          }
        });
      }
    } catch (_) {
      notice(
        'Perubahan belum tersimpan. Buka ulang portofolio dan periksa riwayat.',
      );
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  Future<void> add({
    String? asset,
    TradeKind kind = TradeKind.buy,
    bool importing = false,
  }) async {
    final book = controller.current.refresh(controller.workspace.clock());
    final batch = await sheet<List<Trade>>(
      context,
      importing ? 'Impor portofolio' : 'Catat investasi',
      (c) => [
        _InvestmentForm(book, asset: asset, kind: kind, importing: importing),
      ],
    );
    if (batch == null || !mounted) return;
    await commit(() => controller.invest(book.portfolio, batch));
  }

  Future<void> export(Portfolio data) async {
    final ok = await sheet<bool>(
      context,
      'Ekspor portofolio',
      (c) => [
        info('Baris aktif', '${data.records.length - data.revoked}'),
        txt(
          'Semua aset dan transaksi aktif akan disalin ke papan klip, termasuk harga, biaya dan referensi. Aplikasi lain dapat membacanya.',
          13,
          muted,
        ),
        gap(18),
        LajurAction('Salin CSV', () => Navigator.pop(c, true)),
      ],
    );
    if (ok != true || !mounted) return;
    try {
      await Clipboard.setData(ClipboardData(text: data.csv));
      notice('CSV disalin ke papan klip.');
    } catch (_) {
      notice('CSV belum tersalin.');
    }
  }

  Future<void> holding(String name, Holding h) async {
    final action = await sheet<String>(
      context,
      name,
      (c) => [
        txt('Nilai posisi', 13, muted),
        figure(rp(h.value), 26),
        info('Unit tersisa', showUnits(h.units)),
        if (h.units > 0) ...[
          info('Harga per unit', rp(h.price)),
          info('Harga terakhir', dateLabel(h.quoted!)),
        ],
        info('Modal tersisa', rp(h.cost)),
        info('Laba/rugi terbuka', _gain(h.unrealized)),
        info('Laba/rugi penjualan', _gain(h.realized)),
        info('Hasil bersih', rp(h.income)),
        txt(
          'Pembelian menambah modal beserta biaya. Penjualan melepas modal sesuai proporsi unit yang dijual.',
          12,
          muted,
        ),
        gap(12),
        for (final kind in TradeKind.values)
          if (kind == TradeKind.buy || h.units > 0)
            button(
              kind.label,
              () => Navigator.pop(c, kind.name),
              Row(
                children: [
                  Expanded(
                    child: txt(
                      switch (kind) {
                        TradeKind.buy => 'Beli unit',
                        TradeKind.sell => 'Jual unit',
                        TradeKind.price => 'Perbarui harga',
                        TradeKind.income => 'Catat dividen atau kupon',
                      },
                      14,
                      white,
                      600,
                    ),
                  ),
                  const Icon(LucideIcons.chevron_right, size: 17, color: muted),
                ],
              ),
              id: 'trade-${kind.name}',
            ),
        TextButton(
          onPressed: () => Navigator.pop(c, 'history'),
          child: const Text('Riwayat aset'),
        ),
      ],
    );
    if (action == null || !mounted) return;
    if (action == 'history') {
      setState(() {
        history = true;
        selected = name;
      });
    } else {
      await add(asset: name, kind: TradeKind.values.byName(action));
    }
  }

  Future<void> detail(Portfolio data, Trade trade) async {
    final allowed = data.holdings[trade.asset]?.last == trade;
    final undo = await sheet<bool>(
      context,
      '${trade.kind.label} · ${trade.asset}',
      (c) => [
        info('Tanggal', dateLabel(trade.day)),
        if (trade.kind.movesUnits) info('Unit', showUnits(trade.units)),
        info(
          trade.kind == TradeKind.income ? 'Hasil bruto' : 'Harga per unit',
          rp(trade.price),
        ),
        if (trade.kind != TradeKind.price) ...[
          info('Biaya', rp(trade.fee)),
          info('Nilai bersih', rp(trade.net)),
        ],
        info('Referensi', trade.reference),
        if (allowed)
          TextButton(
            onPressed: () => Navigator.pop(c, true),
            child: txt('Batalkan catatan', 14, red),
          )
        else
          txt(
            trade.voided
                ? 'Catatan dibatalkan.'
                : 'Hanya catatan aktif terakhir per aset yang bisa dibatalkan.',
            13,
            muted,
          ),
      ],
    );
    if (undo != true || !mounted) return;
    late final Portfolio next;
    try {
      next = data.cancel(trade);
    } on FormatException catch (e) {
      notice(e.message);
      return;
    }
    final ok = await sheet<bool>(
      context,
      'Batalkan catatan?',
      (c) => [
        txt(
          '${trade.kind.label} · ${trade.asset} · ${dateLabel(trade.day)}',
          15,
          white,
          620,
        ),
        ..._comparison(data, next),
        txt(
          'Catatan tetap ada di riwayat dengan status dibatalkan. Referensi tidak bisa dipakai lagi.',
          13,
          muted,
        ),
        gap(14),
        LajurAction('Ya, batalkan', () => Navigator.pop(c, true)),
        TextButton(
          onPressed: () => Navigator.pop(c),
          child: const Text('Kembali'),
        ),
      ],
    );
    if (ok == true && mounted) {
      await commit(() => controller.cancelInvestment(data, trade));
    }
  }

  Widget position(String name, Holding h, int total) => group([
    button(
      name,
      () => holding(name, h),
      Padding(
        padding: const EdgeInsets.symmetric(vertical: 10),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              children: [
                Expanded(child: txt(name, 15, white, 640)),
                gap(8),
                const Icon(LucideIcons.chevron_right, color: muted, size: 17),
              ],
            ),
            gap(6),
            txt(
              h.units == 0
                  ? 'Posisi ditutup'
                  : '${showUnits(h.units)} unit × ${rp(h.price)} · ${dateLabel(h.quoted!)}',
              12,
              muted,
            ),
            gap(9),
            figure(rp(h.value), 20),
            if (total > 0 && h.units > 0) ...[
              gap(10),
              LinearProgressIndicator(
                value: h.value / total,
                color: corn,
                backgroundColor: raised,
                minHeight: 6,
                borderRadius: BorderRadius.circular(4),
              ),
            ],
            gap(8),
            txt('Laba/rugi ${_gain(h.gain)}', 13, _tone(h.gain), 620),
          ],
        ),
      ),
      id: 'holding-$name',
    ),
  ]);

  @override
  Widget build(BuildContext context) {
    final data = ref.watch(bookProvider.select((b) => b.portfolio));
    final assets = data.holdings.entries.toList()
      ..sort((a, b) => b.value.value.compareTo(a.value.value));
    final events = history
        ? data.records.reversed
              .where((t) => selected == null || t.asset == selected)
              .toList()
        : const <Trade>[];
    return Scaffold(
      appBar: AppBar(
        backgroundColor: bg,
        foregroundColor: white,
        title: txt('Portofolio', 19, white, 700),
      ),
      body: SafeArea(
        child: Center(
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 490),
            child: AbsorbPointer(
              absorbing: busy,
              child: ListView.builder(
                padding: const EdgeInsets.fromLTRB(14, 4, 14, 32),
                itemCount: 2 + (history ? events.length : assets.length),
                itemBuilder: (c, i) {
                  if (i == 0) {
                    return group([
                      gap(12),
                      txt('Nilai aset · IDR', 13, muted),
                      gap(4),
                      figure(rp(data.value), 28),
                      gap(5),
                      txt(
                        'Laba/rugi total ${_gain(data.gain)}',
                        14,
                        _tone(data.gain),
                        640,
                      ),
                      if (data.holdings.isNotEmpty) ...[
                        info('Modal tersisa', rp(data.cost)),
                        info(
                          'Laba/rugi terbuka',
                          _gain(data.value - data.cost),
                        ),
                        info('Laba/rugi penjualan', _gain(data.realized)),
                        info('Dividen dan kupon', rp(data.income)),
                      ],
                      gap(12),
                      txt(
                        'Harga manual. Catatan ini terpisah dari saldo rekening. Tidak ada transaksi ke broker.',
                        12,
                        muted,
                      ),
                      gap(14),
                      LajurAction('Catat pembelian', () => add()),
                      Wrap(
                        alignment: WrapAlignment.spaceEvenly,
                        children: [
                          TextButton(
                            onPressed: () => add(importing: true),
                            child: const Text('Impor CSV'),
                          ),
                          if (assets.isNotEmpty)
                            TextButton(
                              onPressed: () => export(data),
                              child: const Text('Ekspor CSV'),
                            ),
                        ],
                      ),
                    ]);
                  }
                  if (i == 1) {
                    return Column(
                      children: [
                        gap(14),
                        Row(
                          children: [
                            Expanded(
                              child: txt(
                                history ? 'Riwayat' : 'Aset (${assets.length})',
                                16,
                                white,
                                640,
                              ),
                            ),
                            TextButton(
                              onPressed: () => setState(() {
                                history = !history;
                                selected = null;
                              }),
                              child: Text(history ? 'Lihat aset' : 'Riwayat'),
                            ),
                          ],
                        ),
                        if (history && selected != null)
                          button(
                            'Semua aset',
                            () => setState(() => selected = null),
                            info('Semua aset', selected!),
                          ),
                        if (history ? events.isEmpty : assets.isEmpty)
                          txt(
                            history ? 'Belum ada catatan.' : 'Belum ada aset. Mulai dari pembelian atau impor CSV.',
                            13,
                            muted,
                          ),
                      ],
                    );
                  }
                  if (!history) {
                    final e = assets[i - 2];
                    return Padding(
                      padding: const EdgeInsets.only(top: 10),
                      child: position(e.key, e.value, data.value),
                    );
                  }
                  final trade = events[i - 2];
                  return ListTile(
                    key: ValueKey('trade-row-${trade.reference}'),
                    onTap: () => detail(data, trade),
                    title: txt(
                      '${trade.kind.label} · ${trade.asset}',
                      14,
                      white,
                      610,
                    ),
                    subtitle: txt(
                      '${dateLabel(trade.day)} · ${trade.voided
                          ? 'Dibatalkan'
                          : trade.kind == TradeKind.price
                          ? '${rp(trade.price)} / unit'
                          : rp(trade.net)}',
                      13,
                      muted,
                    ),
                    trailing: const Icon(
                      LucideIcons.chevron_right,
                      size: 17,
                      color: muted,
                    ),
                  );
                },
              ),
            ),
          ),
        ),
      ),
    );
  }
}

List<Widget> _comparison(Portfolio before, Portfolio after) => [
  info('Nilai sebelumnya', rp(before.value)),
  info('Nilai baru', rp(after.value)),
  info('Modal tersisa', rp(after.cost)),
  info('Laba/rugi total', _gain(after.gain)),
];

class _InvestmentForm extends StatefulWidget {
  final Book book;
  final String? asset;
  final TradeKind kind;
  final bool importing;
  const _InvestmentForm(
    this.book, {
    required this.asset,
    required this.kind,
    required this.importing,
  });
  @override
  State<_InvestmentForm> createState() => _InvestmentFormState();
}

class _InvestmentFormState extends State<_InvestmentForm> {
  String name = '', units = '0', price = '', fee = '', csv = '', error = '';
  late String date = tradeDay(widget.book.current);
  TradeKind get kind => widget.kind;
  Portfolio get data => widget.book.portfolio;

  Future<void> preview() async {
    FocusScope.of(context).unfocus();
    try {
      final entries = widget.importing
          ? parseTrades(csv)
          : [
              Trade.parse(
                asset: widget.asset ?? name,
                date: date,
                kind: kind,
                units: units,
                price: price,
                fee: fee.trim().isEmpty ? '0' : fee,
              ),
            ];
      final next = data.append(entries, widget.book.current);
      setState(() => error = '');
      final ok = await sheet<bool>(
        context,
        'Periksa portofolio',
        (c) => [
          txt(
            '${entries.length} catatan · ${entries.map((t) => t.asset).toSet().length} aset',
            15,
            white,
            650,
          ),
          ..._comparison(data, next),
          txt('Saldo rekening dan jurnal tetap.', 13, mint),
          for (final e in entries) ...[
            gap(14),
            group([
              gap(8),
              txt('${e.kind.label} · ${e.asset}', 15, white, 650),
              info('Tanggal', dateLabel(e.day)),
              if (e.kind.movesUnits) info('Unit', showUnits(e.units)),
              info(
                e.kind == TradeKind.income ? 'Hasil bruto' : 'Harga per unit',
                rp(e.price),
              ),
              if (e.kind != TradeKind.price) ...[
                info('Biaya', rp(e.fee)),
                info('Nilai bersih', rp(e.net)),
              ],
              if (widget.importing) info('Referensi', e.reference),
            ], color: raised),
          ],
          gap(16),
          LajurAction('Simpan portofolio', () => Navigator.pop(c, true)),
          TextButton(
            onPressed: () => Navigator.pop(c),
            child: const Text('Ubah isian'),
          ),
        ],
      );
      if (mounted && ok == true) Navigator.pop(context, entries);
    } on FormatException catch (e) {
      setState(() => error = e.message);
    }
  }

  Widget field(
    String id,
    String label,
    ValueChanged<String> update, {
    String? initial,
    bool money = false,
    bool decimal = false,
  }) => TextFormField(
    key: ValueKey('invest-$id'),
    initialValue: initial,
    decoration: InputDecoration(
      labelText: label,
      prefixText: money ? 'Rp ' : null,
    ),
    keyboardType: money || decimal
        ? TextInputType.numberWithOptions(decimal: decimal)
        : TextInputType.text,
    onChanged: update,
  );

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      if (widget.importing) ...[
        txt(
          'Tempel maksimal 100 baris, urut dari yang paling lama per aset. Pisahkan kolom dengan titik koma.',
          13,
          muted,
        ),
        gap(10),
        txt(portfolioHeader, 13, white, 620),
        gap(8),
        txt(
          'Tanggal YYYY-MM-DD. Jenis Beli atau Jual memakai harga per unit. Harga memakai unit dan biaya 0. Hasil memakai unit 0 dan rupiah bruto. Referensi harus unik.',
          12,
          muted,
        ),
        TextField(
          key: const ValueKey('invest-csv'),
          minLines: 4,
          maxLines: 8,
          decoration: const InputDecoration(labelText: 'Data CSV'),
          onChanged: (v) => csv = v,
        ),
      ] else ...[
        txt('${kind.label} · ${widget.asset ?? "Aset lokal"}', 16, white, 650),
        gap(6),
        txt(
          'Rupiah utuh tanpa pemisah. Gunakan tanggal yang sama atau sesudah catatan terakhir aset.',
          12,
          muted,
        ),
        if (widget.asset == null)
          field('name', 'Nama atau kode aset', (v) => name = v),
        field('date', 'Tanggal (YYYY-MM-DD)', (v) => date = v, initial: date),
        if (kind.movesUnits)
          field(
            'units',
            'Unit (maks. 6 desimal)',
            (v) => units = v,
            decimal: true,
          ),
        field(
          'price',
          kind == TradeKind.income
              ? 'Dividen atau kupon bruto'
              : 'Harga per unit',
          (v) => price = v,
          money: true,
        ),
        if (kind != TradeKind.price)
          field('fee', 'Biaya (opsional)', (v) => fee = v, money: true),
      ],
      if (error.isNotEmpty) ...[gap(12), txt(error, 13, lemon)],
      gap(18),
      LajurAction('Periksa', preview),
    ],
  );
}
