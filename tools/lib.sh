# Wspolne funkcje dla tools/ i tests/. Uzycie: . "$(dirname "$0")/../tools/lib.sh"
# Wybiera adb: pod WSL Linuksowe adb nie widzi telefonu, wiec bierzemy adb.exe z Windows.
if [ -n "$ADB" ]; then :
elif command -v adb.exe >/dev/null 2>&1; then ADB=adb.exe
elif command -v adb >/dev/null 2>&1; then ADB=adb
else ADB=
fi
case "$ADB" in *.exe) ADB_WIN=1 ;; *) ADB_WIN=0 ;; esac

# Sciezka pliku w formie, ktora rozumie wybrane adb.
# Starsze wslpath nie tlumaczy sciezki, ktora jeszcze nie istnieje (np. katalog na wyniki),
# wiec wtedy tlumaczymy istniejacy katalog nadrzedny i doklejamy nazwe.
apath() {
    if [ "$ADB_WIN" = 1 ] && command -v wslpath >/dev/null 2>&1; then
        if [ -e "$1" ]; then wslpath -w "$1"
        else printf '%s\\%s\n' "$(wslpath -w "$(dirname "$1")")" "$(basename "$1")"; fi
    else
        printf '%s\n' "$1"
    fi
}

# adb bez znakow CR, ktore dokleja adb.exe.
adbq() { "$ADB" "$@" 2>&1 | tr -d '\r'; }

need_phone() {
    if [ -z "$ADB" ]; then
        echo "Nie znalazlem adb. W Ubuntu pod WSL potrzebne jest adb.exe z Windows w PATH."
        echo "Zamiast tego uruchom w PowerShell wersje .ps1 tego skryptu."
        return 1
    fi
    st=$(adbq get-state | tail -1)
    if [ "$st" != "device" ]; then
        echo "Telefon nie jest gotowy (adb get-state: ${st:-brak}). Podlacz kabel i zezwol na debugowanie USB."
        return 1
    fi
}
