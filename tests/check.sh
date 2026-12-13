#!/bin/sh
# Wszystko, co da sie sprawdzic bez telefonu. Uruchamiane przed kazdym pushem.
# Uzycie: tests/check.sh        (raz wczesniej: tools/setup.sh i tests/jvm/setup.sh)
D="$(cd "$(dirname "$0")" && pwd)"
RC=0
echo "== kontrole repo"
python3 "$D/static/check.py" || RC=1
echo "== overlaye zasobow a zrodla LineageOS 18.1"
OV="$(mktemp)"
python3 "$D/static/overlays.py" > "$OV" 2>&1 || RC=1
grep -v '^  PASS' "$OV" | grep .
rm -f "$OV"
sh "$D/mock/selftest.sh" || RC=1
# Skladnia skryptow PowerShella, jesli jest pod reka pwsh (PowerShell 7).
PWSH="${ZT_PWSH:-$(command -v pwsh || true)}"
if [ -n "$PWSH" ]; then
    echo "== skladnia skryptow .ps1"
    DOTNET_SYSTEM_GLOBALIZATION_INVARIANT=1 "$PWSH" -NoProfile -File "$D/static/parse.ps1" \
        "$D/../tools/install.ps1" "$D/run_all.ps1" "$D/smoke.ps1" || RC=1
fi
echo "== testy JVM i render ekranow"
sh "$D/jvm/run.sh" all || RC=1
echo
if [ "$RC" = 0 ]; then echo "WSZYSTKO PRZESZLO. Rendery: tests/out/render/index.html"; else echo "COS NIE PRZESZLO (patrz wyzej)"; fi
exit $RC
