/// A pasted CSV or TSV statement with a header row and a fixed delimiter.
class StatementTable {
  final List<String> headers;
  final List<List<String>> rows;

  StatementTable._(this.headers, this.rows);

  factory StatementTable.parse(String input, String separator) {
    if (input.length > 5500) {
      throw const FormatException('Tempel maksimal 5.500 karakter.');
    }
    final text = input.replaceFirst('\uFEFF', '').replaceAll('\r\n', '\n');
    final records = <List<String>>[];
    var row = <String>[];
    var field = StringBuffer();
    var quoted = false;
    var closed = false;

    void addField() {
      row.add(field.toString().trim());
      field = StringBuffer();
      closed = false;
    }

    for (var i = 0; i < text.length; i++) {
      final char = text[i];
      if (quoted) {
        if (char != '"') {
          field.write(char);
        } else if (i + 1 < text.length && text[i + 1] == '"') {
          field.write('"');
          i++;
        } else {
          quoted = false;
          closed = true;
        }
      } else if (char == separator || char == '\n') {
        addField();
        if (char == '\n' && (row.length > 1 || row.single.isNotEmpty)) {
          records.add(row);
          row = [];
        } else if (char == '\n') {
          row.clear();
        }
      } else if (char == '"' && field.isEmpty && !closed) {
        quoted = true;
      } else if (closed || char == '"' || char == '\r') {
        throw const FormatException('Periksa tanda kutip dan pemisah CSV.');
      } else {
        field.write(char);
      }
    }
    if (quoted) throw const FormatException('Tanda kutip CSV belum ditutup.');
    addField();
    if (row.length > 1 || row.single.isNotEmpty) records.add(row);
    if (records.isEmpty) {
      throw const FormatException('Tempel judul kolom dan mutasi.');
    }
    final headers = records.removeAt(0);
    if (headers.length < 4 ||
        headers.length > 24 ||
        headers.any((h) => h.isEmpty) ||
        records.any((row) => row.length != headers.length)) {
      throw const FormatException('Periksa judul dan jumlah kolom CSV.');
    }
    if (records.isEmpty || records.length > 20) {
      throw const FormatException('Impor 1–20 baris mutasi per kelompok.');
    }
    return StatementTable._(headers, records);
  }

  Map<String, String> get choices => {
    for (final (i, title) in headers.indexed) '$i': '${i + 1}. $title',
  };

  String guess(Set<String> names, int fallback) {
    final index = headers.indexWhere(
      (header) => names.contains(header.toLowerCase()),
    );
    return '${index < 0 ? fallback : index}';
  }

  List<List<String>> select(List<int> indices) {
    if (indices.length != 4 ||
        indices.toSet().length != 4 ||
        indices.any((i) => i < 0 || i >= headers.length)) {
      throw const FormatException('Pilih kolom berbeda untuk keempat isian.');
    }
    return [
      for (final row in rows) [for (final i in indices) row[i]],
    ];
  }
}
