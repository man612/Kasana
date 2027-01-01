import 'dart:async';

import 'package:flutter/widgets.dart';

import 'book.dart';

/// Due dates are calendar days in the selected book. Only the clock is
/// converted to the book zone. Never shift a DATEONLY or change a receipt.
enum DueTiming {
  later('Belum jatuh tempo'),
  today('Jatuh tempo hari ini'),
  late('Lewat jatuh tempo');

  const DueTiming(this.label);
  final String label;

  static DueTiming compare(DateTime due, DateTime day) =>
      switch (dayOfMonth(due).compareTo(dayOfMonth(day))) {
        < 0 => late,
        > 0 => later,
        _ => today,
      };
}

/// A modal route lives above its caller. Keep its date-sensitive content
/// current independently of the underlying page with one timer per sheet.
class BookDay extends StatefulWidget {
  const BookDay({
    super.key,
    required this.zone,
    required this.clock,
    required this.builder,
  });
  final int zone;
  final DateTime Function() clock;
  final Widget Function(DateTime day) builder;

  @override
  State<BookDay> createState() => _BookDayState();
}

class _BookDayState extends State<BookDay> {
  Timer? midnight;
  late DateTime day;
  late final AppLifecycleListener listener;

  @override
  void initState() {
    super.initState();
    listener = AppLifecycleListener(onResume: refresh, onPause: cancel);
    schedule();
  }

  void cancel() => midnight?.cancel();

  void schedule() {
    cancel();
    final wall = localTime(widget.clock(), widget.zone);
    day = dayOfMonth(wall);
    final next = day.add(const Duration(days: 1));
    midnight = Timer(next.difference(wall), refresh);
  }

  void refresh() {
    if (mounted) setState(schedule);
  }

  @override
  void didUpdateWidget(BookDay oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (widget.zone != oldWidget.zone || widget.clock != oldWidget.clock) {
      schedule();
    }
  }

  @override
  void dispose() {
    cancel();
    listener.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => widget.builder(day);
}
