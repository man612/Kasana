import 'dart:math' as math;

import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import 'book.dart';
import 'components.dart';
import 'csv_export.dart';

enum Dimension {
  bank('Rekening'),
  category('Kategori'),
  payment('Pembayaran');

  final String name;
  const Dimension(this.name);
}

typedef Totals = ({int income, int expense});
Map<String, Totals> pivot(Book book, int month, Dimension by) =>
    pivotDays(book, book.start(month), book.start(month + 1), by);

Map<String, Totals> pivotDays(
  Book book,
  DateTime start,
  DateTime until,
  Dimension by,
) {
  final result = <String, Totals>{};
  for (final line in book.lines) {
    if (line.transfer) continue;
    final date = book.local(line.at);
    if (date.isBefore(start) || !date.isBefore(until)) continue;
    final key = switch (by) {
      Dimension.bank => book.accounts[line.bank].name,
      Dimension.category => categories[line.category],
      Dimension.payment => line.via,
    };
    final prior = result[key] ?? (income: 0, expense: 0);
    result[key] = (
      income: prior.income + math.max(line.value, 0),
      expense: prior.expense - math.min(line.value, 0),
    );
  }
  return result;
}

class Comparison extends StatefulWidget {
  const Comparison(this.book, this.month, {super.key});
  final Book book;
  final int month;
  @override
  State<Comparison> createState() => _ComparisonState();
}

class _ComparisonState extends State<Comparison> {
  Dimension by = Dimension.category;
  DateTimeRange? selected;
  static const _day = Duration(days: 1);
  static String _date(DateTime value) =>
      value.toIso8601String().substring(0, 10);

