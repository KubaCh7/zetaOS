#!/bin/sh
# Instaluje prebuilt/*.apk na telefonie i ustawia to, czego potrzebuja po instalacji przez adb.
# Uzycie w Ubuntu (WSL): ./tools/install.sh        W PowerShell: tools\install.ps1
D="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(dirname "$D")"
. "$D/lib.sh"
need_phone || exit 1
FAIL=0
for N in ZetaDrop ZetaHome ZetaWalls ZetaApps; do
    OUT="$(adbq install -r "$(apath "$ROOT/prebuilt/$N.apk")")"
    case "$OUT" in
        *Success*) echo "$N: zainstalowano" ;;
        *VERSION_DOWNGRADE*) echo "$N: telefon ma juz te wersje albo nowsza z ROM-u, pomijam" ;;
        *) echo "$N: BLAD"; echo "$OUT" | tail -3; FAIL=1 ;;
    esac
done
# Na ROM-ie sprzed poprawki ZetaHome nie moze czytac tapety przez uprawnienie systemowe:
# to uprawnienie daje mu tapete do szkla. Po nowym pelnym buildzie nie jest juz potrzebne.
adbq shell pm grant com.zetaos.home android.permission.READ_EXTERNAL_STORAGE > /dev/null
# Zegar, Galeria i Dyktafon: zdjecia i mikrofon bez pytania.
for PERM in READ_EXTERNAL_STORAGE RECORD_AUDIO READ_CALENDAR READ_CONTACTS CALL_PHONE READ_CALL_LOG READ_SMS SEND_SMS CAMERA; do adbq shell pm grant com.zetaos.apps android.permission.$PERM > /dev/null; done
# Pliki: dostep do wszystkich plikow.
adbq shell appops set com.zetaos.apps MANAGE_EXTERNAL_STORAGE allow > /dev/null
# Nasluch powiadomien dla kropli (aplikacja nie moze wlaczyc go sobie sama).
adbq shell cmd notification allow_listener com.zetaos.drop/com.zetaos.drop.NotifListener > /dev/null
# Ekran glowny od nowa, zeby szklo wczytalo tapete.
adbq shell am force-stop com.zetaos.home > /dev/null
adbq shell am start -a android.intent.action.MAIN -c android.intent.category.HOME > /dev/null
[ "$FAIL" = 0 ] && echo "Gotowe. Testy: ./tests/run_all.sh"
exit $FAIL
