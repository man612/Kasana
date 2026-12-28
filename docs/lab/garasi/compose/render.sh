#!/usr/bin/env bash
# Uses the Android app's test source set only. No change to packaged sources.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
export GARAGE_COMPOSE_SRC="$here"
export LAJUR_ROOT="$(cd "$here/../../../.." && pwd)"
: "${GARAGE_CATALOG:?Set GARAGE_CATALOG to the verified synthetic photo pack}"
GARAGE_CATALOG="$(realpath "$GARAGE_CATALOG")"
export GARAGE_CATALOG GARAGE_ZOOM=1
cd "$LAJUR_ROOT/apps/android"
export REVIEW="$PWD/app/build/garasi-review"
mkdir -p "$REVIEW/native" "$REVIEW/galeri"
video_tests=()
if [[ "${GARAGE_VIDEO:-0}" == 1 ]]; then
  export GARAGE_FRAMES=1
  video_tests=(--tests id.lajur.lab.GarageTest.nativeFrames --tests id.lajur.lab.ReviewTest.componentMotion)
fi
./gradlew -I "$here/review.gradle" --max-workers=2 "$@" :app:testLabDebugUnitTest \
  --tests id.lajur.lab.GarageTest.materialZoom
cp app/build/previews/zoom-*.png "$REVIEW/native/"
cp "$REVIEW/native/zoom-fleet.png" "$REVIEW/Garasi.png"
cp "$here"/references/before-*.png "$REVIEW/"
./gradlew -I "$here/review.gradle" --max-workers=2 "$@" :app:testLabDebugUnitTest \
  --tests id.lajur.lab.ReviewTest.render --tests id.lajur.lab.ReviewTest.identity \
  --tests id.lajur.lab.ReviewTest.library --tests id.lajur.lab.ReviewTest.finishesZoom \
  --tests id.lajur.lab.ReviewTest.finishes --tests id.lajur.lab.GarageMotionTest "${video_tests[@]}"
cd "$REVIEW"
if [[ "${GARAGE_VIDEO:-0}" == 1 ]]; then
  bash "$here/encode.sh"
fi
if [[ "${GARAGE_BOOK:-0}" == 1 ]]; then
  kotlinc "$here/Boards.kt" -include-runtime -d boards.jar
  java -Xmx3g -Djava.awt.headless=true -jar boards.jar
  python3 "$here/book.py"
fi
printf 'Garasi review: %s\n' "$REVIEW"
