# Kazda strona zetaOS Ustawien: otwiera sie, jest na wierzchu, nie zglasza bledow,
# jej linki prowadza do stron, ktore istnieja i ktore wolno otworzyc.
SUITE=settings
echo "== strony Ustawien"
awake || return 0
logcat -b crash -c 2>/dev/null

# nazwa dla routera : klasa aktywnosci
PAGES="home:SystemSettingsActivity display:DisplayActivity battery:BatteryActivity security:SecurityActivity
notifications:NotificationsActivity apps:AppsActivity about:AboutActivity wifi:WifiActivity
bluetooth:BluetoothActivity sound:SoundActivity drop:SettingsActivity search:SettingsSearchActivity
language:LanguageActivity"

for P in $PAGES; do
    NAME="${P%%:*}"; CLS="${P##*:}"
    am start -W -n com.zetaos.drop/.SystemSettingsActivity --es page "$NAME" > /dev/null 2>&1
    sleep 2
    shot "settings_$NAME"
    is "$CLS jest na wierzchu" "com.zetaos.drop/.$CLS" "$(resumed)"
    [ "$CLS" = SettingsActivity ] && continue   # strona Kropli nie ma jeszcze haka stanu
    Z="$(zpage "$CLS" links)"
    is "$CLS odpowiada" "$CLS" "$(echo "$Z" | zval page)"
    BROKEN="$(echo "$Z" | grep -E '^ *zeta\.link\.[0-9]*=(MISSING|DENIED|NONE)' | sed 's/^ *zeta\.link\.[0-9]*=//' | tr '\n' ';')"
    if [ -z "$BROKEN" ]; then ok "$CLS: linki prowadza do istniejacych stron"
    else bad "$CLS: linki prowadza do istniejacych stron" "$BROKEN"; fi
done

Z="$(zpage SystemSettingsActivity)"
E="$(echo "$Z" | zval errors)"
if [ "${E:-0}" = 0 ]; then ok "strony nie zglosily bledow"
else bad "strony nie zglosily bledow" "$(echo "$Z" | grep -E '^ *zeta\.err\.' | sed 's/^ *zeta\.err\.[0-9]*=//' | tr '\n' ';')"; fi

input keyevent KEYCODE_HOME
N="$(crashes)"
if [ "$N" = 0 ]; then ok "brak crashy w czasie testu stron"; else bad "brak crashy w czasie testu stron" "$N w logcat -b crash"; fi
