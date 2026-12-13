# Plynnosc: procent zacinajacych sie klatek, osobno dla stron, szuflady i panelu z kropli.
# Nie przechodzi powyzej 10%. Panel jest mierzony dwa razy: z rozmyciem systemowym i ze
# szklem z rozmytej tapety, zeby bylo widac, ile kosztuje samo rozmycie.
SUITE=perf
echo "== plynnosc"
awake || return 0
screen
input keyevent KEYCODE_HOME
sleep 1

# stages <nazwa> <pakiet> <znacznik> <plik>: dopisuje, na czym klatki traca czas
stages() {
    fstages "$2" "$3" "$4"
    info "$1: etapy klatki" "$FST"
}

# judge <nazwa> <pakiet> [info]: ocenia pomiar od ostatniego reset; z "info" tylko go podaje
judge() {
    gfx "$2"
    if [ -z "$GJ" ] || [ "${GF:-0}" -lt 30 ]; then warn "$1: zacinajace sie klatki" "za malo klatek do oceny (${GF:-0})"
    elif [ "$3" = info ]; then info "$1: zacinajace sie klatki" "$GJ% z $GF klatek; $GD"
    elif [ "$GJ" -le 10 ]; then ok "$1: zacinajace sie klatki" "$GJ% z $GF klatek; $GD"
    else bad "$1: zacinajace sie klatki" "$GJ% z $GF klatek, limit 10%; $GD"; fi
}

# Ekran glowny: przesuwanie stron.
if [ "$(zhome | zval pages)" -gt 1 ] 2>/dev/null; then
    dumpsys gfxinfo com.zetaos.home reset > /dev/null 2>&1
    M="$(fmark com.zetaos.home)"
    I=0
    while [ "$I" -lt 5 ]; do
        input swipe $(( W * 4 / 5 )) $(( H / 2 )) $(( W / 5 )) $(( H / 2 )) 150
        sleep 0.6
        input swipe $(( W / 5 )) $(( H / 2 )) $(( W * 4 / 5 )) $(( H / 2 )) 150
        sleep 0.6
        I=$(( I + 1 ))
    done
    judge "ekran glowny, strony" com.zetaos.home
    stages "ekran glowny, strony" com.zetaos.home "$M" framestats_strony.txt
    sfcomp sf_strony.txt
    info "ekran glowny, strony: skladanie obrazu" "$SFC"
else
    info "ekran glowny, strony: zacinajace sie klatki" "jest tylko jedna strona"
fi

# Ekran glowny: szuflada.
dumpsys gfxinfo com.zetaos.home reset > /dev/null 2>&1
M="$(fmark com.zetaos.home)"
I=0
while [ "$I" -lt 5 ]; do
    input swipe $(( W / 2 )) $(( H * 3 / 4 )) $(( W / 2 )) $(( H / 4 )) 120
    [ "$I" = 4 ] && sfcomp sf_szuflada.txt   # w trakcie ostatniego otwierania
    sleep 1
    input keyevent KEYCODE_BACK
    sleep 1
    I=$(( I + 1 ))
done
judge "ekran glowny, szuflada" com.zetaos.home
stages "ekran glowny, szuflada" com.zetaos.home "$M" framestats_szuflada.txt
info "ekran glowny, szuflada: skladanie obrazu" "$SFC"

# Panel z kropli: piec otwarc i zamkniec.
qs_cycle() { # qs_cycle <plik na zrzut skladania obrazu>
    dumpsys gfxinfo com.zetaos.drop reset > /dev/null 2>&1
    M="$(fmark com.zetaos.drop)"
    I=0
    while [ "$I" -lt 5 ]; do
        zdrop qs open > /dev/null
        [ "$I" = 4 ] && sfcomp "$1"   # w trakcie ostatniego otwierania
        sleep 1.2
        zdrop qs close > /dev/null
        sleep 1
        I=$(( I + 1 ))
    done
}
zdrop blur auto > /dev/null
BLUR="$(zdrop | zval sfblur)"
qs_cycle sf_panel.txt
if [ "$BLUR" = true ]; then
    judge "szybkie ustawienia" com.zetaos.drop
    stages "szybkie ustawienia" com.zetaos.drop "$M" framestats_panel.txt
    info "szybkie ustawienia: skladanie obrazu" "$SFC"
    # To samo bez rozmycia systemowego: roznica to koszt rozmycia na zywo.
    zdrop blur off > /dev/null
    qs_cycle sf_panel_bez_rozmycia.txt
    judge "szybkie ustawienia bez rozmycia systemowego" com.zetaos.drop info
    stages "szybkie ustawienia bez rozmycia systemowego" com.zetaos.drop "$M" framestats_panel_bez_rozmycia.txt
    info "szybkie ustawienia bez rozmycia systemowego: skladanie obrazu" "$SFC"
    zdrop blur auto > /dev/null
else
    judge "szybkie ustawienia" com.zetaos.drop
    stages "szybkie ustawienia" com.zetaos.drop "$M" framestats_panel.txt
    info "szybkie ustawienia: skladanie obrazu" "$SFC"
    info "szybkie ustawienia" "ten build nie ma rozmycia systemowego: panel uzywa rozmytej tapety"
fi

# Ostatnie aplikacje: zgrubnie, ile mija od polecenia do pokazania listy. Kazde sprawdzenie
# stanu samo trwa okolo 0,1 s, wiec to gorna granica, nie dokladny czas.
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
    *) if [ -n "$SEEN" ]; then info "wejscie w ostatnie aplikacje" "najwyzej $(( (T1 - T0) / 1000000 )) ms (pomiar zgrubny, z narzutem)"
       else info "wejscie w ostatnie aplikacje" "lista nie pojawila sie w czasie pomiaru"; fi ;;
esac
input keyevent KEYCODE_HOME
