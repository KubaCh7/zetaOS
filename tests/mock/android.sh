# Udaje komendy Androida 11 dla testow z tests/device, zeby dalo sie je sprawdzic bez telefonu.
# Wywolanie: sh android.sh <komenda> [argumenty]. Scenariusz w ZT_MOCK (ok albo nazwa awarii).
CMD="$1"; shift
S="${ZT_MOCK:-ok}"
STATE="${ZT_STATE:-/tmp/zt-mock-state}"

page_class() {
    case "$1" in
        home) echo SystemSettingsActivity ;; display) echo DisplayActivity ;; battery) echo BatteryActivity ;;
        security) echo SecurityActivity ;; notifications) echo NotificationsActivity ;; apps) echo AppsActivity ;;
        about) echo AboutActivity ;; wifi) echo WifiActivity ;; bluetooth) echo BluetoothActivity ;;
        sound) echo SoundActivity ;; drop) echo SettingsActivity ;; search) echo SettingsSearchActivity ;;
        language) echo LanguageActivity ;; *) echo SystemSettingsActivity ;;
    esac
}

case "$CMD" in
getprop)
    case "$1" in
        sys.boot_completed) echo 1 ;;
        ro.zetaos.version) echo 1.0 ;;
        ro.surface_flinger.supports_background_blur) [ "$S" = noblur ] || echo 1 ;;
        ro.control_privapp_permissions) echo enforce ;;
    esac ;;
cmd)
    case "$*" in
        "role get-role-holders android.app.role.HOME")
            if [ "$S" = nothome ]; then echo com.android.launcher3; else echo com.zetaos.home; fi ;;
    esac ;;
pidof) [ "$S" = nodrop ] || echo 4321 ;;
settings)
    case "$*" in
        "get secure enabled_notification_listeners")
            if [ "$S" = nolistener ]; then echo null; else echo "com.zetaos.drop/com.zetaos.drop.NotifListener"; fi ;;
        "get secure enabled_accessibility_services") echo "com.zetaos.drop/com.zetaos.drop.VolumeKeys" ;;
        "get secure navigation_mode") echo 2 ;;
    esac ;;
logcat)
    case "$*" in
        *" -c"*) : ;;
        *) if [ "$S" = crash ]; then
               echo "12-13 10:00:00.000  999  999 E AndroidRuntime: FATAL EXCEPTION: main"
               echo "12-13 10:00:00.000  999  999 E AndroidRuntime: Process: com.zetaos.home, PID: 999"
           fi ;;
    esac ;;
wm)
    case "$1" in
        size) echo "Physical size: 1080x2220" ;;
        density) echo "Physical density: 420" ;;
    esac ;;
input|sleep) : ;;
screencap) printf 'PNG' > "$2" ;;
am)
    # am start -W -n com.zetaos.drop/.SystemSettingsActivity --es page <nazwa>
    NAME=home
    while [ $# -gt 0 ]; do [ "$1" = page ] && NAME="$2"; shift; done
    if [ "$S" = wrongpage ] && [ "$NAME" = battery ]; then NAME=display; fi
    page_class "$NAME" > "$STATE"
    echo "Status: ok" ;;
dumpsys)
    case "$1 $2" in
    "activity activities")
        if [ "$S" = locked ]; then echo "  mKeyguardShowing=true"; else echo "  mKeyguardShowing=false"; fi
        echo "    mResumedActivity: ActivityRecord{1a2b3c4 u0 com.zetaos.drop/.$(cat "$STATE" 2>/dev/null) t12}" ;;
    "activity com.zetaos.home/.HomeActivity")
        [ "$S" = oldhome ] && exit 0
        echo "TASK 10089:com.zetaos.home id=3 userId=0"
        echo "  ACTIVITY com.zetaos.home/.HomeActivity 4f5e6d7 pid=2222"
        echo "    zeta.version=1.0/101"
        if [ "$S" = noglass ]; then echo "    zeta.glass.ready=false"; else echo "    zeta.glass.ready=true"; fi
        echo "    zeta.drawer.open=false" ;;
    "activity service")
        if [ "$S" = nodrop ]; then echo "No services match: com.zetaos.drop/.DropService"; exit 0; fi
        echo "SERVICE com.zetaos.drop/.DropService 9a8b7c6 pid=4321"
        echo "  Client:"
        echo "    zeta.win.drop=true"
        if [ "$S" = nolistener ]; then echo "    zeta.listener.connected=false"; else echo "    zeta.listener.connected=true"; fi
        echo "    zeta.keys.connected=true" ;;
    "activity com.zetaos.drop/."*)
        CLS="${2#com.zetaos.drop/.}"
        echo "TASK 10090:com.zetaos.drop id=7 userId=0"
        echo "  ACTIVITY com.zetaos.drop/.$CLS 1122334 pid=4321"
        echo "    zeta.page=$CLS"
        echo "    zeta.resumed=true"
        echo "    zeta.link.0=OK target=com.zetaos.drop/.SettingsActivity title=Styl systemu"
        if [ "$S" = brokenlink ] && [ "$CLS" = SecurityActivity ]; then
            echo "    zeta.link.1=DENIED target=android.intent.action.MANAGE_PERMISSIONS title=Uprawnienia aplikacji"
        fi
        if [ "$S" = pageerror ]; then
            echo "    zeta.errors=1"
            echo "    zeta.err.0=secure setting lock_screen_show_notifications: SecurityException"
        else echo "    zeta.errors=0"; fi ;;
    "package "*)
        echo "  Package [$2] (abc1234):"
        echo "    codePath=/data/app/~~Qx1/$2-1"
        echo "    versionCode=101 minSdk=30 targetSdk=30" ;;
    esac ;;
esac
exit 0
