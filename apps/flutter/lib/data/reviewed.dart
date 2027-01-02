// Migration adapter for the reviewed transaction routes. Deliberately separate
// from the local book. Local account indexes must never become remote IDs.
import 'dart:convert';

import 'package:dio/dio.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';

import '../book.dart';

typedef Json = Map<String, dynamic>;
typedef Exchange = Future<Json> Function(
  String path, {
  Json? body,
  String? key,
});

typedef ConfirmLink = Future<void> Function(String id, String? remote);

class Owner {
  final Uri origin;
  final int actor;
  final String book;
  Owner(this.origin, this.actor, this.book) {
    if (origin.scheme != 'https' ||
        origin.host.isEmpty ||
        origin.userInfo.isNotEmpty ||
        origin.path.isNotEmpty ||
        origin.hasQuery ||
        origin.hasFragment ||
        actor <= 0 ||
        book.isEmpty) {
      throw ArgumentError('Lingkup buku tidak valid');
    }
  }
  String get scope =>
      'lajur.v1.${base64Url.encode(utf8.encode(jsonEncode([origin.origin, actor, book]))).replaceAll('=', '')}';
}

abstract interface class Vault {
  Future<String?> read(String name);
  Future<void> write(String name, String? value);
}

class DeviceVault implements Vault {
  const DeviceVault();
  static const _secure = FlutterSecureStorage();
  @override
  Future<String?> read(String name) => _secure.read(key: name);
  @override
  Future<void> write(String name, String? value) => value == null
      ? _secure.delete(key: name)
      : _secure.write(key: name, value: value);
}

class Refusal implements Exception {
  final int status;
  const Refusal(this.status);
}

/// Bind an already authenticated session once per delivery attempt. Never
/// follow redirects with a Cookie header. No interceptor prints credentials.
class ReviewedApi {
  final Dio _dio;
  ReviewedApi._(this._dio);
  static Future<ReviewedApi> open(Owner owner, Vault vault) async {
    final cookie = await vault.read('${owner.scope}.session');
    if (cookie == null ||
        cookie.isEmpty ||
        cookie.contains(RegExp(r'[\r\n]'))) {
      throw const Refusal(401);
    }
    const timeout = Duration(seconds: 20);
    return ReviewedApi._(
      Dio(
        BaseOptions(
          baseUrl: '${owner.origin.origin}/api/v1',
          followRedirects: false,
          connectTimeout: timeout,
          sendTimeout: timeout,
          receiveTimeout: timeout,
          headers: {'Cookie': cookie},
        ),
      ),
    );
  }

  Future<Json> call(String path, {Json? body, String? key}) async {
    if (!const {
      '/user',
      '/transactions/reviewed',
      '/transactions/reviewed/receipt',
      '/transactions/reviewed/transfer',
      '/transactions/transfer-receipt',
      '/transactions/reviewed/settle',
    }.contains(path)) {
      throw ArgumentError('Rute tidak dikenal');
    }
    try {
      final result = await _dio.request<Object>(
        path,
        data: body,
        options: Options(
          method: body == null ? 'GET' : 'POST',
          headers: {'Idempotency-Key': ?key},
        ),
      );
      final data = result.data;
      if (path == '/transactions/reviewed/transfer' &&
          data is Json &&
          data['status'] == 'success' &&
          data['response'] is List) {
        return {};
      }
      if (data is! Json ||
          data['status'] != 'success' ||
          data['response'] is! Json) {
        throw const Refusal(502);
      }
      return data['response'] as Json;
    } on DioException catch (e) {
      throw Refusal(e.response?.statusCode ?? 0);
    }
  }

  void close() => _dio.close(force: true);
}

Json reviewCommand(
  Line row, {
  required String source,
  required int before,
  required String paymentType,
  String? categoryId,
  String? destination,
  int? destinationBalance,
}) {
  if (source.isEmpty ||
      row.value == 0 ||
      row.value.abs() > maxValue ||
      paymentType.isEmpty ||
      (row.transfer
          ? (destination == null ||
                destination.isEmpty ||
                destination == source ||
                destinationBalance == null ||
                row.value > 0)
          : (categoryId == null ||
                categoryId.isEmpty ||
                destination != null))) {
    throw ArgumentError('Periksa rekening dan kategori');
  }
  final payload = {
    'accountId': source,
    'amount': row.value.abs(),
    'note': row.title.trim(),
    'paymentType': paymentType,
    'time': row.at.toUtc().toIso8601String(),
    'transactionType': row.value > 0 ? 'income' : 'expense',
    'transferNature': row.transfer
        ? 'transfer_between_user_accounts'
        : 'not_transfer',
    if (row.transfer) ...{
      'destinationAccountId': destination,
      'destinationAmount': row.value.abs(),
    } else ...{
      'categoryId': categoryId,
      'isPlanned': false,
    },
  };
  return {
    'key': row.id,
    'transfer': row.transfer,
    'body': {
      'payload': payload,
      if (row.transfer)
        'review': {'source': before, 'destination': destinationBalance}
      else ...{
        'command': row.id,
        'operation': 'post',
        'accounts': [
          {'id': source, 'balance': before},
        ],
        'rows': [],
      },
    },
  };
}

