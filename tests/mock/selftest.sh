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
for c in getprop cmd pidof settings logcat wm input sleep screencap am dumpsys monkey; do
    printf '#!/bin/sh\nexec sh "%s/android.sh" %s "$@"\n' "$D" "$c" > "$TMP/bin/$c"
    chmod +x "$TMP/bin/$c"
done
BAD=0

# scenario <nazwa> <oczekiwany kod 0|1> <fragment, ktory musi byc w wynikach>...
scenario() {
    NAME="$1"; WANT="$2"; shift 2
    rm -rf "$TMP/out" "$TMP/state"
    ZT_MOCK="$NAME" ZT_STATE="$TMP/state" ZT_OUT="$TMP/out" PATH="$TMP/bin:$PATH" \
        ZT_SRC_HOME=1111111111111111 ZT_SRC_DROP=2222222222222222 \
        "$SH" "$ROOT/tests/device/run.sh" all > "$TMP/log" 2>&1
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
scenario ok 0 "PASS|smoke|proces kropli dziala" "PASS|smoke|ZetaHome: na telefonie jest kod z repo" "PASS|smoke|ZetaDrop: na telefonie jest kod z repo" "PASS|settings|LanguageActivity jest na wierzchu" "PASS|settings|strony nie zglosily bledow" \
    "PASS|home|pod szuflada nie widac karty z ekranu glownego" "PASS|home|Enter otwiera pierwsze trafienie (Ustawienia)" \
    "PASS|home|styl ikon glass: ekran przebudowany" "PASS|home|nieznany styl ikon jest odrzucany" "PASS|home|Home wraca na pierwsza strone" \
    "PASS|home|dock wlaczony" "PASS|home|przytrzymanie i przesuniecie podnosi ikone" "PASS|home|upuszczona ikona trafia na nowe miejsce" "PASS|home|uklad wraca do stanu sprzed testu" "PASS|home|dock wraca do stanu sprzed testu" \
    "PASS|drop|zmiana glosnosci pokazuje poziom w kropli" "PASS|drop|podlaczenie ladowarki pokazuje krople ladowania" \
    "PASS|drop|powiadomienie pojawia sie w kropli" "PASS|drop|kafel Latarka przelacza latarke" "PASS|drop|Wstecz zamyka szybkie ustawienia" \
    "PASS|drop|wyglad CALL" "PASS|perf|ekran glowny, strony: zacinajace sie klatki" "PASS|perf|ekran glowny, szuflada: zacinajace sie klatki" \
    "PASS|perf|szybkie ustawienia: zacinajace sie klatki" "INFO|perf|szybkie ustawienia bez rozmycia systemowego: zacinajace sie klatki" \
    "p90 9 ms" "rysowanie 11" "INFO|perf|ekran glowny, szuflada: etapy klatki|srednio z 2 klatek: UI 2.0 ms, synchronizacja 1.0, rysowanie 1.0, oddanie klatki 2.0 (czekanie na bufor: pobranie 0.5, zwrot 1.0), GPU konczy 5.0 ms po oddaniu" \
    "INFO|perf|szybkie ustawienia: skladanie obrazu|warstwy skladane przez GPU: 0, sprzetowo: 2" "PASS|monkey|monkey: brak crashy"
scenario noblur 0 "WARN|smoke|blur systemu wlaczony w buildzie" "INFO|perf|szybkie ustawienia|ten build nie ma rozmycia systemowego"
scenario nodrop 1 "FAIL|smoke|proces kropli dziala" "FAIL|smoke|okno kropli jest na ekranie"
scenario nolistener 1 "FAIL|smoke|nasluch powiadomien wlaczony" "FAIL|smoke|nasluch powiadomien podlaczony"
scenario nothome 1 "FAIL|smoke|ZetaHome jest domyslnym ekranem glownym"
scenario nohomeactivity 1 "FAIL|smoke|ekran glowny odpowiada" "FAIL|home|ekran glowny odpowiada"
scenario slowdrop 0 "PASS|smoke|proces kropli dziala"
scenario actoff 0 "INFO|drop|zmiana glosnosci pokazuje poziom w kropli"
scenario dnd 0 "INFO|drop|powiadomienie pojawia sie w kropli"
scenario dropoff 0 "INFO|drop|kropla"
scenario cardup 0 "PASS|drop|pociagniecie kropli otwiera szybkie ustawienia" "PASS|drop|kafel Latarka przelacza latarke"
scenario noglass 1 "FAIL|smoke|szklo ma rozmyta tapete"
scenario oldhome 1 "FAIL|smoke|ekran glowny odpowiada" "FAIL|home|ekran glowny odpowiada"
scenario oldcode 1 "FAIL|smoke|ZetaHome: na telefonie jest kod z repo" "FAIL|smoke|ZetaDrop: na telefonie jest kod z repo"
scenario crash 1 "FAIL|smoke|brak crashy zetaOS i SystemUI" "FAIL|settings|brak crashy w czasie testu stron"
scenario wrongpage 1 "FAIL|settings|BatteryActivity jest na wierzchu"
scenario brokenlink 1 "FAIL|settings|SecurityActivity: linki prowadza do istniejacych stron"
scenario pageerror 1 "FAIL|settings|strony nie zglosily bledow"
scenario locked 1 "FAIL|settings|telefon odblokowany"
scenario ghost 1 "FAIL|home|pod szuflada nie widac karty z ekranu glownego"
scenario nodrawer 1 "FAIL|home|machniecie w gore otwiera szuflade"
scenario nosearch 1 "FAIL|home|pisanie trafia do pola szukania"
scenario badstyle 1 "FAIL|home|styl ikon apple: ekran przebudowany"
scenario nodrag 1 "FAIL|home|przytrzymanie i przesuniecie podnosi ikone" "FAIL|home|upuszczona ikona trafia na nowe miejsce"
scenario nodock 1 "FAIL|home|dock wlaczony"
scenario novolume 1 "FAIL|drop|zmiana glosnosci pokazuje poziom w kropli"
scenario nocharge 1 "FAIL|drop|podlaczenie ladowarki pokazuje krople ladowania"
scenario nonotif 1 "FAIL|drop|powiadomienie pojawia sie w kropli"
scenario noqs 1 "FAIL|drop|pociagniecie kropli otwiera szybkie ustawienia"
scenario notorch 1 "FAIL|drop|kafel Latarka przelacza latarke"
scenario qsnoback 1 "FAIL|drop|Wstecz zamyka szybkie ustawienia"
scenario janky 1 "FAIL|perf|ekran glowny, strony: zacinajace sie klatki" "FAIL|perf|ekran glowny, szuflada: zacinajace sie klatki" "FAIL|perf|szybkie ustawienia: zacinajace sie klatki"
scenario blurslow 1 "PASS|perf|ekran glowny, szuflada: zacinajace sie klatki" "FAIL|perf|szybkie ustawienia: zacinajace sie klatki|15% z 300 klatek" \
    "INFO|perf|szybkie ustawienia bez rozmycia systemowego: zacinajace sie klatki|2% z 300 klatek"
scenario bufwait 0 "oddanie klatki 20.0 (czekanie na bufor: pobranie 18.0, zwrot 1.0)" "warstwy skladane przez GPU: 2, sprzetowo: 0"
scenario slowunlock 0 "PASS|settings|telefon odblokowany" "PASS|settings|LanguageActivity jest na wierzchu"
scenario monkeycrash 1 "FAIL|monkey|monkey: brak crashy" "FAIL|monkey|monkey: wszystkie zdarzenia wyslane"

# tools/lib.sh pod WSL: starsze wslpath odmawia sciezki, ktora jeszcze nie istnieje.
# Katalog na wyniki z telefonu wlasnie taki jest, a mimo to musi dac sie przetlumaczyc.
mkdir -p "$TMP/wsl/bin" "$TMP/wsl/repo/out"
cat > "$TMP/wsl/bin/wslpath" <<'WSL'
#!/bin/sh
# udaje stare wslpath: tlumaczy tylko to, co istnieje
[ "$1" = -w ] || exit 1
[ -e "$2" ] || { echo "wslpath: $2: No such file or directory" >&2; exit 1; }
printf 'W:%s\n' "$(printf '%s' "$2" | tr / '\\')"
WSL
printf '#!/bin/sh\nexit 0\n' > "$TMP/wsl/bin/adb.exe"
chmod +x "$TMP/wsl/bin/wslpath" "$TMP/wsl/bin/adb.exe"
GOT="$(PATH="$TMP/wsl/bin:$PATH" ADB= "$SH" -c ". '$ROOT/tools/lib.sh'; apath '$TMP/wsl/repo/out/phone'" 2>&1)"
WANT="W:$(printf '%s' "$TMP/wsl/repo/out" | tr / '\\')\\phone"
if [ "$GOT" = "$WANT" ]; then echo "  PASS  sciezka na wyniki pod WSL (katalog jeszcze nie istnieje)"
else echo "  FAIL  sciezka na wyniki pod WSL: jest '$GOT', ma byc '$WANT'"; BAD=1; fi
GOT="$(PATH="$TMP/wsl/bin:$PATH" ADB= "$SH" -c ". '$ROOT/tools/lib.sh'; apath '$TMP/wsl/repo/out'" 2>&1)"
WANT="W:$(printf '%s' "$TMP/wsl/repo/out" | tr / '\\')"
if [ "$GOT" = "$WANT" ]; then echo "  PASS  sciezka istniejacego pliku pod WSL"
else echo "  FAIL  sciezka istniejacego pliku pod WSL: jest '$GOT', ma byc '$WANT'"; BAD=1; fi

# Kilka urzadzen adb naraz: telefon na kablu wybierany sam, a gdy sie nie da, jasna podpowiedz.
fake_adb() { # fake_adb <linie listy urzadzen>
    { echo '#!/bin/sh'; echo 'case "$1" in'
      echo "  devices) echo 'List of devices attached'; printf '%b' '$1' ;;"
      echo '  get-state) if [ -n "$ANDROID_SERIAL" ]; then echo device; else echo "error: more than one device/emulator"; fi ;;'
      echo 'esac'; } > "$TMP/wsl/bin/adb.exe"
    chmod +x "$TMP/wsl/bin/adb.exe"
}
fake_adb 'emulator-5554\tdevice\nR58M000000X\tdevice\n'
GOT="$(PATH="$TMP/wsl/bin:$PATH" ADB= ANDROID_SERIAL= "$SH" -c ". '$ROOT/tools/lib.sh'; need_phone && echo \"wybrany=\$ANDROID_SERIAL wslenv=\$WSLENV\"" 2>&1 | tail -1)"
case "$GOT" in "wybrany=R58M000000X wslenv="*ANDROID_SERIAL*) echo "  PASS  emulator i telefon: wybrany telefon" ;;
    *) echo "  FAIL  emulator i telefon: $GOT"; BAD=1 ;; esac
fake_adb 'R58M000000X\tdevice\nR58M000000Y\tdevice\n'
GOT="$(PATH="$TMP/wsl/bin:$PATH" ADB= ANDROID_SERIAL= "$SH" -c ". '$ROOT/tools/lib.sh'; need_phone; echo rc=\$?" 2>&1)"
case "$GOT" in *"export ANDROID_SERIAL="*"rc=1") echo "  PASS  dwa telefony: podpowiedz zamiast mylacego komunikatu" ;;
    *) echo "  FAIL  dwa telefony: $GOT"; BAD=1 ;; esac
exit $BAD
