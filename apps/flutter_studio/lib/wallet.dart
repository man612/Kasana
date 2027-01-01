part of 'main.dart';

// The lower part of the sample BCA artwork contains a name and number.
// Clip at decode display time, preserving the source aspect ratio.
class Art extends StatelessWidget {
  final int id;
  final double width;
  const Art(this.id, this.width, {super.key});
  @override
  Widget build(BuildContext context) => ClipRect(
    child: Align(
      alignment: Alignment.topCenter,
      heightFactor: .505,
      child: Image.asset(
        artwork[id],
        width: width,
        height: width / (id == 0 ? 553 / 348 : 1011 / 638),
        fit: BoxFit.contain,
        filterQuality: FilterQuality.medium,
        cacheWidth: (width * MediaQuery.devicePixelRatioOf(context) * 1.35)
            .round(),
        excludeFromSemantics: true,
      ),
    ),
  );
}

class WalletView extends StatefulWidget {
  const WalletView({
    super.key,
    required this.book,
    required this.bank,
    required this.select,
    required this.hidden,
    required this.open,
  });
  final Book book;
  final int bank;
  final ValueChanged<int> select;
  final bool hidden;
  final VoidCallback open;
  @override
  State<WalletView> createState() => _WalletViewState();
}

class _WalletViewState extends State<WalletView> with TickerProviderStateMixin {
  late final AnimationController motion = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 620),
    value: 1,
  );
  late final tilt = AnimationController.unbounded(vsync: this);
  void release([double velocity = 0]) {
    if (MediaQuery.disableAnimationsOf(context)) {
      tilt.value = 0;
      return;
    }
    tilt.animateWith(
      SpringSimulation(
        const SpringDescription(mass: 1, stiffness: 260, damping: 24),
        tilt.value,
        0,
        velocity.clamp(-3, 3),
        snapToEnd: true,
      ),
    );
  }

  @override
  void dispose() {
    tilt.dispose();
    motion.dispose();
    super.dispose();
  }

  @override
  void didUpdateWidget(WalletView old) {
    super.didUpdateWidget(old);
    if (widget.hidden) {
      motion.stop();
      motion.value = 1;
      tilt.value = 0;
    } else if (old.bank != widget.bank &&
        !MediaQuery.disableAnimationsOf(context)) {
      motion.forward(from: 0);
    }
  }

  void swap() {
    if (motion.isAnimating) return;
    widget.select(1 - widget.bank);
    HapticFeedback.selectionClick();
  }

  Widget deck(double s) {
    return SizedBox.square(
      dimension: s,
      child: AnimatedBuilder(
        animation: Listenable.merge([motion, tilt]),
        builder: (context, child) {
          final t = motion.value;
          final lean = MediaQuery.disableAnimationsOf(context)
              ? 0.0
              : tilt.value;
          final b = widget.bank;
          final lift = math.pow(math.sin(t * math.pi), 2).toDouble();
          final p = Curves.easeInOutCubic.transform(t);
          final lead = t < .49 ? 1 - b : b;
          Widget card(int id) {
            final coming = id == b;
            final depth = coming ? p : 1 - p;
            // Both cards cross behind the lip. They never reveal the number region.
            final slide = coming ? lift : -lift;
            return Positioned(
              left: s * (.11 + .052 * depth + .034 * slide),
              top: s * (.055 + .172 * depth + .47 * lift),
              width: s * .74,
              height: s * .468,
              child: Transform.rotate(
                angle: -.13 + .19 * depth + .18 * slide,
                child: ClipRRect(
                  borderRadius: BorderRadius.circular(s * .054),
                  child: ColoredBox(
                    color: id == 0
                        ? const Color(0xff1970a1)
                        : const Color(0xff392719),
                    child: Align(
                      alignment: Alignment.topCenter,
                      child: Art(id, s * .74),
                    ),
                  ),
                ),
              ),
            );
          }

          return Transform(
            alignment: Alignment.center,
            transform: Matrix4.identity()
              ..setEntry(3, 2, .0016)
              ..rotateZ(.115 - .165 * lift + lean * .12)
              ..rotateY(-.21 + .37 * lift + lean * .35),
            child: Stack(
              clipBehavior: Clip.none,
              fit: StackFit.expand,
              children: [
                Image.asset(
                  'assets/wallet_back.png',
                  excludeFromSemantics: true,
                ),
                if (!widget.hidden)
                  Positioned.fill(
                    bottom: s * .18,
                    child: ClipRect(
                      child: Stack(children: [card(1 - lead), card(lead)]),
                    ),
                  ),
                Transform.translate(
                  offset: Offset(0, lift * s * .04),
                  child: Image.asset(
                    'assets/wallet_face.png',
                    excludeFromSemantics: true,
                  ),
                ),
              ],
            ),
          );
        },
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final hidden = widget.hidden;
    final b = widget.bank;
    final bank = hidden ? 'Rekening' : banks[b];
    final balance = hidden ? '••••••' : rp(widget.book.balance(b));
    final overall = hidden ? '••••••' : rp(widget.book.total);
    return LayoutBuilder(
      builder: (c, box) {
        final w = box.maxWidth;
        final small = w < 335;
        final s = math.min(186.0, w * .43);
        return GestureDetector(
          onHorizontalDragUpdate: hidden
              ? null
              : (d) {
                  tilt.value = (tilt.value + d.delta.dx / 65).clamp(-1, 1);
                },
          onHorizontalDragEnd: hidden
              ? null
              : (d) {
                  final v = d.velocity.pixelsPerSecond.dx;
                  if (tilt.value.abs() > .42 || v.abs() > 530) {
                    swap();
                  }
                  release(v / 65);
                },
          onHorizontalDragCancel: release,
          child: Row(
            children: [
              gap(small ? 5 : 9),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    txt('Saldo gabungan', 12, white, 510),
                    gap(3),
                    figure(overall, small ? 23 : 26),
                    gap(small ? 12 : 17),
                    button(
                      '$bank, $balance. Buka akun',
                      widget.open,
                      Container(
                        padding: const EdgeInsets.fromLTRB(13, 9, 8, 9),
                        decoration: fill(const Color(0xff192868), 18),
                        child: Row(
                          children: [
                            Expanded(
                              child: AnimatedSwitcher(
                                duration: hidden
                                    ? Duration.zero
                                    : timing(context, 170),
                                layoutBuilder: (current, previous) => Stack(
                                  alignment: Alignment.centerLeft,
                                  children: [...previous, ?current],
                                ),
                                child: Column(
                                  key: ValueKey(bank),
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    txt(bank, 12, const Color(0xffdee7ff)),
                                    gap(2),
                                    figure(balance, 14),
                                  ],
                                ),
                              ),
                            ),
                            gap(4),
                            disc(
                              LucideIcons.arrow_up_right,
                              base: white,
                              ink: bg,
                              size: 26,
                              glyph: 15,
                            ),
                          ],
                        ),
                      ),
                      id: 'open-account',
                    ),
                  ],
                ),
              ),
              gap(3),
              SizedBox(
                width: s,
                child: hidden
                    ? deck(s)
                    : button(
                        'Ganti ke ${banks[1 - b]}',
                        swap,
                        RepaintBoundary(child: deck(s)),
                        id: 'next-card',
                      ),
              ),
            ],
          ),
        );
      },
    );
  }
}

