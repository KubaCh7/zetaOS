#!/bin/sh
# Nakleja lapki z patches/<Aplikacja>/ na zrodla w drzewie Androida (np. patches/Trebuchet na
# packages/apps/Trebuchet). Bezpieczne do powtarzania: co juz jest nalozone, pomija.
# Uzycie przed pelnym buildem:  vendor/zetaos/tools/apply_patches.sh        (z korzenia drzewa)
# albo:  ANDROID_BUILD_TOP=~/zetaos vendor/zetaos/tools/apply_patches.sh
set -e
D="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(dirname "$D")"
TOP="${ANDROID_BUILD_TOP:-$(cd "$ROOT/../.." 2>/dev/null && pwd)}"
[ -d "$TOP/build/make" ] || { echo "Nie widze drzewa Androida w $TOP (ustaw ANDROID_BUILD_TOP)"; exit 1; }
FAIL=0
for dir in "$ROOT"/patches/*/; do
    [ -d "$dir" ] || continue
    APP="$(basename "$dir")"
    SRC="$TOP/packages/apps/$APP"
    [ -d "$SRC" ] || { echo "$APP: brak $SRC, pomijam"; continue; }
    for p in "$dir"*.patch; do
        [ -f "$p" ] || continue
        N="$(basename "$p")"
        if git -C "$SRC" apply --reverse --check "$p" >/dev/null 2>&1; then
            echo "$APP: $N juz nalozona"
        elif git -C "$SRC" apply --check "$p" >/dev/null 2>&1; then
            git -C "$SRC" apply "$p" && echo "$APP: $N nalozona"
        else
            echo "$APP: $N NIE PASUJE do tych zrodel (zmienil sie kod Trebucheta?)"; FAIL=1
        fi
    done
done
exit $FAIL
