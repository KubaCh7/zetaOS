#!/bin/sh
# Testy bez telefonu: logika (JUnit) i render prawdziwych ekranow do PNG (Robolectric).
# Uzycie: tests/jvm/run.sh [unit|render|all] [ZetaHome|ZetaDrop|ZetaWalls|ZetaApps]
# Raz wczesniej: tools/setup.sh i tests/jvm/setup.sh
set -e
D="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$D/../.." && pwd)"
C="$ROOT/tests/.cache"; T="$ROOT/tools/.cache"
MODE="${1:-all}"; ONLY="${2:-}"
[ -s "$C/lib/junit-4.13.2.jar" ] || { echo "Brakuje bibliotek. Uruchom najpierw: tests/jvm/setup.sh"; exit 1; }
if ! command -v javac >/dev/null 2>&1; then
    for j in "$ROOT/../../prebuilts/jdk/jdk11/linux-x86/bin"; do [ -x "$j/javac" ] && PATH="$j:$PATH"; done
fi
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
LIBS="$(ls "$C"/lib/*.jar | tr '\n' ':')"
OUT="$ROOT/tests/out/render"
STATUS=0
for N in ZetaHome ZetaDrop ZetaWalls ZetaApps; do
    [ -z "$ONLY" ] || [ "$ONLY" = "$N" ] || continue
    [ -d "$ROOT/packages/$N/tests" ] || continue
    # A build that fails must say why: its output is shown, not thrown away.
    if ! NO_PREBUILT=1 sh "$ROOT/tools/build_apk.sh" "$N" > "$C/build-$N.log" 2>&1; then
        cat "$C/build-$N.log"
        echo "== $N: aplikacja sie nie buduje, testy nie ruszyly"
        exit 1
    fi
    APP="$T/out/$N"; TC="$C/classes/$N"
    rm -rf "$TC"; mkdir -p "$TC/com/android/tools" "$OUT/$N"
    PKG="$(sed -n 's/.*package="\([^"]*\)".*/\1/p' "$ROOT/packages/$N/AndroidManifest.xml" | head -1)"
    {
        echo "android_merged_manifest=$ROOT/packages/$N/AndroidManifest.xml"
        echo "android_resource_apk=$APP/base.apk"
        echo "android_custom_package=$PKG"
    } > "$TC/com/android/tools/test_config.properties"
    find "$D/src" "$ROOT/packages/$N/tests" -name '*.java' > "$C/tests-$N.txt"
    javac -nowarn -Xlint:none -d "$TC" -cp "$LIBS$APP/classes:$T/p30/android.jar" @"$C/tests-$N.txt"
    # Nested types that newer Robolectric shadows expect but Android 11 lacks: keep only
    # the nested classes of the stand-ins in tests/jvm/stubs, never the outer class.
    rm -rf "$C/stubs"; mkdir -p "$C/stubs"
    find "$D/stubs" -name '*.java' > "$C/stubs.txt"
    javac -nowarn -Xlint:none -d "$C/stubs" @"$C/stubs.txt"
    (cd "$C/stubs" && find . -name '*$*.class' | while read -r f; do mkdir -p "$TC/$(dirname "$f")"; cp "$f" "$TC/$f"; done)
    ALL="$(cd "$ROOT/packages/$N/tests" && find . -name '*Test.java' | sed 's#^\./##; s#\.java$##; s#/#.#g' | sort)"
    case "$MODE" in
        unit) CLS="$(echo "$ALL" | grep -v 'RenderTest$' || true)" ;;
        render) CLS="$(echo "$ALL" | grep 'RenderTest$' || true)" ;;
        *) CLS="$ALL" ;;
    esac
    [ -n "$CLS" ] || continue
    echo "== $N: $(echo "$CLS" | wc -l) klas testow ($MODE)"
    # The exit status must be java's own: in a pipe it would be grep's, and a failed
    # test would pass unnoticed.
    # shellcheck disable=SC2086
    java -Drobolectric.offline=true -Drobolectric.dependency.dir="$C/android-all" \
        -Dzt.out="$OUT/$N" -Dzt.root="$ROOT" \
        -cp "$LIBS$APP/classes:$TC:$T/p30/android.jar" org.junit.runner.JUnitCore $CLS \
        > "$C/junit-$N.log" 2>&1 || STATUS=1
    grep -v -E '^WARNING: (A terminally|sun.misc|Please consider|java.lang.System|Use --enable|A restricted|Restricted)' "$C/junit-$N.log" || true
    grep -q '^OK (' "$C/junit-$N.log" || STATUS=1
done

# Galeria renderow do obejrzenia w przegladarce.
if [ -d "$OUT" ]; then
    {
        echo '<!doctype html><meta charset="utf-8"><title>zetaOS: rendery</title>'
        echo '<style>body{background:#111;color:#eee;font:14px sans-serif;margin:24px}figure{display:inline-block;margin:0 16px 24px 0;vertical-align:top}img{width:270px;border:1px solid #333;border-radius:12px;display:block}figcaption{margin-top:6px;color:#aaa}</style>'
        echo '<h1>zetaOS: prawdziwe ekrany narysowane bez telefonu</h1>'
        for d in "$OUT"/*/; do
            [ -d "$d" ] || continue
            echo "<h2>$(basename "$d")</h2>"
            for f in "$d"*.png; do
                [ -f "$f" ] || continue
                echo "<figure><a href=\"$(basename "$d")/$(basename "$f")\"><img src=\"$(basename "$d")/$(basename "$f")\"></a><figcaption>$(basename "$f" .png)</figcaption></figure>"
            done
        done
    } > "$OUT/index.html"
fi
exit $STATUS
