#!/bin/sh
# Buduje prebuilt/<Nazwa>.apk bez drzewa Androida: aapt2, javac, d8, zipalign, apksigner.
# Uzycie: tools/build_apk.sh [ZetaHome|ZetaDrop|ZetaWalls|ZetaApps|all]      (raz wczesniej: tools/setup.sh)
# NO_PREBUILT=1 buduje tylko do tools/.cache/out (tak robia testy).
#
# Wersje: manifest ma parzysty versionCode (tak buduje sie ROM), a APK stad dostaje numer
# o 1 nizszy. Dzieki temu APK z adb wchodzi na starszy ROM, a nowszy ROM po flashu
# wygrywa z kopia w /data (Android przy rownych numerach zostawia kopie z /data).
set -e
D="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(dirname "$D")"
C="$D/.cache"
BT="$C/bt30"; B34="$C/bt34"; JAR="$C/p30/android.jar"
if [ ! -x "$BT/aapt2" ] || [ ! -f "$JAR" ] || [ ! -s "$C/keys/platform.pk8" ]; then
    echo "Brakuje narzedzi. Uruchom najpierw: tools/setup.sh"; exit 1
fi
# JDK: z PATH albo z drzewa Androida (prebuilts/jdk).
if ! command -v javac >/dev/null 2>&1; then
    for j in "$ROOT/../../prebuilts/jdk/jdk11/linux-x86/bin" "$ROOT/../../prebuilts/jdk/jdk9/linux-x86/bin"; do
        [ -x "$j/javac" ] && PATH="$j:$PATH" && break
    done
fi
command -v javac >/dev/null 2>&1 || { echo "Nie znalazlem javac (JDK)."; exit 1; }
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS

build() {
    N=$1; APP="$ROOT/packages/$N"; O="$C/out/$N"
    [ -f "$APP/AndroidManifest.xml" ] || { echo "Nie ma $APP"; exit 1; }
    VC=$(sed -n 's/.*android:versionCode="\([0-9][0-9]*\)".*/\1/p' "$APP/AndroidManifest.xml" | head -1)
    [ -n "$VC" ] && [ $((VC % 2)) -eq 0 ] || { echo "$N: versionCode w manifescie musi byc parzysty (jest: $VC)"; exit 1; }
    rm -rf "$O"; mkdir -p "$O/gen" "$O/classes"
    # Odcisk zrodel: plik w assets trafia do APK i do ROM-u, aplikacja podaje go w dumpsys.
    SH="$(python3 -I "$D/srchash.py" "$APP")"
    [ -n "$SH" ] || { echo "$N: nie policzylem odcisku zrodel"; exit 1; }
    mkdir -p "$APP/assets"
    [ "$(cat "$APP/assets/zeta_src.txt" 2>/dev/null)" = "$SH" ] || printf '%s\n' "$SH" > "$APP/assets/zeta_src.txt"
    "$BT/aapt2" compile --dir "$APP/res" -o "$O/res.zip"
    "$BT/aapt2" link -I "$JAR" --manifest "$APP/AndroidManifest.xml" \
        --min-sdk-version 30 --target-sdk-version 30 \
        --version-code $((VC - 1)) --replace-version \
        -A "$APP/assets" \
        --java "$O/gen" -o "$O/base.apk" "$O/res.zip"
    find "$APP/src" "$O/gen" -name '*.java' > "$O/sources.txt"
    if ! javac -nowarn -Xlint:none -source 8 -target 8 \
        -bootclasspath "$JAR:$BT/core-lambda-stubs.jar" -d "$O/classes" @"$O/sources.txt" 2> "$O/javac.log"; then
        grep -v -E '^(warning|Note|Picked up)' "$O/javac.log" || true
        echo "$N: kompilacja nie przeszla"; exit 1
    fi
    find "$O/classes" -name '*.class' > "$O/classes.txt"
    [ -s "$O/classes.txt" ] || { echo "$N: brak klas"; exit 1; }
    xargs python3 -I "$D/strip_mp.py" < "$O/classes.txt"
    (cd "$O/classes" && zip -qr ../classes.jar .)
    "$B34/d8" --min-api 30 --lib "$JAR" --output "$O" "$O/classes.jar"
    cp "$O/base.apk" "$O/unsigned.apk"
    (cd "$O" && zip -qj unsigned.apk classes.dex)
    "$B34/zipalign" -f 4 "$O/unsigned.apk" "$O/aligned.apk"
    "$B34/apksigner" sign --key "$C/keys/platform.pk8" --cert "$C/keys/platform.x509.pem" \
        --out "$O/$N.apk" "$O/aligned.apk"
    if [ -n "$NO_PREBUILT" ]; then
        echo "$N: zbudowane w $O (bez kopii do prebuilt/)"
    else
        mkdir -p "$ROOT/prebuilt"
        cp "$O/$N.apk" "$ROOT/prebuilt/$N.apk"
        echo "$N: prebuilt/$N.apk (versionCode $((VC - 1)), ROM $VC, odcisk $SH)"
    fi
}

case "${1:-all}" in
    all) build ZetaDrop; build ZetaHome; build ZetaWalls; build ZetaApps ;;
    *) build "$1" ;;
esac
