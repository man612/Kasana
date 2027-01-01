import 'package:lajur/book.dart';
import 'package:lajur/controller.dart';
import 'package:lajur/main.dart';

Lajur demo() {
  final now = DateTime.utc(2027, 1, 18, 6);
  final lines = <Line>[
    Line('Kopi susu', -34500, 0, 0, DateTime.utc(2027, 1, 18), 'QRIS'),
    Line('Kereta bandara', -65500, 1, 1, DateTime.utc(2027, 1, 17), 'Debit'),
    Line('Pasar Minggu', -93000, 2, 0, DateTime.utc(2027, 1, 16), 'QRIS'),
    Line('Makan malam', -154000, 0, 0, DateTime.utc(2027, 1, 14), 'QRIS'),
    Line(
      'Proyek Januari',
      1200000,
      3,
      0,
      DateTime.utc(2027, 1, 10),
      'Transfer bank',
    ),
  ];
  const history = [
    (816000, 474000),
    (1050000, 653000),
    (612000, 807000),
    (986000, 447000),
    (1380000, 987000),
  ];
  int net = 0;
  for (var i = 4; i >= 0; i--) {
    final (a, b) = history[i];
    net += a - b;
    lines.add(
      Line('Proyek', a, 3, 0, DateTime.utc(2026, 8 + i, 17), 'Transfer bank'),
    );
    lines.add(Line('Belanja', -b, 2, 0, DateTime.utc(2026, 8 + i, 10), 'QRIS'));
  }
  return Lajur(
    Workspace(
      Book(
        accounts: [
          Account('BCA Utama', 5795000 - net, 0),
          const Account('Mandiri Gold', 800000, 1),
        ],
        lines: lines,
        now: now,
      ),
      clock: () => now,
    ),
  );
}
