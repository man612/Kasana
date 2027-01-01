import 'dart:math' as math;

import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';
import 'package:flutter/physics.dart';
import 'package:flutter_lucide/flutter_lucide.dart';

import 'book.dart';
import 'pipit.dart';
part 'wallet.dart';
part 'reports.dart';
part 'entry.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await StudioArt.load();
  runApp(const LajurStudio());
}

const bg = Color(0xff101010),
    panel = Color(0xff1d1d1d),
    raised = Color(0xff2b2b2b),
    white = Color(0xfffafafa),
    muted = Color(0xffbcbcbc);
const blue = Color(0xff365ce1),
    mint = Color(0xff43dfae),
    corn = Color(0xff7597ff),
    lemon = Color(0xffffc75d),
    red = Color(0xffff8075);
const symbols = [
  LucideIcons.coffee,
  LucideIcons.train_front,
  LucideIcons.shopping_bag,
  LucideIcons.banknote,
  LucideIcons.arrow_left_right,
];
const tones = [lemon, corn, Color(0xffc0a2ff), mint, corn];
const names = ['Dasbor', 'Akun', 'Jurnal', 'Analisis'];
const tabs = [
  LucideIcons.layout_grid,
  LucideIcons.wallet,
  LucideIcons.book_open,
  LucideIcons.chart_column,
];
const quick = Duration(milliseconds: 220);
Duration timing(BuildContext context, [int ms = 260]) =>
    MediaQuery.disableAnimationsOf(context)
    ? Duration.zero
    : Duration(milliseconds: ms);
Widget gap(double n) => SizedBox(width: n, height: n);
BoxDecoration fill(Color c, [double r = 24]) =>
    BoxDecoration(color: c, borderRadius: BorderRadius.circular(r));
TextStyle face(double size, {Color c = white, int w = 500}) => TextStyle(
  color: c,
  fontFamily: 'Inter',
  fontSize: size,
  height: 1.26,
  fontVariations: [
    FontVariation('wght', w.toDouble()),
    FontVariation('opsz', size.clamp(14, 32)),
  ],
  letterSpacing: size > 16 ? -size * .037 : -.16,
  fontFeatures: const [FontFeature.tabularFigures()],
);
Widget txt(String text, [double size = 13, Color c = white, int w = 500]) =>
    Text(
      text,
      style: face(size, c: c, w: w),
    );
Widget figure(String text, double size, [Color c = white]) => FittedBox(
  fit: BoxFit.scaleDown,
  alignment: Alignment.centerLeft,
  child: txt(text, size, c, 605),
);
Widget button(
  String label,
  VoidCallback tap,
  Widget child, {
  String? id,
  bool? selected,
}) => Semantics(
  label: label,
  onTap: tap,
  button: true,
  selected: selected,
  child: ExcludeSemantics(
    child: Material(
      color: Colors.transparent,
      child: InkWell(
        key: id == null ? null : ValueKey(id),
        borderRadius: BorderRadius.circular(28),
        onTap: tap,
        child: ConstrainedBox(
          constraints: const BoxConstraints(minHeight: 48, minWidth: 48),
          child: Center(widthFactor: 1, heightFactor: 1, child: child),
        ),
      ),
    ),
  ),
);
Widget disc(
  IconData icon, {
  Color base = raised,
  Color ink = white,
  double size = 36,
  double glyph = 18,
}) => Container(
  width: size,
  height: size,
  decoration: fill(base, size),
  alignment: Alignment.center,
  child: Icon(icon, color: ink, size: glyph),
);
Widget group(List<Widget> children, {Color color = panel, double pad = 16}) =>
    Container(
      width: double.infinity,
      padding: EdgeInsets.symmetric(horizontal: pad, vertical: 6),
      decoration: fill(color),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        mainAxisSize: MainAxisSize.min,
        children: children,
      ),
    );
Widget primary(String title, VoidCallback? action) => FilledButton(
  onPressed: action,
  style: FilledButton.styleFrom(
    minimumSize: const Size(0, 50),
    backgroundColor: blue,
    foregroundColor: white,
    textStyle: face(14, w: 640),
    padding: const EdgeInsets.symmetric(horizontal: 16),
  ),
  child: Row(
    mainAxisAlignment: MainAxisAlignment.center,
    children: [
      Text(title),
      gap(10),
      const Icon(LucideIcons.arrow_right, size: 17),
    ],
  ),
);

class LajurStudio extends StatelessWidget {
  const LajurStudio({super.key});
  @override
  Widget build(BuildContext context) => MaterialApp(
    debugShowCheckedModeBanner: false,
    title: 'Lajur Studio',
    theme: ThemeData(
      brightness: Brightness.dark,
      scaffoldBackgroundColor: bg,
      fontFamily: 'Inter',
      colorScheme: const ColorScheme.dark(primary: corn, surface: panel),
      splashFactory: InkRipple.splashFactory,
    ),
    home: const Studio(),
  );
}

class Studio extends StatefulWidget {
  const Studio({super.key});
  @override
  State<Studio> createState() => _StudioState();
}

class _StudioState extends State<Studio> {
  final book = Book();
  int saved = 0, event = 0;
  Cue cue = Cue.peek;
  bool showPipit = true;
  final pages = PageController();
  int tab = 0, bank = 0, month = today, filter = 0;
  bool private = false, activityFirst = false, walletShown = true;
  @override
  void dispose() {
    pages.dispose();
    super.dispose();
  }

