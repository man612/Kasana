#!/usr/bin/env bash
# Run with the JDK and Android build-tools on PATH. Example usage in README.md.
set -euo pipefail
apk=$1
src=$2
echo 'Artefak'
sha256sum "$apk" "$src"
apksigner verify --verbose "$apk" |grep -E 'Verifies|^Verified.*true'
aapt dump badging "$apk" |grep -E '^package:|^launchable-activity'
echo 'Berkas HTML dan JavaScript dalam APK'
unzip -Z1 "$apk"|awk '/\.(html?|js|mjs|wasm)$/{print; n++} END{print n+0}'
echo 'Kelas dan panggilan terpilih dalam DEX APK'
dexdump -d "$apk" |grep -E "Class descriptor.*Llajur/studio/(MainActivity|DashboardKt|WalletKt|GlassKt);|invoke-static.*(Llajur/studio/(DashboardKt;.StudioDashboard|WalletKt;.WalletDeck|GlassKt;.Crystal):|Landroidx/activity/compose/ComponentActivityKt;.setContent)" |cut -c1-215
echo 'Plugin KMP dan target modul design'
unzip -p "$src" design/build.gradle.kts|grep -E 'multiplatform|androidTarget|jvm\(|ios|commonMain'
echo 'Kode sumber modul aplikasi'
unzip -p "$src" app/src/main/kotlin/lajur/studio/MainActivity.kt|grep -E 'setContent|StudioDashboard|class MainActivity'
echo 'Sumber UI bersama dalam ZIP'
unzip -Z1 "$src"|grep '^design/src/commonMain.*kt$'
echo 'Referensi WebView atau WebKit di sumber bersama dan peluncur Android'
unzip -p "$src" 'design/src/commonMain/*.kt' 'app/src/main/*.kt' 'lajur/src/commonMain/*.kt' |awk '/WebView|android.webkit/{print;n++} END{print n+0}'

echo 'Asal gambar di galeri'
unzip -p "$src" scripts/gallery.py |grep -E "images=root|data:images?|data:image/png" |cut -c1-160
echo 'Cara gambar dibuat oleh tes desktop'
unzip -p "$src" design/src/desktopTest/kotlin/lajur/studio/StudioTest.kt |grep -E 'val scene=ImageComposeScene|return scene.render|StudioDashboard\(state|File\("build/'