class Dock extends StatelessWidget {
  final int tab;
  final ValueChanged<int> go;
  final VoidCallback add;
  final int saved;
  const Dock(this.tab, this.go, this.add, this.saved, {super.key});
  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.fromLTRB(12, 6, 12, 10),
    child: Row(
      children: [
        Expanded(
          child: LayoutBuilder(
            builder: (context, box) {
              final available = box.maxWidth - 8;
              final active = math.min(108.0, available - 144);
              final fixed = (available - active) / 3;
              final menu = active >= 85;
              final cell = menu ? fixed : available / 4;
              final selected = menu ? active : cell;
              return GestureDetector(
                onHorizontalDragEnd: (d) => go(
                  (tab + (d.velocity.pixelsPerSecond.dx < 0 ? -1 : 1)).clamp(
                    0,
                    3,
                  ),
                ),
                child: Container(
                  height: 56,
                  padding: const EdgeInsets.all(4),
                  decoration: fill(raised, 32),
                  child: Stack(
                    children: [
                      AnimatedPositioned(
                        left: tab * cell,
                        top: 0,
                        bottom: 0,
                        width: selected,
                        curve: Curves.easeOutCubic,
                        duration: timing(context),
                        child: DecoratedBox(decoration: fill(white, 30)),
                      ),
                      Row(
                        children: [
                          for (int i = 0; i < 4; i++)
                            SizedBox(
                              width: tab == i ? selected : cell,
                              child: button(
                                names[i],
                                () => go(i),
                                Row(
                                  mainAxisAlignment: MainAxisAlignment.center,
                                  children: [
                                    Icon(
                                      tabs[i],
                                      size: 19,
                                      color: tab == i ? bg : muted,
                                    ),
                                    if (menu && tab == i) ...[
                                      gap(7),
                                      Flexible(
                                        child: FittedBox(
                                          child: txt(names[i], 12, bg, 620),
                                        ),
                                      ),
                                    ],
                                  ],
                                ),
                                id: 'tab$i',
                                selected: tab == i,
                              ),
                            ),
                        ],
                      ),
                    ],
                  ),
                ),
              );
            },
          ),
        ),
        gap(8),
        TweenAnimationBuilder<double>(
          key: ValueKey(saved),
          tween: Tween(begin: saved == 0 ? 1 : 0, end: 1),
          duration: timing(context, 1240),
          builder: (context, t, child) {
            final done = t < .82;
            final phase = math.min(1.0, done ? t * 5 : (t - .82) / .18);
            return button(
              'Tambah transaksi',
              add,
              Transform.scale(
                scale: 1 - .15 * math.sin(phase * math.pi),
                child: Transform.rotate(
                  angle: (done ? -.28 : 1.57) * (1 - phase),
                  child: disc(
                    done ? LucideIcons.check : LucideIcons.plus,
                    base: done ? mint : blue,
                    ink: done ? bg : white,
                    size: 56,
                    glyph: 25,
                  ),
                ),
              ),
              id: 'add',
            );
          },
        ),
      ],
    ),
  );
}
