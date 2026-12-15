#!/usr/bin/env bash
# Install a checksummed full JDK (not a JRE) in the isolated Lajur home.
set -euo pipefail

[[ ${1-} != --help && ${1-} != -h ]] || { echo "usage: $0 (no arguments)"; exit 0; }
(( $# == 0 )) || { echo 'This script takes no arguments.' >&2; exit 2; }
[[ "$(uname -s)" = Linux && "$(uname -m)" = x86_64 ]] || {
  echo 'Pinned JDK archive is for Linux x86_64 only.' >&2; exit 3;
}
for bin in curl tar sha256sum mktemp flock; do
  command -v "$bin" >/dev/null || { printf 'Tool required: %s\n' "$bin" >&2; exit 3; }
done
root="$HOME/.local/share/lajur-android"
jdk="$root/jdk-17"
version=17.0.21.1
revision=2
sha=0b0ac5eab6db6abaec68c9913bcddb31321e5da411c45073d520d9c125e6f7b4
is_full_jdk() {
  [[ -f "$1/release" && -x "$1/bin/java" && -x "$1/bin/javac" && -x "$1/bin/jlink" ]] &&
    grep -Fxq "JAVA_VERSION=\"$version\"" "$1/release" &&
    grep -Fxq 'IMPLEMENTOR="Eclipse Adoptium"' "$1/release"
}
if ! is_full_jdk "$jdk"; then
  mkdir -p "$root"
  exec 9>"$root/.jdk-setup.lock"
  flock -n 9 || { echo 'Another Lajur JDK setup is active.' >&2; exit 3; }
  if ! is_full_jdk "$jdk"; then
    [[ ! -e "$jdk" ]] || { echo 'Existing Lajur JDK path is not the pinned full JDK; leave it untouched.' >&2; exit 3; }
    tmp=$(mktemp -d "$root/.jdk.XXXXXXXX")
    trap 'rm -rf -- "$tmp"' EXIT
    curl --fail --silent --show-error --location --proto '=https' --proto-redir '=https' \
      --retry 2 --connect-timeout 15 --max-time 240 \
      "https://github.com/adoptium/temurin17-binaries/releases/download/jdk-${version}%2B${revision}/OpenJDK17U-jdk_x64_linux_hotspot_${version}_${revision}.tar.gz" \
      -o "$tmp/jdk.tar.gz"
    printf '%s  %s\n' "$sha" "$tmp/jdk.tar.gz" | sha256sum -c -
    mkdir "$tmp/unpacked"
    tar -xzf "$tmp/jdk.tar.gz" --strip-components=1 -C "$tmp/unpacked"
    is_full_jdk "$tmp/unpacked" || { echo 'Verified archive did not contain the expected full JDK.' >&2; exit 1; }
    mv -- "$tmp/unpacked" "$jdk"
  fi
fi
"$jdk/bin/java" -version
"$jdk/bin/javac" -version
"$jdk/bin/jlink" --version
