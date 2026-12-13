#!/bin/sh
# Sprawdza skrypty z tests/device bez telefonu: uruchamia je na udawanym Androidzie
# (tests/mock/android.sh) i pilnuje, zeby przechodzily, kiedy jest dobrze, i NIE
# przechodzily, kiedy cos jest zepsute. Test, ktory nie umie oblac, nic nie sprawdza.
D="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$D/../.." && pwd)"
SH="$(command -v dash || command -v sh)"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
mkdir -p "$TMP/bin"
for c in getprop cmd pidof settings logcat wm input sleep screencap am dumpsys; do
    printf '#!/bin/sh\nexec sh "%s/android.sh" %s "$@"\n' "$D" "$c" > "$TMP/bin/$c"
    chmod +x "$TMP/bin/$c"
done
BAD=0

# scenario <nazwa> <oczekiwany kod 0|1> <fragment, ktory musi byc w wynikach>...
scenario() {
    NAME="$1"; WANT="$2"; shift 2
    rm -rf "$TMP/out"
    ZT_MOCK="$NAME" ZT_STATE="$TMP/state" ZT_OUT="$TMP/out" PATH="$TMP/bin:$PATH" \
        "$SH" "$ROOT/tests/device/run.sh" smoke settings > "$TMP/log" 2>&1
    GOT=$?
    [ "$GOT" = 0 ] || GOT=1
    RESULT=ok
    [ "$GOT" = "$WANT" ] || RESULT="kod $GOT zamiast $WANT"
    for NEED in "$@"; do
        grep -q -F "$NEED" "$TMP/out/results.txt" 2>/dev/null || RESULT="brak w wynikach: $NEED"
    done
    grep -q '<table>' "$TMP/out/report.html" 2>/dev/null || RESULT="brak raportu HTML"
    if grep -q -E 'not found|syntax error|unexpected|bad substitution' "$TMP/log"; then RESULT="blad skryptu: $(grep -m1 -E 'not found|syntax error|unexpected|bad substitution' "$TMP/log")"; fi
    if [ "$RESULT" = ok ]; then echo "  PASS  scenariusz $NAME"; else echo "  FAIL  scenariusz $NAME: $RESULT"; BAD=1; sed 's/^/        /' "$TMP/log" | tail -12; fi
}

echo "== autotest skryptow testowych ($SH)"
scenario ok 0 "PASS|smoke|proces kropli dziala" "PASS|settings|LanguageActivity jest na wierzchu" "PASS|settings|strony nie zglosily bledow"
scenario noblur 0 "WARN|smoke|blur systemu wlaczony w buildzie"
scenario nodrop 1 "FAIL|smoke|proces kropli dziala" "FAIL|smoke|okno kropli jest na ekranie"
scenario nolistener 1 "FAIL|smoke|nasluch powiadomien wlaczony" "FAIL|smoke|nasluch powiadomien podlaczony"
scenario nothome 1 "FAIL|smoke|ZetaHome jest domyslnym ekranem glownym"
scenario noglass 1 "FAIL|smoke|szklo ma rozmyta tapete"
scenario oldhome 1 "FAIL|smoke|ekran glowny odpowiada"
scenario crash 1 "FAIL|smoke|brak crashy zetaOS i SystemUI" "FAIL|settings|brak crashy w czasie testu stron"
scenario wrongpage 1 "FAIL|settings|BatteryActivity jest na wierzchu"
scenario brokenlink 1 "FAIL|settings|SecurityActivity: linki prowadza do istniejacych stron"
scenario pageerror 1 "FAIL|settings|strony nie zglosily bledow"
scenario locked 1 "FAIL|settings|telefon odblokowany"
exit $BAD
