import 'dart:async';
import 'dart:io';
import 'dart:math' as math;

import 'package:flutter/services.dart';
import 'package:flutter_lucide/flutter_lucide.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:path_provider/path_provider.dart';

import 'accounts.dart';
import 'book.dart';
import 'components.dart';
import 'controller.dart';
import 'data/protected.dart';
import 'data/ledger.dart';
import 'data/reviewed.dart' show DeviceVault;
import 'data/session.dart';
import 'pipit.dart';
import 'planner.dart';
import 'portfolio.dart';
import 'journal_actions.dart';
import 'server.dart';
import 'insights.dart';
import 'loan_simulation.dart';

export 'components.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await StudioArt.load();
  await SystemChrome.setEnabledSystemUIMode(SystemUiMode.edgeToEdge);
  SystemChrome.setSystemUIOverlayStyle(
    const SystemUiOverlayStyle(
      statusBarColor: Colors.transparent,
      statusBarIconBrightness: Brightness.light,
      systemNavigationBarColor: Colors.transparent,
      systemNavigationBarIconBrightness: Brightness.light,
      systemNavigationBarContrastEnforced: false,
    ),
  );
  try {
    final dir = await getApplicationSupportDirectory();
    final data = await Workspace.load(
      await openProtected(File('${dir.path}/lajur.db'), const DeviceVault()),
    );
    runApp(Lajur(data));
  } catch (_) {
    runApp(
      MaterialApp(
        home: Scaffold(
          backgroundColor: bg,
          body: SafeArea(
            child: Center(
              child: Padding(
                padding: const EdgeInsets.all(24),
                child: txt(
                  'Buku tidak dapat dibuka. Periksa ruang penyimpanan lalu buka ulang LAJUR.',
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class Lajur extends StatefulWidget {
  final Workspace workspace;
  const Lajur(this.workspace, {super.key});
  @override
  State<Lajur> createState() => _LajurState();
}

class _LajurState extends State<Lajur> {
  Workspace get workspace => widget.workspace;
  late DesignPreset? style = DesignPreset.decode(workspace.prefs['studio']);
  @override
  Widget build(BuildContext context) => ProviderScope(
    overrides: [workspaceProvider.overrideWithValue(workspace)],
    child: MaterialApp(
      debugShowCheckedModeBanner: false,
      title: 'LAJUR',
      theme: ThemeData(
        brightness: Brightness.dark,
        scaffoldBackgroundColor: bg,
        fontFamily: 'Inter',
        colorScheme: const ColorScheme.dark(primary: corn, surface: panel),
        splashFactory: InkRipple.splashFactory,
      ),
      builder: (context, child) => DesignScope(preset: style, child: child!),
      home: LedgerShell(onDesign: (value) => setState(() => style = value)),
    ),
  );
}

class LedgerShell extends ConsumerStatefulWidget {
  final ValueChanged<DesignPreset?> onDesign;
  const LedgerShell({super.key, required this.onDesign});
  @override
  ConsumerState<LedgerShell> createState() => _LedgerShellState();
}

class _LedgerShellState extends ConsumerState<LedgerShell> {
  late Book book;
  List<String> get banks => book.banks;
  BookController get controller => ref.read(bookProvider.notifier);
  late final AppLifecycleListener lifecycle;
  Timer? rollover;
  bool glassOn = true;
  @override
  void initState() {
    super.initState();
    final w = ref.read(workspaceProvider);
    final p = w.prefs;
    bank = (p['bank'] ?? 0).clamp(
      0,
      math.max(0, w.initial.accounts.length - 1),
    );
    private = p['private'] == 1;
    layout = TileKind.decode(
      p['layout'] ??
          (p['first'] == 1
              ? 132
              : p['wallet'] == 0
              ? 23
              : null),
    );
    limits.addAll(p);
    showPipit = p['pipit'] != 0;
    glassOn = p['glass'] != 0;
    lifecycle = AppLifecycleListener(onResume: refreshClock);
    if (w.store != null) schedule();
  }

  void schedule() {
    rollover?.cancel();
    final now = DateTime.now().toUtc();
    rollover = Timer(
      DateTime.utc(now.year, now.month, now.day, now.hour + 1).difference(now),
      refreshClock,
    );
  }

  void refreshClock() {
    if (!mounted) return;
    controller.resume();
    if (ref.read(workspaceProvider).store != null) schedule();
  }

  Future<void> pref(String key, int value) async {
    try {
      await controller.setPref(key, value);
    } catch (_) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('Pengaturan belum tersimpan.')),
        );
      }
    }
  }

  void persist() {
    for (final e in {
      'private': private,

      'pipit': showPipit,
      'glass': glassOn,
    }.entries) {
      pref(e.key, e.value ? 1 : 0);
    }
  }

  Future<void> createAccount() async {
    final i = await sheet<int>(
      context,
      'Tambah rekening',
      (c) => [NewAccount(book, controller.add)],
    );
    if (i != null && mounted) choose(i);
  }

  Future<void> editAccount() async {
    final i = bank;
    await sheet<int>(
      context,
      'Ubah nama dan kartu',
      (c) => [
        NewAccount(book, (a) => controller.updateAccount(i, a), editing: i),
      ],
    );
  }

  int saved = 0, event = 0;
  Cue cue = Cue.peek;
  bool showPipit = true;
  final pages = PageController();
  final scrolls = List.generate(4, (_) => ScrollController());
  bool below = false;
  final taps = Stopwatch()..start();
  int lastTab = -1, lastTime = -1000;
  void dockTap(int i) {
    final now = taps.elapsedMilliseconds;
    final scroll = scrolls[i];
    if (i == tab &&
        i == lastTab &&
        now - lastTime <= 300 &&
        scroll.hasClients) {
      if (MediaQuery.disableAnimationsOf(context)) {
        scroll.jumpTo(0);
      } else {
        scroll.animateTo(0, duration: quick, curve: Curves.easeOutCubic);
      }
    }
    lastTime = now;
    lastTab = i;
    go(i);
  }

  int tab = 0, bank = 0, month = today;
  bool private = false;
  late List<TileKind> layout;
  final limits = <String, int>{};
  String get budgetKey => limitKey(book.start(month));
  Widget budget() {
    final cap = limits[budgetKey] ?? 0;
    final spent = book.flow(month).$2;
    final left = cap - spent;
    return group([
      Row(
        children: [
          Expanded(child: txt('Anggaran', 15, white, 630)),
          if (!private)
            button(
              'Atur anggaran',
              changeLimit,
              txt(cap == 0 ? 'Atur batas' : 'Ubah', 13, corn, 620),
              id: 'limit',
            ),
        ],
      ),
      txt(book.period(month), 12, muted),
      gap(8),
      if (!private && cap > 0) ...[
        figure(rp(left.abs()), 20, left >= 0 ? mint : red),
        gap(3),
        txt(
          left >= 0 ? 'Tersisa dari ${rp(cap)}' : 'Melebihi batas ${rp(cap)}',
          13,
          muted,
        ),
        gap(10),
        LinearProgressIndicator(
          value: (spent / cap).clamp(0, 1),
          backgroundColor: raised,
          color: left >= 0 ? mint : red,
          minHeight: 10,
          borderRadius: BorderRadius.circular(8),
        ),
      ] else
        txt(private ? '••••••' : 'Belum ada batas pengeluaran', 14),
      gap(12),
    ]);
  }

  Future<void> changeLimit() async {
    final key = budgetKey;
    String digits = (limits[key] ?? 0).toString();
    final result = await sheet<int>(
      context,
      'Anggaran ${book.period(month)}',
      (c) => [
        TextFormField(
          initialValue: digits,
          key: const ValueKey('budget-input'),
          keyboardType: TextInputType.number,
          inputFormatters: [
            FilteringTextInputFormatter.digitsOnly,
            LengthLimitingTextInputFormatter(12),
          ],
          onChanged: (v) => digits = v,
          style: face(18),
          decoration: const InputDecoration(
            prefixText: 'Rp ',
            labelText: 'Batas pengeluaran',
          ),
        ),
        gap(12),
        txt('Isi 0 untuk melepas batas bulan ini.', 13, muted),
        gap(16),
        primary('Simpan batas', () {
          if (digits.isNotEmpty) Navigator.pop(c, int.parse(digits));
        }),
      ],
    );
    if (!mounted || result == null) return;
    try {
      await controller.setPref(key, result);
      if (mounted) setState(() => limits[key] = result);
    } catch (_) {
      if (mounted) {
        ScaffoldMessenger.of(
          context,
        ).showSnackBar(const SnackBar(content: Text('Batas belum tersimpan.')));
      }
    }
  }

  @override
  void dispose() {
    lifecycle.dispose();
    rollover?.cancel();
    for (final scroll in scrolls) {
      scroll.dispose();
    }
    pages.dispose();
    super.dispose();
  }

  void go(int i) {
    if (i == tab) return;
    setState(() => tab = i);
    if (!pages.hasClients) return;
    if (MediaQuery.disableAnimationsOf(context)) {
      pages.jumpToPage(i);
    } else {
      final far = (pages.page! - i).abs() > 1.1;
      pages.animateToPage(
        i,
        duration: far ? const Duration(milliseconds: 340) : quick,
        curve: far ? Curves.easeInOutCubic : Curves.easeOutCubic,
      );
    }
  }

  void choose(int i) => setState(() {
    bank = i;
    pref("bank", i);
    cue = Cue.switchCard;
    event++;
  });
  void selectMonth(int i) => setState(() => month = i);
  String show(int value) => private ? '••••••' : rp(value);
  Future<({List<SendTarget> options, String actor})?> _sendOptions() async {
    final store = controller.workspace.store;
    if (serverOrigin.isEmpty || store == null || private) return null;
    try {
      final session = ServerSession(
        Uri.parse(serverOrigin),
        const DeviceVault(),
      );
      try {
        final owner = await session.cachedOwner();
        if (owner == null) return null;
        return (
          options: await store.targets(owner.scope),
          actor: '${owner.origin.host} · pengguna ${owner.actor}',
        );
      } finally {
        session.close();
      }
    } catch (_) {
      // Failure to read cached permissions must not prevent a local entry.
      return null;
    }
  }

  bool openingEntry = false;
  Future<void> compose() async {
    if (private) {
      await sheet<void>(
        context,
        'Privasi aktif',
        (c) => [
          txt(
            'Tampilkan saldo untuk memeriksa nominal transaksi ini.',
            13,
            muted,
          ),
          gap(16),
          primary('Tampilkan saldo', () {
            setState(() => private = false);
            persist();
            Navigator.pop(c);
          }),
        ],
      );
      return;
    }
    if (book.accounts.isEmpty) {
      await createAccount();
      return;
    }
    if (openingEntry) return;
    openingEntry = true;
    final targets = await _sendOptions();
    openingEntry = false;
    if (!mounted || private || ModalRoute.of(context)?.isCurrent != true) {
      return;
    }
    final result = await showModalBottomSheet<Line>(
      context: context,
      useSafeArea: true,
      isScrollControlled: true,
      backgroundColor: Colors.transparent,
      enableDrag: false,
      isDismissible: false,
      builder: (_) => EntrySheet(
        book: book.refresh(ref.read(workspaceProvider).clock()),
        submit: controller.post,
        targets: targets?.options ?? const [],
        serverActor: targets?.actor,
        approve: (line, target) async {
          final now = await _sendOptions();
          if (!mounted ||
              now == null ||
              !now.options.any(
                (t) => t.scope == target.scope && t.revision == target.revision,
              )) {
            throw StateError('Periksa kembali tujuan');
          }
          await controller.postApproved(line, target);
        },
        initialBank: bank,
        showPipit: showPipit,
      ),
    );
    if (result != null && mounted) {
      setState(() {
        pref("bank", result.bank);
        saved++;
        event++;
        cue = Cue.saved;
        bank = result.bank;
        final date = book.local(result.at);
        final offset =
            (date.year - book.current.year) * 12 +
            date.month -
            book.current.month;
        month = offset >= -5 && offset <= 0 ? today + offset : today;
      });
      HapticFeedback.lightImpact();
      if (tab != 0) go(0);
    }
  }

  Future<void> settings() async {
    await sheet<void>(
      context,
      'Atur dasbor',
      (c) => [
        StatefulBuilder(
          builder: (context, refresh) {
            Widget toggle(String label, bool val, VoidCallback f) =>
                SwitchListTile(
                  contentPadding: EdgeInsets.zero,
                  title: txt(label, 14),
                  value: val,
                  activeTrackColor: blue,
                  onChanged: (_) {
                    setState(f);
                    persist();
                    refresh(() {});
                  },
                );
            return Column(
              children: [
                button(
                  'Susun widget',
                  () async {
                    final next = await sheet<List<TileKind>>(
                      context,
                      'Susun widget',
                      (_) => [LayoutEditor(layout)],
                    );
                    if (next != null && mounted) {
                      setState(() => layout = next);
                      await pref('layout', TileKind.encode(next));
                    }
                  },
                  Row(
                    children: [
                      const Icon(
                        LucideIcons.layout_grid,
                        size: 18,
                        color: corn,
                      ),
                      gap(10),
                      Expanded(child: txt('Susun widget', 14)),
                      const Icon(
                        LucideIcons.chevron_right,
                        size: 17,
                        color: muted,
                      ),
                    ],
                  ),
                  id: 'layout',
                ),
                toggle(
                  'Tampilkan Pipit',
                  showPipit,
                  () => showPipit = !showPipit,
                ),
                toggle('Kaca navigasi', glassOn, () => glassOn = !glassOn),
                toggle('Sembunyikan saldo', private, () => private = !private),
              ],
            );
          },
        ),
        if (serverOrigin.isNotEmpty)
          button(
            'Buku server',
            () {
              try {
                final session = ServerSession(
                  Uri.parse(serverOrigin),
                  const DeviceVault(),
                );
                Navigator.pop(c);
                Navigator.push(
                  context,
                  MaterialPageRoute<void>(
                    builder: (_) => ServerPage(
                      session,
                      hidden: private,
                      local: controller,
                      onLimits: (values) {
                        if (mounted) setState(() => limits.addAll(values));
                      },
                    ),
                  ),
                );
              } on FormatException catch (_) {
                ScaffoldMessenger.of(context).showSnackBar(
                  const SnackBar(content: Text('Periksa alamat server.')),
                );
              } on ArgumentError catch (_) {
                ScaffoldMessenger.of(context).showSnackBar(
                  const SnackBar(content: Text('Server memerlukan HTTPS.')),
                );
              }
            },
            info('Buku server', 'Masuk / lanjutkan'),
            id: 'server',
          ),
        if (serverOrigin.isNotEmpty && controller.workspace.store != null)
          StopIncoming(controller.workspace.store!),
        button(
          'Design Studio',
          () {
            Navigator.pop(c);
            Navigator.push(
              context,
              MaterialPageRoute<void>(
                builder: (_) => DesignStudio(
                  book,
                  hidden: private,
                  initial: DesignScope.of(context),
                  apply: (style) async {
                    await controller.setPref('studio', style?.code ?? 0);
                    if (mounted) widget.onDesign(style);
                  },
                ),
              ),
            );
          },
          info('Design Studio', 'Eksperimen'),
          id: 'studio',
        ),
        button('Zona waktu', () async {
          final zone = await options(c, 'Zona waktu', zones, book.zone);
          if (zone != null && c.mounted) {
            Navigator.pop(c);
            await pref('zone', zone);
          }
        }, info('Zona waktu', zones[book.zone])),
        gap(14),
        txt('Buku lokal · Hanya tersimpan di perangkat ini.', 12, muted),
      ],
    );
  }

  bool get heroVisible =>
      tab == 0 &&
      !below &&
      layout.first == TileKind.wallet &&
      book.accounts.isNotEmpty;
  Widget character() => Semantics(
    button: !private,
    label: private ? 'Pipit tidur' : 'Sapa Pipit',
    child: GestureDetector(
      key: const ValueKey('pipit'),
      behavior: HitTestBehavior.opaque,
      onTap: private
          ? null
          : () => setState(() {
              cue = Cue.saved;
              event++;
            }),
      child: Pipit(
        cue: private ? Cue.sleep : cue,
        event: event,
        direction: bank == 0 ? 1 : -1,
      ),
    ),
  );
  bool get compact => MediaQuery.sizeOf(context).width < 350;
  void openPlanner() {
    if (private || book.accounts.isEmpty) return;
    Navigator.push(
      context,
      MaterialPageRoute<void>(builder: (_) => PlannerPage(bank, limits)),
    );
  }

  Widget header() => ColoredBox(
    color: heroVisible ? blue : bg,
    child: Padding(
      padding: compact
          ? const EdgeInsets.fromLTRB(16, 0, 8, 0)
          : const EdgeInsets.fromLTRB(20, 7, 10, 5),
      child: Row(
        children: [
          if (tab == 0) ...[
            Transform(
              transform: Matrix4.skewX(-.38),
              child: Row(
                children: [
                  for (int i = 0; i < 2; i++)
                    Container(
                      width: 5,
                      height: 16,
                      margin: const EdgeInsets.only(right: 3),
                      decoration: fill(i == 0 ? corn : white, 1),
                    ),
                ],
              ),
            ),
            gap(7),
          ],
          Expanded(
            child: Row(
              children: [
                Flexible(
                  child: FittedBox(
                    fit: BoxFit.scaleDown,
                    child: txt(
                      tab == 0 ? 'Lajur.' : names[tab],
                      19,
                      white,
                      720,
                    ),
                  ),
                ),
                if (compact && heroVisible && showPipit)
                  SizedBox(width: 62, height: 48, child: character()),
              ],
            ),
          ),
          if (!private && book.accounts.isNotEmpty)
            button(
              'Rencana',
              openPlanner,
              Stack(
                children: [
                  disc(
                    LucideIcons.calendar_days,
                    base: heroVisible ? const Color(0xff2546bd) : raised,
                  ),
                  if (book.schedules.any((s) => s.ready(book)))
                    Positioned(
                      right: 0,
                      top: 0,
                      child: Container(
                        width: 10,
                        height: 10,
                        decoration: fill(lemon),
                      ),
                    ),
                ],
              ),
              id: 'planner',
            ),
          button(
            private ? 'Tampilkan saldo' : 'Sembunyikan saldo',
            () => setState(() {
              private = !private;
              cue = Cue.peek;
              persist();
            }),
            disc(
              private ? LucideIcons.eye_off : LucideIcons.eye,
              base: heroVisible ? const Color(0xff2546bd) : raised,
            ),
            id: 'privacy',
          ),
          button(
            'Atur dasbor',
            settings,
            disc(
              LucideIcons.sliders_horizontal,
              base: heroVisible ? const Color(0xff2546bd) : raised,
            ),
            id: 'settings',
          ),
        ],
      ),
    ),
  );
  Widget home(double inset) {
    final recent = transactions(
      book.lines.take(5),
      more: () {
        go(2);
      },
    );
    final chart = FlowCard(
      book: book,
      month: month,
      select: selectMonth,
      hidden: private,
    );
    final narrow = MediaQuery.sizeOf(context).width < 350;
    final width = narrow ? 92.0 : 108.0;
    Widget pad(Widget w) => Padding(
      padding: EdgeInsets.symmetric(horizontal: inset),
      child: w,
    );
    final wallet = Tide(
      pulse: event,
      child: Stack(
        alignment: Alignment.bottomCenter,
        children: [
          Padding(
            padding: EdgeInsets.fromLTRB(
              inset,
              0,
              inset,
              narrow && layout.first == TileKind.wallet
                  ? 12
                  : showPipit
                  ? 60
                  : 27,
            ),
            child: WalletView(
              book: book,
              bank: bank,
              select: choose,
              hidden: private,
              open: () => go(1),
            ),
          ),
          if (showPipit && (!narrow || layout.first != TileKind.wallet))
            Positioned(
              bottom: -7,
              width: width,
              height: width * 224 / 252,
              child: character(),
            ),
        ],
      ),
    );
    Widget block(TileKind t) => switch (t) {
      TileKind.wallet =>
        layout.first == t
            ? wallet
            : pad(
                ClipRRect(
                  borderRadius: BorderRadius.circular(26),
                  child: wallet,
                ),
              ),
      TileKind.flow => pad(chart),
      TileKind.latest => pad(recent),
      TileKind.breakdown => pad(Insights(book, private, month, () => go(3))),
      TileKind.budget => pad(budget()),
    };
    return NotificationListener<ScrollUpdateNotification>(
      onNotification: (n) {
        final past = n.metrics.pixels > (compact ? 98 : 165);
        if (n.depth == 0 && n.metrics.axis == Axis.vertical && past != below) {
          setState(() => below = past);
        }
        return false;
      },
      child: ListView(
        controller: scrolls[0],
        padding: const EdgeInsets.only(bottom: 94),
        children: [
          if (!layout.contains(TileKind.wallet)) ...[
            pad(
              group([
                gap(8),
                txt('Saldo gabungan', 12, muted),
                gap(4),
                figure(show(book.total), 23),
                gap(8),
              ]),
            ),
            gap(12),
          ],
          for (final t in layout) ...[
            KeyedSubtree(key: ValueKey(t), child: block(t)),
            gap(t == TileKind.wallet ? 1 : 12),
          ],
        ],
      ),
    );
  }

  Widget scrolling(int page, double inset, List<Widget> children) =>
      ListView.separated(
        controller: scrolls[page],
        padding: EdgeInsets.fromLTRB(inset, 3, inset, 94),
        itemCount: children.length,
        itemBuilder: (_, i) => children[i],
        separatorBuilder: (_, _) => gap(12),
      );
  Widget transactions(Iterable<Line> rows, {VoidCallback? more}) => group([
    Row(
      children: [
        Expanded(
          child: txt(
            more == null ? 'Transaksi' : 'Terbaru · Semua waktu',
            14,
            white,
            620,
          ),
        ),
        if (more != null)
          button(
            'Buka jurnal',
            more,
            Row(
              children: [
                txt('Lihat semua', 12, muted),
                gap(4),
                const Icon(LucideIcons.chevron_right, color: muted, size: 14),
              ],
            ),
          )
        else
          Padding(
            padding: const EdgeInsets.symmetric(vertical: 14),
            child: txt('Semua waktu', 12, muted),
          ),
      ],
    ),
    if (rows.isEmpty)
      Padding(
        padding: const EdgeInsets.only(bottom: 16),
        child: txt("Belum ada transaksi", 13, muted),
      ),
    for (final line in rows) transaction(line),
    gap(3),
  ]);
  Widget transaction(Line line, {bool reverse = false}) {
    final idx = line.category;
    final value = private
        ? '••••••'
        : reverse
        ? '+${rp(line.value.abs())}'
        : line.signed;
    return button(
      '${line.title}, ${book.date(line)}, $value',
      () => JournalActions(
        context,
        controller,
        book,
      ).details(line, value, hidden: private),
      Padding(
        padding: const EdgeInsets.symmetric(vertical: 9),
        child: Row(
          children: [
            Container(
              width: 36,
              height: 36,
              decoration: fill(tones[idx].withValues(alpha: .13), 13),
              child: Icon(symbols[idx], size: 17, color: tones[idx]),
            ),
            gap(11),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    line.title,
                    style: face(13, w: 590),
                    maxLines: 2,
                    overflow: TextOverflow.ellipsis,
                  ),
                  gap(3),
                  txt(book.date(line), 12, muted),
                ],
              ),
            ),
            gap(6),
            ConstrainedBox(
              constraints: BoxConstraints(
                maxWidth: MediaQuery.sizeOf(context).width * .34,
              ),
              child: figure(
                value,
                13,
                line.value > 0 || reverse ? mint : white,
              ),
            ),
          ],
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    book = ref.watch(bookProvider);
    final inset = MediaQuery.sizeOf(context).width < 350 ? 12.0 : 16.0;
    return Scaffold(
      body: ColoredBox(
        color: heroVisible ? blue : bg,
        child: SafeArea(
          bottom: false,
          child: ColoredBox(
            color: bg,
            child: SafeArea(
              top: false,
              child: Center(
                child: ConstrainedBox(
                  constraints: const BoxConstraints(maxWidth: 490),
                  child: Column(
                    children: [
                      header(),
                      Expanded(
                        child: Stack(
                          fit: StackFit.expand,
                          children: [
                            WorkspaceSwipe(
                              go: go,
                              tab: tab,
                              child: PageView.builder(
                                physics: const NeverScrollableScrollPhysics(),
                                controller: pages,
                                itemCount: 4,

                                itemBuilder: (_, i) => book.accounts.isEmpty
                                    ? Welcome(
                                        add: private ? compose : createAccount,
                                        pipit: showPipit,
                                        tab: i,
                                      )
                                    : switch (i) {
                                        0 => home(inset),
                                        1 => AccountsView(
                                          book: book,
                                          private: private,
                                          bank: bank,
                                          scroll: scrolls[1],
                                          inset: inset,
                                          choose: choose,
                                          createAccount: createAccount,
                                          editAccount: editAccount,
                                          transaction: transaction,
                                        ),
                                        2 => JournalView(
                                          book,
                                          private,
                                          scrolls[2],
                                          inset,
                                          transaction,
                                          tools: (rows) => JournalActions(
                                            context,
                                            controller,
                                            book,
                                          ).tools(rows),
                                        ),
                                        _ => scrolling(3, inset, [
                                          FlowCard(
                                            book: book,
                                            month: month,
                                            select: selectMonth,
                                            hidden: private,
                                          ),
                                          Categories(book, private, month),
                                          if (!private) ...[
                                            PortfolioLink(book.portfolio),
                                            Comparison(book, month),
                                            LajurAction(
                                              'Simulasi pinjaman',
                                              () => sheet<void>(
                                                context,
                                                'Simulasi pinjaman',
                                                (_) => [const LoanSimulation()],
                                              ),
                                            ),
                                            gap(12),
                                            LajurAction(
                                              'Simulasi investasi',
                                              () => sheet<void>(
                                                context,
                                                'Simulasi investasi',
                                                (_) => [const Scenario()],
                                              ),
                                            ),
                                          ],
                                        ]),
                                      },
                              ),
                            ),
                            const Positioned(
                              left: 0,
                              right: 0,
                              bottom: 0,
                              height: 90,
                              child: IgnorePointer(
                                child: DecoratedBox(
                                  decoration: BoxDecoration(
                                    gradient: LinearGradient(
                                      begin: Alignment.topCenter,
                                      end: Alignment.bottomCenter,
                                      colors: [
                                        Color(0x00101010),
                                        Color(0xd9101010),
                                        bg,
                                      ],
                                      stops: [0, .35, 1],
                                    ),
                                  ),
                                ),
                              ),
                            ),
                            Align(
                              alignment: Alignment.bottomCenter,
                              child: Dock(
                                tab,
                                dockTap,
                                compose,
                                saved,
                                glassOn: glassOn && !private,
                              ),
                            ),
                          ],
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}
