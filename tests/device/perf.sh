# Plynnosc: procent zacinajacych sie klatek przy przesuwaniu stron, szufladzie i panelu.
# Nie przechodzi powyzej 10%. Do tego pomiar wejscia w "ostatnie aplikacje" (tylko informacja).
SUITE=perf
echo "== plynnosc"
awake || return 0
screen
input keyevent KEYCODE_HOME
sleep 1

dumpsys gfxinfo com.zetaos.home reset > /dev/null 2>&1
I=0
while [ "$I" -lt 5 ]; do
    input swipe $(( W * 4 / 5 )) $(( H / 2 )) $(( W / 5 )) $(( H / 2 )) 150
    sleep 0.6
    input swipe $(( W / 5 )) $(( H / 2 )) $(( W * 4 / 5 )) $(( H / 2 )) 150
    sleep 0.6
    I=$(( I + 1 ))
done
I=0
while [ "$I" -lt 5 ]; do
    input swipe $(( W / 2 )) $(( H * 3 / 4 )) $(( W / 2 )) $(( H / 4 )) 120
    sleep 1
    input keyevent KEYCODE_BACK
    sleep 1
    I=$(( I + 1 ))
done
J="$(janky com.zetaos.home)"; F="$(frames com.zetaos.home)"
if [ -z "$J" ]; then warn "ekran glowny: zacinajace sie klatki" "brak danych z gfxinfo"
elif [ "$J" -le 10 ]; then ok "ekran glowny: zacinajace sie klatki" "$J% z $F klatek"
else bad "ekran glowny: zacinajace sie klatki" "$J% z $F klatek, limit 10%"; fi

dumpsys gfxinfo com.zetaos.drop reset > /dev/null 2>&1
I=0
while [ "$I" -lt 5 ]; do
    zdrop qs open > /dev/null
    sleep 1.2
    zdrop qs close > /dev/null
    sleep 1
    I=$(( I + 1 ))
done
J="$(janky com.zetaos.drop)"; F="$(frames com.zetaos.drop)"
if [ -z "$J" ]; then warn "szybkie ustawienia: zacinajace sie klatki" "brak danych z gfxinfo"
elif [ "$J" -le 10 ]; then ok "szybkie ustawienia: zacinajace sie klatki" "$J% z $F klatek"
else bad "szybkie ustawienia: zacinajace sie klatki" "$J% z $F klatek, limit 10%"; fi

# Ostatnie aplikacje: ile mija od polecenia do pokazania listy.
T0="$(date +%s%N 2>/dev/null)"
input keyevent KEYCODE_APP_SWITCH
I=0
SEEN=
while [ "$I" -lt 40 ]; do
    case "$(resumed)" in *RecentsActivity*|*quickstep*) SEEN=1; break ;; esac
    I=$(( I + 1 ))
done
T1="$(date +%s%N 2>/dev/null)"
case "$T0$T1" in
    *N*|"") info "wejscie w ostatnie aplikacje" "ten system nie podaje czasu w nanosekundach" ;;
    *) if [ -n "$SEEN" ]; then info "wejscie w ostatnie aplikacje" "$(( (T1 - T0) / 1000000 )) ms (z narzutem pomiaru)"
       else info "wejscie w ostatnie aplikacje" "lista nie pojawila sie w czasie pomiaru"; fi ;;
esac
input keyevent KEYCODE_HOME
