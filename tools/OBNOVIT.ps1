# Vrátí vše zpět: zapne vypnuté balíčky a původní domovskou obrazovku. Spouští se přes OBNOVIT.bat.
$ErrorActionPreference = 'Continue'
$Root = Split-Path -Parent $PSScriptRoot
$State = Join-Path $env:USERPROFILE '.mujtv'
$cmd = Get-Command adb -ErrorAction SilentlyContinue
$adb = if ($cmd) { $cmd.Source } else { Join-Path $Root 'platform-tools\adb.exe' }
if (-not (Test-Path $adb)) { Write-Host 'Chybí adb – nejdřív spusť NASTAVIT.bat.'; Read-Host; exit 1 }

$saved = Join-Path $State 'tv.txt'
$Target = if (Test-Path $saved) { (Get-Content $saved -Raw).Trim() } else { (Read-Host 'IP televize').Trim() }
if ($Target -notmatch ':') { $Target = "$Target`:5555" }
& $adb connect $Target | Out-Null
Start-Sleep 2
if ((& $adb -s $Target get-state 2>&1 | Out-String).Trim() -ne 'device') {
    Write-Host "TV $Target není připojená (zapni Ladění USB a potvrď dialog na TV)."; Read-Host; exit 1
}

$pk = @('com.google.android.apps.tv.launcherx', 'com.google.android.tungsten.setupwraith',
        'com.google.android.tvlauncher', 'com.tcl.waterfall.overseas')
$latest = Join-Path $State 'applied-latest.json'
if (Test-Path $latest) { $pk += @((Get-Content $latest -Raw | ConvertFrom-Json).disabled) }
foreach ($p in ($pk | Select-Object -Unique)) {
    $r = (& $adb -s $Target shell pm enable $p 2>&1 | Out-String)
    if ($r -match 'enabled') { Write-Host "  zapnuto $p" -ForegroundColor Green }
}
if ((Read-Host 'Odinstalovat i MůjTV? [a/n]').Trim().ToLower() -eq 'a') {
    & $adb -s $Target uninstall cz.mujtv.launcher
}
Remove-Item $latest -ErrorAction SilentlyContinue
& $adb -s $Target reboot
Write-Host 'Hotovo, televize se restartuje do původního stavu.' -ForegroundColor Green
Read-Host 'Enter = zavřít' | Out-Null
