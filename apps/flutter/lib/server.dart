import 'dart:async';

import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';
import 'package:flutter_lucide/flutter_lucide.dart';
import 'package:uuid/uuid.dart';

import 'book.dart';
import 'book_day.dart';
import 'components.dart';
import 'controller.dart';
import 'csv_export.dart';
import 'data/bills.dart';
import 'data/bridge.dart';
import 'data/cash_comparison.dart';
import 'data/import_history.dart';
import 'data/investment_contributions.dart';
import 'data/ledger.dart';
import 'data/loan_projection.dart';
import 'data/loans.dart';
import 'data/organizer.dart';
import 'data/overview.dart';
import 'data/portfolio_comparison.dart';
import 'data/reviewed.dart';
import 'data/savings_goal.dart';
import 'data/session.dart';
import 'data/server_book.dart';
import 'data/statement.dart';
import 'data/wealth.dart';
import 'data/wealth_export.dart';
import 'data/venture.dart';

part 'server_forms.dart';
part 'resources.dart';
part 'budget_review.dart';
part 'bills.dart';
part 'server_zone.dart';
part 'loans.dart';
part 'exchange.dart';
part 'incoming.dart';
part 'outgoing.dart';
part 'match_review.dart';
part 'copy_report.dart';
part 'access.dart';
part 'recovery.dart';
part 'organizer.dart';
part 'overview.dart';
part 'wealth.dart';
part 'server_cash_comparison.dart';
part 'server_portfolio_comparison.dart';
part 'server_import_history.dart';
part 'server_contributions.dart';
part 'server_savings_goal.dart';
part 'server_vehicle.dart';
part 'server_inventory.dart';
part 'server_tracker.dart';
part 'server_duplicate_review.dart';
part 'server_payees.dart';

const serverOrigin = String.fromEnvironment('LAJUR_API_ORIGIN');

class ServerPage extends StatefulWidget {
  final ServerSession session;
  final bool hidden;
  final BookController? local;
  final ValueChanged<Map<String, int>>? onLimits;
  final DateTime Function() clock;
  const ServerPage(
    this.session, {
    super.key,
    required this.hidden,
    this.local,
    this.onLimits,
    this.clock = DateTime.now,
  });
  @override
  State<ServerPage> createState() => _ServerPageState();
}

