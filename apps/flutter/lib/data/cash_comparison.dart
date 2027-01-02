import '../book.dart' show csvCell, parseCalendarDate, zones;
import 'reviewed.dart';
import 'server_book.dart';
import 'wealth.dart' show reportCents;

const _day = Duration(days: 1);

class CashWindow {
  final DateTime start, end;
  const CashWindow._(this.start, this.end);

  factory CashWindow.monthToDate(DateTime day) => CashWindow._(
    DateTime.utc(day.year, day.month),
    DateTime.utc(day.year, day.month, day.day),
  );

  factory CashWindow.parse(String from, String to, DateTime today) {
    final start = parseCalendarDate(from), end = parseCalendarDate(to);
    if (start == null ||
        end == null ||
        end.isBefore(start) ||
        dayOf(end).compareTo(dayOf(today)) > 0 ||
        end.difference(start).inDays >= 183) {
      throw const FormatException(
        'Periksa rentang tanggal, maksimal 183 hari.',
      );
    }
    final range = CashWindow._(start, end);
    if (range.previous.start.year < 1) {
      throw const FormatException('Periode pembanding mendahului tahun 1.');
    }
    return range;
  }

  int get days => end.difference(start).inDays + 1;
  CashWindow get previous =>
      CashWindow._(start.subtract(Duration(days: days)), start.subtract(_day));
}

typedef CashAmounts = ({int income, int expenses});
const CashAmounts _zero = (income: 0, expenses: 0);

CashAmounts _add(CashAmounts a, CashAmounts b) =>
    (income: a.income + b.income, expenses: a.expenses + b.expenses);
CashAmounts _subtract(CashAmounts a, CashAmounts b) =>
    (income: a.income - b.income, expenses: a.expenses - b.expenses);

CashAmounts _read(Object? value) {
  if (value is! Json) throw const Refusal(502);
  final income = reportCents(value['income']);
  final expenses = reportCents(value['expenses']);
  if (income - expenses != reportCents(value['netFlow'])) {
    throw const Refusal(502);
  }
  return (income: income, expenses: expenses);
}

class CashComparison {
  final CashWindow current;
  final String zone;
  final CashAmounts recent, previous;
  final List<({String label, CashAmounts recent, CashAmounts previous})>
  categories;

  const CashComparison._(
    this.current,
    this.zone,
    this.recent,
    this.previous,
    this.categories,
  );

  static Future<CashComparison> load(ServerBook book, CashWindow range) async {
    final api = book.session;
    if (api.owner.scope != book.scope) throw const Refusal(403);
    final zone = zones[book.zone];
    final ids = book.accounts.map((account) => account['id']).join(',');
    if (ids.isEmpty) {
      return CashComparison._(range, zone, _zero, _zero, const []);
    }
    final earlier = range.previous;
    final query = Uri(
      queryParameters: {
        'from': dayOf(earlier.start),
        'to': dayOf(range.end),
        'granularity': 'daily',
        'excludePlanned': 'true',
        'accountIds': ids,
      },
    ).query;
    final report = await api.exchange(
      '/stats/cash-flow?$query',
      timezone: zone,
    );
    if (api.owner.scope != book.scope) throw const Refusal(403);
    final rows = report['periods'];
    if (rows is! List || rows.length != range.days * 2) {
      throw const Refusal(502);
    }

    var recent = _zero, previous = _zero;
    final labels = <String, String>{};
    final currentCategories = <String, CashAmounts>{},
        oldCategories = <String, CashAmounts>{};
    for (final (index, row) in rows.indexed) {
      final date = dayOf(earlier.start.add(Duration(days: index)));
      if (row is! Json ||
          row['periodStart'] != date ||
          row['periodEnd'] != date) {
        throw const Refusal(502);
      }
      final amounts = _read(row);
      final isRecent = index >= range.days;
      if (isRecent) {
        recent = _add(recent, amounts);
      } else {
        previous = _add(previous, amounts);
      }
      final categories = row['categories'];
      if (categories is! List) throw const Refusal(502);
      final destination = isRecent ? currentCategories : oldCategories;
      final seen = <String>{};
      for (final category in categories) {
        if (category is! Json ||
            category['categoryId'] is! String ||
            category['name'] is! String) {
          throw const Refusal(502);
        }
        final id = category['categoryId'] as String;
        final label = category['name'] as String;
        if (!seen.add(id) || (labels.containsKey(id) && labels[id] != label)) {
          throw const Refusal(502);
        }
        labels[id] = label;
        final amount = (
          income: reportCents(category['incomeAmount']),
          expenses: reportCents(category['expenseAmount']),
        );
        destination[id] = _add(destination[id] ?? _zero, amount);
      }
    }
    if (_read(report['totals']) != _add(recent, previous)) {
      throw const Refusal(502);
    }

    final items = [
      for (final entry in labels.entries)
        (
          label: entry.value,
          recent: currentCategories[entry.key] ?? _zero,
          previous: oldCategories[entry.key] ?? _zero,
        ),
    ]..sort((a, b) => a.label.compareTo(b.label));
    final unclassified = (
      label: 'Tanpa kategori',
      recent: _subtract(recent, currentCategories.values.fold(_zero, _add)),
      previous: _subtract(previous, oldCategories.values.fold(_zero, _add)),
    );
    if (unclassified.recent != _zero || unclassified.previous != _zero) {
      items.add(unclassified);
    }
    return CashComparison._(range, zone, recent, previous, items);
  }

  String get csv {
    String amount(int cents) =>
        '${cents < 0 ? '-' : ''}${cents.abs() ~/ 100}.${(cents.abs() % 100).toString().padLeft(2, '0')}';
    String row(
      CashWindow window,
      String type,
      String label,
      CashAmounts values,
    ) =>
        '${dayOf(window.start)};${dayOf(window.end)};$zone;$type;${csvCell(label)};'
        '${amount(values.income)};${amount(values.expenses)};${amount(values.income - values.expenses)}';
    return [
      'Tanggal awal;Tanggal akhir;Zona;Jenis;Kelompok;Pemasukan (Rp);Pengeluaran (Rp);Arus bersih (Rp)',
      row(current, 'Ringkasan', 'Total', recent),
      row(current.previous, 'Ringkasan', 'Total', previous),
      for (final category in categories) ...[
        row(current, 'Kategori', category.label, category.recent),
        row(current.previous, 'Kategori', category.label, category.previous),
      ],
    ].join('\r\n');
  }
}