  @override
  void didUpdateWidget(Comparison oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.month != widget.month) selected = null;
  }

  Future<void> changeRange() async {
    final book = widget.book;
    final latest = DateTime.utc(
      book.current.year,
      book.current.month,
      book.current.day,
    );
    final monthEnd = book.start(widget.month + 1).subtract(_day);
    var start = _date(selected?.start ?? book.start(widget.month));
    var end = _date(
      selected?.end ?? (monthEnd.isAfter(latest) ? latest : monthEnd),
    );
    final key = GlobalKey<FormState>();
    final range = await sheet<DateTimeRange>(
      context,
      'Rentang arus kas',
      (c) => [
        txt('Masukkan tanggal dalam format YYYY-MM-DD.', 13, muted),
        Form(
          key: key,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              gap(12),
              TextFormField(
                key: const ValueKey('comparison-from'),
                initialValue: start,
                decoration: const InputDecoration(labelText: 'Tanggal awal'),
                onChanged: (value) => start = value.trim(),
                validator: (_) => parseCalendarDate(start) == null
                    ? 'Periksa tanggal awal.'
                    : null,
              ),
              gap(10),
              TextFormField(
                key: const ValueKey('comparison-to'),
                initialValue: end,
                decoration: const InputDecoration(labelText: 'Tanggal akhir'),
                onChanged: (value) => end = value.trim(),
                validator: (_) {
                  final from = parseCalendarDate(start),
                      to = parseCalendarDate(end);
                  if (to == null || to.isAfter(latest)) {
                    return 'Periksa tanggal akhir.';
                  }
                  if (from != null && to.isBefore(from)) {
                    return 'Tanggal akhir mendahului tanggal awal.';
                  }
                  if (from != null &&
                      from.subtract(to.difference(from) + _day).year < 1) {
                    return 'Periksa rentang pembanding.';
                  }
                  return null;
                },
              ),
              gap(16),
              LajurAction('Terapkan rentang', () {
                if (key.currentState!.validate()) {
                  Navigator.pop(
                    c,
                    DateTimeRange(
                      start: parseCalendarDate(start)!,
                      end: parseCalendarDate(end)!,
                    ),
                  );
                }
              }),
            ],
          ),
        ),
      ],
    );
    if (mounted && range != null) setState(() => selected = range);
  }

  Future<void> copyComparison(
    List<({DateTime from, DateTime until, Map<String, Totals> values})> periods,
  ) async {
    final dimension = by.name;
    final destination = await sheet<CsvDestination>(
      context,
      'Salin CSV perbandingan',
      (c) => [
        txt(
          'CSV memuat ringkasan ${dimension.toLowerCase()}. Aplikasi lain dapat membaca papan klip.',
          14,
        ),
        gap(12),
        ...csvDestinations(c),
      ],
    );
    if (destination == null || !mounted) return;
    final csv = [
      'Tanggal awal;Tanggal akhir;Dimensi;Kelompok;Pemasukan (Rp);Pengeluaran (Rp)',
      for (final period in periods)
        for (final key in period.values.keys.toList()..sort())
          '${_date(period.from)};${_date(period.until.subtract(_day))};${csvCell(dimension)};${csvCell(key)};${period.values[key]!.income};${period.values[key]!.expense}',
    ].join('\n');
    final messenger = ScaffoldMessenger.of(context);
    try {
      final message = await saveCsv(csv, CsvName.comparison, destination);
      if (mounted && message != null) {
        messenger.showSnackBar(SnackBar(content: Text(message)));
      }
    } catch (_) {
      if (mounted) {
        messenger.showSnackBar(
          const SnackBar(content: Text('Ekspor CSV belum berhasil.')),
        );
      }
    }
  }

  Widget amountCell(int value, bool positive) => value == 0
      ? txt('—', 13, muted)
      : figure(
          '${positive ? '+' : '−'}${rp(value)}',
          13,
          positive ? mint : white,
        );
  @override
  Widget build(BuildContext context) {
    final book = widget.book, month = widget.month;
    final range = selected;
    final start = range?.start ?? book.start(month);
    final end = range?.end.add(_day) ?? book.start(month + 1);
    final before = range == null
        ? book.start(month - 1)
        : start.subtract(end.difference(start));
    final current = pivotDays(book, start, end, by);
    final last = pivotDays(book, before, start, by);
    final labels = range == null
        ? [book.period(month), book.period(month - 1)]
        : [
            '${dateLabel(start)} – ${dateLabel(end.subtract(_day))}',
            '${dateLabel(before)} – ${dateLabel(start.subtract(_day))}',
          ];
    final rowLabels = range == null
        ? [
            for (final d in [start, before])
              months[d.month - 1].substring(0, 3),
          ]
        : ['Pilihan', 'Sebelum'];
    final keys = {...current.keys, ...last.keys}.toList()..sort();
    return group([
      gap(12),
      txt('Perbandingan arus kas', 16, white, 660),
      gap(4),
      txt('${labels[0]} dibanding ${labels[1]} · Tanpa transfer', 12, muted),
      Wrap(
        spacing: 6,
        children: [
          TextButton(onPressed: changeRange, child: const Text('Ubah rentang')),
          if (range != null)
            TextButton(
              onPressed: () => setState(() => selected = null),
              child: const Text('Pakai pilihan bulan'),
            ),
        ],
      ),
      gap(12),
      Container(
        padding: const EdgeInsets.all(3),
        decoration: fill(raised, 24),
        child: Row(
          children: [
            for (final d in Dimension.values)
              Expanded(
                flex: d == Dimension.payment ? 12 : 10,
                child: button(
                  d.name,
                  () => setState(() => by = d),
                  AnimatedContainer(
                    duration: timing(context),
                    decoration: fill(by == d ? blue : raised, 22),
                    height: 42,
                    alignment: Alignment.center,
                    padding: const EdgeInsets.symmetric(horizontal: 4),
                    child: FittedBox(
                      fit: BoxFit.scaleDown,
                      child: txt(d.name, 12, by == d ? white : muted, 600),
                    ),
                  ),
                  selected: d == by,
                ),
              ),
          ],
        ),
      ),
      if (keys.isNotEmpty) ...[
        gap(16),
        Row(
          children: [
            const SizedBox(width: 60),
            Expanded(
              child: Align(
                alignment: Alignment.centerRight,
                child: txt('Masuk', 12, muted),
              ),
            ),
            gap(6),
            Expanded(
              child: Align(
                alignment: Alignment.centerRight,
                child: txt('Keluar', 12, muted),
              ),
            ),
          ],
        ),
      ],
      if (keys.isEmpty) ...[
        gap(14),
        txt('Belum ada arus kas pada kedua periode.', 13, muted),
      ],
      for (final key in keys) ...[
        gap(16),
        txt(key, 14, corn, 620),
        gap(8),
        for (final data in [current[key], last[key]].indexed)
          Padding(
            padding: const EdgeInsets.only(bottom: 6),
            child: Row(
              children: [
                SizedBox(width: 60, child: txt(rowLabels[data.$1], 12, muted)),
                Expanded(
                  child: Align(
                    alignment: Alignment.centerRight,
                    child: amountCell(data.$2?.income ?? 0, true),
                  ),
                ),
                gap(6),
                Expanded(
                  child: Align(
                    alignment: Alignment.centerRight,
                    child: amountCell(data.$2?.expense ?? 0, false),
                  ),
                ),
              ],
            ),
          ),
      ],
      if (keys.isNotEmpty)
        TextButton.icon(
          onPressed: () => copyComparison([
            (from: start, until: end, values: current),
            (from: before, until: start, values: last),
          ]),
          icon: const Icon(Icons.copy, size: 16),
          label: const Text('Ekspor CSV'),
        ),
      gap(12),
    ]);
  }
}

