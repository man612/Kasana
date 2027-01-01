import 'package:flutter/gestures.dart' show DragStartBehavior;

import 'dart:async';
import 'dart:io';
import 'dart:ui' as ui;

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:path_provider/path_provider.dart';
import 'package:liquid_glass_widgets/liquid_glass_widgets.dart' as glass;

import 'controller.dart';
import 'data/ledger.dart';

import 'dart:math' as math;

import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';
import 'package:flutter/physics.dart';
import 'package:flutter_lucide/flutter_lucide.dart';

import 'book.dart';
import 'pipit.dart';
part 'design.dart';
part 'dashboard.dart';
part 'wallet.dart';
part 'reports.dart';
part 'entry.dart';
part 'setup.dart';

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
      Ledger.open(File('${dir.path}/lajur.db')),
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

class Lajur extends StatelessWidget {
  final Workspace workspace;
  const Lajur(this.workspace, {super.key});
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
      home: const LedgerShell(),
    ),
  );
}

class LedgerShell extends ConsumerStatefulWidget {
  const LedgerShell({super.key});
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

  int tab = 0, bank = 0, month = today, filter = 0;
  bool private = false;
  late List<TileKind> layout;
  final limits = <String, int>{};
  String get budgetKey =>
      'budget-${book.start(month).year}-${book.start(month).month}';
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
    if (MediaQuery.disableAnimationsOf(context) ||
        (pages.page! - i).abs() > 1.1) {
      pages.jumpToPage(i);
    } else {
      pages.animateToPage(i, duration: quick, curve: Curves.easeOutCubic);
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
          txt(tab == 0 ? 'Lajur.' : names[tab], 19, white, 720),
          if (compact && heroVisible && showPipit)
            SizedBox(width: 62, height: 48, child: character()),
          const Spacer(),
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
        filter = 0;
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
  Widget accounts(double inset) {
    final rows = book.lines.where((e) => e.involved(bank));
    return scrolling(1, inset, [
      group([
        gap(14),
        txt('Saldo gabungan', 12, muted),
        gap(6),
        figure(show(book.total), 23),
        gap(14),
        if (!private &&
            banks.length == 2 &&
            book.balance(0) > 0 &&
            book.balance(1) > 0)
          ClipRRect(
            borderRadius: BorderRadius.circular(6),
            child: Row(
              children: [
                for (int i = 0; i < 2; i++)
                  Expanded(
                    flex: book.balance(i),
                    child: Container(height: 9, color: i == 0 ? corn : lemon),
                  ),
              ],
            ),
          ),
        gap(10),
        for (int i = 0; i < banks.length; i++)
          button(
            '${banks[i]}, ${show(book.balance(i))}, tampilkan mutasi',
            () => choose(i),
            AnimatedContainer(
              duration: timing(context),
              decoration: fill(bank == i ? raised : panel, 17),
              padding: const EdgeInsets.symmetric(vertical: 13, horizontal: 12),
              child: Row(
                children: [
                  if (!private)
                    Stack(
                      alignment: Alignment.bottomCenter,
                      children: [
                        SizedBox(
                          width: 66,
                          height: 42,
                          child: Align(
                            alignment: Alignment.topCenter,
                            child: ClipRRect(
                              borderRadius: const BorderRadius.vertical(
                                top: Radius.circular(7),
                              ),
                              child: Art(book.accounts[i].art, 66),
                            ),
                          ),
                        ),
                        Container(
                          width: 66,
                          height: 23,
                          alignment: Alignment.centerRight,
                          padding: const EdgeInsets.only(right: 6),
                          decoration: BoxDecoration(
                            color: i == 0
                                ? const Color(0xff1b527a)
                                : const Color(0xff664225),
                            borderRadius: const BorderRadius.vertical(
                              bottom: Radius.circular(7),
                            ),
                          ),
                          child: Container(
                            width: 13,
                            height: 3,
                            decoration: fill(i == 0 ? corn : lemon),
                          ),
                        ),
                      ],
                    )
                  else
                    disc(LucideIcons.wallet),
                  gap(12),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        txt(banks[i], 12, muted),
                        gap(4),
                        figure(show(book.balance(i)), 15),
                      ],
                    ),
                  ),
                  if (i == bank)
                    disc(
                      LucideIcons.check,
                      size: 22,
                      glyph: 14,
                      base: white,
                      ink: bg,
                    ),
                ],
              ),
            ),
            selected: i == bank,
            id: 'account$i',
          ),
        if (!private)
          button(
            'Tambah rekening',
            createAccount,
            Row(
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                const Icon(LucideIcons.plus, color: corn, size: 17),
                gap(7),
                txt('Tambah rekening', 13, corn, 620),
              ],
            ),
            id: 'new-account',
          ),
        gap(6),
      ]),
      group([
        Padding(
          padding: const EdgeInsets.symmetric(vertical: 13),
          child: txt('Mutasi ${banks[bank]}', 14, white, 610),
        ),
        if (rows.isEmpty)
          Padding(
            padding: const EdgeInsets.only(bottom: 16),
            child: txt("Belum ada mutasi", 13, muted),
          ),
        for (final row in rows) transaction(row, reverse: row.bank != bank),
      ]),
    ]);
  }

  Widget journal(double inset) {
    const filters = ['Semua', 'Keluar', 'Masuk', 'Transfer'];
    final rows = book.lines.where(
      (line) => switch (filter) {
        1 => line.value < 0 && !line.transfer,
        2 => line.value > 0,
        3 => line.transfer,
        _ => true,
      },
    );
    return scrolling(2, inset, [
      Container(
        decoration: fill(panel, 28),
        padding: const EdgeInsets.all(4),
        child: Row(
          children: [
            for (int i = 0; i < filters.length; i++)
              Expanded(
                child: button(
                  filters[i],
                  () => setState(() => filter = i),
                  AnimatedContainer(
                    duration: timing(context, 160),
                    height: 48,
                    alignment: Alignment.center,
                    decoration: fill(i == filter ? white : panel, 24),
                    child: txt(filters[i], 12, i == filter ? bg : muted, 550),
                  ),
                  selected: i == filter,
                  id: 'filter$i',
                ),
              ),
          ],
        ),
      ),
      if (rows.isEmpty)
        group([
          gap(26),
          Center(
            child: disc(LucideIcons.arrow_left_right, size: 48, ink: corn),
          ),
          gap(15),
          Center(
            child: txt(
              filter == 3 ? 'Belum ada transfer' : 'Belum ada transaksi',
              14,
              white,
              610,
            ),
          ),
          gap(9),
          Center(
            child: txt(
              filter == 3
                  ? 'Antarrekening di buku ini'
                  : 'Ketuk + untuk mencatat',
              12,
              muted,
            ),
          ),
          gap(24),
        ])
      else
        transactions(rows),
    ]);
  }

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
      () => sheet<void>(
        context,
        'Detail transaksi',
        (c) => [
          Center(
            child: disc(symbols[idx], ink: tones[idx], size: 52, glyph: 24),
          ),
          gap(12),
          Center(child: txt(line.title, 15)),
          gap(4),
          Center(child: figure(value, 24)),
          gap(18),
          group([
            info('Tanggal', book.date(line)),
            info(
              'Waktu',
              '${timeLabel(book.local(line.at))} ${zones[book.zone]}',
            ),
            info('Rekening', banks[line.bank]),
            if (line.transfer) info('Tujuan', banks[line.destination!]),
            info('Kategori', categories[idx]),
            info('Pembayaran', line.via),
          ], color: raised),
        ],
      ),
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
                                        1 => accounts(inset),
                                        2 => journal(inset),
                                        _ => scrolling(3, inset, [
                                          FlowCard(
                                            book: book,
                                            month: month,
                                            select: selectMonth,
                                            hidden: private,
                                          ),
                                          Categories(book, private, month),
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
