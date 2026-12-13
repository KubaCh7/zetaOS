# Smoke test po flashu albo po instalacji APK: czy system i obie aplikacje zyja.
SUITE=smoke
echo "== smoke"

is "system wystartowal (sys.boot_completed)" 1 "$(getprop sys.boot_completed)"

V="$(getprop ro.zetaos.version)"
if [ -n "$V" ]; then ok "wersja zetaOS" "$V"; else bad "wersja zetaOS" "brak ro.zetaos.version: to nie jest build zetaOS"; fi

if [ "$(getprop ro.surface_flinger.supports_background_blur)" = 1 ]; then ok "blur systemu wlaczony w buildzie"
else warn "blur systemu wlaczony w buildzie" "brak wlasciwosci: potrzebny nowszy pelny build, szklo uzywa rozmytej tapety"; fi

has "ZetaHome jest domyslnym ekranem glownym" "$(cmd role get-role-holders android.app.role.HOME 2>&1)" com.zetaos.home

if [ -n "$(pidof com.zetaos.drop)" ]; then ok "proces kropli dziala"; else bad "proces kropli dziala" "pidof com.zetaos.drop nic nie zwrocil"; fi
D="$(zdrop)"
is "okno kropli jest na ekranie" true "$(echo "$D" | zval win.drop)"
has "nasluch powiadomien wlaczony" "$(settings get secure enabled_notification_listeners)" com.zetaos.drop/
is "nasluch powiadomien podlaczony" true "$(echo "$D" | zval listener.connected)"
has "usluga klawiszy glosnosci wlaczona" "$(settings get secure enabled_accessibility_services)" com.zetaos.drop/
is "usluga klawiszy glosnosci podlaczona" true "$(echo "$D" | zval keys.connected)"

H="$(zhome)"
if [ -z "$H" ]; then bad "ekran glowny odpowiada" "brak stanu z dumpsys: stara wersja ZetaHome albo proces nie dziala"
else
    ok "ekran glowny odpowiada" "wersja $(echo "$H" | zval version)"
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
info "ekran" "$(wm size 2>/dev/null | tr -d '\r' | head -1), $(wm density 2>/dev/null | tr -d '\r' | head -1)"
info "biala lista uprawnien" "ro.control_privapp_permissions=$(getprop ro.control_privapp_permissions)"
