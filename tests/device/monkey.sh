# Monkey: losowe dotkniecia w obu aplikacjach. Nie przechodzi przy crashu albo zawieszeniu.
# Uwaga: malpa naprawde klika, wiec moze przelaczyc Wi-Fi, jezyk albo styl. Dlatego ten
# zestaw nie jest w domyslnym przebiegu: ./tests/run_all.sh monkey
SUITE=monkey
echo "== monkey"
awake || return 0
EVENTS="${ZT_MONKEY:-5000}"
M="$(monkey -p com.zetaos.home -p com.zetaos.drop --pct-syskeys 0 --throttle 100 -v "$EVENTS" 2>&1 | tr -d '\r')"
echo "$M" | tail -40 > "$OUT/monkey.txt"
case "$M" in
    *"// CRASH"*) bad "monkey: brak crashy" "$(echo "$M" | grep -m1 '// CRASH')" ;;
    *) ok "monkey: brak crashy" ;;
esac
case "$M" in
    *"NOT RESPONDING"*) bad "monkey: brak zawieszen (ANR)" "$(echo "$M" | grep -m1 'NOT RESPONDING')" ;;
    *) ok "monkey: brak zawieszen (ANR)" ;;
esac
case "$M" in
    *"Events injected: $EVENTS"*) ok "monkey: wszystkie zdarzenia wyslane" "$EVENTS" ;;
    *) bad "monkey: wszystkie zdarzenia wyslane" "$(echo "$M" | grep -m1 'Events injected' || echo 'przerwane')" ;;
esac
input keyevent KEYCODE_HOME
