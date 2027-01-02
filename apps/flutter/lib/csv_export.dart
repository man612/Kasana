import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import 'components.dart';

enum CsvDestination { clipboard, document }

enum JournalCsvName {
  local('LAJUR-jurnal-lokal.csv'),
  server('LAJUR-jurnal-server.csv');

  final String filename;
  const JournalCsvName(this.filename);
}

bool get supportsCsvDocument =>
    !kIsWeb && defaultTargetPlatform == TargetPlatform.android;

List<Widget> csvDestinations(BuildContext context) => [
  if (supportsCsvDocument) ...[
    LajurAction(
      'Simpan berkas CSV',
      () => Navigator.pop(context, CsvDestination.document),
    ),
    TextButton(
      onPressed: () => Navigator.pop(context, CsvDestination.clipboard),
      child: const Text('Salin CSV'),
    ),
  ] else
    LajurAction(
      'Salin CSV',
      () => Navigator.pop(context, CsvDestination.clipboard),
    ),
];

Future<String?> exportJournalCsv(
  String csv,
  JournalCsvName name,
  CsvDestination destination,
) async {
  if (destination == CsvDestination.clipboard) {
    await Clipboard.setData(ClipboardData(text: csv));
    return 'CSV disalin ke papan klip.';
  }
  const channel = MethodChannel('id.lajur.lab.lajur/csv');
  final written = await channel.invokeMethod<bool>('save', {
    'name': name.filename,
    'bytes': Uint8List.fromList(utf8.encode(csv)),
  });
  return written == true ? 'Berkas CSV disimpan.' : null;
}
