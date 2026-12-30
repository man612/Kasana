#!/usr/bin/env bash
# Optional project-local design references. Never run upstream scripts or enable hooks.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
mkdir -p .agents/skills
tmp=$(mktemp -d)
trap 'rm -r -- "$tmp"' EXIT
while read -r repo sha prefix skills; do
  src="$tmp/${repo%/*}"
  if [[ -n "${LAJUR_SKILL_SOURCES:-}" && -d "$LAJUR_SKILL_SOURCES/$repo" ]]; then
    src="$LAJUR_SKILL_SOURCES/$repo"
  else
    git init -q "$src"
    git -C "$src" fetch -q --depth=1 "https://github.com/$repo.git" "$sha"
  fi
  test "$(git -C "$src" rev-parse "$sha^{commit}")" = "$sha"
  for name in $skills; do
    dst=".agents/skills/$name"
    if [[ -e "$dst" ]]; then
      [[ -f "$dst/.source" && "$(cat "$dst/.source")" == "$repo $sha" ]] || { echo "Periksa $dst sebelum mengganti" >&2; exit 1; }
      continue
    fi
    out="$tmp/$name"
    mkdir -p "$out"
    while read -r file; do
      case "$file" in
        "$prefix/$name/"*.md) path=${file#"$prefix/$name/"} ;;
        LICENSE|LICENSE.md|NOTICE.md) path="UPSTREAM-$file" ;;
        *) continue ;;
      esac
      mkdir -p "$out/$(dirname "$path")"
      git -C "$src" show "$sha:$file" > "$out/$path"
    done < <(git -C "$src" ls-tree -r --name-only "$sha" -- "$prefix/$name/" LICENSE LICENSE.md NOTICE.md)
    test -s "$out/SKILL.md"
    echo "$repo $sha" > "$out/.source"
    mv "$out" "$dst"
  done
done < scripts/design-skills.lock
