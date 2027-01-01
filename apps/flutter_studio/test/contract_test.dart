import 'dart:ui' show Color;

import 'package:flutter_test/flutter_test.dart';
import 'package:lajur_studio/book.dart';
import 'package:lajur_studio/main.dart';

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
    final b = Book();
    final before = b.total;
    b.lines.insert(0, const Line('Pindah', -90000, 4, 0, 18, 'Transfer bank'));
    expect(b.total, before);
    expect(b.balance(1), 824500);
    expect(b.flow(today), (1200000, 347000));
  });
}