class ReviewedQueue {
  // Old prepared commands lack a category label or the late-commit check.
  // Preserve their exact body for receipt lookup and settlement only.
  static bool requiresNewApproval(Json row) =>
      row['approvedName'] != null &&
      (row['recovered'] == true ||
          row['body']['approval']?['comparison'] == null);

  final Owner owner;
  final Vault vault;
  ReviewedQueue(this.owner, this.vault);
  String get _key => '${owner.scope}.outbox';
  static final _active = <String>{};
  Future<T> _exclusive<T>(Future<T> Function() work) async {
    if (!_active.add(_key)) throw StateError('Sinkronisasi sedang berjalan');
    try {
      return await work();
    } finally {
      _active.remove(_key);
    }
  }

  Future<List<Json>> pending() async =>
      (jsonDecode(await vault.read(_key) ?? '[]') as List)
          .cast<Json>()
          .toList();
  Future<void> _write(List<Json> rows) =>
      vault.write(_key, rows.isEmpty ? null : jsonEncode(rows));
  Future<void> enqueue(Json command) {
    final snapshot = jsonDecode(jsonEncode(command)) as Json;
    return _exclusive(() async {
      final rows = await pending();
      for (final item in rows) {
        if (item['key'] == snapshot['key']) {
          if (jsonEncode(item) != jsonEncode(snapshot)) {
            throw StateError('UUID sudah digunakan');
          }
          return;
        }
      }
      if (rows.length >= 24) throw StateError('Sinkronkan antrean dahulu');
      await _write([...rows, snapshot]);
    });
  }

  Future<void> requestCancellation(String id) => _exclusive(() async {
    final rows = await pending();
    final item = rows.singleWhere((row) => row['key'] == id);
    item['cancel'] = true;
    await _write(rows);
  });

  Future<List<String>> deliver() async {
    final api = await ReviewedApi.open(owner, vault);
    try {
      return await drain(api.call);
    } finally {
      api.close();
    }
  }

  Future<List<String>> drain(
    Exchange send, {
    String? retryKey,
    ConfirmLink? link,
    bool Function()? active,
  }) => _process(
    send,
    lookupOnly: false,
    retryKey: retryKey,
    link: link,
    active: active,
  );

  // GET only. No receipt does not mean that the original request failed.
  Future<List<String>> checkReceipts(
    Exchange send, {
    ConfirmLink? link,
    bool Function()? active,
  }) => _process(send, lookupOnly: true, link: link, active: active);

