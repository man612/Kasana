#!/usr/bin/env bash
set -eu
# Ekspor dari PNG asli ke aset aplikasi. Gunakan direktori sementara untuk membandingkan hasil.
cd "$(dirname "$0")"
out="${1:-../../../../apps/mobile/assets/ink}"
mkdir -p "$out"
for name in oyen saku ledger categories; do
  quality=93
  options=()
  case "$name" in
    oyen) size=720:480; options=(-compression_level 6) ;;
    ledger) size=256:256; options=(-compression_level 6) ;;
    saku) size=480:-2 ;;
    categories) size=324:324; quality=91 ;;
  esac
  ffmpeg -v error -n -i "$name.png" -vf "scale=$size:flags=lanczos,format=yuva420p" \
    -c:v libwebp -quality "$quality" "${options[@]}" "$out/$name.webp"
done
