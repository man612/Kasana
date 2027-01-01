#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
dest=${1:?Berikan direktori keluaran baru}
mkdir "$dest"
export STUDIO_OUT="$(realpath "$dest")"
export STUDIO_MOVIE=320
flutter pub get
flutter analyze --no-pub
flutter test --no-pub -r expanded
ffmpeg -v error -framerate 20 -i "$STUDIO_OUT/320-frames/%04d.png" -an -c:v libx264 -crf 15 -pix_fmt yuv420p -movflags +faststart "$STUDIO_OUT/interaksi-320.mp4"
