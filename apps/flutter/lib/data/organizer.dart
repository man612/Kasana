import 'reviewed.dart';
import 'server_book.dart';
import 'session.dart';

enum Collection {
  payees('Penerima', '/payees'),
  trackers('Pelacak pengeluaran', '/trackers'),
  groups('Kelompok transaksi', '/transaction-groups'),
  rules('Aturan kategori', '/automations'),
  platforms('Platform investasi privat', '/venture/platforms'),
  deals('Investasi privat', '/venture/deals');

  const Collection(this.title, this.path);
  final String title, path;

  Future<List<Json>> load(ServerSession api) async {
    final data = await api.request(path + (this == payees ? '?limit=200' : ''));
    return rowsOf(data is Json ? data['data'] : data)
        .where((e) => this != deals || e['currencyCode'] == 'IDR')
        .toList();
  }
}

// Decimal strings from venture endpoints can have up to ten fractional digits.
// Never round a non-integral investment to whole rupiah in the UI.
int? principalOf(Object? value) {
  final match = RegExp(r'^(\d{1,16})(?:\.0+)?$').firstMatch('$value');
  if (match == null) return null;
  final n = int.parse(match[1]!);
  return n <= 9007199254740991 ? n : null;
}

Json categoryRule(String name, String keyword, String category) => {
  'name': name,
  'isEnabled': false,
  'conditions': {
    'match': 'all',
    'items': [
      {
        'field': 'note',
        'operator': 'contains_any',
        'value': [keyword],
      },
      {'field': 'transactionType', 'operator': 'equals', 'value': 'expense'},
    ],
  },
  'actions': [
    {'type': 'set_category', 'categoryId': category},
  ],
};

// Permit activation only if we can describe the complete effect before saving.
String? ruleKeyword(Json rule) {
  if (rule['conditions'] case {
    'match': 'all',
    'items': [
      {'field': 'note', 'operator': 'contains_any', 'value': [String keyword]},
      {'field': 'transactionType', 'operator': 'equals', 'value': 'expense'},
    ],
  }) {
    if (rule['actions'] case [
      {'type': 'set_category', 'categoryId': String _},
    ]) {
      return keyword;
    }
  }
  return null;
}

Json privateDeal(String name, String amount, String platform, DateTime now) => {
  'name': name,
  'currencyCode': 'IDR',
  'principal': amount,
  'platformId': platform,
  'investmentDate': dayOf(now),
};

enum ReviewList {
  transfers('Kandidat transfer', '/transactions/transfer-recommendations'),
  pending('Tertunda', '/transactions/reconciliation/stuck-pending'),
  history('Riwayat rekonsiliasi', '/transactions/reconciliation/history'),
  imports('Riwayat impor lainnya', '/import/batches-history');

  const ReviewList(this.title, this.path);
  final String title, path;

  Future<List<Json>> load(ServerSession api, {String? transaction}) async {
    if (this == transfers && transaction == null) throw const Refusal(422);
    final result = await api.request(
      transaction == null
          ? path
          : '$path?transactionId=${Uri.encodeQueryComponent(transaction)}',
    );
    return rowsOf(this == imports ? (result as Json)['items'] : result);
  }
}
