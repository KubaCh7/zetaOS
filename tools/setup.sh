#!/bin/sh
# Pobiera to, czego potrzebuje tools/build_apk.sh, do tools/.cache (poza gitem).
# Uruchom raz: tools/setup.sh
set -e
D="$(cd "$(dirname "$0")" && pwd)"
C="$D/.cache"
TREE="$(cd "$D/../../.." 2>/dev/null && pwd)"
mkdir -p "$C/keys"

get() { # get <url> <plik>
    [ -s "$2" ] && return 0
    echo "pobieram $(basename "$2")"
    curl -fsSL --retry 3 -o "$2.part" "$1"
    mv "$2.part" "$2"
}

unpack() { # unpack <zip> <katalog docelowy> <plik kontrolny>
    [ -e "$2/$3" ] && return 0
    rm -rf "$2" "$C/tmp"
    mkdir -p "$C/tmp"
    unzip -q "$1" -d "$C/tmp"
    mv "$C/tmp"/* "$2"
    rmdir "$C/tmp"
}

G=https://dl.google.com/android/repository
get "$G/build-tools_r30.0.3-linux.zip" "$C/bt30.zip"
get "$G/build-tools_r34-linux.zip" "$C/bt34.zip"
get "$G/platform-30_r03.zip" "$C/p30.zip"
unpack "$C/bt30.zip" "$C/bt30" aapt2
unpack "$C/bt34.zip" "$C/bt34" d8
unpack "$C/p30.zip" "$C/p30" android.jar

# Publiczny klucz testowy AOSP "platform": tym samym podpisany jest ROM (build testowy).
# Jesli obok jest drzewo Androida, bierzemy klucz z niego.
SEC="$TREE/build/make/target/product/security"
K=https://raw.githubusercontent.com/LineageOS/android_build/lineage-18.1/target/product/security
for f in platform.pk8 platform.x509.pem; do
    if [ -s "$C/keys/$f" ]; then :
    elif [ -s "$SEC/$f" ]; then cp "$SEC/$f" "$C/keys/$f"
    else get "$K/$f" "$C/keys/$f"
    fi
done
echo "Gotowe: $C"
