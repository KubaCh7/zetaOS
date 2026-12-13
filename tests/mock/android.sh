# Udaje komendy Androida 11 dla testow z tests/device, zeby dalo sie je sprawdzic bez telefonu.
# Wywolanie: sh android.sh <komenda> [argumenty]. Scenariusz w ZT_MOCK (ok albo nazwa awarii).
# Stan "telefonu" (co jest na wierzchu, czy szuflada jest otwarta...) lezy w plikach w ZT_STATE.
CMD="$1"; shift
S="${ZT_MOCK:-ok}"
ST="${ZT_STATE:-/tmp/zt-mock-state}"
mkdir -p "$ST"
get() { if [ -f "$ST/$1" ]; then cat "$ST/$1"; else echo "$2"; fi; }
put() { echo "$2" > "$ST/$1"; }
SW=16; SH=400   # maly udawany ekran: surowy zrzut ma kilkadziesiat kB

page_class() {
    case "$1" in
        home) echo SystemSettingsActivity ;; display) echo DisplayActivity ;; battery) echo BatteryActivity ;;
        security) echo SecurityActivity ;; notifications) echo NotificationsActivity ;; apps) echo AppsActivity ;;
        about) echo AboutActivity ;; wifi) echo WifiActivity ;; bluetooth) echo BluetoothActivity ;;
        sound) echo SoundActivity ;; drop) echo SettingsActivity ;; search) echo SettingsSearchActivity ;;
        language) echo LanguageActivity ;; *) echo SystemSettingsActivity ;;
    esac
}
go_home() { put top com.zetaos.home/.HomeActivity; put drawer false; put homevis true; put query ""; put page 0; put qs false; }
event() { put event "$1@$(date +%s)000"; put kind "$1"; }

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
        "role "*)   # Android 11 zna tylko add-role-holder, remove-role-holder i clear-role-holders
            echo "Unknown command: $2" ;;
        "package resolve-activity --components "*android.intent.category.HOME*)
            if [ "$S" = nothome ]; then echo "com.android.launcher3/.lineage.LineageLauncher"; else echo "com.zetaos.home/.HomeActivity"; fi ;;
        "notification post "*)
            # w trybie Nie przeszkadzac kropla milczy; w scenariuszu cardup karta wisi dluzej
            if [ "$S" != nonotif ] && [ "$S" != dnd ]; then event NOTIFICATION; [ "$S" = cardup ] && put cardleft 6; fi ;;
        "statusbar collapse") put shade false ;;
    esac ;;
pidof)
    [ "$S" = nodrop ] && exit 0
    if [ "$S" = slowdrop ]; then   # tuz po instalacji: proces pojawia sie po chwili
        PN="$(get pidn 0)"; put pidn $(( PN + 1 ))
        [ "$PN" -ge 3 ] || exit 0
    fi
    echo 4321 ;;
settings)
    case "$*" in
        "get secure enabled_notification_listeners")
            if [ "$S" = nolistener ]; then echo null; else echo "com.zetaos.drop/com.zetaos.drop.NotifListener"; fi ;;
        "get secure enabled_accessibility_services") echo "com.zetaos.drop/com.zetaos.drop.VolumeKeys" ;;
        "get secure navigation_mode") echo 2 ;;
        "get global zen_mode") if [ "$S" = dnd ]; then echo 1; else echo 0; fi ;;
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
        size) echo "Physical size: ${SW}x${SH}" ;;
        density) echo "Physical density: 420" ;;
    esac ;;
sleep) : ;;
date) exec /bin/date "$@" ;;
monkey)
    echo ":Monkey: seed=1 count=5000"
    if [ "$S" = monkeycrash ]; then echo "// CRASH: com.zetaos.home (pid 2222)"; echo "** Monkey aborted due to error."; echo "Events injected: 312"
    else echo "Events injected: 5000"; echo "// Monkey finished"; fi ;;
screencap)
    if [ "$1" = -p ]; then printf 'PNG' > "$2"; exit 0; fi
    # surowy zrzut: 16 bajtow naglowka, potem piksele. Karta (wiersze 20..59) jest biala,
    # kiedy widac ekran glowny; w scenariuszu "ghost" takze pod otwarta szuflada.
    WHITE=no
    if [ "$(get homevis true)" = true ] && [ "$(get drawer false)" = false ]; then WHITE=yes; fi
    [ "$S" = ghost ] && WHITE=yes
    {
        head -c 16 /dev/zero
        head -c $(( SW * 20 * 4 )) /dev/zero
        if [ "$WHITE" = yes ]; then head -c $(( SW * 40 * 4 )) /dev/zero | tr '\0' '\377'; else head -c $(( SW * 40 * 4 )) /dev/zero; fi
        head -c $(( SW * (SH - 60) * 4 )) /dev/zero
    } > "$1" ;;
