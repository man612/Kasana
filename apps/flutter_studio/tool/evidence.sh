#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp="$(mktemp -d)"
export STUDIO_OUT="$tmp" STUDIO_MOVIE=320
flutter test --no-pub -r expanded
ffmpeg -v error -framerate 20 -i "$tmp/320-frames/%04d.png" -c:v libx264 -an -crf 15 -pix_fmt yuv420p -movflags +faststart "$tmp/320-gerak.mp4"
ffmpeg -v error -framerate 20 -i "$tmp/actor/%04d.png" -c:v libx264 -an -crf 15 -pix_fmt yuv420p -movflags +faststart "$tmp/252-pipit.mp4"
printf 'Media: %s\n' "$tmp"
