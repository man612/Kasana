#!/usr/bin/env bash
# Read-only baselines. Keep host evidence out of packaged sources and Git.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
: "${GARAGE_CATALOG:?Provide the registered photo pack}"
: "${GARAGE_BEFORE:?Provide a directory of 4f4ab0de9 PixelCopy captures}"
before=$(realpath "$GARAGE_BEFORE")
test -s "$before/zoom-fleet.png"
test -s "$before/zoom-add.png"
export GARAGE_CATALOG="$(realpath "$GARAGE_CATALOG")" GARAGE_ZOOM=1 GARAGE_FRAMES=1
export LAJUR_ROOT="$(cd "$here/../../../.." && pwd)"
export GARAGE_COMPOSE_SRC="$here"
cd "$LAJUR_ROOT/apps/android"
export REVIEW="$PWD/app/build/garasi-review"
out="$PWD/app/build/previews"
mkdir -p "$REVIEW/native" "$REVIEW/galeri"
test "$before" != "$out"
python3 -B "$here/check_native.py"
./gradlew -I "$here/review.gradle" --max-workers=2 -Pkotlin.compiler.execution.strategy=in-process \
  -Dorg.gradle.jvmargs="-Xmx5g -XX:ReservedCodeCacheSize=768m -XX:ActiveProcessorCount=4" "$@" :app:testLabDebugUnitTest \
  --tests id.lajur.lab.GarageTest --tests id.lajur.lab.GarageMotionTest \
  --tests id.lajur.lab.GarageIntegratedTest --tests id.lajur.lab.VehicleNativeTest \
  --tests id.lajur.lab.LabRenderTest.vehicleInventoryAndValuationUseNativeLedger \
  --tests id.lajur.lab.LabRenderTest.selectingSameVehicleTypePreservesCustomDepreciation \
  --tests id.lajur.lab.LabRenderTest.cp46AcquisitionDateRejectsInvalidInputAndReturnsToDraft \
  --tests id.lajur.lab.RouteInteractionTest.inventoryDeltaOpensVehicleAndKeepsAcquisitionHistory \
  --tests id.lajur.lab.RouteInteractionTest.vehicleDateRejectsPrepurchaseAndUsesHistoricalAnchor
cp "$out"/zoom-*.png "$REVIEW/native/"
cp "$out/zoom-fleet.png" "$REVIEW/Garasi.png"
ffmpeg -loglevel error -y -framerate 125/4 -i "$out/integrated/sequence/%04d.png" \
  -frames:v 276 -an -c:v libx264 -crf 15 -pix_fmt yuv420p -movflags +faststart "$REVIEW/Garasi-50.mp4"
test "$(ffprobe -v error -select_streams v:0 -show_entries stream=nb_frames -of csv=p=0 "$REVIEW/Garasi-50.mp4")" = 276
python3 "$here/portfolio.py" "$before" "$REVIEW/Garasi-50.pdf"
printf 'Native review: %s\n' "$REVIEW"
