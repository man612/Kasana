#!/usr/bin/env bash
# Build an independent copy without the Rive plugin, never modify the studio.
set -euo pipefail
cd "$(dirname "$0")/.."
dst="$(mktemp -d)/lajur_studio"
mkdir -p "$dst/tool"
cp -R lib assets shaders test pubspec.yaml analysis_options.yaml "$dst/"
cp tool/{host,evidence}.sh "$dst/tool/"
cp -R tool/lite/sprites "$dst/assets/"
cp tool/lite/actor.txt "$dst/lib/actor.dart"
cp tool/lite/locked.txt "$dst/pubspec.lock"
cd "$dst"
rm assets/pipit.riv
sed -i '/^  rive:/d;s|assets/pipit.riv|assets/sprites/|' pubspec.yaml
sed -i "s|import 'package:rive/rive.dart' as rv;|import 'dart:convert';\nimport 'package:flutter/services.dart';|" lib/pipit.dart
dart format lib >/dev/null
flutter pub get --enforce-lockfile
printf 'Lite: %s\n' "$dst"
