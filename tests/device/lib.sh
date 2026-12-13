# Wspolne funkcje testow zetaOS. Dziala na telefonie (/system/bin/sh) i pod dash z tests/mock.
# Wyniki: $OUT/results.txt, jedna linia na sprawdzenie: STAN|zestaw|nazwa|szczegoly
OUT="${ZT_OUT:-/data/local/tmp/zt/out}"
RES="$OUT/results.txt"
SUITE="${SUITE:-test}"
mkdir -p "$OUT"

rec() { # rec <STAN> <nazwa> [szczegoly]
    printf '%s|%s|%s|%s\n' "$1" "$SUITE" "$2" "${3:-}" >> "$RES"
    printf '  %-4s  %s%s\n' "$1" "$2" "${3:+  ($3)}"
}
ok()   { rec PASS "$1" "${2:-}"; }
bad()  { rec FAIL "$1" "${2:-}"; }
warn() { rec WARN "$1" "${2:-}"; }
info() { rec INFO "$1" "${2:-}"; }

# is <nazwa> <oczekiwane> <faktyczne>
is() { if [ "$2" = "$3" ]; then ok "$1"; else bad "$1" "jest: ${3:-nic}, ma byc: $2"; fi; }
# has <nazwa> <tekst> <szukany fragment>
has() { case "$2" in *"$3"*) ok "$1" ;; *) bad "$1" "brak: $3" ;; esac; }

# Zrzut ekranu do raportu.
shot() {
    if screencap -p "$OUT/$1.png" 2>/dev/null; then printf 'IMG|%s|%s|%s\n' "$SUITE" "$1" "$1.png" >> "$RES"; fi
}

# Stan aplikacji z hakow testowych (linie zeta.klucz=wartosc).
zhome() { dumpsys activity com.zetaos.home/.HomeActivity --zeta 2>/dev/null | tr -d '\r'; }
zpage() { dumpsys activity "com.zetaos.drop/.$1" --zeta $2 2>/dev/null | tr -d '\r'; }
zdrop() { dumpsys activity service com.zetaos.drop/.DropService "$@" 2>/dev/null | tr -d '\r'; }
# zval <klucz>: wartosc pierwszej linii zeta.<klucz>= ze standardowego wejscia
zval() { sed -n "s/^ *zeta\.$1=//p" | head -1; }

# Ktora aktywnosc jest na wierzchu, np. com.zetaos.drop/.DisplayActivity
resumed() {
    dumpsys activity activities 2>/dev/null | tr -d '\r' | grep -E 'mResumedActivity|ResumedActivity:' \
        | head -1 | sed -n 's/.* \([A-Za-z0-9_.]*\/[A-Za-z0-9_.$]*\).*/\1/p'
}

# Liczba crashy naszych aplikacji i SystemUI w buforze crashy.
crashes() {
    logcat -b crash -d 2>/dev/null | grep -c -E 'Process: (com\.zetaos\.|com\.android\.systemui)'
}

# Telefon musi byc wybudzony i odblokowany, inaczej testy ekranow nic nie widza.
# Ekran blokady bez kodu znika dopiero po chwili animacji, wiec czekamy, a nie sprawdzamy raz.
kg_gone() { ! dumpsys activity activities 2>/dev/null | grep -q 'mKeyguardShowing=true'; }
awake() {
    input keyevent KEYCODE_WAKEUP 2>/dev/null
    wm dismiss-keyguard 2>/dev/null
    if ! wait_for 6 kg_gone; then
        bad "telefon odblokowany" "odblokuj ekran i uruchom testy jeszcze raz"
        return 1
    fi
    sleep 1
    ok "telefon odblokowany"
}

# Rozmiar ekranu w pikselach: ustawia W i H.
screen() {
    SZ="$(wm size 2>/dev/null | tr -d '\r' | sed -n 's/.*: *\([0-9][0-9]*\)x\([0-9][0-9]*\).*/\1 \2/p' | tail -1)"
    W="${SZ% *}"; H="${SZ#* }"
}

# rect <"l,t,r,b">: ustawia RL RT RR RB
rect() {
    RL="${1%%,*}"; R_="${1#*,}"; RT="${R_%%,*}"; R_="${R_#*,}"; RR="${R_%%,*}"; RB="${R_#*,}"
}

# white <l> <t> <r> <b>: ile prawie bialych pikseli jest w prostokacie (co 6. wiersz).
# Czyta surowy zrzut ekranu, wiec nie potrzebuje niczego poza tym, co jest w systemie.
white() {
    RAW="$OUT/.cap.raw"
    screencap "$RAW" 2>/dev/null || { echo -1; return; }
    screen
    HDR=$(( ($(wc -c < "$RAW") - W * H * 4) / 4 ))
    WN=0; WY="$2"
    while [ "$WY" -lt "$4" ]; do
        WC="$(dd if="$RAW" bs=4 skip=$(( HDR + WY * W + $1 )) count=$(( $3 - $1 )) 2>/dev/null \
            | od -An -v -tu1 -w4 | while read -r r g b a; do
                if [ "${r:-0}" -gt 235 ] && [ "${g:-0}" -gt 235 ] && [ "${b:-0}" -gt 235 ]; then echo x; fi
            done | wc -l)"
        WN=$(( WN + WC ))
        WY=$(( WY + 6 ))
    done
    rm -f "$RAW"
    echo "$WN"
}

