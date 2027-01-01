#!/usr/bin/env bash
# Run on a copy of Flutter Lite. No production manifest or database changes.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
root="$(cd "$here/../../.." && pwd)"
cd "$root/apps/flutter_studio"
log="$(mktemp)"
bash tool/lite.sh | tee "$log"
dst="$(sed -n 's/^Lite: //p' "$log")"
test -n "$dst" && test "$dst" != "$PWD" && test -f "$dst/pubspec.yaml"
cd "$dst"
sed -i '/^dependencies:/a\  liquid_glass_widgets: 1.35.0' pubspec.yaml
cp "$here/probe.lock" pubspec.lock
cp "$here/"*_test.dart test/
flutter pub get --enforce-lockfile
flutter test --no-pub -r expanded test/glass_test.dart test/edge_test.dart
cd "$root/apps/mobile"
node --input-type=module <<'JS'
import {deckSwipeIndex} from './src/deck.ts';
for(const [d,v] of [[-55,-73.33],[-64,-73.33],[-20,-950],[-19,-950]]){
  console.log('Expo distance / velocity / next',d,v,deckSwipeIndex(0,2,d,v))
}
JS
node --test tests/{ledger,widgets,outbox,rail,local-book}.test.mjs
