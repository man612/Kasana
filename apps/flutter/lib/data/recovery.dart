part of 'session.dart';

class VerificationPending implements Exception {
  const VerificationPending();
}

void validateNewPassword(String password) {
  // Server bcrypt accepts at most 72 bytes without truncation.
  if (password.length < 8 || utf8.encode(password).length > 72) {
    throw const FormatException(
      'Gunakan minimal 8 karakter dan maksimal 72 bita.',
    );
  }
}

extension AccountRecovery on ServerSession {
  Future<bool> emailEnabled() async {
    if (_cookie != null) throw const Refusal(409);
    final features = await _request('/auth/features');
    if (features.data case {
      'status': 'success',
      'response': {'emailEnabled': bool enabled},
    }) {
      return enabled;
    }
    throw const Refusal(502);
  }

  Future<void> _send(String path, Json body) async {
    if (_cookie != null) throw const Refusal(409);
    final result = await _request(path, body: body);
    if (result.data case {'status': true}) return;
    throw const Refusal(502);
  }

  Future<void> requestEmail(String email, {required bool verify}) async {
    final address = email.trim();
    if (!RegExp(r'^[^\s@]+@[^\s@]+\.[^\s@]+$').hasMatch(address)) {
      throw const FormatException('Periksa alamat email.');
    }
    if (!await emailEnabled()) {
      throw const FormatException('Layanan email belum aktif di server ini.');
    }
    await _send(
      verify ? '/auth/send-verification-email' : '/auth/request-password-reset',
      {
        'email': address,
        if (!verify) 'redirectTo': '${origin.origin}/reset-password',
      },
    );
  }

  // Only accept the exact link sent for this app. Never open the pasted URL
  // or pass it on to Dio. The one-time token travels in the POST body only.
  Future<void> resetPassword(String link, String password) async {
    final prefix = '${origin.origin}/api/v1/auth/reset-password/';
    final location = '${origin.origin}/reset-password';
    final suffix = '?callbackURL=${Uri.encodeComponent(location)}';
    final value = link.trim();
    if (value.length != prefix.length + 24 + suffix.length ||
        !value.startsWith(prefix) ||
        !value.endsWith(suffix)) {
      throw const FormatException(
        'Tempel tautan asli dari email pemulihan server ini.',
      );
    }
    final token = value.substring(prefix.length, prefix.length + 24);
    if (!RegExp(r'^[a-zA-Z0-9]{24}$').hasMatch(token)) {
      throw const FormatException('Tautan pemulihan tidak valid.');
    }
    validateNewPassword(password);
    await _send('/auth/reset-password', {
      'token': token,
      'newPassword': password,
    });
  }
}
