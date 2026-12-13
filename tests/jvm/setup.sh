#!/bin/sh
# Pobiera biblioteki testow JVM do tests/.cache (poza gitem). Uruchom raz: tests/jvm/setup.sh
# Okolo 330 MB: Robolectric, natywna grafika i Android 11 dla JVM.
set -e
D="$(cd "$(dirname "$0")" && pwd)"
C="$(dirname "$D")/.cache"
mkdir -p "$C/lib" "$C/android-all"

CENTRAL=https://repo1.maven.org/maven2
MIRROR=https://maven-central.storage-download.googleapis.com/maven2
GOOGLE=https://dl.google.com/dl/android/maven2

fetch() { # fetch <plik> <url...>: pierwszy adres, ktory odpowie
    out=$1; shift
    [ -s "$out" ] && return 0
    for u in "$@"; do
        if curl -fsSL --retry 2 --max-time 900 -o "$out.part" "$u"; then mv "$out.part" "$out"; return 0; fi
    done
    rm -f "$out.part"
    echo "Nie udalo sie pobrac $(basename "$out")"; return 1
}

grep -v '^#' "$D/deps.txt" | while IFS=: read -r g a t v; do
    [ -n "$a" ] || continue
    p="$(echo "$g" | tr . /)/$a/$v/$a-$v.$t"
    f="$C/lib/$a-$v.$t"
    case "$g" in
        androidx.*) fetch "$f" "$GOOGLE/$p" ;;
        # duzy plik: Maven Central potrafi odmowic (429), wiec najpierw lustro Google
        *) case "$a" in nativeruntime-dist-compat) fetch "$f" "$MIRROR/$p" "$CENTRAL/$p" ;; *) fetch "$f" "$CENTRAL/$p" "$MIRROR/$p" ;; esac ;;
    esac
    if [ "$t" = aar ] && [ ! -s "$C/lib/$a-$v.jar" ]; then unzip -p "$f" classes.jar > "$C/lib/$a-$v.jar"; fi
done

# Android 11 (SDK 30) przygotowany dla Robolectric 4.18.1
A=android-all-instrumented-11-robolectric-6757853-i7.jar
P=org/robolectric/android-all-instrumented/11-robolectric-6757853-i7/$A
fetch "$C/android-all/$A" "$MIRROR/$P" "$CENTRAL/$P"
echo "Gotowe: $C"
