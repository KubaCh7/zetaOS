# Smoke test po flashu albo po instalacji APK: czy system i obie aplikacje zyja.
SUITE=smoke
echo "== smoke"

is "system wystartowal (sys.boot_completed)" 1 "$(getprop sys.boot_completed)"

V="$(getprop ro.zetaos.version)"
if [ -n "$V" ]; then ok "wersja zetaOS" "$V"; else bad "wersja zetaOS" "brak ro.zetaos.version: to nie jest build zetaOS"; fi

if [ "$(getprop ro.surface_flinger.supports_background_blur)" = 1 ]; then ok "blur systemu wlaczony w buildzie"
else warn "blur systemu wlaczony w buildzie" "brak wlasciwosci: potrzebny nowszy pelny build, szklo uzywa rozmytej tapety"; fi

# Co otwiera przycisk Home. (Android 11 nie ma "cmd role get-role-holders".)
HA="$(cmd package resolve-activity --components -a android.intent.action.MAIN -c android.intent.category.HOME 2>&1 | tr -d '\r' | tail -1)"
case "$HA" in
    com.zetaos.home/*) ok "ZetaHome jest domyslnym ekranem glownym" ;;
    *) bad "ZetaHome jest domyslnym ekranem glownym" "przycisk Home otwiera: ${HA:-nic}. Ustaw: adb shell cmd package set-home-activity com.zetaos.home/.HomeActivity" ;;
esac

# Czy na telefonie jest kod z tego repo: aplikacja podaje odcisk zrodel, z ktorych ja zbudowano,
# a tests/run_all przekazuje odcisk z repo. Bez tego reszta wynikow moglaby opisywac stara wersje.
samecode() { # samecode <aplikacja> <odcisk z repo> <stan aplikacji z dumpsys>
    [ -n "$2" ] || return 0
    # aplikacja nie odpowiada albo nie ma hakow testowych: mowi o tym inne sprawdzenie
    echo "$3" | grep -q '^ *zeta\.' || return 0
    SC="$(echo "$3" | zval src)"
    if [ "$SC" = "$2" ]; then ok "$1: na telefonie jest kod z repo" "$SC"
    else bad "$1: na telefonie jest kod z repo" "telefon: ${SC:-starsza wersja}, repo: $2. Uruchom tools/install i testy jeszcze raz"; fi
}

# Tuz po instalacji system dopiero podlacza uslugi kropli: chwila cierpliwosci.
drop_up() { [ -n "$(pidof com.zetaos.drop)" ]; }
if wait_for 10 drop_up; then ok "proces kropli dziala"; else bad "proces kropli dziala" "pidof com.zetaos.drop nic nie zwrocil"; fi
D="$(zdrop)"
samecode ZetaDrop "$ZT_SRC_DROP" "$D"
is "okno kropli jest na ekranie" true "$(echo "$D" | zval win.drop)"
has "nasluch powiadomien wlaczony" "$(settings get secure enabled_notification_listeners)" com.zetaos.drop/
is "nasluch powiadomien podlaczony" true "$(echo "$D" | zval listener.connected)"
has "usluga klawiszy glosnosci wlaczona" "$(settings get secure enabled_accessibility_services)" com.zetaos.drop/
is "usluga klawiszy glosnosci podlaczona" true "$(echo "$D" | zval keys.connected)"

H="$(zhome)"
samecode ZetaHome "$ZT_SRC_HOME" "$H"
# Pusty wynik to za malo: gdy ZetaHome nie dziala albo jest stary, dumpsys tez cos wypisuje.
HV="$(echo "$H" | zval version)"
if [ -z "$HV" ]; then bad "ekran glowny odpowiada" "brak stanu z dumpsys: stara wersja ZetaHome albo nie jest uruchomiony"
else
    ok "ekran glowny odpowiada" "wersja $HV"
    if [ "$(echo "$H" | zval glass.ready)" = true ]; then ok "szklo ma rozmyta tapete"
    else bad "szklo ma rozmyta tapete" "ZetaHome nie moze odczytac tapety: uruchom tools/install albo zflashuj nowy build"; fi
fi

N="$(crashes)"
if [ "$N" = 0 ]; then ok "brak crashy zetaOS i SystemUI"; else bad "brak crashy zetaOS i SystemUI" "$N w logcat -b crash"; fi

# Informacje do raportu (nic nie oceniaja).
for p in com.zetaos.home com.zetaos.drop; do
    P="$(dumpsys package "$p" 2>/dev/null | tr -d '\r')"
    VC="$(echo "$P" | sed -n 's/^ *versionCode=\([0-9]*\).*/\1/p' | head -1)"
    CP="$(echo "$P" | sed -n 's/^ *codePath=//p' | head -1)"
    case "$CP" in
        /data/*) info "$p" "wersja $VC, kopia z adb w $CP" ;;
        *) info "$p" "wersja $VC, z ROM-u: $CP" ;;
    esac
done
case "$(settings get secure navigation_mode)" in
    2) info "nawigacja" "gesty" ;;
    0) info "nawigacja" "3 przyciski: zamykanie do ikony dziala tylko dla gestu w gore" ;;
    *) info "nawigacja" "tryb $(settings get secure navigation_mode)" ;;
esac
info "ROM" "$(getprop ro.lineage.version), zbudowany $(getprop ro.build.date)"
info "ekran" "$(wm size 2>/dev/null | tr -d '\r' | head -1), $(wm density 2>/dev/null | tr -d '\r' | head -1)"
info "biala lista uprawnien" "ro.control_privapp_permissions=$(getprop ro.control_privapp_permissions)"
