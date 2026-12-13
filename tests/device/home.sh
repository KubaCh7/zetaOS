# Ekran glowny: szuflada (i to, ze nie widac pod nia ekranu glownego), szukanie,
# cztery style ikon, strony.
SUITE=home
echo "== ekran glowny"
awake || return 0
logcat -b crash -c 2>/dev/null
screen
home_is() { [ "$(zhome | zval "$1")" = "$2" ]; }

am start -W -a android.intent.action.MAIN -c android.intent.category.HOME > /dev/null 2>&1
input keyevent KEYCODE_HOME
sleep 1
Z="$(zhome)"
if [ -z "$(echo "$Z" | zval version)" ]; then
    bad "ekran glowny odpowiada" "brak stanu z dumpsys: ZetaHome nie jest ekranem glownym albo jest stary"
    return 0
fi
is "ekran glowny jest na wierzchu" true "$(echo "$Z" | zval resumed)"
is "szuflada zamknieta na starcie" false "$(echo "$Z" | zval drawer.open)"
shot home
STYLE0="$(echo "$Z" | zval icons)"

# Biale litery daty na karcie kalendarza: sa teraz, nie moze ich byc po otwarciu szuflady.
CARD="$(echo "$Z" | zval card.rect)"
case "$CARD" in
    *,*,*,*) rect "$CARD"; CH=$(( (RB - RT) / 2 )); BEFORE="$(white "$RL" "$RT" "$RR" $(( RT + CH )))" ;;
    *) BEFORE=-1 ;;
esac

input swipe $(( W / 2 )) $(( H * 3 / 4 )) $(( W / 2 )) $(( H / 4 )) 120
if wait_for 3 home_is drawer.open true; then ok "machniecie w gore otwiera szuflade"
else bad "machniecie w gore otwiera szuflade" "drawer.open=$(zhome | zval drawer.open)"; fi
sleep 1
shot drawer
Z="$(zhome)"
is "ekran glowny schowany pod szuflada" false "$(echo "$Z" | zval home.visible)"
AFTER=-1
[ "$BEFORE" -le 0 ] || AFTER="$(white "$RL" "$RT" "$RR" $(( RT + CH )))"
if [ "$BEFORE" -gt 0 ] && [ "$AFTER" = 0 ]; then ok "pod szuflada nie widac karty z ekranu glownego" "bialych pikseli przed: $BEFORE, po: 0"
elif [ "$BEFORE" -le 0 ]; then warn "pod szuflada nie widac karty z ekranu glownego" "nie udalo sie zmierzyc (przed: $BEFORE)"
else bad "pod szuflada nie widac karty z ekranu glownego" "bialych pikseli przed: $BEFORE, po: $AFTER"; fi

# Szukanie: pierwsze litery nazwy naszych Ustawien w jezyku telefonu, potem Enter.
case "$(echo "$Z" | zval locale)" in pl*) Q=ust ;; *) Q=set ;; esac
input text "$Q"
sleep 1
Z="$(zhome)"
is "pisanie trafia do pola szukania" "$Q" "$(echo "$Z" | zval drawer.query)"
N="$(echo "$Z" | zval drawer.shown)"
if [ "${N:-0}" -ge 1 ]; then ok "szukanie '$Q' cos znajduje" "$N"; else bad "szukanie '$Q' cos znajduje" "0 wynikow"; fi
shot drawer_search
input keyevent KEYCODE_ENTER
sleep 2
has "Enter otwiera pierwsze trafienie (Ustawienia)" "$(resumed)" com.zetaos.drop/
input keyevent KEYCODE_HOME
sleep 1
is "po powrocie szuflada jest zamknieta" false "$(zhome | zval drawer.open)"
is "po powrocie ekran glowny jest widoczny" true "$(zhome | zval home.visible)"

# Cztery style ikon, przelaczane tak jak robia to Ustawienia.
for S in drop apple glass dark; do
    R="$(am broadcast -n com.zetaos.home/.HomeControl -a com.zetaos.home.action.OPTIONS --es icons "$S" 2>&1)"
    has "styl ikon $S: polecenie przyjete" "$R" "icons=$S"
    sleep 2
    is "styl ikon $S: ekran przebudowany" "$S" "$(zhome | zval icons)"
    shot "icons_$S"
done
am broadcast -n com.zetaos.home/.HomeControl -a com.zetaos.home.action.OPTIONS --es icons "${STYLE0:-drop}" > /dev/null 2>&1
R="$(am broadcast -n com.zetaos.home/.HomeControl -a com.zetaos.home.action.OPTIONS --es icons bzdura 2>&1)"
has "nieznany styl ikon jest odrzucany" "$R" "result=0"
sleep 1

# Dock: wlaczenie przenosi do niego pierwszy rzad ikon, wylaczenie oddaje je na strone.
DOCK0="$(zhome | zval dock.on)"
R="$(am broadcast -n com.zetaos.home/.HomeControl -a com.zetaos.home.action.OPTIONS --ez dock true 2>&1)"
has "dock: polecenie przyjete" "$R" "dock=1"
sleep 2
is "dock wlaczony" true "$(zhome | zval dock.on)"
N="$(zhome | zval dock.items)"
if [ "${N:-0}" -ge 1 ]; then ok "dock ma ikony" "$N"; else bad "dock ma ikony" "pusty"; fi
shot dock
[ "$DOCK0" = true ] || am broadcast -n com.zetaos.home/.HomeControl -a com.zetaos.home.action.OPTIONS --ez dock false > /dev/null 2>&1
sleep 2
is "dock wraca do stanu sprzed testu" "${DOCK0:-false}" "$(zhome | zval dock.on)"

# Strony: przesuniecie w bok, jesli jest wiecej niz jedna.
P="$(zhome | zval pages)"
if [ "${P:-1}" -gt 1 ]; then
    input swipe $(( W * 4 / 5 )) $(( H / 2 )) $(( W / 5 )) $(( H / 2 )) 150
    sleep 1
    is "przesuniecie w lewo pokazuje druga strone" 1 "$(zhome | zval page)"
    shot home_page2
    input keyevent KEYCODE_HOME
    sleep 1
    is "Home wraca na pierwsza strone" 0 "$(zhome | zval page)"
else
    info "strony" "jest tylko jedna strona: dodaj ikone z szuflady, zeby sprawdzic przesuwanie"
fi

N="$(crashes)"
if [ "$N" = 0 ]; then ok "brak crashy w czasie testu ekranu glownego"; else bad "brak crashy w czasie testu ekranu glownego" "$N w logcat -b crash"; fi
