#!/bin/sh
# Testy zetaOS na telefonie. Uzycie w Ubuntu (WSL): ./tests/run_all.sh [smoke settings ...]
# Skrypty z tests/device ida na telefon, tam sie wykonuja, a wyniki i zrzuty wracaja do
# tests/out/phone. Raport: tests/out/phone/report.html
D="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(dirname "$D")"
. "$ROOT/tools/lib.sh"
need_phone || exit 1
DEV=/data/local/tmp/zt
adbq shell "rm -rf $DEV; mkdir -p $DEV/out" > /dev/null
for f in "$D"/device/*.sh; do "$ADB" push "$(apath "$f")" "$DEV/" > /dev/null 2>&1; done
# Odciski zrodel z repo: smoke porownuje je z tym, co podaja aplikacje na telefonie.
SRC_HOME="$(head -1 "$ROOT/packages/ZetaHome/assets/zeta_src.txt" 2>/dev/null | tr -cd '0-9a-f')"
SRC_DROP="$(head -1 "$ROOT/packages/ZetaDrop/assets/zeta_src.txt" 2>/dev/null | tr -cd '0-9a-f')"
"$ADB" shell "ZT_SRC_HOME=$SRC_HOME ZT_SRC_DROP=$SRC_DROP sh $DEV/run.sh $*" | tr -d '\r'
RC="$("$ADB" shell "grep -c '^FAIL|' $DEV/out/results.txt" 2>/dev/null | tr -d '\r')"
rm -rf "$ROOT/tests/out/phone"
mkdir -p "$ROOT/tests/out"
"$ADB" pull "$DEV/out" "$(apath "$ROOT/tests/out/phone")" > /dev/null 2>&1
echo "Raport: $(apath "$ROOT/tests/out/phone/report.html")"
[ "${RC:-1}" = 0 ]
