import 'dart:convert';

import 'package:dio/dio.dart';

import 'reviewed.dart';

part 'recovery.dart';

/// This client owns exactly one cookie. Only the configured HTTPS origin may
/// receive it. Each new login creates a fresh client, including after expiry.
class ServerSession {
  final Uri origin;
  final Vault vault;
  final Dio _http;
  Owner? _owner;
  String? _cookie;
  Owner get owner => _owner ?? (throw const Refusal(401));
  ReviewedQueue get queue => ReviewedQueue(owner, vault);
  String get _active =>
      'lajur.active.${base64Url.encode(utf8.encode(origin.origin))}';

  ServerSession(this.origin, this.vault, {HttpClientAdapter? adapter})
    : _http = Dio() {
    Owner(origin, 1, 'IDR'); // Validate before accepting any credentials.
    const timeout = Duration(seconds: 20);
    _http.options = BaseOptions(
      baseUrl: '${origin.origin}/api/v1',
      followRedirects: false,
      connectTimeout: timeout,
      sendTimeout: timeout,
      receiveTimeout: timeout,
    );
    if (adapter != null) _http.httpClientAdapter = adapter;
  }

  Future<Response<Object>> _request(
    String path, {
    Object? body,
    String? key,
    String? method,
    String? timezone,
  }) async {
    if (!RegExp(r'^/[a-zA-Z0-9_-]+(/[a-zA-Z0-9_-]+)*$')
        .hasMatch(path.split('?').first)) {
      throw ArgumentError('Rute tidak valid');
    }
    try {
      return await _http.request<Object>(
        path,
        data: body,
        options: Options(
          method: method ?? (body == null ? 'GET' : 'POST'),
          headers: {
            'Cookie': ?_cookie,
            if (path.startsWith('/auth/')) 'Origin': origin.origin,
            'Idempotency-Key': ?key,
            'X-Timezone': ?timezone,
            if (path == '/transactions/trash' ||
                path.startsWith('/transactions?') ||
                path.startsWith('/transactions/by-ids?'))
              'X-Lajur-Review': '1',
          },
        ),
      );
    } on DioException catch (e) {
      throw Refusal(e.response?.statusCode ?? 0);
    }
  }

  Future<Object?> request(
    String path, {
    Object? body,
    String? key,
    String? method,
  }) => _response(path, body: body, key: key, method: method);

  Future<Object?> _response(
    String path, {
    Object? body,
    String? key,
    String? method,
    String? timezone,
  }) async {
    if (_cookie == null) throw const Refusal(401);
    final result = await _request(
      path,
      body: body,
      key: key,
      method: method,
      timezone: timezone,
    );
    if (result.statusCode == 204 &&
        (method == 'DELETE' || path.endsWith('/leave'))) {
      return null;
    }
    final data = result.data;
    // The controller factory omits response when a delete has no return value.
    if (method == 'DELETE' &&
        result.statusCode == 200 &&
        data is Json &&
        data.length == 1 &&
        data['status'] == 'success') {
      return null;
    }
    if (data is! Json ||
        data['status'] != 'success' ||
        !data.containsKey('response')) {
      throw const Refusal(502);
    }
    return data['response'];
  }

  Future<Json> exchange(
    String path, {
    Json? body,
    String? key,
    String? timezone,
  }) async {
    final data = timezone == null
        ? await request(path, body: body, key: key)
        : await _response(path, body: body, key: key, timezone: timezone);
    // Settlement is verified separately using /transfer-receipt.
    if (path == '/transactions/reviewed/transfer' && data is List) return {};
    if (data is! Json) throw const Refusal(502);
    return data;
  }