  void go(int i) {
    if (i == tab) return;
    setState(() => tab = i);
    if (MediaQuery.disableAnimationsOf(context) ||
        (pages.page! - i).abs() > 1.1) {
      pages.jumpToPage(i);
    } else {
      pages.animateToPage(i, duration: quick, curve: Curves.easeOutCubic);
    }
  }

  void choose(int i) => setState(() {
    bank = i;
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
            'Tampilkan saldo untuk memeriksa nominal transaksi di studio.',
            13,
            muted,
          ),
          gap(16),
          primary('Tampilkan saldo', () {
            setState(() => private = false);
            Navigator.pop(c);
          }),
        ],
      );
      return;
    }
    final result = await showModalBottomSheet<Line>(
      context: context,
      useSafeArea: true,
      isScrollControlled: true,
      backgroundColor: Colors.transparent,
      builder: (_) =>
          EntrySheet(book: book, initialBank: bank, showPipit: showPipit),
    );
    if (result != null && mounted) {
      setState(() {
        book.lines.insert(0, result);
        saved++;
        event++;
        cue = Cue.saved;
        bank = result.bank;
        month = today;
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
                    refresh(() {});
                  },
                );
            return Column(
              children: [
                toggle(
                  'Tampilkan dompet',
                  walletShown,
                  () => walletShown = !walletShown,
                ),
                toggle(
                  'Dahulukan transaksi',
                  activityFirst,
                  () => activityFirst = !activityFirst,
                ),
                toggle(
                  'Tampilkan Pipit',
                  showPipit,
                  () => showPipit = !showPipit,
                ),
                toggle('Sembunyikan saldo', private, () => private = !private),
              ],
            );
          },
        ),
        gap(14),
        txt(
          'Studio Flutter  ·  Data contoh, 18 Januari 2027 WIB. Perubahan hanya berlaku selama sesi ini.',
          12,
          muted,
        ),
      ],
    );
  }

  bool get heroVisible => tab == 0 && walletShown;
  Widget header() => ColoredBox(
    color: heroVisible ? blue : bg,
    child: Padding(
      padding: const EdgeInsets.fromLTRB(20, 7, 10, 5),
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
          const Spacer(),
          button(
            private ? 'Tampilkan saldo' : 'Sembunyikan saldo',
            () => setState(() {
              private = !private;
              cue = Cue.peek;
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
    return ListView(
      padding: const EdgeInsets.only(bottom: 18),
      children: [
        if (walletShown)
          Tide(
            pulse: event,
            child: Stack(
              alignment: Alignment.bottomCenter,
              children: [
                Padding(
                  padding: EdgeInsets.fromLTRB(
                    inset,
                    0,
                    inset,
                    showPipit ? (narrow ? 53 : 60) : 27,
                  ),
                  child: WalletView(
                    book: book,
                    bank: bank,
                    select: choose,
                    hidden: private,
                    open: () => go(1),
                  ),
                ),
                if (showPipit)
                  Positioned(
                    bottom: -7,
                    width: width,
                    height: width * 224 / 252,
                    child: Semantics(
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
                    ),
                  ),
              ],
            ),
          )
        else
          pad(
            group([
              txt('Saldo gabungan', 12, muted),
              figure(show(book.total), 23),
            ]),
          ),
        gap(walletShown ? 1 : 12),
        pad(activityFirst ? recent : chart),
        gap(12),
        pad(activityFirst ? chart : recent),
      ],
    );
  }

  Widget scrolling(double inset, List<Widget> children) => ListView.separated(
    padding: EdgeInsets.fromLTRB(inset, 3, inset, 18),
    itemCount: children.length,
    itemBuilder: (_, i) => children[i],
    separatorBuilder: (_, _) => gap(12),
  );
  Widget accounts(double inset) {
    final rows = book.lines.where((e) => e.bank == bank || e.transfer);
    return scrolling(inset, [
      group([
        gap(14),
        txt('Saldo gabungan', 12, muted),
        gap(6),
        figure(show(book.total), 23),
        gap(14),
        if (!private && book.balance(0) > 0 && book.balance(1) > 0)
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
        for (int i = 0; i < 2; i++)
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
                              child: Art(i, 66),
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
        gap(6),
      ]),
      group([
        Padding(
          padding: const EdgeInsets.symmetric(vertical: 13),
          child: txt('Mutasi ${banks[bank]}', 14, white, 610),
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
    return scrolling(inset, [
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
          Center(child: txt('Belum ada transfer', 14, white, 610)),
          gap(9),
          Center(child: txt('Antarrekening di buku ini', 12, muted)),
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
            more == null ? 'Transaksi' : 'Transaksi terbaru',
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
      '${line.title}, ${line.date}, $value',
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
            info('Tanggal', line.date),
            info('Rekening', banks[line.bank]),
            if (line.transfer) info('Tujuan', banks[1 - line.bank]),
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
                  txt(line.date, 12, muted),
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
                  constraints: const BoxConstraints(maxWidth: 520),
                  child: Column(
                    children: [
                      header(),
                      Expanded(
                        child: PageView.builder(
                          controller: pages,
                          itemCount: 4,
                          onPageChanged: (i) => setState(() => tab = i),
                          itemBuilder: (_, i) => switch (i) {
                            0 => home(inset),
                            1 => accounts(inset),
                            2 => journal(inset),
                            _ => scrolling(inset, [
                              FlowCard(
                                book: book,
                                month: month,
                                select: selectMonth,
                                hidden: private,
                              ),
                              Categories(book, private),
                            ]),
                          },
                        ),
                      ),
                      Dock(tab, go, compose, saved),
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
