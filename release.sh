#!/bin/bash
# Аналог `yarn release:fix` из clicksink: ./release.sh [fix|minor|major] (по умолчанию fix).
# Поднимает версию в app/build.gradle.kts, коммитит «chore(release): X.Y.Z», ставит тег vX.Y.Z
# и пушит. Сборку и GitHub Release делает CI по тегу (.github/workflows/release.yml).
# Перед запуском допишите в CHANGELOG.md раздел «## X.Y.Z» — из него берётся текст релиза.
set -euo pipefail
cd "$(dirname "$0")"

BUMP="${1:-fix}"
F=app/build.gradle.kts

[[ "$(git branch --show-current)" == main ]] || { echo "Релиз делается из main"; exit 1; }
# CI собирает из тега: незакоммиченное в релиз не попадёт. CHANGELOG закоммитим вместе с версией.
[[ -z "$(git status --porcelain -- . ':!CHANGELOG.md')" ]] || { echo "Сначала закоммитьте изменения:"; git status --short; exit 1; }

cur=$(sed -nE 's/^val appVersionName = "([0-9]+\.[0-9]+\.[0-9]+)"/\1/p' "$F")
code=$(sed -nE 's/^ *versionCode = ([0-9]+)$/\1/p' "$F")
[[ -n "$cur" && -n "$code" ]] || { echo "Не нашёл версию в $F"; exit 1; }
IFS=. read -r major minor patch <<< "$cur"
case "$BUMP" in
  major) major=$((major + 1)); minor=0; patch=0 ;;
  minor) minor=$((minor + 1)); patch=0 ;;
  fix)   patch=$((patch + 1)) ;;
  *) echo "Использование: $0 [fix|minor|major]"; exit 1 ;;
esac
ver="$major.$minor.$patch"

grep -qx "## $ver" CHANGELOG.md || { echo "В CHANGELOG.md нет раздела «## ${ver}»"; exit 1; }
git rev-parse -q --verify "refs/tags/v$ver" >/dev/null && { echo "Тег v$ver уже есть"; exit 1; }

perl -pi -e "s/^val appVersionName = \".*\"/val appVersionName = \"$ver\"/; s/^( *versionCode = )\d+\$/\${1}$((code + 1))/" "$F"
git commit -m "chore(release): $ver" -- "$F" CHANGELOG.md
git tag "v$ver"
# Всё или ничего: иначе при отставшем main ушёл бы только тег, и CI собрал бы старый код.
git push --atomic origin HEAD "v$ver"
echo "Релиз $cur → $ver (versionCode $((code + 1))): сборка идёт в GitHub Actions."