input)
    case "$1 $2" in
    "keyevent KEYCODE_HOME") go_home ;;
    "keyevent KEYCODE_BACK")
        if [ "$(get qs false)" = true ]; then [ "$S" = qsnoback ] || put qs false
        elif [ "$(get drawer false)" = true ]; then put drawer false; put homevis true; fi ;;
    "keyevent KEYCODE_ENTER")
        if [ "$(get drawer false)" = true ] && [ "$(get shown 0)" != 0 ]; then
            put top com.zetaos.drop/.SystemSettingsActivity; put drawer false; put homevis true
        fi ;;
    "keyevent KEYCODE_VOLUME_UP") [ "$S" = novolume ] || [ "$S" = actoff ] || event VOLUME ;;
    "keyevent KEYCODE_APP_SWITCH") put top com.android.launcher3/com.android.quickstep.RecentsActivity ;;
    "text "*)
        if [ "$(get drawer false)" = true ] && [ "$S" != nosearch ]; then
            put query "$2"
            case "$2" in set|ust) put shown 1 ;; *) put shown 0 ;; esac
        fi ;;
    "swipe "*)
        X1="$2"; Y1="$3"; X2="$4"; Y2="$5"
        DX=$(( X2 - X1 )); DY=$(( Y2 - Y1 ))
        [ "$DX" -ge 0 ] || DX=$(( -DX ))
        ADY="$DY"; [ "$ADY" -ge 0 ] || ADY=$(( -ADY ))
        if [ "$ADY" -gt "$DX" ]; then
            if [ "$DY" -lt 0 ]; then
                if [ "$(get top "")" = com.zetaos.home/.HomeActivity ] && [ "$S" != nodrawer ]; then
                    put drawer true; put homevis false; put shown 18
                fi
            elif [ "$Y1" -lt 30 ] && [ "$X1" -ge 4 ] && [ "$X1" -lt 12 ]; then
                # karta jeszcze na ekranie: uchwyt nie dziala, dotyk bierze okno kropli
                if [ "$S" != noqs ] && [ "$(get cardleft 0)" = 0 ]; then put qs true; fi
            elif [ "$Y1" -lt 30 ]; then
                put shade true   # obok kropli otwiera sie panel Androida
            fi
        elif [ "$(get pages 2)" -gt 1 ]; then
            if [ "$X2" -lt "$X1" ]; then put page 1; else put page 0; fi
        fi ;;
    "draganddrop "*)
        # przeciagniecie zamienia dwie pierwsze ikony; w scenariuszu nodrag ikona nie reaguje
        if [ "$S" != nodrag ] && [ "$(get top "")" = com.zetaos.home/.HomeActivity ]; then
            put dragn $(( $(get dragn 0) + 1 ))
            if [ "$(get order "Phone|Messages")" = "Phone|Messages" ]; then put order "Messages|Phone"; else put order "Phone|Messages"; fi
        fi ;;
    "tap "*)
        if [ "$(get qs false)" = true ] && [ "$S" != notorch ]; then
            if [ "$(get torch false)" = true ]; then put torch false; else put torch true; fi
        fi ;;
    esac ;;
am)
    case "$1" in
    start)
        case "$*" in
            *android.intent.category.HOME*) go_home ;;
            *)  NAME=home
                while [ $# -gt 0 ]; do [ "$1" = page ] && NAME="$2"; shift; done
                if [ "$S" = wrongpage ] && [ "$NAME" = battery ]; then NAME=display; fi
                put top "com.zetaos.drop/.$(page_class "$NAME")" ;;
        esac
        echo "Status: ok" ;;
    broadcast)
        V=; DK=
        while [ $# -gt 0 ]; do
            [ "$1" = icons ] && V="$2"
            [ "$1" = dock ] && DK="$2"
            shift
        done
        if [ -n "$DK" ]; then
            [ "$S" = nodock ] || put dock "$DK"
            if [ "$DK" = true ]; then D1=1; else D1=0; fi
            echo "Broadcast completed: result=-1, data=\"icons=$(get icons drop);dock=$D1\""
            exit 0
        fi
        case "$V" in
            drop|apple|glass|dark)
                [ "$S" = badstyle ] || put icons "$V"
                echo "Broadcast completed: result=-1, data=\"icons=$V;dock=0\"" ;;
            *) echo "Broadcast completed: result=0, data=\"icons=$(get icons drop);dock=0\"" ;;
        esac ;;
    esac ;;
