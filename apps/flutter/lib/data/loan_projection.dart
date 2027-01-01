import 'dart:math' as math;

import '../book.dart' show maxValue;

/// Annual percentage in ten-thousandths of one percent.
int? annualRate(String input) {
  final parts = RegExp(r'^(\d{1,2})(?:[.,](\d{1,4}))?$')
      .firstMatch(input.trim());
  if (parts == null) return null;
  return int.parse(parts[1]!) * 10000 +
      int.parse((parts[2] ?? '').padRight(4, '0'));
}

typedef LoanMonth = ({int principal, int interest, int remaining});
typedef LoanEstimate = ({
  List<LoanMonth> months,
  int totalInterest,
  bool paidOff,
});

/// Fixed payment at month end, interest rounded to whole rupiah each month.
LoanEstimate estimateLoan({
  required int balance,
  required int rate,
  required int monthly,
}) {
  if (balance < 1 ||
      balance > maxValue ||
      rate < 0 ||
      rate > 999999 ||
      monthly < 1 ||
      monthly > maxValue) {
    throw ArgumentError('Periksa pokok, bunga dan cicilan.');
  }
  const divisor = 12 * 100 * 10000;
  final months = <LoanMonth>[];
  var totalInterest = 0;
  while (balance > 0 && months.length < 1200) {
    // Divide before multiplying to stay within exact integer range on web.
    final interest =
        (balance ~/ divisor) * rate +
        ((balance % divisor) * rate + divisor ~/ 2) ~/ divisor;
    if (monthly <= interest) break;
    final principal = math.min(monthly - interest, balance);
    balance -= principal;
    totalInterest += interest;
    months.add((principal: principal, interest: interest, remaining: balance));
  }
  return (months: months, totalInterest: totalInterest, paidOff: balance == 0);
}
