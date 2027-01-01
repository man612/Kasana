import 'package:uuid/uuid.dart';

const today = 5; // index of the current month in the six-month window
const months = [
  'Januari',
  'Februari',
  'Maret',
  'April',
  'Mei',
  'Juni',
  'Juli',
  'Agustus',
  'September',
  'Oktober',
  'November',
  'Desember',
];
const zones = ['WIB', 'WITA', 'WIT'];
const days = ['Senin', 'Selasa', 'Rabu', 'Kamis', 'Jumat', 'Sabtu', 'Minggu'];
const artNames = [
  'BCA Blue',
  'Mandiri 1',
  'Mandiri 2',
  'Mandiri 3',
  'Mandiri 4',
  'Mandiri 5',
  'Mandiri 6',
  'BCA Gold',
  'BCA Platinum',
];
const artwork = [
  'assets/paspor_blue.webp',
  'assets/mandiri_1.webp',
  'assets/mandiri_2.webp',
  'assets/mandiri_3.webp',
  'assets/mandiri_4.webp',
  'assets/mandiri_5.webp',
  'assets/mandiri_6.webp',
  'assets/paspor_gold.webp',
  'assets/paspor_platinum.webp',
];
const categories = [
  'Makan & minum',
  'Transportasi',
  'Belanja',
  'Pendapatan',
  'Transfer',
];
const maxValue = 999999999999;
String amount(int n) => n.abs().toString().replaceAllMapped(
  RegExp(r'(\d)(?=(\d{3})+(?!\d))'),
  (m) => '${m[1]}.',
);
String rp(int n) => '${n < 0 ? "−" : ""}Rp${amount(n)}';
String dateLabel(DateTime d) =>
    '${d.day} ${months[d.month - 1].substring(0, 3)} ${d.year}';
String timeLabel(DateTime d) =>
    "${d.hour.toString().padLeft(2, '0')}:${d.minute.toString().padLeft(2, '0')}";
DateTime localTime(DateTime instant, int zone) =>
    instant.toUtc().add(Duration(hours: 7 + zone));
DateTime instantOf(DateTime wallTime, int zone) =>
    wallTime.toUtc().subtract(Duration(hours: 7 + zone));

class Account {
  final String name;
  final int opening, art;
  const Account(this.name, this.opening, this.art);
}

class Line {
  final String id, title, via;
  final int value, category, bank;
  final int? destination;
  final DateTime at;
  Line(
    this.title,
    this.value,
    this.category,
    this.bank,
    this.at,
    this.via, {
    this.destination,
    String? id,
  }) : id = id ?? const Uuid().v4();
  bool get transfer => category == 4;
  String get signed => '${value > 0 ? "+" : ""}${rp(value)}';
  bool involved(int i) => bank == i || destination == i;
}

class Book {
  final List<Account> accounts;
  final List<Line> lines;
  final int zone;
  final DateTime now;
  Book({
    List<Account> accounts = const [],
    List<Line> lines = const [],
    this.zone = 0,
    DateTime? now,
  }) : accounts = List.unmodifiable(accounts),
       lines = List.unmodifiable(lines),
       now = (now ?? DateTime.now()).toUtc() {
    RangeError.checkValidIndex(zone, zones);
  }
  Book refresh(DateTime clock, {int? region}) =>
      Book(accounts: accounts, lines: lines, zone: region ?? zone, now: clock);
  DateTime local(DateTime instant) => localTime(instant, zone);
  DateTime get current => local(now);
  DateTime start(int i) =>
      DateTime.utc(current.year, current.month + i - today);
  String period(int i) => '${months[start(i).month - 1]} ${start(i).year}';
  String date(Line line) => dateLabel(local(line.at));
  List<String> get banks => [for (final bank in accounts) bank.name];
  late final balances = List<int>.unmodifiable(_balances());
  List<int> _balances() {
    final values = [for (final account in accounts) account.opening];
    for (final line in lines) {
      values[line.bank] += line.value;
      if (line.transfer) values[line.destination!] -= line.value;
    }
    return values;
  }

  int balance(int bank) => balances[bank];
  int get total => balances.fold(0, (sum, n) => sum + n);
  Book addAccount(Account a) => _account(a);
  Book updateAccount(int index, String name, int art) {
    return _account(Account(name.trim(), accounts[index].opening, art), index);
  }

  Book _account(Account a, [int? index]) {
    if (a.name.trim().isEmpty ||
        a.name.length > 48 ||
        a.opening < 0 ||
        a.opening > maxValue ||
        a.art < 0 ||
        a.art >= artwork.length ||
        accounts.indexed.any(
          (pair) =>
              pair.$1 != index &&
              pair.$2.name.toLowerCase() == a.name.trim().toLowerCase(),
        )) {
      throw ArgumentError('Rekening tidak valid atau sudah ada');
    }
    final next = [...accounts];
    if (index == null) {
      next.add(a);
    } else {
      next[index] = a;
    }
    return Book(accounts: next, lines: lines, zone: zone, now: now);
  }

  Book post(Line e) {
    if (e.bank < 0 ||
        e.bank >= accounts.length ||
        e.value == 0 ||
        e.value.abs() > maxValue ||
        e.category < 0 ||
        e.category >= categories.length ||
        (e.category == 3) != (e.value > 0) ||
        e.transfer != (e.destination != null) ||
        (e.transfer &&
            (e.bank == e.destination ||
                e.destination! < 0 ||
                e.destination! >= accounts.length)) ||
        e.at.isAfter(now) ||
        e.title.trim().isEmpty ||
        lines.any((l) => l.id == e.id)) {
      throw ArgumentError('Transaksi tidak valid atau sudah ada');
    }
    final sorted = lines.toList();
    final index = sorted.indexWhere((l) => !l.at.isAfter(e.at));
    sorted.insert(index < 0 ? sorted.length : index, e);
    return Book(accounts: accounts, lines: sorted, zone: zone, now: now);
  }

  late final List<List<int>> _totals = _group();
  List<List<int>> _group() {
    final sums = List.generate(6, (_) => List.filled(4, 0));
    for (final line in lines) {
      if (line.transfer) continue;
      final d = local(line.at);
      final m = today + (d.year - current.year) * 12 + d.month - current.month;
      if (m >= 0 && m <= today) sums[m][line.category] += line.value.abs();
    }
    return sums;
  }

  (int, int) flow(int month) {
    final v = _totals[month];
    return (v[3], v[0] + v[1] + v[2]);
  }

  int category(int month, int id) => _totals[month][id];
}
