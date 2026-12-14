# Instaluje prebuilt\*.apk na telefonie i ustawia to, czego potrzebuja po instalacji przez adb.
# Uzycie: powershell -ExecutionPolicy Bypass -File tools\install.ps1
$root = Split-Path -Parent $PSScriptRoot
$state = (& adb get-state 2>$null | Out-String).Trim()
if ($state -ne "device") {
    Write-Host "Telefon nie jest gotowy (adb get-state: $state). Podlacz kabel i zezwol na debugowanie USB."
    exit 1
}
$fail = 0
foreach ($n in @("ZetaDrop", "ZetaHome", "ZetaWalls", "ZetaApps")) {
    $apk = Join-Path $root ("prebuilt\" + $n + ".apk")
    $out = (& adb install -r $apk 2>&1 | Out-String)
    if ($out -match "Success") { Write-Host ($n + ": zainstalowano") }
    elseif ($out -match "VERSION_DOWNGRADE") { Write-Host ($n + ": telefon ma juz te wersje albo nowsza z ROM-u, pomijam") }
    else { Write-Host ($n + ": BLAD"); Write-Host $out; $fail = 1 }
}
# Tapeta do szkla na ROM-ie sprzed poprawki, nasluch powiadomien dla kropli, ekran glowny od nowa.
& adb shell pm grant com.zetaos.home android.permission.READ_EXTERNAL_STORAGE | Out-Null
& adb shell pm grant com.zetaos.apps android.permission.READ_EXTERNAL_STORAGE | Out-Null
foreach ($p in @("RECORD_AUDIO", "READ_CALENDAR", "READ_CONTACTS", "CALL_PHONE", "READ_CALL_LOG", "READ_SMS", "SEND_SMS", "CAMERA")) { & adb shell pm grant com.zetaos.apps android.permission.$p | Out-Null }
& adb shell appops set com.zetaos.apps MANAGE_EXTERNAL_STORAGE allow | Out-Null
& adb shell cmd notification allow_listener com.zetaos.drop/com.zetaos.drop.NotifListener | Out-Null
& adb shell am force-stop com.zetaos.home | Out-Null
& adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME | Out-Null
if ($fail -eq 0) { Write-Host "Gotowe. Testy: tests\run_all.ps1" }
exit $fail
