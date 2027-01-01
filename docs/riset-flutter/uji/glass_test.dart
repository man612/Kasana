import 'dart:ui' as ui;

import 'package:material_ui/material_ui.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:liquid_glass_widgets/liquid_glass_widgets.dart' as glass;
import 'package:lajur_studio/main.dart';

void main() {
  // Probe the host renderer only.
  for (final quality in [
    glass.GlassQuality.minimal,
    glass.GlassQuality.standard,
  ]) {
    testWidgets('Glass under Dock $quality', (t) async {
      debugPrint(
        "PROBE glass=$quality shaderFilterSupported=${ui.ImageFilter.isShaderFilterSupported}",
      );
      t.view.devicePixelRatio = 1;
      t.view.physicalSize = const Size(320, 640);
      addTearDown(t.view.reset);
      int selected = 0;
      await t.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: Align(
              alignment: Alignment.bottomCenter,
              child: glass.GlassContainer(
                quality: quality,
                height: 72,
                width: 320,
                child: Dock(0, (i) => selected = i, () {}, 0),
              ),
            ),
          ),
        ),
      );
      await t.pump(const Duration(milliseconds: 250));
      await t.tap(find.byKey(const ValueKey('tab2')));
      await t.pump();
      expect(selected, 2);
      expect(t.takeException(), isNull);
      await t.pumpWidget(const SizedBox());
    });
  }
}
