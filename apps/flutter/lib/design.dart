part of 'components.dart';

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
      Flexible(child: Text(title, textAlign: TextAlign.center)),
      gap(10),
      const Icon(LucideIcons.arrow_right, size: 17),
    ],
  ),
);
