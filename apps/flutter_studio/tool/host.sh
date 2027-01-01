#!/usr/bin/env bash
# Generate a disposable Android runner outside the repository.
set -euo pipefail
source_dir="$(cd "$(dirname "$0")/.." && pwd)"
host="$(mktemp -d)/lajur_studio"
flutter create --empty --platforms=android --no-pub --org id.lajur.lab --project-name lajur_studio "$host"
cp -R "$source_dir"/{lib,assets,shaders,pubspec.yaml,pubspec.lock,test,analysis_options.yaml} "$host/"
cd "$host"
flutter pub get --enforce-lockfile
printf 'Flutter host: %s\n' "$host"
