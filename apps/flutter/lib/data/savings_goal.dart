import '../book.dart' show parseCalendarDate;
import 'reviewed.dart';
import 'wealth.dart' show reportCents;

const goalPercentLimit = 10000;

int? parseGoalPercent(String input) {
  final match = RegExp(r'^(\d{1,3})(?:[,.](\d{1,2}))?$').firstMatch(input);
  if (match == null) return null;
  final value =
      int.parse(match[1]!) * 100 + int.parse((match[2] ?? '').padRight(2, '0'));
  return value > 0 && value <= goalPercentLimit ? value : null;
}

String goalPercentText(int hundredths) {
  final fraction = hundredths % 100;
  return '${hundredths ~/ 100}'
      '${fraction == 0 ? '' : ',${fraction.toString().padLeft(2, '0')}'}';
}

Map<String, int> heldGoalShares(List<Json> goals, {String? except}) {
  final held = <String, int>{};
  for (final goal in goals) {
    if (except != null && goal['id'] == except) continue;
    if (goal['status'] != 'active' && goal['status'] != 'paused') continue;
    for (final share in (goal['accounts'] as List).cast<Json>()) {
      if (share['sharePercent'] == null) continue;
      final id = share['accountId'] as String;
      held.update(
        id,
        (prior) => prior + reportCents(share['sharePercent']),
        ifAbsent: () => reportCents(share['sharePercent']),
      );
    }
  }
  return held;
}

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
