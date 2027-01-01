import 'dart:math' as math;

import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import 'book.dart';
import 'components.dart';

enum Dimension {
  bank('Rekening'),
  category('Kategori'),
  payment('Pembayaran');

  final String name;
  const Dimension(this.name);
}

typedef Totals = ({int income, int expense});
Map<String, Totals> pivot(Book book, int month, Dimension by) {
  final result = <String, Totals>{};
  final start = book.start(month), end = book.start(month + 1);
  for (final line in book.lines) {
    if (line.transfer) continue;
    final date = book.local(line.at);
    if (date.isBefore(start) || !date.isBefore(end)) continue;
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
    final current = pivot(book, month, by);
    final last = pivot(book, month - 1, by);
    final keys = {...current.keys, ...last.keys}.toList()..sort();
    return group([
      gap(12),
      txt('Perbandingan arus kas', 16, white, 660),
      gap(4),
      txt(
        '${book.period(month)} dibanding ${book.period(month - 1)} · Tanpa transfer',
        12,
        muted,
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
            const SizedBox(width: 48),
            Expanded(child: txt('Masuk', 12, muted)),
            gap(6),
            Expanded(child: txt('Keluar', 12, muted)),
          ],
        ),
      ],
      if (keys.isEmpty) ...[
        gap(14),
        txt('Belum ada arus kas pada kedua bulan.', 13, muted),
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
                SizedBox(
                  width: 48,
                  child: txt(
                    months[book.start(month - data.$1).month - 1].substring(
                      0,
                      3,
                    ),
                    12,
                    muted,
                  ),
                ),
                Expanded(child: amountCell(data.$2?.income ?? 0, true)),
                gap(6),
                Expanded(child: amountCell(data.$2?.expense ?? 0, false)),
              ],
            ),
          ),
      ],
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