  Future<void> login(String email, String password, {String? name}) async {
    if (_cookie != null) throw StateError('Keluar dahulu.');
    final result = await _request(
      name == null ? '/auth/sign-in/email' : '/auth/sign-up/email',
      body: {'email': email.trim(), 'password': password, 'name': ?name},
    );
    final cookies = _sessionCookies(result.headers);
    if (name != null && cookies.isEmpty && result.data is Json) {
      final data = result.data as Json;
      if (data.containsKey('token') &&
          data['token'] == null &&
          data['user'] is Json) {
        throw const VerificationPending();
      }
    }
    if (cookies.length != 1) throw const Refusal(401);
    _cookie = cookies.single;
    try {
      final actor = (await exchange('/user'))['id'] as int;
      final next = Owner(origin, actor, 'IDR');
      final currency = await request('/user/currencies/base');
      if (currency == null) {
        await request('/user/currencies/base', body: {'currencyCode': 'IDR'});
      } else if ((currency as Json)['currencyCode'] != 'IDR') {
        throw const Refusal(422);
      }
      await vault.write('${next.scope}.session', _cookie);
      await vault.write(_active, actor.toString());
      _owner = next;
    } catch (_) {
      _cookie = null;
      rethrow;
    }
  }

  bool _validCookie(String value) =>
      RegExp(r'^(?:__Secure-)?bt_auth\.session_token=[^\s;,]+$')
          .hasMatch(value);

  List<String> _sessionCookies(Headers headers) =>
      (headers['set-cookie'] ?? const <String>[])
          .map((line) => line.split(';').first)
          .where(_validCookie)
          .toList();

  Future<void> changePassword(String current, String next) async {
    final expected = owner;
    validateNewPassword(next);
    if (current.isEmpty ||
        current == next ||
        utf8.encode(current).length > 72) {
      throw const FormatException('Gunakan kata sandi baru yang berbeda.');
    }
    final result = await _request(
      '/auth/change-password',
      body: {
        'currentPassword': current,
        'newPassword': next,
        'revokeOtherSessions': true,
      },
    );
    if (owner.scope != expected.scope) throw const Refusal(409);
    try {
      final cookies = _sessionCookies(result.headers);
      if (result.data case {'token': String token, 'user': Map()}
          when token.isNotEmpty && cookies.length == 1) {
        _cookie = cookies.single;
      } else {
        throw const Refusal(502);
      }
      if ((await exchange('/user'))['id'] != expected.actor) {
        throw const Refusal(403);
      }
      if (owner.scope != expected.scope) throw const Refusal(409);
      await vault.write('${expected.scope}.session', _cookie);
    } catch (_) {
      if (_owner?.scope == expected.scope) await forget();
      throw const Refusal(401);
    }
  }

  // Offline display of the destination only. Never authorizes a network call.
  Future<Owner?> cachedOwner() async {
    final actor = int.tryParse(await vault.read(_active) ?? '');
    if (actor == null || actor <= 0) return null;
    final cached = Owner(origin, actor, 'IDR');
    final cookie = await vault.read('${cached.scope}.session');
    return cookie != null && _validCookie(cookie) ? cached : null;
  }

  Future<bool> restore() async {
    final actor = int.tryParse(await vault.read(_active) ?? '');
    if (actor == null) return false;
    final expected = Owner(origin, actor, 'IDR');
    final token = await vault.read('${expected.scope}.session');
    if (token == null || !_validCookie(token)) return false;
    _cookie = token;
    try {
      if ((await exchange('/user'))['id'] != actor) throw const Refusal(403);
      final currency = await request('/user/currencies/base');
      if (currency is! Json || currency['currencyCode'] != 'IDR') {
        throw const Refusal(403);
      }
      _owner = expected;
      return true;
    } on Refusal catch (e) {
      if (e.status != 401 && e.status != 403) rethrow;
      await forget();
      return false;
    } finally {
      if (_owner == null) _cookie = null;
    }
  }

  Future<void> forget() async {
    _cookie = null;
    _owner = null;
    final id = int.tryParse(await vault.read(_active) ?? '');
    await vault.write(_active, null);
    if (id != null) {
      await vault.write('${Owner(origin, id, 'IDR').scope}.session', null);
    }
  }

  Future<List<DateTime>> sessionDates() async {
    final data = await request('/user/sessions') as List;
    return [for (final s in data) DateTime.parse(s['updatedAt'])];
  }

  Future<void> revokeOthers() async {
    if (_cookie == null) throw const Refusal(401);
    final response = await _request('/auth/revoke-other-sessions', body: {});
    if (response.data case {'status': true}) return;
    throw const Refusal(502);
  }

  Future<void> logout() async {
    try {
      await _request('/auth/sign-out', body: {});
    } finally {
      await forget();
    }
  }

  void close() => _http.close(force: true);
}