// Nominal annual rate, monthly compounding and end-of-month deposits.
// No rounding or persistence in the financial ledger.
({int balance, int principal, int? monthsToTarget}) simulate({
  required int capital,
  required int monthly,
  required int annualPercent,
  required int years,
  required int spending,
  required int withdrawal,
}) {
  if (capital < 0 ||
      monthly < 0 ||
      spending < 0 ||
      capital > maxValue ||
      monthly > maxValue ||
      spending > maxValue ||
      annualPercent < 0 ||
      annualPercent > 15 ||
      years < 1 ||
      years > 40 ||
      withdrawal < 2 ||
      withdrawal > 8) {
    throw ArgumentError('Parameter di luar rentang simulasi');
  }
  final target = spending * 1200 / withdrawal;
  double value = capital.toDouble();
  int? reached = spending > 0 && value >= target ? 0 : null;
  for (int i = 1; i <= years * 12; i++) {
    value = value * (1 + annualPercent / 1200) + monthly;
    if (spending > 0 && value >= target) reached ??= i;
  }
  return (
    balance: value.round(),
    principal: capital + years * 12 * monthly,
    monthsToTarget: reached,
  );
}

class Scenario extends StatefulWidget {
  const Scenario({super.key});
  @override
  State<Scenario> createState() => _ScenarioState();
}

class _ScenarioState extends State<Scenario> {
  int capital = 0,
      monthly = 0,
      years = 10,
      rate = 0,
      spending = 0,
      withdrawal = 4;
  Widget input(String label, ValueChanged<int> change) => TextField(
    decoration: InputDecoration(labelText: label, prefixText: 'Rp '),
    keyboardType: TextInputType.number,
    inputFormatters: [
      FilteringTextInputFormatter.digitsOnly,
      LengthLimitingTextInputFormatter(12),
      TextInputFormatter.withFunction((oldValue, value) {
        if (value.text.isEmpty) return value;
        final formatted = amount(int.parse(value.text));
        return TextEditingValue(
          text: formatted,
          selection: TextSelection.collapsed(offset: formatted.length),
        );
      }),
    ],
    onChanged: (s) =>
        setState(() => change(int.tryParse(s.replaceAll('.', '')) ?? 0)),
  );
  Widget slider(
    String label,
    int n,
    int low,
    int high,
    String unit,
    ValueChanged<int> change,
  ) => Column(
    children: [
      info(label, '$n$unit'),
      Slider(
        min: low.toDouble(),
        max: high.toDouble(),
        divisions: high - low,
        value: n.toDouble(),
        onChanged: (v) => setState(() => change(v.round())),
      ),
    ],
  );
  @override
  Widget build(BuildContext context) {
    final result = simulate(
      capital: capital,
      monthly: monthly,
      years: years,
      annualPercent: rate,
      spending: spending,
      withdrawal: withdrawal,
    );
    final reached = result.monthsToTarget;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        txt(
          'Simulasi saja. Setoran akhir bulan dengan imbal hasil tetap yang dimajemukkan bulanan. Belum memperhitungkan biaya, pajak, inflasi atau risiko.',
          12,
          muted,
        ),
        input('Modal awal', (n) => capital = n),
        input('Setoran per bulan', (n) => monthly = n),
        slider('Jangka waktu', years, 1, 40, ' tahun', (n) => years = n),
        slider('Imbal hasil per tahun', rate, 0, 15, '%', (n) => rate = n),
        info('Modal dan setoran', rp(result.principal)),
        info('Hasil simulasi', rp(result.balance - result.principal)),
        txt('Nilai akhir', 13, muted),
        figure(rp(result.balance), 25, mint),
        gap(20),
        txt('Target biaya hidup', 16, white, 620),
        input('Kebutuhan bulanan', (n) => spending = n),
        slider(
          'Penarikan tahunan',
          withdrawal,
          2,
          8,
          '%',
          (n) => withdrawal = n,
        ),
        if (spending > 0) ...[
          info('Target dana', rp((spending * 1200 / withdrawal).ceil())),
          txt(
            reached == null
                ? 'Target belum tercapai dalam periode ini.'
                : reached == 0
                ? 'Modal awal sudah mencapai target.'
                : 'Target tercapai setelah $reached bulan.',
          ),
          gap(8),
          txt(
            'Target dihitung dari biaya hidup setahun dibagi tingkat penarikan. Ini tidak menjamin dana akan bertahan.',
            12,
            muted,
          ),
        ],
        gap(12),
        LajurAction('Tutup simulasi', () => Navigator.pop(context)),
      ],
    );
  }
}
