import '../book.dart' show rp;
import 'reviewed.dart';

// The report wire format has two decimal places. Check accounting identities
// in integer cents. Beyond 2^46 a wire double can skip decimal cent values.
int reportCents(Object? value) {
  if (value is! num || !value.isFinite || value.abs() >= 70_368_744_177_664) {
    throw const Refusal(502);
  }
  final cents = (value * 100).round();
  if (cents / 100 != value) throw const Refusal(502);
  return cents;
}

String reportRupiah(int cents) {
  final magnitude = cents.abs();
  final remainder = magnitude % 100;
  return '${cents < 0 ? '−' : ''}${rp(magnitude ~/ 100)}'
      '${remainder == 0 ? '' : ',${remainder.toString().padLeft(2, '0')}'}';
}