class _ServerPageState extends State<ServerPage> with WidgetsBindingObserver {
  ServerSession get api => widget.session;
  ServerBook? snapshot;
  ServerBook get book => snapshot!;
  final _scroll = ScrollController();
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
  bool? billMatches;
  bool restoreFailed = false;
  bool get foreground =>
      WidgetsBinding.instance.lifecycleState == null ||
      WidgetsBinding.instance.lifecycleState == AppLifecycleState.resumed;
  Map<String, CopyReview> copies = {};
  CopyReport? copyReport;
  String incomingStatus = '';
  List<IncomingMatch> heldEntries = const [];
  List<ApprovedPost> outgoing = const [];
  int scanNumber = 0;
  bool scanFailed = false;
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    restoreSession();
  }

  Future<void> restoreSession() => run(() async {
    restoreFailed = false;
    try {
      authenticated = await api.restore();
    } catch (_) {
      restoreFailed = true;
      rethrow;
    }
    if (authenticated) {
      password.clear();
      email.clear();
      name.clear();
      await checkPending();
    }
  });

  bool active(int generation) =>
      mounted &&
      foreground &&
      generation == _generation &&
      authenticated &&
      !hidden &&
      ModalRoute.of(context)?.isCurrent == true;

  Future<void> checkPending() async {
    final generation = _generation;
    if (!active(generation)) return;
    final queue = api.queue;
    final scope = api.owner.scope;
    final store = widget.local?.workspace.store;
    if (store != null) await restoreDispatch(store, queue);
    final waiting = await queue.pending();
    if (waiting.isNotEmpty && waiting.first['cancel'] != true) {
      final results = await queue.checkReceipts(
        api.exchange,
        active: () => active(generation),
        link: store == null
            ? null
            : (id, remote) => store.confirm(scope, id, remote),
      );
      if (!active(generation)) return;
      notice = results.isEmpty
          ? 'Belum ada konfirmasi dari server.'
          : 'Tercatat tanpa kirim ulang.';
    }
    if (!active(generation)) return;
    final check = await BillCheck.pending(api);
    if (check != null && active(generation)) {
      final result = await check.inspect(api);
      if (active(generation)) billMatches = result.matches;
    } else if (store != null && waiting.isEmpty && active(generation)) {
      await deliverApproved(generation);
    }
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    stopRetries();
    _scroll.dispose();
    email.dispose();
    name.dispose();
    password.dispose();
    api.close();
    super.dispose();
  }

  void clear() {
    stopRetries();
    snapshot = null;
    heldEntries = const [];
    billCheck = null;
    billMatches = null;
    copies = {};
    rows = [];
    pending = [];
    outgoing = const [];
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

  void warnIncoming(String text) => setState(() => incomingStatus = text);
  void warn(String text) {
    // Quick checks can finish without run(). Keep their feedback visible
    // even when the tapped menu item was below the fold.
    if (_scroll.hasClients) _scroll.jumpTo(0);
    setState(() => notice = text);
  }

  Future<void> changeView(Future<void> Function() task) =>
      run(task, refreshLinks: false);

  Future<void> run(
    Future<void> Function() task, {
    bool refreshLinks = true,
  }) async {
    if (busy || !mounted) return;
    if (_timer != null) stopRetries();
    setState(() {
      if (refreshLinks) {
        scanNumber++;
        copyReport = null;
        incomingStatus = '';
        heldEntries = const [];
        scanFailed = false;
      }
      busy = true;
      billMatches = null;
      notice = '';
      ready = false;
    });
    var unconfirmed = false;
    var changed = false;
    try {
      try {
        await task();
      } catch (e) {
        if (e is Refusal && e.status == 401) rethrow;
        changed = e is Refusal && e.status == 409;
        unconfirmed =
            e is Refusal && const {0, 408, 503, 504}.contains(e.status);
        notice = explain(e);
      }
      if (authenticated && mounted && !hidden) {
        final store = widget.local?.workspace.store;
        if (store != null) await restoreDispatch(store, api.queue);
        outgoing = await store?.approvals(api.owner.scope) ?? const [];
        pending = await api.queue.pending();
        if (unconfirmed && pendingSubjectAction != null && !hidden) {
          notice = '';
        }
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
        if (changed &&
            pending.isNotEmpty &&
            (approvalConflict(pending.first) != null ||
                pending.first['conflict'] == true)) {
          notice = '';
        }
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
      if (mounted) {
        // A retry can finish while the journal is scrolled past the notice.
        if ((notice.isNotEmpty || pendingSubjectAction != null) &&
            _scroll.hasClients) {
          _scroll.jumpTo(0);
        }
        setState(() => busy = false);
        if (refreshLinks && ready && authenticated && !hidden) {
          unawaited(scanCopies());
        }
      }
    }
  }

  Future<void> scanCopies() async {
    final link = bridge;
    final generation = _generation;
    if (link == null || !active(generation) || pending.isNotEmpty) return;
    final scan = ++scanNumber;
    bool current() => scan == scanNumber && active(generation);
    try {
      await scanIncoming(link, current);
      if (!current()) return;
      final report = await link.scan(active: current);
      if (!current() || report == null) return;
      setState(() {
        copyReport = report;
        scanFailed = false;
      });
    } catch (error) {
      if (!current()) return;
      if (error is Refusal && error.status == 401 && !picking) {
        await run(() => Future.error(error));
        return;
      }
      setState(() {
        copyReport = null;
        scanFailed = true;
      });
    }
  }

  Future<void> reload() => run(checkPending);
  Future<void> login() => run(() async {
    try {
      await api.login(
        email.text,
        password.text,
        name: register ? name.text.trim() : null,
      );
    } on VerificationPending {
      if (!mounted) return;
      register = false;
      name.clear();
      password.clear();
      notice = 'Periksa email untuk verifikasi, lalu masuk kembali.';
      return;
    }
    authenticated = true;
    if (mounted) {
      password.clear();
      email.clear();
      name.clear();
      await checkPending();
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
    if (!mounted) return;
    if (state != AppLifecycleState.resumed) {
      setState(stopRetries);
    } else if (!busy && !picking && active(_generation)) {
      reload();
    }
  }

  void retryLater(String key, int generation, int attempt) {
    if (!active(generation) || attempt >= _delays.length) {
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
            final results = await api.queue.drain(
              api.exchange,
              active: () => active(generation),
              retryKey: key,
              link: store == null
                  ? null
                  : (id, remote) => store.confirm(scope, id, remote),
            );
            if (results.isNotEmpty) notice = 'Bukti diterima dari server.';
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

  String? get pendingSubjectAction => pending.isEmpty
      ? null
      : switch (pending.first['body']?['operation']) {
          'createBill' => 'Membuat jadwal',
          'linkBill' => 'Menautkan pengeluaran',
          'reopenBill' => 'Membuka ulang periode',
          'stopBill' => 'Menghentikan jadwal',
          'resumeBill' => 'Mengaktifkan jadwal',
          'setBillAuto' => 'Mengubah pencatatan otomatis',
          'editBill' => 'Mengubah jadwal tagihan',
          'extendBill' => 'Memperpanjang cicilan',
          'ventureInitial' => 'Mencatat investasi awal',
          'ventureValuation' => 'Mencatat valuasi',
          'ventureCash' => 'Mencatat arus investasi',
          'ventureLink' => 'Menautkan investasi ke jurnal',
          'ventureUnlink' => 'Melepas tautan investasi',
          _ => null,
        };

  Widget pendingPanel() {
    final cancelling = pending.first['cancel'] == true;
    final needsApproval = ReviewedQueue.requiresNewApproval(pending.first);
    final stamp = pending.first['body']?['approval']?['comparison']?['zone'];
    final zone = stamp is String ? zones.indexOf(stamp) : -1;
    final difference = approvalConflict(pending.first);
    final conflict = pending.first['conflict'] == true;
    final canRetry = !needsApproval && !conflict && difference == null;
    final operation = pending.first['body']['operation'];
    final investment = operation is String && operation.startsWith('venture');
    final subjectName =
        pending.first['subjectName'] ??
        pending.first['scheduleName'] ??
        (pendingSubjectAction != null
            ? pending.first['body']['payload']['name']
            : null);
    return group([
      gap(10),
      Row(
        children: [
          Icon(
            cancelling ? LucideIcons.undo_2 : LucideIcons.clock_3,
            color: lemon,
            size: 20,
          ),
          const SizedBox(width: 10),
          Expanded(
            child: Semantics(
              liveRegion: true,
              child: txt(
                cancelling
                    ? 'Pembatalan tertunda'
                    : conflict && difference == null
                    ? 'Pengiriman ditahan'
                    : difference != null
                    ? 'Periksa perubahan'
                    : 'Menunggu bukti',
                17,
                white,
                650,
              ),
            ),
          ),
        ],
      ),
      gap(8),
      if (pending.first['approvedName'] case final String destination) ...[
        gap(8),
        txt(pending.first['body']['payload']['note'], 15),
        figure(
          rp(
            rupiah(pending.first['body']['payload']['amount']) *
                (pending.first['body']['payload']['transactionType'] ==
                        'expense'
                    ? -1
                    : 1),
          ),
          23,
        ),
        gap(12),
        group(
          [
            if (zone >= 0)
              info(
                'Tanggal',
                '${dateLabel(localTime(DateTime.parse(pending.first['body']['payload']['time']), zone))} · $stamp',
                inset: 7,
              ),
            info('Tujuan awal', destination, inset: 7),
            if (pending.first['body']['approval']?['categoryName']
                case final String category)
              info('Kategori awal', category, inset: 7),
            if (difference != null && !cancelling) ...[
              if (difference.prior case final prior?)
                info('Saldo acuan', rp(prior), inset: 7),
              info(difference.label, difference.value, inset: 7, ink: lemon),
            ],
          ],
          color: raised,
          pad: 12,
        ),
        gap(12),
      ],
      if (const {
        'linkPrincipal',
        'unlinkPrincipal',
      }.contains(pending.first['body']?['operation'])) ...[
        txt(
          pending.first['body']['operation'] == 'linkPrincipal'
              ? 'Menautkan pokok'
              : 'Melepas tautan pokok',
          14,
          white,
          620,
        ),
        info('Pinjaman', pending.first['body']['payload']['loanName']),
        info(
          'Pokok',
          rp(rupiah(pending.first['body']['payload']['principal'])),
        ),
        gap(8),
      ],
      if (pendingSubjectAction case final title?) ...[
        txt(title, 13, muted),
        if (subjectName is String) txt(subjectName, 16, white, 620),
        if (const {
          'linkBill',
          'reopenBill',
        }.contains(pending.first['body']['operation']))
          info(
            'Jatuh tempo',
            _billDate(pending.first['body']['payload']['due']),
            inset: 6,
          ),
        gap(8),
        txt(
          cancelling
              ? 'Perubahan yang sudah tersimpan tetap berlaku.'
              : conflict
              ? investment
                    ? 'Investasi berubah. Periksa bukti, lalu minta pembatalan sebelum meninjau ulang.'
                    : 'Periode atau jurnal berubah. Periksa bukti, lalu minta pembatalan sebelum memilih ulang.'
              : 'Pemeriksaan tidak mengirim ulang perintah.',
          14,
          muted,
        ),
      ] else if (needsApproval && !cancelling)
        txt(
          'Antrean ini perlu diperiksa ulang. Jika belum tercatat, minta pembatalan lalu tinjau kembali transaksi lokal.',
          14,
          lemon,
        )
      else if (difference != null && !cancelling)
        txt(
          'Periksa apakah transaksi sudah tercatat sebelum meminta pembatalan.',
          14,
          muted,
        )
      else if (conflict && !cancelling)
        txt(
          'Periksa bukti dulu. Jika belum tercatat, minta pembatalan lalu bandingkan transaksi mirip.',
          14,
          muted,
        )
      else
        txt(
          cancelling
              ? 'Jika sudah tercatat, transaksi tetap ada di jurnal.'
              : 'Periksa ${pending.length} perintah di server tanpa mengirim ulang.',
          14,
          muted,
        ),
      gap(14),
      if (!cancelling) LajurAction('Periksa bukti', reload),
      if (cancelling) LajurAction('Lanjutkan pembatalan', () => sync(false)),
      if (!cancelling && ready)
        Wrap(
          alignment: WrapAlignment.spaceEvenly,
          children: [
            if (canRetry)
              TextButton(
                onPressed: () => sync(false),
                child: const Text('Kirim ulang'),
              ),
            TextButton(
              onPressed: () => sync(true),
              child: const Text('Minta pembatalan'),
            ),
          ],
        ),
      if (canRetry && !cancelling && pending.length == 1) ...[
        gap(8),
        retryControls(),
      ],
      gap(6),
    ]);
  }

  Widget retryControls() => Column(
    children: [
      txt(
        _timer == null
            ? 'Mode otomatis memeriksa bukti sebelum mengirim ulang. Berhenti saat layar ditutup.'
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
          txt(
            pendingSubjectAction == null
                ? 'Jika server sudah mencatatnya, transaksi tetap ada di jurnal.'
                : 'Perubahan yang sudah diterima server tetap berlaku.',
          ),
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
          : 'Perintah dikonfirmasi server.';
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
    await changeView(() async {
      search = fields['text']!;
      bank = fields['bank'] == 'all' ? null : fields['bank'];
      month = d;
      offset = 0;
    });
  }

  void togglePrivacy() {
    stopRetries();
    setState(() {
      hidden = !hidden;
      if (hidden) {
        notice = '';
        search = '';
        offset = 0;
        scanNumber++;
        copyReport = null;
        heldEntries = const [];
        incomingStatus = '';
        copies = {};
        rows = [];
        ready = false;
      }
    });
    if (!hidden) reload();
  }

  String money(int cents) => hidden ? '••••••' : reportRupiah(cents);
  List<Widget> signIn() => [
    if (restoreFailed)
      TextButton(
        onPressed: restoreSession,
        child: const Text('Coba pulihkan sesi'),
      ),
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
    if (!register)
      TextButton(
        onPressed: busy ? null : recoverAccess,
        child: const Text('Lupa sandi atau perlu verifikasi?'),
      ),
    TextButton(
      onPressed: () => setState(() {
        register = !register;
        password.clear();
      }),
      child: Text(register ? 'Sudah punya akun' : 'Buat akun uji'),
    ),
  ];
  Future<void> exportPage({bool all = false}) async {
    final generation = _generation;
    final source = book;
    final choice = await options(
      context,
      all ? 'Ekspor hasil filter' : 'Ekspor halaman jurnal',
      ['Waktu, rekening dan rupiah', 'Sertakan catatan'],
      -1,
    );
    if (!mounted || choice == null || !active(generation)) return;
    final notes = choice == 1;
    final items = all
        ? await source.journalExport(
            search: search,
            bank: bank,
            month: month,
            notes: notes,
          )
        : rows;
    if (!mounted || !active(generation)) return;
    if (items.isEmpty) {
      return warn('Belum ada mutasi yang cocok untuk diekspor.');
    }
    final csv = journalCsv(items, source.zone, sources, notes: notes);
    final destination = await sheet<CsvDestination>(
      context,
      'Ekspor ${items.length} baris',
      (c) => [
        group([
          txt(all ? 'Semua hasil filter' : 'Halaman jurnal', 14, white, 650),
          info('Zona waktu', zones[source.zone], inset: 6),
          info('Catatan', notes ? 'Disertakan' : 'Dikecualikan', inset: 6),
        ], color: raised),
        gap(12),
        if (all) txt('Mutasi buatan Anda pada rekening IDR aktif.', 13, muted),
        gap(6),
        group(
          [
            SingleChildScrollView(
              scrollDirection: Axis.horizontal,
              child: Text(
                journalCsv(
                  items.take(4).toList(),
                  source.zone,
                  sources,
                  notes: notes,
                ),
                style: face(12),
              ),
            ),
          ],
          color: raised,
          pad: 12,
        ),
        if (items.length > 4)
          txt('Cuplikan 4 dari ${items.length} baris.', 12, muted),
        gap(12),
        txt('Aplikasi lain dapat membaca papan klip.', 12, muted),
        gap(12),
        ...csvDestinations(c),
      ],
    );
    if (!mounted || !active(generation) || destination == null) return;
    try {
      final message = await saveCsv(csv, CsvName.server, destination);
      if (mounted && message != null) warn(message);
    } catch (_) {
      if (mounted) warn('Ekspor CSV belum berhasil.');
    }
  }

  Widget menuRow(String label, IconData icon, VoidCallback action) => button(
    label,
    action,
    Row(
      children: [
        Icon(icon, color: corn, size: 19),
        const SizedBox(width: 12),
        Expanded(child: txt(label, 14, white, 560)),
        const Icon(LucideIcons.chevron_right, size: 17, color: muted),
      ],
    ),
  );

  Widget journalTab(bool plan) {
    final label = plan ? 'Rencana' : 'Jurnal';
    final selected = planned == plan;
    return Expanded(
      child: button(
        label,
        () {
          if (!selected) {
            changeView(() async {
              planned = plan;
              offset = 0;
            });
          }
        },
        AnimatedContainer(
          duration: timing(context, 180),
          alignment: Alignment.center,
          constraints: const BoxConstraints(minHeight: 38),
          decoration: fill(selected ? white : Colors.transparent, 24),
          child: Row(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              if (selected) ...[
                const Icon(LucideIcons.check, size: 16, color: bg),
                const SizedBox(width: 5),
              ],
              Flexible(child: txt(label, 14, selected ? bg : muted, 620)),
            ],
          ),
        ),
        selected: selected,
      ),
    );
  }

  List<Widget> content() => [
    if (!hidden && billCheck != null) ...[
      txt(
        switch (billMatches) {
          true => 'Bukti tagihan cocok',
          false => 'Bukti tagihan belum cocok',
          null => 'Hasil tagihan belum diperiksa',
        },
        15,
        billMatches == true ? white : lemon,
        650,
      ),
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
      if (!hidden && pending.isEmpty && billCheck == null) ...[
        gap(6),
        Row(
          children: [
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  txt('Saldo rekening', 14, muted, 600),
                  if (money(book.totalCents).length <= 9) ...[
                    gap(3),
                    figure(money(book.totalCents), 26),
                  ],
                ],
              ),
            ),
            gap(6),
            zoneButton(),
          ],
        ),
        if (money(book.totalCents).length > 9)
          figure(money(book.totalCents), 26),
      ] else ...[
        gap(12),
        txt('Saldo rekening · ${zones[book.zone]}', 13, muted),
        figure(money(book.totalCents), 26),
      ],
      gap(12),
      for (final a in book.accounts)
        info(a['name'], money(reportCents(a['currentBalance']))),
      if (!hidden && pending.isEmpty)
        Row(
          children: [
            Expanded(
              child: TextButton(
                style: TextButton.styleFrom(
                  backgroundColor: white,
                  foregroundColor: bg,
                  minimumSize: const Size(0, 48),
                  padding: const EdgeInsets.symmetric(horizontal: 4),
                ),
                onPressed: () => pick(showOverview),
                child: const Text(
                  'Ringkasan server',
                  textAlign: TextAlign.center,
                  style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600),
                ),
              ),
            ),
            const SizedBox(width: 8),
            Expanded(
              child: TextButton(
                style: TextButton.styleFrom(
                  backgroundColor: raised,
                  foregroundColor: white,
                  minimumSize: const Size(0, 48),
                  padding: const EdgeInsets.symmetric(horizontal: 4),
                ),
                onPressed: addAccount,
                child: const Text(
                  'Tambah rekening',
                  textAlign: TextAlign.center,
                  style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600),
                ),
              ),
            ),
          ],
        ),
      gap(8),
    ]),
    if (pending.isEmpty && !hidden) ...[
      gap(10),
      LajurAction(
        sources.isEmpty ? 'Buat rekening' : 'Catat di server',
        () => compose(),
      ),
      gap(10),
      group([
        if (outgoing.isNotEmpty)
          menuRow(
            'Pengiriman lokal · ${outgoing.length}',
            LucideIcons.arrow_up_right,
            () => pick(remainingPosts),
          ),
        if (heldEntries.isNotEmpty)
          menuRow(
            'Periksa ${heldEntries.length} transaksi mirip',
            LucideIcons.arrow_left_right,
            () => pick(reviewHeld),
          ),
        if (copyReport case final report? when report.total > 0)
          reportRow(report),
        if (scanFailed)
          menuRow('Cek ulang salinan', LucideIcons.refresh_cw, reload),
        menuRow('Rekening dan akses', LucideIcons.wallet, () => pick(access)),
        if (bridge != null) ...[
          menuRow(
            'Salin otomatis',
            LucideIcons.arrow_down_left,
            () => pick(incomingSettings),
          ),
          if (incomingStatus.isNotEmpty)
            Padding(
              padding: const EdgeInsets.only(left: 31, bottom: 8),
              child: Semantics(
                liveRegion: true,
                child: txt(incomingStatus, 13, muted),
              ),
            ),
        ],
        if (bridge != null && sources.isNotEmpty)
          menuRow(
            'Kirim dari buku lokal',
            LucideIcons.arrow_up_right,
            () => pick(sendLocal),
          ),
        menuRow(
          'Rencana, aset dan pengaturan',
          LucideIcons.calendar_days,
          () => pick(resources),
        ),
      ]),
    ],
    gap(16),
    Row(
      children: [
        Expanded(
          child: Container(
            padding: const EdgeInsets.symmetric(horizontal: 5),
            decoration: fill(raised, 28),
            child: Row(children: [journalTab(false), journalTab(true)]),
          ),
        ),
        const SizedBox(width: 8),
        IconButton(
          tooltip: 'Cari dan filter',
          onPressed: hidden ? null : filters,
          icon: const Icon(LucideIcons.search),
        ),
      ],
    ),
    gap(10),
    if (search.isNotEmpty || bank != null || month != null)
      TextButton(
        onPressed: () => changeView(() async {
          search = '';
          bank = null;
          month = null;
          offset = 0;
        }),
        child: const Text('Hapus filter'),
      ),
    if (rows.isEmpty) const Center(child: Text('Tidak ada catatan')),
    if (rows.isNotEmpty)
      group([
        for (final row in rows)
          Material(
            color: Colors.transparent,
            child: ListTile(
              contentPadding: EdgeInsets.zero,
              title: txt(
                row['note'] == null || row['note'] == ''
                    ? (row['transactionType'] == 'expense'
                          ? 'Pengeluaran'
                          : 'Pemasukan')
                    : row['note'],
                14,
                white,
                600,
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
                    reportCents(row['amount']) *
                        (row['transactionType'] == 'expense' ? -1 : 1),
                  ),
                  14,
                  row['transactionType'] == 'expense' ? white : mint,
                ),
              ),
              onTap: hidden ? null : () => pick(() => detail(row)),
            ),
          ),
      ]),
    if (!hidden && !planned && rows.isNotEmpty)
      Wrap(
        spacing: 6,
        children: [
          TextButton(
            onPressed: exportPage,
            child: const Text('Ekspor halaman CSV'),
          ),
          TextButton(
            onPressed: () => pick(() => exportPage(all: true)),
            child: const Text('Ekspor semua hasil CSV'),
          ),
        ],
      ),
    if (offset > 0 || hasNext)
      Row(
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          if (offset > 0)
            TextButton(
              onPressed: () => changeView(() async {
                offset -= pageSize;
              }),
              child: const Text('Sebelumnya'),
            ),
          txt('Hal. ${1 + offset ~/ pageSize}', 12, muted),
          if (hasNext)
            TextButton(
              onPressed: () => changeView(() async {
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
                  onPressed: togglePrivacy,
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
                controller: _scroll,
                padding: const EdgeInsets.all(16),
                children: [
                  if (busy)
                    const LinearProgressIndicator()
                  else ...[
                    if (notice.isNotEmpty)
                      Padding(
                        padding: const EdgeInsets.only(bottom: 16),
                        child: Semantics(
                          liveRegion: true,
                          child: txt(notice, 14, corn),
                        ),
                      ),
                    if (authenticated && !hidden && pending.isNotEmpty) ...[
                      pendingPanel(),
                      gap(14),
                    ],
                    if (!authenticated)
                      ...signIn()
                    else if (hidden)
                      group([
                        gap(14),
                        const Icon(LucideIcons.eye_off, size: 26, color: muted),
                        gap(12),
                        Center(child: txt('Buku disamarkan', 17, white, 630)),
                        gap(8),
                        Text(
                          'Saldo, rekening dan transaksi tersembunyi. Salin otomatis dijeda.',
                          textAlign: TextAlign.center,
                          style: face(14, c: muted),
                        ),
                        gap(16),
                        TextButton(
                          style: TextButton.styleFrom(
                            minimumSize: const Size(0, 48),
                            backgroundColor: raised,
                          ),
                          onPressed: togglePrivacy,
                          child: txt('Tampilkan buku', 14, white, 610),
                        ),
                        gap(10),
                      ])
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
