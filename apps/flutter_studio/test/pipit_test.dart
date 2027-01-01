import 'dart:io';
import 'dart:ui' as ui;

import 'package:flutter/rendering.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lajur_studio/pipit.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  setUpAll(StudioArt.load);
  tearDownAll(StudioArt.dispose);
  testWidgets('Pipit merespons lalu berhenti saat diam', (tester) async {
    final out = Platform.environment['STUDIO_OUT'];
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(252, 224);
    addTearDown(tester.view.reset);
    final key = GlobalKey();
    int frame = 0, event = 0;
    final poses = <int>{};
    for (final (cue, dir, count) in [
      (Cue.peek, 1.0, 22),
      (Cue.switchCard, -1.0, 16),
      (Cue.switchCard, 1.0, 16),
      (Cue.edit, 1.0, 14),
      (Cue.sleep, 1.0, 14),
      (Cue.review, 1.0, 15),
      (Cue.saved, 1.0, 32),
    ]) {
      await tester.pumpWidget(
        RepaintBoundary(
          key: key,
          child: ColoredBox(
            color: const Color(0xff365ce1),
            child: Pipit(cue: cue, direction: dir, event: ++event),
          ),
        ),
      );
      await tester.pump();
      for (int i = 0; i < count; i++) {
        await tester.pump(const Duration(milliseconds: 50));
        if (out == null && i != 6) continue;
        final r =
            key.currentContext!.findRenderObject()! as RenderRepaintBoundary;
        await tester.runAsync(() async {
          final img = await r.toImage();
          final data = await img.toByteData(format: ui.ImageByteFormat.png);
          img.dispose();
          final bytes = data!.buffer.asUint8List();
          if (i == 6) poses.add(Object.hashAll(bytes));
          if (out != null) {
            final file = File(
              '$out/actor/${(frame++).toString().padLeft(4, '0')}.png',
            );
            await file.parent.create(recursive: true);
            await file.writeAsBytes(bytes);
          }
        });
      }
      await tester.pumpAndSettle();
      expect(tester.binding.hasScheduledFrame, isFalse);
    }
    expect(poses.length, greaterThanOrEqualTo(6));
    await tester.pumpWidget(const SizedBox());
  });
}
