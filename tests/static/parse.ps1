$bad = 0
foreach ($f in $args) {
    $tokens = $null; $errors = $null
    [void][System.Management.Automation.Language.Parser]::ParseFile($f, [ref]$tokens, [ref]$errors)
    if ($errors.Count -gt 0) { $bad = 1; Write-Host "FAIL $f"; $errors | ForEach-Object { Write-Host ("   " + $_.Extent.StartLineNumber + ": " + $_.Message) } }
    else { Write-Host "PASS $f" }
}
exit $bad
