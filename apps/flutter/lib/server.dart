import 'dart:async';

import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';
import 'package:flutter_lucide/flutter_lucide.dart';
import 'package:uuid/uuid.dart';

import 'book.dart';
import 'components.dart';
import 'controller.dart';
import 'data/bills.dart';
import 'data/bridge.dart';
import 'data/loan_projection.dart';
import 'data/loans.dart';
import 'data/organizer.dart';
import 'data/overview.dart';
import 'data/reviewed.dart';
import 'data/session.dart';
import 'data/server_book.dart';

part 'server_forms.dart';
part 'resources.dart';
part 'bills.dart';
part 'loans.dart';
part 'exchange.dart';
part 'access.dart';
part 'organizer.dart';
part 'overview.dart';

const serverOrigin = String.fromEnvironment('LAJUR_API_ORIGIN');

class ServerPage extends StatefulWidget {
  final ServerSession session;
  final bool hidden;
  final BookController? local;
  const ServerPage(this.session, {super.key, required this.hidden, this.local});
  @override
  State<ServerPage> createState() => _ServerPageState();
}

class _ServerPageState extends State<ServerPage> with WidgetsBindingObserver {
  ServerSession get api => widget.session;
  ServerBook? snapshot;
  ServerBook get book => snapshot!;
  final email = TextEditingController(),
      password = TextEditingController(),
      name = TextEditingController();
  late bool hidden = widget.hidden;
  bool register = false,
      busy = false,
      authenticated = false,
      planned = false,
      ready = false;
  String notice = '', search = '';
  String? bank;
  DateTime? month;
  int offset = 0;
  bool hasNext = false;
  List<Json> rows = [], pending = [];
  BillCheck? billCheck;
  Map<String, CopyReview> copies = {};
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    run(() async {
      authenticated = await api.restore();
    });
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    stopRetries();
    email.dispose();
    name.dispose();
    password.dispose();
    api.close();
    super.dispose();
  }

  void clear() {
    stopRetries();
    snapshot = null;
    billCheck = null;
    copies = {};
    rows = [];
    pending = [];
    bank = null;
    month = null;
    search = '';
    offset = 0;
    planned = false;
    authenticated = false;
    ready = false;
    hidden = widget.hidden;
  }

  String explain(Object e) => switch (e) {
    Refusal(status: 401) => 'Periksa email dan sandi atau masuk ulang.',
    Refusal(status: 403) => 'Akses ditolak. Periksa izin akun.',
    Refusal(status: 409) =>
      'Saldo atau data berubah. Periksa jurnal sebelum mencoba lagi.',
    Refusal(status: 422) => 'Periksa kembali isian dan mata uang IDR.',
    Refusal(status: 429) => 'Tunggu sebentar sebelum mencoba lagi.',
    _ => 'Belum dapat memastikan hasil. Muat ulang sebelum mencoba lagi.',
  };
  // An async picker can finish after a network wait. Keep its parent page
  // locked until all sheets are closed so the user cannot switch sessions
  // underneath a pending action.
  bool picking = false;
  Future<void> pick(Future<void> Function() task) async {
    if (picking || busy || hidden || !authenticated || !ready) return;
    setState(() => picking = true);
    try {
      await task();
    } catch (e) {
      if (mounted) await run(() => Future.error(e));
    } finally {
      if (mounted) setState(() => picking = false);
    }
  }

  void warn(String text) => setState(() => notice = text);
  Future<void> run(Future<void> Function() task) async {
    if (busy || !mounted) return;
    if (_timer != null) stopRetries();
    setState(() {
      busy = true;
      notice = '';
      ready = false;
    });
    try {
      try {
        await task();
      } catch (e) {
        if (e is Refusal && e.status == 401) rethrow;
        notice = explain(e);
      }
      if (authenticated && mounted) {
        pending = await api.queue.pending();
        billCheck = await BillCheck.pending(api);
        final fresh = await ServerBook.load(api);
        if (!fresh.usable.any((a) => a['id'] == bank)) bank = null;
        final data = await fresh.journal(
          planned: planned,
          bank: bank,
          search: search,
          month: month,
          offset: offset,
        );
        snapshot = fresh;
        rows = data
            .where(
              (row) => fresh.accounts.any((a) => a['id'] == row['accountId']),
            )
            .toList();
        copies = planned ? {} : await bridge?.compare(rows) ?? {};
        hasNext = data.length == pageSize;
        ready = true;
      }
    } catch (e) {
      notice = explain(e);
      if (e is Refusal && e.status == 401) {
        clear();
        try {
          await api.forget();
        } catch (_) {
          notice = 'Sesi perangkat belum dapat dihapus.';
        }
      }
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  Future<void> reload() => run(() async {});
  Future<void> login() => run(() async {
    await api.login(
      email.text,
      password.text,
      name: register ? name.text.trim() : null,
    );
    authenticated = true;
    if (mounted) {
      password.clear();
      email.clear();
      name.clear();
    }
  });
  Future<void> logout() => run(() async {
    clear();
    try {
      await api.logout();
    } catch (_) {
      notice = 'Periksa pencabutan sesi di server dan penyimpanan perangkat.';
    }
  });
  // Consent is limited to this visible screen and a single durable command.
  Timer? _timer;
  static const _delays = [3, 8, 20];
  int _generation = 0;
  int _attempt = 0;
  void stopRetries() {
    _generation++;
    _timer?.cancel();
    _timer = null;
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state != AppLifecycleState.resumed && mounted) {
      setState(stopRetries);
    }
  }

  void retryLater(String key, int generation, int attempt) {
    if (!mounted ||
        generation != _generation ||
        !authenticated ||
        hidden ||
        attempt >= _delays.length) {
      return;
    }
    setState(() {
      _attempt = attempt;
      _timer = Timer(Duration(seconds: _delays[attempt]), () async {
        if (!mounted || generation != _generation) return;
        setState(() => _timer = null);
        if (!authenticated ||
            hidden ||
            busy ||
            picking ||
            ModalRoute.of(context)?.isCurrent != true) {
          return;
        }
        var retry = false;
        await run(() async {
          try {
            final store = widget.local?.workspace.store;
            final scope = api.owner.scope;
            await api.queue.drain(
              api.exchange,
              retryKey: key,
              link: store == null
                  ? null
                  : (id, remote) => store.confirm(scope, id, remote),
            );
            notice = 'Bukti diterima dari server.';
          } on Refusal catch (e) {
            retry = const {0, 408, 503, 504}.contains(e.status);
            rethrow;
          }
        });
        if (retry && pending.length == 1 && pending.single['key'] == key) {
          retryLater(key, generation, attempt + 1);
        }
      });
    });
  }

  Widget retryControls() => Column(
    children: [
      txt(
        _timer == null
            ? 'Kirim ulang perintah yang sudah disetujui saat layar ini terbuka. Berhenti jika terjadi konflik.'
            : 'Percobaan ${_attempt + 1} dari 3 dijadwalkan. Menutup layar menghentikan jadwal.',
        12,
        muted,
      ),
      TextButton(
        onPressed: () {
          if (_timer != null) {
            setState(stopRetries);
          } else {
            retryLater(pending.single['key'], _generation, 0);
          }
        },
        child: Text(
          _timer == null ? 'Coba otomatis hingga 3 kali' : 'Hentikan percobaan',
        ),
      ),
    ],
  );

  Future<void> sync(bool cancel) async {
    setState(stopRetries);
    final cmd = pending.first;
    if (cancel &&
        !await _review(context, 'Batalkan perintah?', [
          txt('Jika server sudah mencatatnya, transaksi tetap ada di jurnal.'),
        ], action: 'Periksa dan batalkan')) {
      return;
    }
    await run(() async {
      if (cancel) await api.queue.requestCancellation(cmd['key']);
      final result = bridge == null
          ? await api.queue.drain(api.exchange)
          : await bridge!.deliver();
      notice = result.contains('cancelled')
          ? 'Pembatalan dikonfirmasi.'
          : 'Sudah tercatat di server.';
    });
  }

  Future<void> filters() async {
    final fields = await _form(context, 'Telusuri jurnal', {
      'text': _Field('Catatan atau nominal', initial: search, optional: true),
      'bank': _Field(
        'Rekening',
        choices: {'all': 'Semua', ...sources},
        initial: bank ?? 'all',
      ),
      'month': _Field(
        'Bulan (YYYY-MM)',
        initial: month == null ? '' : dayOf(month!).substring(0, 7),
        optional: true,
      ),
    }, submit: 'Terapkan');
    if (fields == null || !mounted) return;
    final raw = fields['month']!;
    final d = DateTime.tryParse('$raw-01T00:00Z');
    if (raw.isNotEmpty && (d == null || dayOf(d).substring(0, 7) != raw)) {
      return warn('Periksa bulan.');
    }
    await run(() async {
      search = fields['text']!;
      bank = fields['bank'] == 'all' ? null : fields['bank'];
      month = d;
      offset = 0;
    });
  }

  String money(int n) => hidden ? '••••••' : rp(n);
  List<Widget> signIn() => [
    gap(20),
    txt(register ? 'Buat akun uji' : 'Masuk ke buku server', 23, white, 670),
    gap(8),
    txt(
      '${api.origin.host} · Data sintetis saja. Buku lokal tetap terpisah. Akun baru menggunakan IDR.',
      13,
      muted,
    ),
    gap(18),
    if (register)
      TextField(
        controller: name,
        decoration: const InputDecoration(labelText: 'Nama'),
      ),
    TextField(
      controller: email,
      keyboardType: TextInputType.emailAddress,
      decoration: const InputDecoration(labelText: 'Email'),
    ),
    TextField(
      controller: password,
      obscureText: true,
      enableSuggestions: false,
      autocorrect: false,
      decoration: const InputDecoration(labelText: 'Kata sandi'),
    ),
    gap(20),
    LajurAction(register ? 'Daftar' : 'Masuk', busy ? null : login),
    TextButton(
      onPressed: () => setState(() {
        register = !register;
        password.clear();
      }),
      child: Text(register ? 'Sudah punya akun' : 'Buat akun uji'),
    ),
  ];
  Future<void> exportPage() async {
    final choice = await options(context, 'Ekspor halaman jurnal', [
      'Waktu, rekening dan rupiah',
      'Sertakan catatan',
    ], -1);
    if (!mounted || choice == null || hidden) return;
    final csv = journalCsv(rows, book.zone, sources, notes: choice == 1);
    if (!await _review(context, 'Salin ${rows.length} baris?', [
          txt(
            'Hanya halaman dan filter aktif. Aplikasi lain mungkin bisa membaca papan klip.',
            13,
            muted,
          ),
          gap(12),
          txt(csv, 12),
        ], action: 'Salin CSV') ||
        !mounted ||
        hidden) {
      return;
    }
    try {
      await Clipboard.setData(ClipboardData(text: csv));
      if (mounted) warn('CSV disalin ke papan klip.');
    } catch (_) {
      if (mounted) warn('Tidak bisa menyalin CSV.');
    }
  }

  List<Widget> content() => [
    if (!hidden && billCheck != null) ...[
      txt('Hasil tagihan belum diperiksa', 15, lemon, 650),
      txt(
        'Periksa periode sebelumnya sebelum membayar atau melewati tagihan lain.',
        13,
        muted,
      ),
      TextButton(
        onPressed: () => pick(checkBill),
        child: const Text('Periksa hasil tagihan'),
      ),
    ],
    group([
      gap(12),
      txt('Saldo rekening · ${zones[book.zone]}', 12, muted),
      figure(money(book.total), 26),
      gap(12),
      for (final a in book.accounts)
        info(a['name'], money(rupiah(a['currentBalance']))),
      if (!hidden && pending.isEmpty)
        TextButton(
          onPressed: () => pick(showOverview),
          child: const Text('Ringkasan server'),
        ),
      if (!hidden && pending.isEmpty)
        TextButton(onPressed: addAccount, child: const Text('Tambah rekening')),
    ]),
    if (!hidden && pending.isEmpty)
      TextButton(
        onPressed: () => pick(access),
        child: const Text("Rekening dan akses"),
      ),
    gap(14),
    if (pending.isNotEmpty)
      group([
        gap(12),
        txt('Menunggu bukti · ${pending.length} perintah', 15, white, 650),
        txt(
          'Saldo berasal dari server. Perintah tertunda tidak dihitung lagi.',
          12,
          muted,
        ),
        if (!hidden)
          TextButton(
            onPressed: () => sync(false),
            child: const Text('Coba lagi'),
          ),
        if (!hidden && pending.first['cancel'] != true)
          TextButton(
            onPressed: () => sync(true),
            child: const Text('Minta pembatalan'),
          ),
      ])
    else if (!hidden) ...[
      LajurAction(
        sources.isEmpty ? 'Buat rekening' : 'Catat di server',
        () => compose(),
      ),
      if (bridge != null && sources.isNotEmpty)
        TextButton(
          onPressed: () => pick(sendLocal),
          child: const Text('Kirim dari buku lokal'),
        ),
      TextButton(
        onPressed: () => pick(resources),
        child: const Text('Rencana, aset dan pengaturan'),
      ),
    ],
    gap(14),
    Row(
      children: [
        for (final plan in [false, true])
          Expanded(
            child: ChoiceChip(
              label: Text(plan ? 'Rencana' : 'Jurnal'),
              selected: planned == plan,
              onSelected: (_) => run(() async {
                planned = plan;
                offset = 0;
              }),
            ),
          ),
        IconButton(
          tooltip: 'Cari dan filter',
          onPressed: hidden ? null : filters,
          icon: const Icon(LucideIcons.search),
        ),
      ],
    ),
    if (search.isNotEmpty || bank != null || month != null)
      TextButton(
        onPressed: () => run(() async {
          search = '';
          bank = null;
          month = null;
          offset = 0;
        }),
        child: const Text('Hapus filter'),
      ),
    if (!hidden && !planned && rows.isNotEmpty)
      TextButton(
        onPressed: exportPage,
        child: const Text('Ekspor halaman CSV'),
      ),
    if (rows.isEmpty) const Center(child: Text('Tidak ada catatan')),
    for (final row in rows)
      ListTile(
        contentPadding: EdgeInsets.zero,
        title: txt(
          row['note'] == null || row['note'] == ''
              ? (row['transactionType'] == 'expense'
                    ? 'Pengeluaran'
                    : 'Pemasukan')
              : row['note'],
        ),
        subtitle: txt(
          "${dateLabel(localTime(DateTime.parse(row['time']), book.zone))} · ${sources[row['accountId']] ?? 'Rekening terkait'}${hidden ? '' : copyLabel(copies[row['id']])}",
          12,
          muted,
        ),
        trailing: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 124),
          child: figure(
            money(
              rupiah(row['amount']) *
                  (row['transactionType'] == 'expense' ? -1 : 1),
            ),
            14,
            row['transactionType'] == 'expense' ? white : mint,
          ),
        ),
        onTap: hidden ? null : () => pick(() => detail(row)),
      ),
    Row(
      mainAxisAlignment: MainAxisAlignment.spaceBetween,
      children: [
        if (offset > 0)
          TextButton(
            onPressed: () => run(() async {
              offset -= pageSize;
            }),
            child: const Text('Sebelumnya'),
          ),
        txt('Hal. ${1 + offset ~/ pageSize}', 12, muted),
        if (hasNext)
          TextButton(
            onPressed: () => run(() async {
              offset += pageSize;
            }),
            child: const Text('Berikutnya'),
          ),
      ],
    ),
  ];
  @override
  Widget build(BuildContext context) => PopScope(
    canPop: !busy && !picking,
    child: Scaffold(
      appBar: AppBar(
        title: txt('Buku server', 16),
        actions: authenticated && !busy && !picking
            ? [
                IconButton(
                  onPressed: () {
                    stopRetries();
                    if (!hidden && search.isNotEmpty) {
                      run(() async {
                        hidden = true;
                        search = '';
                        offset = 0;
                      });
                    } else {
                      setState(() => hidden = !hidden);
                    }
                  },
                  tooltip: hidden ? 'Buka nominal' : 'Samarkan nominal',
                  icon: Icon(hidden ? LucideIcons.eye_off : LucideIcons.eye),
                ),
                IconButton(
                  onPressed: reload,
                  tooltip: 'Muat ulang',
                  icon: const Icon(LucideIcons.refresh_cw),
                ),
                IconButton(
                  onPressed: logout,
                  tooltip: 'Keluar',
                  icon: const Icon(LucideIcons.log_out),
                ),
              ]
            : null,
      ),
      body: SafeArea(
        child: Center(
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 490),
            child: AbsorbPointer(
              absorbing: picking,
              child: ListView(
                padding: const EdgeInsets.all(16),
                children: [
                  if (busy)
                    const LinearProgressIndicator()
                  else ...[
                    if (picking) txt('Menunggu pilihan…', 12, muted),
                    if (notice.isNotEmpty)
                      Padding(
                        padding: const EdgeInsets.only(bottom: 16),
                        child: Semantics(
                          liveRegion: true,
                          child: txt(notice, 14, corn),
                        ),
                      ),
                    if (authenticated &&
                        !hidden &&
                        pending.length == 1 &&
                        pending.single['cancel'] != true)
                      retryControls(),
                    if (!authenticated)
                      ...signIn()
                    else if (ready)
                      ...content()
                    else
                      LajurAction('Muat ulang', reload),
                  ],
                ],
              ),
            ),
          ),
        ),
      ),
    ),
  );
}
