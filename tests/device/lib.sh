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
awake() {
    input keyevent KEYCODE_WAKEUP 2>/dev/null
    wm dismiss-keyguard 2>/dev/null
    sleep 1
    if dumpsys activity activities 2>/dev/null | grep -q 'mKeyguardShowing=true'; then
        bad "telefon odblokowany" "odblokuj ekran i uruchom testy jeszcze raz"
        return 1
    fi
    ok "telefon odblokowany"
}
