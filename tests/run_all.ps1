# Testy zetaOS na telefonie. Uzycie: powershell -ExecutionPolicy Bypass -File tests\run_all.ps1 [smoke settings ...]
# Skrypty z tests\device ida na telefon, tam sie wykonuja, a wyniki i zrzuty wracaja do
# tests\out\phone. Raport: tests\out\phone\report.html
$here = $PSScriptRoot
$state = (& adb get-state 2>$null | Out-String).Trim()
if ($state -ne "device") {
    Write-Host "Telefon nie jest gotowy (adb get-state: $state). Podlacz kabel i zezwol na debugowanie USB."
    exit 1
}
$dev = "/data/local/tmp/zt"
& adb shell ("rm -rf " + $dev + "; mkdir -p " + $dev + "/out") | Out-Null
Get-ChildItem (Join-Path $here "device") -Filter *.sh | ForEach-Object {
    & adb push $_.FullName ($dev + "/") 2>&1 | Out-Null
}
$suites = ($args -join " ")
& adb shell ("sh " + $dev + "/run.sh " + $suites)
$failed = (& adb shell ("grep -c ""^FAIL|"" " + $dev + "/out/results.txt") | Out-String).Trim()
$out = Join-Path $here "out\phone"
if (Test-Path $out) { Remove-Item -Recurse -Force $out }
New-Item -ItemType Directory -Force (Join-Path $here "out") | Out-Null
& adb pull ($dev + "/out") $out 2>&1 | Out-Null
Write-Host ("Raport: " + (Join-Path $out "report.html"))
if ($failed -eq "0") { exit 0 } else { exit 1 }
