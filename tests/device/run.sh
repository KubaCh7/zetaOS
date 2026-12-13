#!/system/bin/sh
# Uruchamia zestawy testow na telefonie i sklada raport.
# Uzycie (robi to tests/run_all): sh /data/local/tmp/zt/run.sh [smoke settings home drop perf | all | monkey]
DIR="$(cd "$(dirname "$0")" && pwd)"
. "$DIR/lib.sh"
: > "$RES"
START="$(date +%s)"
[ $# -gt 0 ] || set -- smoke settings home drop perf
[ "$1" != all ] || set -- smoke settings home drop perf monkey
for S in "$@"; do
    if [ -f "$DIR/$S.sh" ]; then . "$DIR/$S.sh"; else SUITE="$S"; bad "zestaw $S" "nie ma takiego zestawu"; fi
done
P="$(grep -c '^PASS|' "$RES")"; F="$(grep -c '^FAIL|' "$RES")"; W="$(grep -c '^WARN|' "$RES")"
echo
echo "Wynik: $P PASS, $F FAIL, $W ostrzezen ($(( $(date +%s) - START )) s)"
if [ "$F" != 0 ]; then echo "Nie przeszly:"; grep '^FAIL|' "$RES" | sed 's/^FAIL|\([^|]*\)|\([^|]*\)|\(.*\)$/  [\1] \2: \3/'; fi

# Raport HTML: wyniki i zrzuty ekranu, do otwarcia na PC.
{
    echo '<!doctype html><meta charset="utf-8"><title>zetaOS: testy</title>'
    echo '<style>body{background:#111;color:#eee;font:15px sans-serif;margin:24px}table{border-collapse:collapse}td{padding:4px 12px;border-bottom:1px solid #2a2a2a}.PASS{color:#30d158}.FAIL{color:#ff453a;font-weight:bold}.WARN{color:#ff9f0a}.INFO{color:#8e8e93}figure{display:inline-block;margin:0 14px 20px 0;vertical-align:top}img{width:216px;border:1px solid #333;border-radius:10px;display:block}figcaption{color:#aaa;margin-top:4px;font-size:12px}</style>'
    echo "<h1>zetaOS: testy na telefonie</h1><p><b class=PASS>$P PASS</b>, <b class=FAIL>$F FAIL</b>, <b class=WARN>$W ostrzezen</b>. $(date)</p><table>"
    grep -v '^IMG|' "$RES" | sed 's/&/\&amp;/g; s/</\&lt;/g' | sed 's/^\([A-Z]*\)|\([^|]*\)|\([^|]*\)|\(.*\)$/<tr><td class=\1>\1<\/td><td>\2<\/td><td>\3<\/td><td>\4<\/td><\/tr>/'
    echo '</table><h2>Zrzuty ekranu</h2>'
    grep '^IMG|' "$RES" | sed 's/^IMG|\([^|]*\)|\([^|]*\)|\(.*\)$/<figure><a href="\3"><img src="\3"><\/a><figcaption>\1: \2<\/figcaption><\/figure>/'
} > "$OUT/report.html"
[ "$F" = 0 ]
