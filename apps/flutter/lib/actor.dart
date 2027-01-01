part of 'pipit.dart';

// Same authored timeline as the Rive experiment, sampled on Flutter's clock.
class _Backend {
  static final poses = <String, ui.Image>{};
  static final clips = <String, _Clip>{};
  static Future<void> load() async {
    if (poses.isNotEmpty) return;
    final map = jsonDecode(
      await rootBundle.loadString('assets/sprites/clips.json'),
    ) as Map<String, dynamic>;
    for (final entry in map.entries) {
      final clip = _Clip(entry.value as List);
      clips[entry.key] = clip;
      for (final (_, name) in clip.sequence) {
        if (poses.containsKey(name)) continue;
        final data = await rootBundle.load('assets/sprites/$name.webp');
        final codec = await ui.instantiateImageCodec(
          Uint8List.sublistView(data),
        );
        try {
          poses[name] = (await codec.getNextFrame()).image;
        } finally {
          codec.dispose();
        }
      }
    }
  }

  static void dispose() {
    for (final pose in poses.values) {
      pose.dispose();
    }
    poses.clear();
    clips.clear();
  }
}

class _Clip {
  final List<(double, String)> sequence;
  final List<List<double>> motion;
  _Clip(List raw)
    : sequence = [
        for (final row in raw[0])
          ((row[0] as num).toDouble(), row[1] as String),
      ],
      motion = [
        for (final row in raw[1]) [for (final n in row) (n as num).toDouble()],
      ];
  Widget sample(double t) {
    final f = t * 60;
    final image = _Backend.poses[sequence.lastWhere((s) => s.$1 <= f).$2]!;
    final i = motion.indexWhere((v) => v.first >= f, 1);
    final a = motion[i - 1], b = motion[i];
    final p = (f - a.first) / (b.first - a.first);
    double blend(int j) => a[j] + (b[j] - a[j]) * p;
    return FittedBox(
      child: SizedBox(
        width: 252,
        height: 224,
        child: Transform.translate(
          offset: Offset(blend(1), blend(2)),
          child: Transform.rotate(
            angle: blend(3),
            child: RawImage(image: image),
          ),
        ),
      ),
    );
  }
}

class _PipitState extends State<Pipit> with SingleTickerProviderStateMixin {
  late final anim = AnimationController(vsync: this);
  void play() {
    if (MediaQuery.disableAnimationsOf(context)) {
      anim.value = 1;
    } else {
      anim.duration = Duration(
        milliseconds: (1000 * clipSeconds(widget.cue)).round(),
      );
      anim.forward(from: 0);
    }
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    play();
  }

  @override
  void didUpdateWidget(Pipit old) {
    super.didUpdateWidget(old);
    if (old.event != widget.event ||
        old.cue != widget.cue ||
        old.direction != widget.direction) {
      play();
    }
  }

  @override
  void dispose() {
    anim.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final clip = _Backend.clips[clipName(widget.cue, widget.direction)]!;
    return RepaintBoundary(
      child: AnimatedBuilder(
        animation: anim,
        builder: (_, _) => clip.sample(anim.value),
      ),
    );
  }
}
