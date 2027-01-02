part of 'server.dart';

Map<String, _Field> _trackerPeriodFields({String start = '', String end = ''}) {
  String? validate(String value) =>
      value.isEmpty || parseCalendarDate(value) != null
      ? null
      : 'Gunakan format YYYY-MM-DD.';
  return {
    'start': _Field(
      'Mulai (YYYY-MM-DD)',
      initial: start,
      optional: true,
      validate: validate,
    ),
    'end': _Field(
      'Selesai (YYYY-MM-DD)',
      initial: end,
      optional: true,
      validate: validate,
    ),
  };
}

bool _orderedTrackerDays(String start, String end) =>
    start.isEmpty || end.isEmpty || start.compareTo(end) <= 0;

extension _ServerTracker on _ServerPageState {
  Future<void> showTracker(String path) async {
    final generation = _generation;
    final [tracker, detail] = await Future.wait([
      api.exchange(path),
      api.exchange('$path/stats'),
    ]);
    if (!mounted || !active(generation)) return;
    final stats = detail['summary'] as Json;
    final first = _trackerInstant(tracker['startDate']);
    final last = _trackerInstant(tracker['endDate']);
    final zone = book.zone;
    final choice = await sheet<String>(
      context,
      tracker['name'],
      (c) => [
        if (first != null) info('Mulai', dateLabel(localTime(first, zone))),
        if (last != null) info('Selesai', dateLabel(localTime(last, zone))),
        if (first != null || last != null) info('Zona buku', zones[zone]),
        if (tracker['limitAmount'] case final num amount)
          info('Batas', reportRupiah(reportCents(amount))),
        info('Transaksi tertaut', '${stats['transactionsCount']}'),
        info('Pemasukan', reportRupiah(reportCents(stats['actualIncome']))),
        info('Pengeluaran', reportRupiah(reportCents(stats['actualExpense']))),
        gap(12),
        LajurAction('Pilih transaksi', () => Navigator.pop(c, 'members')),
        if (tracker['userId'] == api.owner.actor &&
            tracker['status'] == 'active' &&
            tracker['rulesEnabled'] == false &&
            tracker['aiEnabled'] == false)
          TextButton(
            onPressed: () => Navigator.pop(c, 'period'),
            child: const Text('Atur periode'),
          ),
      ],
    );
    if (choice == null || !mounted || !active(generation)) return;
    if (choice == 'period') {
      return editTrackerPeriod(path, tracker, generation);
    }
    await selectMembers(
      tracker['name'],
      '$path/transactions',
      group: false,
      first: first,
      last: last,
    );
  }

  DateTime? _trackerInstant(Object? date) =>
      date == null ? null : DateTime.parse(date as String);

  Future<void> editTrackerPeriod(
    String path,
    Json tracker,
    int generation,
  ) async {
    final zone = book.zone;
    String calendar(Object? raw) {
      final instant = _trackerInstant(raw);
      return instant == null ? '' : dayOf(localTime(instant, zone));
    }

    final beforeStart = calendar(tracker['startDate']);
    final beforeEnd = calendar(tracker['endDate']);
    final fields = await _form(
      context,
      'Atur periode pelacak',
      _trackerPeriodFields(start: beforeStart, end: beforeEnd),
      hint: 'Tanggal mengikuti zona ${zones[zone]}.',
    );
    if (fields == null || !mounted || !active(generation)) return;
    final start = fields['start']!, end = fields['end']!;
    if (!_orderedTrackerDays(start, end)) {
      return warn('Tanggal selesai harus pada atau setelah tanggal mulai.');
    }
    if (start == beforeStart && end == beforeEnd) {
      return warn('Periode belum diubah.');
    }
    if (!await _review(context, 'Periksa periode pelacak', [
          info('Pelacak', tracker['name']),
          info('Mulai', start.isEmpty ? 'Tanpa tanggal' : _billDate(start)),
          info('Selesai', end.isEmpty ? 'Tanpa tanggal' : _billDate(end)),
          info('Zona buku', zones[zone]),
        ]) ||
        !mounted ||
        !active(generation)) {
      return;
    }
    await run(() async {
      final result = await api.request(
        '$path/review-period',
        method: 'PUT',
        body: {
          'before': {
            'startDate': tracker['startDate'],
            'endDate': tracker['endDate'],
          },
          'start': start.isEmpty ? null : start,
          'end': end.isEmpty ? null : end,
          'zone': zones[zone],
        },
      );
      if (result is! Json || result['id'] != tracker['id']) {
        throw const Refusal(502);
      }
      notice = 'Periode pelacak tersimpan.';
    });
  }
}
