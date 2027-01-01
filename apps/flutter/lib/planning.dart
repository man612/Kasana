part of 'book.dart';

DateTime dayOfMonth(DateTime wall) =>
    DateTime.utc(wall.year, wall.month, wall.day);

enum IntervalPlan {
  once('Sekali'),
  weekly('Mingguan'),
  fortnight('Dua mingguan'),
  monthly('Bulanan'),
  quarter('Tiga bulanan'),
  semester('Enam bulanan'),
  yearly('Tahunan');

  const IntervalPlan(this.label);
  final String label;

  int get monthsPerCycle => switch (this) {
    quarter => 3,
    semester => 6,
    yearly => 12,
    _ => 1,
  };

  DateTime date(DateTime anchor, int cycle) {
    if (cycle < 0 || (this == once && cycle != 0)) throw ArgumentError();
    if (this == weekly || this == fortnight) {
      return anchor.add(Duration(days: cycle * (this == weekly ? 7 : 14)));
    }
    // Always count from the original day. February must not move March 31.
    final month = anchor.month + cycle * monthsPerCycle;
    final last = DateTime.utc(anchor.year, month + 1, 0).day;
    return DateTime.utc(anchor.year, month, anchor.day.clamp(1, last));
  }
}

typedef Resolution = ({
  DateTime due,
  DateTime resolved,
  String? entry,
  int? value,
});

class Schedule {
  // The template carries a calendar day, never an instant or a journal UUID.
  final Line template;
  final IntervalPlan interval;
  final List<Resolution> history;
  final bool stopped;
  Schedule(
    this.template,
    this.interval, {
    Iterable<Resolution> history = const [],
    this.stopped = false,
  }) : history = List.unmodifiable(history);
  String get id => template.id;
  bool get finished => interval == IntervalPlan.once && history.isNotEmpty;
  bool get active => !stopped && !finished;
  DateTime get due => interval.date(template.at, finished ? 0 : history.length);
  bool ready(Book book) => readyOn(book.current);
  bool readyOn(DateTime day) => active && !due.isAfter(dayOfMonth(day));

  Line payment(DateTime instant, int amount) {
    if (amount <= 0 || amount > maxValue) {
      throw ArgumentError('Nominal tidak valid');
    }
    return Line(
      template.title,
      template.value.sign * amount,
      template.category,
      template.bank,
      instant,
      template.via,
      destination: template.destination,
    );
  }

  Schedule advance(DateTime now, Line? entry, {required bool stop}) {
    if (!active || (stop && entry != null)) throw StateError('Jadwal berubah');
    return Schedule(
      template,
      interval,
      stopped: stop,
      history: [
        ...history,
        if (!stop)
          (due: due, resolved: now, entry: entry?.id, value: entry?.value),
      ],
    );
  }
}

class SavingsGoal {
  final String id, name;
  final int target, revision;
  final Map<int, int> shares;
  SavingsGoal(
    this.name,
    this.target,
    Map<int, int> shares, {
    String? id,
    this.revision = 0,
  }) : id = id ?? const Uuid().v4(),
       shares = Map.unmodifiable(shares);

  int portion(Book book, int bank) {
    final balance = book.balance(bank), percent = shares[bank]!;
    if (balance <= 0) return 0;
    return (balance ~/ 100) * percent + (balance % 100) * percent ~/ 100;
  }

  int saved(Book book) =>
      shares.keys.fold(0, (n, bank) => n + portion(book, bank));

  void check(Book book) {
    if (name.trim().isEmpty ||
        name.length > 48 ||
        target < 1 ||
        target > maxValue ||
        shares.isEmpty) {
      throw ArgumentError('Isi nama, target dan porsi rekening.');
    }
    for (final e in shares.entries) {
      RangeError.checkValidIndex(e.key, book.accounts);
      final used = book.goals
          .where((g) => g.id != id)
          .fold<int>(0, (n, g) => n + (g.shares[e.key] ?? 0));
      if (e.value < 1 || e.value + used > 100) {
        throw ArgumentError(
          'Porsi ${book.accounts[e.key].name} yang tersedia ${100 - used}%.',
        );
      }
    }
  }
}

String limitKey(DateTime d, [int? category]) =>
    'budget-${d.year}-${d.month}${category == null ? '' : '-$category'}';

/// Remaining occurrences within a calendar month, independent of device time.
/// Skip older months arithmetically so long overdue plans stay cheap to read.
extension ScheduleForecast on Schedule {
  int countIn(DateTime month) {
    if (!active) return 0;
    final start = DateTime.utc(month.year, month.month);
    final end = DateTime.utc(month.year, month.month + 1);
    final next = due;
    if (!next.isBefore(end)) return 0;
    if (interval == IntervalPlan.once) return next.isBefore(start) ? 0 : 1;
    if (interval == IntervalPlan.weekly || interval == IntervalPlan.fortnight) {
      final days = interval == IntervalPlan.weekly ? 7 : 14;
      int before(DateTime d) =>
          d.isAfter(next) ? (d.difference(next).inDays + days - 1) ~/ days : 0;
      return before(end) - before(start);
    }
    final offset = (start.year - next.year) * 12 + start.month - next.month;
    return offset % interval.monthsPerCycle == 0 ? 1 : 0;
  }
}

extension BudgetForecast on Book {
  List<int> pendingForMonth(int index) {
    final values = List.filled(4, 0);
    for (final plan in schedules) {
      final row = plan.template;
      if (!row.transfer) {
        values[row.category] += plan.countIn(start(index)) * row.value.abs();
      }
    }
    return values;
  }
}