  Future<List<String>> _process(
    Exchange send, {
    required bool lookupOnly,
    String? retryKey,
    ConfirmLink? link,
    bool Function()? active,
  }) => _exclusive(() async {
    final rows = await pending();
    if (retryKey != null &&
        (rows.length != 1 ||
            rows.single['key'] != retryKey ||
            rows.single['cancel'] == true)) {
      throw const Refusal(409);
    }
    final results = <String>[];
    bool stopped() => active != null && !active();
    if (rows.isEmpty ||
        stopped() ||
        (lookupOnly && rows.first['cancel'] == true)) {
      return results;
    }
    final profile = await send('/user');
    if (profile['id'] != owner.actor) throw const Refusal(403);
    while (rows.isNotEmpty) {
      final row = rows.first;
      if (stopped() || (lookupOnly && row['cancel'] == true)) break;
      final id = row['key'] as String;
      final local = row['local'] as String?;
      if (local != null && link == null) throw const Refusal(409);
      final body = row['body'] as Json;
      final payload = body['payload'];
      final transfer = row['transfer'] == true;
      final cancel = row['cancel'] == true;
      final expected = transfer ? 'transfer' : body['operation'] as String;
      final period = expected == 'linkBill' || expected == 'reopenBill';
      final schedule = const {
        'stopBill',
        'resumeBill',
        'setBillAuto',
        'editBill',
        'extendBill',
      }.contains(expected);
      final venture = expected.startsWith('venture');
      final ventureSubject = venture && (body['accounts'] as List).isEmpty;
      final source = transfer
          ? payload['accountId']
          : schedule
          ? payload['bill']
          : ventureSubject
          ? payload['deal']
          : body['accounts'][0]['id'];
      final receipt = transfer
          ? '/transactions/transfer-receipt'
          : '/transactions/reviewed/receipt';
      Json? proof;
      if (lookupOnly || retryKey != null) {
        try {
          proof = await send(receipt, key: id);
        } on Refusal catch (error) {
          if (error.status != 404) rethrow;
          if (lookupOnly) break;
        }
        // The page may have been hidden during either GET. Consent to
        // retry expires on pause, including while a request is in flight.
        if (stopped()) break;
      }
      if (proof == null) {
        if (!cancel && (requiresNewApproval(row) || row['conflict'] == true)) {
          throw const Refusal(409);
        }
        if (cancel) {
          proof = await send(
            '/transactions/reviewed/settle',
            body: {
              'command': id,
              'source': source,
              if (schedule || ventureSubject) 'schedule': true,
              if (transfer) 'destination': payload['destinationAccountId'],
            },
          );
        } else if (transfer) {
          await send('/transactions/reviewed/transfer', body: body, key: id);
          if (stopped()) break;
          proof = await send(receipt, key: id);
        } else {
          try {
            proof = await send('/transactions/reviewed', body: body, key: id);
          } on Refusal catch (error) {
            if ((period || venture || row['approvedName'] != null) &&
                error.status == 409) {
              // Never silently retry after the server rejected the original
              // comparison, even when the account balance later matches.
              row['conflict'] = true;
              await _write(rows);
            }
            rethrow;
          }
        }
      }
      if (stopped()) break;
      final cancelled = cancel && proof['operation'] == 'cancelled';
      if (proof['command'] != id ||
          (cancelled &&
              (schedule || venture || period || expected == 'createBill') &&
              (proof['source'] != source ||
                  proof['ids'] is! List ||
                  (proof['ids'] as List).isNotEmpty)) ||
          ((!transfer || cancel) &&
              !cancelled &&
              proof['operation'] != expected)) {
        throw const Refusal(502);
      }
      if (!transfer && !cancelled) {
        final ids = proof['ids'];
        if (ids is! List ||
            ids.isEmpty ||
            ids.any((id) => id is! String || id.isEmpty) ||
            ids.toSet().length != ids.length ||
            (expected == 'import' && ids.length != (payload as List).length) ||
            (expected == 'post' && ids.length != 1) ||
            (expected == 'trashDuplicate' &&
                (ids.length != 2 ||
                    ids.first != payload['keep'] ||
                    !(body['rows'] as List).every(
                      (r) => ids.contains(r['id']),
                    ))) ||
            (schedule && (ids.length != 1 || ids.single != source)) ||
            (venture &&
                (ids.length != 2 ||
                    ids.first != payload['deal'] ||
                    (payload['event'] != null &&
                        ids[1] != payload['event']))) ||
            (period &&
                (ids.length != 2 + (body['rows'] as List).length ||
                    ids[0] != payload['bill'] ||
                    ids[1] != payload['period'] ||
                    (ids.length == 3 && ids[2] != body['rows'][0]['id']))) ||
            (expected == 'createBill' && ids.length != 2) ||
            (expected == 'installment' && ids.length != 3) ||
            (const {'linkPrincipal', 'unlinkPrincipal'}.contains(expected) &&
                (ids.length !=
                        (expected == 'linkPrincipal' ? 2 : 1) +
                            (payload['interest'] == null ? 0 : 1) ||
                    ids.first != body['rows'][0]['id'] ||
                    (expected == 'unlinkPrincipal' &&
                        payload['interest'] != null &&
                        ids.last != body['rows'][2]['id']))) ||
            ((expected == 'voidInstallment' ||
                    expected == 'restoreInstallment') &&
                (ids.length != (body['rows'] as List).length ||
                    ids.asMap().entries.any(
                      (e) => body['rows'][e.key]['id'] != e.value,
                    ))) ||
            (const {'loanPlan', 'loanNote'}.contains(expected) &&
                (ids.length != 1 || ids.single != source)) ||
            (const {
                  'edit',
                  'confirm',
                  'visibility',
                  'trash',
                  'restore',
                  'tags',
                }.contains(expected) &&
                !(body['rows'] as List).every((r) => ids.contains(r['id'])))) {
          throw const Refusal(502);
        }
      }
      if (transfer && !cancelled) {
        final legs = proof['legs'];
        final n = payload['amount'] as int;
        if (legs is! List ||
            legs.length != 2 ||
            legs[0]['signedRupiah'] != -n ||
            legs[1]['signedRupiah'] != n ||
            legs[0]['account'] != source ||
            legs[1]['account'] != payload['destinationAccountId']) {
          throw const Refusal(502);
        }
      }
      if (local != null) {
        final remote = cancelled
            ? null
            : (transfer ? proof['legs'][0]['row'] : proof['ids'][0]);
        if (!cancelled && (remote is! String || remote.isEmpty)) {
          throw const Refusal(502);
        }
        await link!(local, remote);
      }
      rows.removeAt(0);
      await _write(rows);
      results.add(cancelled ? 'cancelled' : expected);
    }
    return results;
  });
}
