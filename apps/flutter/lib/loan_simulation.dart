import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import 'book.dart';
import 'components.dart';
import 'data/loan_projection.dart';

int? _wholeRupiah(String input) {
  final digits = input.replaceAll('.', '');
  if (!RegExp(r'^\d{1,12}$').hasMatch(digits)) return null;
  final n = int.parse(digits);
  return input == amount(n) ? n : null;
}

final _rupiahInput = TextInputFormatter.withFunction((old, next) {
  final digits = next.text.replaceAll('.', '');
  if (!RegExp(r'^\d{1,12}$').hasMatch(digits)) return next;
  // A pasted decimal like 12.5 must never silently become 125 rupiah.
  final label = amount(int.parse(digits));
  final end = next.selection.extentOffset;
  if (next.text.contains('.') && next.text != label) {
    if (_wholeRupiah(old.text) == null) return next;
    final delta = next.text.length - old.text.length;
    final singleDigitEdit =
        delta == 1 &&
        end > 0 &&
        next.text[end - 1] != '.' &&
        next.text.replaceRange(end - 1, end, '') == old.text;
    final deletion =
        delta == -1 &&
        end >= 0 &&
        old.text.replaceRange(end, end + 1, '') == next.text;
    if (!singleDigitEdit && !deletion) return next;
  }
  final tail = end < 0
      ? 0
      : next.text.substring(end).replaceAll('.', '').length;
  var cursor = label.length;
  for (var left = tail; left > 0 && cursor > 0;) {
    if (label[--cursor] != '.') left--;
  }
  return TextEditingValue(
    text: label,
    selection: TextSelection.collapsed(offset: cursor),
  );
});

class LoanSimulation extends StatefulWidget {
  const LoanSimulation({super.key});
  @override
  State<LoanSimulation> createState() => _LoanSimulationState();
}

class _LoanSimulationState extends State<LoanSimulation> {
  int? balance, monthly, extra = 0, rate;
  int index = 0;

  Widget input(
    String label,
    ValueChanged<int?> change, {
    bool percent = false,
    bool optional = false,
  }) => TextField(
    decoration: InputDecoration(
      labelText: label,
      prefixText: percent ? null : 'Rp ',
      suffixText: percent ? '%' : null,
    ),
    keyboardType: TextInputType.numberWithOptions(decimal: percent),
    inputFormatters: percent ? null : [_rupiahInput],
    onChanged: (v) {
      final value = v.trim();
      final n = percent
          ? annualRate(value)
          : value.isEmpty && optional
          ? 0
          : _wholeRupiah(value);
      setState(() {
        index = 0;
        change(n);
      });
    },
  );

  List<Widget> result() {
    final debt = balance, base = monthly, more = extra, annual = rate;
    if (debt == null ||
        base == null ||
        more == null ||
        debt == 0 ||
        base == 0 ||
        base + more > maxValue) {
      return [
        txt(
          'Isi sisa pokok dan cicilan dengan rupiah utuh. Gunakan angka tanpa pemisah, maksimal 12 digit.',
          13,
          muted,
        ),
      ];
    }
    if (annual == null) {
      return [txt('Isi bunga tahunan antara 0 dan 99,9999%.', 13, lemon)];
    }
    final plan = estimateLoan(
      balance: debt,
      rate: annual,
      monthly: base + more,
    );
    if (!plan.paidOff) {
      return [
        txt(
          plan.months.isEmpty
              ? 'Cicilan belum melebihi bunga bulan pertama. Naikkan pembayaran bulanan.'
              : 'Pinjaman belum lunas setelah 1.200 bulan. Naikkan pembayaran bulanan.',
          13,
          lemon,
        ),
      ];
    }
    final standard = more > 0
        ? estimateLoan(balance: debt, rate: annual, monthly: base)
        : null;
    final months = plan.months;
    final row = months[index];
    return [
      group([
        gap(8),
        txt('Perkiraan lunas', 13, muted),
        figure('${months.length} bulan', 25, mint),
        info('Total bunga', rp(plan.totalInterest)),
        info('Total dibayar', rp(debt + plan.totalInterest)),
        if (standard != null) ...[
          if (standard.paidOff)
            txt(
              'Tanpa tambahan ${standard.months.length} bulan · Hemat bunga ${rp(standard.totalInterest - plan.totalInterest)}',
              13,
              mint,
              620,
            )
          else
            txt(
              'Tanpa tambahan, pinjaman belum lunas dalam 1.200 bulan.',
              13,
              lemon,
            ),
          gap(8),
        ],
      ], color: raised),
      gap(18),
      txt('Bulan ke-${index + 1} dari ${months.length}', 16, white, 650),
      if (months.length > 1)
        Slider(
          value: index.toDouble(),
          max: (months.length - 1).toDouble(),
          divisions: months.length - 1,
          semanticFormatterCallback: (v) => 'Bulan ke-${v.round() + 1}',
          onChanged: (v) => setState(() => index = v.round()),
        ),
      info('Pembayaran', rp(row.principal + row.interest)),
      info('Pokok', rp(row.principal)),
      info('Bunga', rp(row.interest)),
      info('Sisa pinjaman', rp(row.remaining)),
    ];
  }

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      txt(
        'Bunga tetap dihitung dari sisa pokok tiap bulan dan dibulatkan ke rupiah terdekat. Biaya lain belum termasuk. Simulasi ini tidak disimpan.',
        12,
        muted,
      ),
      input('Sisa pokok', (n) => balance = n),
      input('Bunga per tahun', (n) => rate = n, percent: true),
      input('Cicilan bulanan', (n) => monthly = n),
      input('Tambahan per bulan (opsional)', (n) => extra = n, optional: true),
      gap(16),
      ...result(),
      gap(16),
      LajurAction('Tutup simulasi', () => Navigator.pop(context)),
    ],
  );
}
