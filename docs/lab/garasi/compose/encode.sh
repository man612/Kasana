#!/usr/bin/env bash
# Run in app/build/garasi-review after both recordings have passed.
set -euo pipefail
encode_motion() {
    ffmpeg -loglevel error -y -framerate 125/4 -i "$1/%04d.png" -frames:v "$2" -an -c:v libx264 -crf 15 \
      -pix_fmt yuv420p -movflags +faststart "$3"
    test "$(ffprobe -v error -select_streams v:0 -show_entries stream=nb_frames -of csv=p=0 "$3")" = "$2"
}
encode_motion ../previews/garage-motion 668 Garasi-Motion.mp4
encode_motion interactions 389 Garasi-Komponen.mp4
mkdir -p seq
n=0
for i in $(seq 0 66);do
    f=$(printf 'motion/%03d.png' "$i")
    test -f "$f"
    case "$i" in 0|16|33|49|66) repeats=13;; *) repeats=1;; esac
    for j in $(seq 1 $repeats);do
        ln -sf "../$f" "$(printf 'seq/%03d.png' "$n")"
        n=$((n+1))
    done
done
ffmpeg -y -loglevel error -framerate 16 -i 'seq/%03d.png' -frames:v 127 -vf 'crop=780:1296:0:216,scale=780:1296:flags=lanczos,format=yuv420p' -vcodec libx264 -crf 14 -movflags +faststart Garasi-Pill.mp4
ffprobe -v error -show_entries stream=width,height,duration,nb_frames -of csv=p=0 Garasi-Pill.mp4
