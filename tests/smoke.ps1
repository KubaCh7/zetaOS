# Smoke test po flashu albo po instalacji APK. Uzycie: powershell -ExecutionPolicy Bypass -File tests\smoke.ps1
& (Join-Path $PSScriptRoot "run_all.ps1") smoke
exit $LASTEXITCODE
