import 'dart:ui' show Color;

import 'package:flutter_test/flutter_test.dart';
import 'package:lajur/book.dart';
import 'package:lajur/main.dart';

double contrast(Color a, Color b) {
  final first = a.computeLuminance() + .05;
  final second = b.computeLuminance() + .05;
  return first > second ? first / second : second / first;
}

void main() {
  test('Kontras teks dan batang pada warna akhir', () {
    for (final (a, b) in [
      (white, panel),
      (muted, raised),
      (white, blue),
      (bg, mint),
      (bg, white),
    ]) {
      expect(contrast(a, b), greaterThanOrEqualTo(4.5));
    }
    for (final tone in [corn, mint]) {
      expect(
        contrast(Color.lerp(panel, tone, .84)!, const Color(0xff2c2c2c)),
        greaterThanOrEqualTo(3),
      );
    }
  });
  test('Transfer tidak menaikkan pengeluaran', () {
    final b = Book(
      accounts: const [Account('Satu', 200000, 0), Account('Dua', 10000, 1)],
    );
    final after = b.post(
      Line('Pindah', -90000, 4, 0, b.now, 'Transfer bank', destination: 1),
    );
    expect(after.total, b.total);
    expect(after.balance(1), 100000);
    expect(after.flow(today), (0, 0));
  });
}
