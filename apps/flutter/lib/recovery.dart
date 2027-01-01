part of 'server.dart';

extension _Recovery on _ServerPageState {
  Future<void> recoverAccess() async {
    password.clear();
    final done = await Navigator.of(context).push<bool>(
      MaterialPageRoute(builder: (_) => _RecoverAccess(api, email.text)),
    );
    if (mounted && done == true) {
      warn('Kata sandi diperbarui. Masuk dengan sandi baru.');
    }
  }

  Future<void> changePassword() async {
    final result = await Navigator.of(context)
        .push<bool>(MaterialPageRoute(builder: (_) => _ChangePassword(api)));
    if (!mounted || result == null) return;
    await run(() async {
      if (result) notice = 'Kata sandi diperbarui. Sesi lain diakhiri.';
    });
    if (mounted && !result) {
      warn(
        'Periksa sesi. Gunakan sandi baru saat masuk jika perubahan sudah tercatat.',
      );
    }
  }
}

Widget _secretInput(
  TextEditingController controller,
  String label,
  bool busy,
) => TextField(
  controller: controller,
  enabled: !busy,
  obscureText: true,
  autocorrect: false,
  enableSuggestions: false,
  enableIMEPersonalizedLearning: false,
  decoration: InputDecoration(labelText: label),
);

class _ChangePassword extends StatefulWidget {
  final ServerSession api;
  const _ChangePassword(this.api);

  @override
  State<_ChangePassword> createState() => _ChangePasswordState();
}

class _ChangePasswordState extends State<_ChangePassword> {
  final current = TextEditingController();
  final next = TextEditingController();
  final repeat = TextEditingController();
  bool busy = false;
  String notice = '';

  @override
  void dispose() {
    current.dispose();
    next.dispose();
    repeat.dispose();
    super.dispose();
  }

  Future<void> save() async {
    if (busy) return;
    if (next.text != repeat.text) {
      setState(() => notice = 'Kedua kata sandi baru belum sama.');
      return;
    }
    FocusScope.of(context).unfocus();
    setState(() {
      busy = true;
      notice = '';
    });
    try {
      await widget.api.changePassword(current.text, next.text);
      if (mounted) Navigator.pop(context, true);
    } on FormatException catch (error) {
      notice = error.message;
    } on Refusal catch (error) {
      if (error.status == 400) {
        if (mounted) current.clear();
        notice = 'Periksa kata sandi saat ini.';
      } else if (error.status == 429) {
        notice = 'Tunggu sebentar sebelum mencoba lagi.';
      } else if (mounted) {
        Navigator.pop(context, false);
      }
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => PopScope(
    canPop: !busy,
    child: Scaffold(
      appBar: AppBar(title: txt('Ubah kata sandi', 16)),
      body: SafeArea(
        child: Center(
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 490),
            child: ListView(
              padding: const EdgeInsets.all(20),
              children: [
                txt(widget.api.origin.authority, 13, muted),
                gap(12),
                txt('Setelah disimpan, perangkat lain perlu masuk ulang.', 14),
                gap(12),
                _secretInput(current, 'Kata sandi saat ini', busy),
                gap(8),
                _secretInput(next, 'Kata sandi baru', busy),
                gap(8),
                _secretInput(repeat, 'Ulangi kata sandi baru', busy),
                if (notice.isNotEmpty) ...[
                  gap(12),
                  Semantics(liveRegion: true, child: txt(notice, 14, corn)),
                ],
                gap(16),
                LajurAction('Simpan kata sandi', busy ? null : save),
              ],
            ),
          ),
        ),
      ),
    ),
  );
}

class _RecoverAccess extends StatefulWidget {
  final ServerSession api;
  final String email;
  const _RecoverAccess(this.api, this.email);
  @override
  State<_RecoverAccess> createState() => _RecoverAccessState();
}

class _RecoverAccessState extends State<_RecoverAccess> {
  late final email = TextEditingController(text: widget.email);
  final link = TextEditingController();
  final password = TextEditingController();
  final repeat = TextEditingController();
  bool entering = false, busy = false;
  String notice = '';

  void clearSecrets() {
    link.clear();
    password.clear();
    repeat.clear();
  }

  @override
  void dispose() {
    email.dispose();
    link.dispose();
    password.dispose();
    repeat.dispose();
    super.dispose();
  }

  void switchMode() {
    clearSecrets();
    setState(() {
      entering = !entering;
      notice = '';
    });
  }

  Future<void> submit({bool verify = false}) async {
    if (busy) return;
    FocusScope.of(context).unfocus();
    setState(() {
      busy = true;
      notice = '';
    });
    try {
      if (entering) {
        if (password.text != repeat.text) {
          throw const FormatException('Kedua kata sandi belum sama.');
        }
        await widget.api.resetPassword(link.text, password.text);
        if (!mounted) return;
        clearSecrets();
        Navigator.of(context).pop(true);
        return;
      }
      await widget.api.requestEmail(email.text, verify: verify);
      if (!mounted) return;
      entering = !verify;
      notice = verify
          ? 'Jika verifikasi diperlukan, buka tautan di email lalu masuk kembali.'
          : 'Jika akun tersedia, periksa kotak masuk dan folder spam.';
    } on FormatException catch (e) {
      notice = e.message;
    } catch (e) {
      notice = switch (e) {
        Refusal(status: 429) => 'Tunggu sebentar sebelum mencoba lagi.',
        Refusal(status: 400) when entering =>
          'Tautan tidak valid atau kedaluwarsa. Minta tautan baru.',
        _ =>
          entering
              ? 'Hasil belum pasti. Coba masuk dengan sandi baru sebelum mengulang.'
              : 'Permintaan belum terkonfirmasi. Periksa koneksi dan email.',
      };
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => PopScope(
    canPop: !busy,
    child: Scaffold(
      appBar: AppBar(title: txt('Pulihkan akses', 16)),
      body: SafeArea(
        child: Center(
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 490),
            child: ListView(
              padding: const EdgeInsets.all(20),
              children: [
                txt(widget.api.origin.authority, 13, muted),
                gap(10),
                txt(
                  entering ? 'Buat sandi baru' : 'Periksa email akun',
                  24,
                  white,
                  650,
                ),
                gap(12),
                if (notice.isNotEmpty) ...[
                  Semantics(liveRegion: true, child: txt(notice, 14, corn)),
                  gap(14),
                ],
                if (entering) ...[
                  txt(
                    'Salin tautan pemulihan dari email tanpa membukanya. Jangan bagikan tautan. Setelah sandi diubah, masuk ulang di semua perangkat.',
                    13,
                    muted,
                  ),
                  gap(12),
                  _secretInput(link, 'Tautan pemulihan', busy),
                  _secretInput(password, 'Kata sandi baru', busy),
                  _secretInput(repeat, 'Ulangi kata sandi', busy),
                ] else
                  TextField(
                    enabled: !busy,
                    controller: email,
                    keyboardType: TextInputType.emailAddress,
                    decoration: const InputDecoration(labelText: 'Email akun'),
                  ),
                gap(20),
                LajurAction(
                  entering ? 'Ubah kata sandi' : 'Kirim tautan pemulihan',
                  busy ? null : () => submit(),
                ),
                if (!entering)
                  TextButton(
                    onPressed: busy ? null : () => submit(verify: true),
                    child: const Text('Kirim ulang verifikasi email'),
                  ),
                TextButton(
                  onPressed: busy ? null : switchMode,
                  child: Text(
                    entering ? 'Minta tautan baru' : 'Sudah punya tautan',
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    ),
  );
}