dumpsys)
    case "$1 $2" in
    "activity activities")
        KG=false
        [ "$S" = locked ] && KG=true
        if [ "$S" = slowunlock ]; then   # ekran blokady bez kodu znika dopiero po chwili
            KN="$(get kgn 0)"; put kgn $(( KN + 1 ))
            [ "$KN" -lt 3 ] && KG=true
        fi
        echo "  mKeyguardShowing=$KG"
        echo "    mResumedActivity: ActivityRecord{1a2b3c4 u0 $(get top com.zetaos.home/.HomeActivity) t12}" ;;
    "activity com.zetaos.home/.HomeActivity")
        if [ "$S" = nohomeactivity ]; then   # tak odpowiada Android, gdy aktywnosc nie jest uruchomiona
            echo "Bad activity command, or no activities match: com.zetaos.home/.HomeActivity"
            echo "Use -h for help."
            exit 0
        fi
        echo "TASK 10089:com.zetaos.home id=3 userId=0"
        echo "  ACTIVITY com.zetaos.home/.HomeActivity 4f5e6d7 pid=2222"
        if [ "$S" = oldhome ]; then          # stary ZetaHome bez hakow: zwykly zrzut aktywnosci
            echo "    Local Activity 4f5e6d7 State:"
            echo "      mResumed=true mStopped=false mFinished=false"
            echo "    ViewRoot:"
            echo "      mAdded=true mRemoved=false"
            exit 0
        fi
        echo "    zeta.version=1.0/101"
        if [ "$S" = oldcode ]; then echo "    zeta.src=0000000000000000"; else echo "    zeta.src=${ZT_SRC_HOME:-}"; fi
        if [ "$(get top "")" = com.zetaos.home/.HomeActivity ]; then echo "    zeta.resumed=true"; else echo "    zeta.resumed=false"; fi
        echo "    zeta.locale=en-US"
        echo "    zeta.icons=$(get icons drop)"
        if [ "$S" = noglass ]; then echo "    zeta.glass.ready=false"; else echo "    zeta.glass.ready=true"; fi
        echo "    zeta.home.visible=$(get homevis true)"
        echo "    zeta.drawer.open=$(get drawer false)"
        echo "    zeta.drawer.shown=$(get shown 0)"
        echo "    zeta.drawer.query=$(get query "")"
        echo "    zeta.page=$(get page 0)"
        echo "    zeta.pages=$(get pages 2)"
        echo "    zeta.dock.on=$(get dock false)"
        if [ "$(get dock false)" = true ]; then echo "    zeta.dock.items=4"; else echo "    zeta.dock.items=0"; fi
        echo "    zeta.card.rect=2,20,14,60"
        echo "    zeta.drag.starts=$(get dragn 0)"
        echo "    zeta.drag.refused=0"
        O="$(get order "Phone|Messages")"
        echo "    zeta.cell.0=${O%%|*}|1,100,4,103"
        echo "    zeta.cell.1=${O#*|}|6,100,9,103" ;;
    "activity service")
        if [ "$S" = nodrop ]; then echo "No services match: com.zetaos.drop/.DropService"; exit 0; fi
        case "$4 $5" in
            "demo "*) put kind "$5" ;;
            "qs open") put qs true ;;
            "qs close") put qs false ;;
            "blur off") put blur off ;;
            "blur auto") put blur auto ;;
        esac
        echo "SERVICE com.zetaos.drop/.DropService 9a8b7c6 pid=4321"
        echo "  Client:"
        echo "    zeta.enabled=$(if [ "$S" = dropoff ]; then echo false; else echo true; fi)"
        echo "    zeta.off=$(if [ "$S" = actoff ]; then echo volume,; fi)"
        echo "    zeta.kind=$(get kind REST)"
        # uchwyt kropli: przyjmuje dotyk dopiero, gdy zniknie karta (kazdy odczyt stanu to chwila czasu)
        CL="$(get cardleft 0)"
        echo "    zeta.grab.rect=4,0,12,30"
        if [ "$CL" -gt 0 ]; then echo "    zeta.grab.touchable=false"; put cardleft $(( CL - 1 )); else echo "    zeta.grab.touchable=true"; fi
        if [ "$S" = oldcode ]; then echo "    zeta.src=0000000000000000"; else echo "    zeta.src=${ZT_SRC_DROP:-}"; fi
        echo "    zeta.win.drop=true"
        echo "    zeta.qs.showing=$(get qs false)"
        if [ "$S" = noblur ] || [ "$(get blur auto)" = off ]; then echo "    zeta.sfblur=false"; else echo "    zeta.sfblur=true"; fi
        if [ "$S" = nolistener ]; then echo "    zeta.listener.connected=false"; else echo "    zeta.listener.connected=true"; fi
        echo "    zeta.keys.connected=true"
        [ -f "$ST/event" ] && echo "    zeta.event.0=$(get event "")"
        if [ "$(get qs false)" = true ]; then echo "    zeta.qs.tile.2=torch,$(get torch false),8,50"; fi ;;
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
    "battery unplug") put plugged no ;;
    "battery set")
        if [ "$3 $4" = "ac 1" ] && [ "$(get plugged yes)" = no ] && [ "$S" != nocharge ]; then event CHARGE; fi
        put plugged yes ;;
    "battery reset") put plugged yes ;;
    "SurfaceFlinger "*|"SurfaceFlinger")
        echo "Display 0 HWC layers:"
        echo " com.android.systemui.ImageWallpaper#0"
        if [ "$S" = bufwait ]; then
            echo "  rel      0 |         2013 |     CLIENT |          0 |    0    0 1080 2220 |"
            echo " com.zetaos.home/com.zetaos.home.HomeActivity#0"
            echo "  rel      0 |            1 |     CLIENT |          0 |    0    0 1080 2220 |"
        else
            echo "  rel      0 |         2013 |     DEVICE |          0 |    0    0 1080 2220 |"
            echo " com.zetaos.home/com.zetaos.home.HomeActivity#0"
            echo "  rel      0 |            1 |     DEVICE |          0 |    0    0 1080 2220 |"
        fi ;;
    "gfxinfo "*)
        [ "$3" = reset ] && exit 0
        if [ "$3" = framestats ]; then
            # dwie klatki: aplikacja liczy 4 ms; w scenariuszu bufwait 20 ms czeka na bufor
            echo "---PROFILEDATA---"
            echo "Flags,IntendedVsync,Vsync,OldestInputEvent,NewestInputEvent,HandleInputStart,AnimationStart,PerformTraversalsStart,DrawStart,SyncQueued,SyncStart,IssueDrawCommandsStart,SwapBuffers,FrameCompleted,DequeueBufferDuration,QueueBufferDuration,GpuCompleted,"
            if [ "$S" = bufwait ]; then SWAP=20000000; DQ=18000000; else SWAP=2000000; DQ=500000; fi
            FN="$(get fsn 0)"; put fsn $(( FN + 1 ))   # kazdy odczyt widzi nowsze klatki
            for T in $(( 900000000000 + FN * 1000000000 )) $(( 900016000000 + FN * 1000000000 )); do
                echo "0,$T,$T,0,0,$T,$T,$T,$T,$(( T + 2000000 )),$(( T + 2000000 )),$(( T + 3000000 )),$(( T + 4000000 )),$(( T + 4000000 + SWAP )),$DQ,1000000,$(( T + 9000000 )),"
            done
            echo "1,1,1,0,0,1,1,1,1,1,1,1,1,1,1,1,1,"
            echo "---PROFILEDATA---"
            exit 0
        fi
        echo "** Graphics info for pid 2222 [$2] **"
        echo "Total frames rendered: 300"
        SLOW=no
        [ "$S" = janky ] && SLOW=yes
        # blurslow: panel tnie sie tylko wtedy, gdy dziala rozmycie systemowe
        [ "$S" = blurslow ] && [ "$2" = com.zetaos.drop ] && [ "$(get blur auto)" != off ] && SLOW=yes
        if [ "$SLOW" = yes ]; then echo "Janky frames: 45 (15.00%)"; echo "90th percentile: 34ms"
        else echo "Janky frames: 6 (2.00%)"; echo "90th percentile: 9ms"; fi
        echo "50th percentile: 6ms"
        echo "95th percentile: 40ms"
        echo "99th percentile: 57ms"
        echo "Number Missed Vsync: 3"
        echo "Number Slow UI thread: 2"
        echo "Number Slow bitmap uploads: 0"
        echo "Number Slow issue draw commands: 11" ;;
    esac ;;
esac
exit 0
