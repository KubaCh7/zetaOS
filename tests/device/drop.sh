# Kropla: glosnosc, ladowarka, powiadomienie, szybkie ustawienia, wyglady bez bodzca z adb.
SUITE=drop
echo "== kropla"
awake || return 0
logcat -b crash -c 2>/dev/null
screen
drop_event() { case "$(zdrop | zval event.0)" in "$1@"*) return 0 ;; *) return 1 ;; esac; }
drop_is() { [ "$(zdrop | zval "$1")" = "$2" ]; }

cmd notification allow_listener com.zetaos.drop/com.zetaos.drop.NotifListener > /dev/null 2>&1
input keyevent KEYCODE_HOME
sleep 1
D="$(zdrop)"
case "$D" in
    *"No services match"*|"") bad "usluga kropli dziala" "otworz raz Ustawienia zetaOS albo uruchom telefon ponownie"; return 0 ;;
esac
ok "usluga kropli dziala"
is "okno kropli jest na ekranie" true "$(echo "$D" | zval win.drop)"

# Glosnosc. Wstrzykniety klawisz nie przechodzi przez usluge klawiszy, wiec kropla
# reaguje na sama zmiane glosnosci (i obok pojawia sie tez systemowy panel).
input keyevent KEYCODE_VOLUME_DOWN
sleep 1
input keyevent KEYCODE_VOLUME_UP
if wait_for 3 drop_event VOLUME; then ok "zmiana glosnosci pokazuje poziom w kropli"; shot drop_volume
else bad "zmiana glosnosci pokazuje poziom w kropli" "ostatnie zdarzenie: $(zdrop | zval event.0)"; fi
sleep 2

# Ladowarka. Pod USB telefon juz "laduje", wiec najpierw odlaczenie.
dumpsys battery unplug
sleep 1
dumpsys battery set ac 1
if wait_for 3 drop_event CHARGE; then ok "podlaczenie ladowarki pokazuje krople ladowania"; shot drop_charge
else bad "podlaczenie ladowarki pokazuje krople ladowania" "ostatnie zdarzenie: $(zdrop | zval event.0)"; fi
dumpsys battery reset
sleep 4

# Powiadomienie testowe.
cmd notification post -S bigtext -t 'Test' zetatag 'zetaOS test' > /dev/null 2>&1
if wait_for 4 drop_event NOTIFICATION; then ok "powiadomienie pojawia sie w kropli"; shot drop_notification
else bad "powiadomienie pojawia sie w kropli" "ostatnie zdarzenie: $(zdrop | zval event.0), nasluch: $(zdrop | zval listener.connected)"; fi
sleep 5

# Szybkie ustawienia: pociagniecie kropli w dol, latarka, zamkniecie przyciskiem Wstecz.
input swipe $(( W / 2 )) 40 $(( W / 2 )) $(( H / 4 )) 250
if wait_for 3 drop_is qs.showing true; then
    ok "pociagniecie kropli otwiera szybkie ustawienia"
    sleep 1
    shot quick_settings
    T="$(zdrop | zval qs.tile.2)"     # torch,<on>,<x>,<y>
    T_="${T#*,}"; ON0="${T_%%,*}"; T_="${T_#*,}"; TX="${T_%%,*}"; TY="${T_#*,}"
    if [ -n "$TX" ]; then
        input tap "$TX" "$TY"
        sleep 1
        T="$(zdrop | zval qs.tile.2)"; T_="${T#*,}"; ON1="${T_%%,*}"
        if [ "$ON1" != "$ON0" ]; then ok "kafel Latarka przelacza latarke"; else bad "kafel Latarka przelacza latarke" "stan bez zmian: $ON1"; fi
        input tap "$TX" "$TY"
        sleep 1
    else
        bad "kafel Latarka przelacza latarke" "brak polozenia kafla w stanie panelu"
    fi
    input keyevent KEYCODE_BACK
    if wait_for 3 drop_is qs.showing false; then ok "Wstecz zamyka szybkie ustawienia"
    else bad "Wstecz zamyka szybkie ustawienia"; zdrop qs close > /dev/null; fi
else
    bad "pociagniecie kropli otwiera szybkie ustawienia" "qs.showing=$(zdrop | zval qs.showing)"
fi
sleep 1

# Wyglady, ktorych nie da sie wywolac z adb (polaczenie, timer, muzyka): pokaz z haka.
for K in CALL TIMER MUSIC_CARD UNLOCK; do
    zdrop demo "$K" > /dev/null
    sleep 1
    is "wyglad $K" "$K" "$(zdrop | zval kind)"
    shot "drop_$K"
    sleep 4
done

N="$(crashes)"
if [ "$N" = 0 ]; then ok "brak crashy w czasie testu kropli"; else bad "brak crashy w czasie testu kropli" "$N w logcat -b crash"; fi
