import '../book.dart' show parseCalendarDate;
import 'reviewed.dart';
import 'wealth.dart' show reportCents;

int? goalCurrentCents(Json goal) => switch (goal['insights']) {
  {'baseCurrencyCode': 'IDR', 'currentValue': final value} => reportCents(
    value,
  ),
  _ => null,
};

typedef GoalMonth = ({DateTime end, int cents, int? change});

List<GoalMonth> goalHistory(Json goal) {
  if (goalCurrentCents(goal) == null) return [];
  final insights = goal['insights'];
  if (insights
      case {
        'input': {
          'today': final String today,
          'months': final List dates,
          'accounts': final List accounts,
        },
        'monthEndValues': final List values,
      }
      when dates.isNotEmpty &&
          dates.length == values.length &&
          dates.last == today) {
    DateTime? earliest;
    for (final account in accounts) {
      if (account is! Json) throw const Refusal(502);
      final start = parseCalendarDate(account['firstDataDate']);
      // The server carries the first balance backwards before this date.
      if (start == null) return [];
      if (earliest == null || start.isAfter(earliest)) earliest = start;
    }
    if (earliest == null) return [];
    final points = <GoalMonth>[];
    for (final (index, day) in dates.indexed) {
      final date = parseCalendarDate(day);
      if (date == null) throw const Refusal(502);
      if (day == today || date.isBefore(earliest)) continue;
      final cents = reportCents(values[index]);
      points.add((
        end: date,
        cents: cents,
        change: points.isEmpty ? null : cents - points.last.cents,
      ));
    }
    return points.reversed.toList();
  }
  throw const Refusal(502);
}
