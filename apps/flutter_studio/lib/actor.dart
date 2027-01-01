part of 'pipit.dart';

class _Backend {
  static rv.File? file;
  static Future<void> load() async {
    await rv.RiveNative.init();
    file ??= await rv.File.asset(
      'assets/pipit.riv',
      riveFactory: rv.Factory.flutter,
    );
    if (file == null) throw StateError('Pipit tidak bisa dimuat');
  }

  static void dispose() {
    file?.dispose();
    file = null;
  }
}

class _PipitState extends State<Pipit> {
  late final board = _Backend.file!.defaultArtboard()!;
  late final painter = _PipitPainter();
  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    painter.start(widget, MediaQuery.disableAnimationsOf(context));
  }

  @override
  void didUpdateWidget(Pipit old) {
    super.didUpdateWidget(old);
    if (old.event != widget.event ||
        old.cue != widget.cue ||
        old.direction != widget.direction) {
      painter.start(widget, MediaQuery.disableAnimationsOf(context));
    }
  }

  @override
  void dispose() {
    painter.dispose();
    board.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => ExcludeSemantics(
    child: IgnorePointer(
      child: RepaintBoundary(
        child: rv.RiveArtboardWidget(artboard: board, painter: painter),
      ),
    ),
  );
}

final class _PipitPainter extends rv.BasicArtboardPainter {
  final tracks = <String, rv.Animation>{};
  Cue cue = Cue.peek;
  double direction = 1;
  double t = 0;
  bool still = false;
  @override
  void artboardChanged(rv.Artboard artboard) {
    super.artboardChanged(artboard);
    for (final name in [
      'Peek',
      'Left',
      'Right',
      'Sleep',
      'Listen',
      'Smile',
      'Wave',
    ]) {
      tracks[name] = artboard.animationNamed(name)!;
    }
    advance(0);
  }

  void start(Pipit state, bool reduced) {
    cue = state.cue;
    direction = state.direction;
    still = reduced;
    t = 0;
    if (tracks.isNotEmpty) {
      advance(0);
      scheduleRepaint();
    }
  }

  void pose(String name, double value) {
    final anim = tracks[name]!;
    anim.time = value.clamp(0, 1) * anim.duration;
    anim.apply();
  }

  @override
  bool advance(double elapsedSeconds) {
    final duration = clipSeconds(cue);
    t = still ? 1.0 : (t + elapsedSeconds / duration).clamp(0, 1);
    pose(clipName(cue, direction), t);
    super.advance(elapsedSeconds);
    return t < 1;
  }

  @override
  void dispose() {
    for (final a in tracks.values) {
      a.dispose();
    }
    super.dispose();
  }
}
