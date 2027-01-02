import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import 'components.dart';

enum CsvDestination { clipboard, document }

enum CsvName {
  local('LAJUR-jurnal-lokal.csv'),
  server('LAJUR-jurnal-server.csv'),
  portfolio('LAJUR-portofolio.csv'),
  wealthReconciliation('LAJUR-rekonsiliasi-kekayaan.csv'),
  serverComparison('LAJUR-perbandingan-arus-kas-server.csv'),
  comparison('LAJUR-perbandingan-arus-kas.csv');

  final String filename;
  const CsvName(this.filename);
}

bool get supportsCsvDocument =>
    !kIsWeb && defaultTargetPlatform == TargetPlatform.android;
const _documents = MethodChannel('id.lajur.lab.lajur/csv');

Future<String?> openStatementDocument() async {
  final bytes = await _documents.invokeMethod<Uint8List>('open');
  if (bytes == null) return null;
  final text = utf8.decode(bytes);
  if (text.isEmpty || text.length > 5500) {
    throw const FormatException(
      'Pilih berkas teks UTF-8 hingga 5.500 karakter.',
    );
  }
  return text;
}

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

Future<String?> saveCsv(
  String csv,
  CsvName name,
  CsvDestination destination,
) async {
  if (destination == CsvDestination.clipboard) {
    await Clipboard.setData(ClipboardData(text: csv));
    return 'CSV disalin ke papan klip.';
  }
  final written = await _documents.invokeMethod<bool>('save', {
    'name': name.filename,
    'bytes': Uint8List.fromList(utf8.encode(csv)),
  });
  return written == true ? 'Berkas CSV disimpan.' : null;
}