# wait_for <sekundy> <komenda...>: powtarza komende co pol sekundy, az sie uda
wait_for() {
    WT=$(( $1 * 2 )); shift
    while [ "$WT" -gt 0 ]; do
        if "$@"; then return 0; fi
        sleep 0.5
        WT=$(( WT - 1 ))
    done
    return 1
}

# gfx <pakiet>: statystyki klatek od ostatniego "reset". Ustawia:
#   GJ procent zacinajacych sie klatek (liczba calkowita albo pusto), GF liczbe klatek,
#   GD szczegoly do raportu: percentyle i to, co bylo wolne (watek UI, rysowanie, bitmapy).
gfx() {
    GX="$(dumpsys gfxinfo "$1" 2>/dev/null | tr -d '\r')"
    GJ="$(echo "$GX" | sed -n 's/^ *Janky frames: *[0-9]* *(\([0-9]*\)[.,]*[0-9]*%).*/\1/p' | head -1)"
    GF="$(echo "$GX" | sed -n 's/^ *Total frames rendered: *\([0-9]*\).*/\1/p' | head -1)"
    gnum() { echo "$GX" | sed -n "s/^ *$1: *\([0-9]*\).*/\1/p" | head -1; }
    GD="p50 $(gnum '50th percentile') ms, p90 $(gnum '90th percentile') ms, p95 $(gnum '95th percentile') ms, p99 $(gnum '99th percentile') ms"
    GD="$GD; wolne: UI $(gnum 'Number Slow UI thread'), rysowanie $(gnum 'Number Slow issue draw commands'), bitmapy $(gnum 'Number Slow bitmap uploads'), vsync $(gnum 'Number Missed Vsync')"
}

# Etapy klatki z "gfxinfo framestats": gdzie klatka traci czas. Aplikacja liczy i rysuje
# (UI, synchronizacja, rysowanie), potem oddaje klatke systemowi i czeka na wolny bufor.
# Dlugie "oddanie klatki" przy krotkim rysowaniu znaczy, ze wolny jest system, nie aplikacja.
# fmark <pakiet>: znacznik czasu najnowszej klatki, do pominiecia starszych w fstages.
fmark() {
    command -v awk > /dev/null 2>&1 || { echo 0; return; }
    dumpsys gfxinfo "$1" framestats 2>/dev/null | tr -d '\r' \
        | awk -F, '$1 == "0" && $2 + 0 > m { m = $2 + 0 } END { printf "%.0f\n", m + 0 }'
}
# fstages <pakiet> <znacznik> <plik>: ustawia FST (opis), surowe dane zostaja w $OUT/<plik>.
fstages() {
    dumpsys gfxinfo "$1" framestats 2>/dev/null | tr -d '\r' > "$OUT/$3"
    if ! command -v awk > /dev/null 2>&1; then FST="brak awk na telefonie, surowe dane: $3"; return; fi
    FST="$(awk -F, -v since="$2" '
        $1 == "Flags" { for (i = 1; i <= NF; i++) c[$i] = i; next }
        $1 == "0" && c["FrameCompleted"] && $(c["IntendedVsync"]) + 0 > since + 0 && $(c["FrameCompleted"]) + 0 > 0 {
            n++
            ui += $(c["SyncQueued"]) - $(c["IntendedVsync"])
            sy += $(c["IssueDrawCommandsStart"]) - $(c["SyncQueued"])
            dr += $(c["SwapBuffers"]) - $(c["IssueDrawCommandsStart"])
            sw += $(c["FrameCompleted"]) - $(c["SwapBuffers"])
            if (c["DequeueBufferDuration"]) dq += $(c["DequeueBufferDuration"])
            if (c["QueueBufferDuration"]) qu += $(c["QueueBufferDuration"])
            if (c["GpuCompleted"] && $(c["GpuCompleted"]) + 0 > 0) { g += $(c["GpuCompleted"]) - $(c["SwapBuffers"]); gn++ }
        }
        END {
            if (!n) { print "brak klatek do policzenia"; exit }
            printf "srednio z %d klatek: UI %.1f ms, synchronizacja %.1f, rysowanie %.1f, oddanie klatki %.1f", n, ui / n / 1e6, sy / n / 1e6, dr / n / 1e6, sw / n / 1e6
            printf " (czekanie na bufor: pobranie %.1f, zwrot %.1f)", dq / n / 1e6, qu / n / 1e6
            if (gn) printf ", GPU konczy %.1f ms po oddaniu", g / gn / 1e6
            print ""
        }' "$OUT/$3")"
}
# sfcomp <plik>: jak system sklada teraz obraz. Ustawia SFC: ile warstw sklada GPU, a ile
# sprzet. Skladanie przez GPU zabiera aplikacji czas karty graficznej.
sfcomp() {
    dumpsys SurfaceFlinger 2>/dev/null | tr -d '\r' > "$OUT/$1"
    SFC="warstwy skladane przez GPU: $(grep -c '| *CLIENT *|' "$OUT/$1"), sprzetowo: $(grep -c '| *DEVICE *|' "$OUT/$1")"
}
