// All demo values are integer rupiah. The clock is fixed in WIB.
const months = [
  'Agustus',
  'September',
  'Oktober',
  'November',
  'Desember',
  'Januari',
];
const today = 5;
String period(int i) => '${months[i]} ${i == today ? 2027 : 2026}';
String amount(int n) => n.abs().toString().replaceAllMapped(
  RegExp(r'(\d)(?=(\d{3})+(?!\d))'),
  (m) => '${m[1]}.',
);
String rp(int n) => '${n < 0 ? "−" : ""}Rp${amount(n)}';
const banks = ['BCA Utama', 'Mandiri Gold'];
const artwork = ['assets/paspor_blue.webp', 'assets/mandiri_1.webp'];
const categories = [
  'Makan & minum',
  'Transportasi',
  'Belanja',
  'Pendapatan',
  'Transfer',
];

class Line {
  final String title;
  final int value, category, bank, day;
  final String via;
  const Line(
    this.title,
    this.value,
    this.category,
    this.bank,
    this.day, [
    this.via = 'QRIS',
  ]);
  bool get transfer => category == 4;
  String get date => '$day Jan 2027';
  String get signed => '${value > 0 ? "+" : ""}${rp(value)}';
}

class Book {
  final lines = <Line>[
    const Line('Kopi susu', -34500, 0, 0, 18),
    const Line('Kereta bandara', -65500, 1, 1, 17, 'Debit'),
    const Line('Pasar Minggu', -93000, 2, 0, 16),
    const Line('Makan malam', -154000, 0, 0, 14),
    const Line('Proyek Januari', 1200000, 3, 0, 10, 'Transfer bank'),
  ];
  // Monthly opening balances of the two demo accounts, then January activity.
  int balance(int bank) => lines.fold(
    [5795000, 800000][bank],
    (sum, e) =>
        sum +
        (e.bank == bank
            ? e.value
            : e.transfer
            ? -e.value
            : 0),
  );
  int get total => balance(0) + balance(1);
  static const history = [
    (816000, 474000),
    (1050000, 653000),
    (612000, 807000),
    (986000, 447000),
    (1380000, 987000),
  ];
  (int, int) flow(int month) {
    if (month != today) return history[month];
    int incoming = 0, outgoing = 0;
    for (final row in lines.where((r) => !r.transfer)) {
      if (row.value > 0) {
        incoming += row.value;
      } else {
        outgoing -= row.value;
      }
    }
    return (incoming, outgoing);
  }

  int category(int id) =>
      lines.where((l) => l.category == id).fold(0, (sum, l) => sum - l.value);
}
