import 'dart:math' as math;
import 'dart:ui' as ui;

import 'package:flutter/widgets.dart';

import 'dart:convert';

import 'package:flutter/services.dart';
part 'actor.dart';

/// Share only the decoded file. The sheet must never control the home rig.
class StudioArt {
  static ui.FragmentProgram? _program;
  static Future<void> load() async {
    await _Backend.load();
    _program ??= await ui.FragmentProgram.fromAsset('shaders/tide.frag');
  }

  static void dispose() => _Backend.dispose();
}

enum Cue { peek, switchCard, sleep, edit, review, saved }

/// The rig only receives action names, a direction, and an event counter.
/// No amounts, balances or typed text are passed to the animation.
class Pipit extends StatefulWidget {
  const Pipit({
    super.key,
    required this.cue,
    required this.event,
    this.direction = 1,
  });
  final Cue cue;
  final int event;
  final double direction;
  @override
  State<Pipit> createState() => _PipitState();
}

String clipName(Cue cue, double direction) => switch (cue) {
  Cue.peek => 'Peek',
  Cue.switchCard => direction < 0 ? 'Left' : 'Right',
  Cue.sleep => 'Sleep',
  Cue.edit => 'Listen',
  Cue.review => 'Smile',
  Cue.saved => 'Wave',
};

class Tide extends StatefulWidget {
  final int pulse;
  final Widget child;
  const Tide({super.key, required this.pulse, required this.child});
  @override
  State<Tide> createState() => _TideState();
}

class _TideState extends State<Tide> with SingleTickerProviderStateMixin {
  late final anim = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 680),
    value: 1,
  );
  late final shader = StudioArt._program!.fragmentShader();
  @override
  void didUpdateWidget(Tide old) {
    super.didUpdateWidget(old);
    if (old.pulse != widget.pulse && !MediaQuery.disableAnimationsOf(context)) {
      anim.forward(from: 0);
    }
  }

  @override
  void dispose() {
    anim.dispose();
    shader.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Stack(
    children: [
      Positioned.fill(
        child: RepaintBoundary(
          child: CustomPaint(
            painter: _Wave(shader, anim, widget.pulse.isOdd ? 1.0 : -1.0),
          ),
        ),
      ),
      widget.child,
    ],
  );
}

class _Wave extends CustomPainter {
  final ui.FragmentShader shader;
  final Animation<double> animation;
  final double direction;
  _Wave(this.shader, this.animation, this.direction)
    : super(repaint: animation);
  @override
  void paint(Canvas c, Size s) {
    final t = animation.value;
    shader
      ..setFloat(0, s.width)
      ..setFloat(1, s.height)
      ..setFloat(2, math.sin(2 * math.pi * t) * (1 - t))
      ..setFloat(3, direction);
    c.drawRect(Offset.zero & s, Paint()..shader = shader);
  }

  @override
  bool shouldRepaint(_Wave old) => old.direction != direction;
}

double clipSeconds(Cue cue) => switch (cue) {
  Cue.edit => .32,
  Cue.switchCard => .72,
  Cue.saved => 1.25,
  Cue.peek => .96,
  Cue.sleep => .18,
  Cue.review => .48,
};
