# MůjTV – kompletní instalace na TCL Google TV z Windows, bez Pythonu.
# Spouští se přes NASTAVIT.bat (dvojklik).
$ErrorActionPreference = 'Continue'
$Root = Split-Path -Parent $PSScriptRoot
Set-Location $Root
$State = Join-Path $env:USERPROFILE '.mujtv'
New-Item -ItemType Directory -Force $State | Out-Null
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
$ProgressPreference = 'SilentlyContinue'

function Step($m) { Write-Host ""; Write-Host "=== $m ===" -ForegroundColor Cyan }
function Ok($m)   { Write-Host "  OK  $m" -ForegroundColor Green }
function Warn($m) { Write-Host "  !!  $m" -ForegroundColor Yellow }
function Ask($m)  { return (Read-Host "  $m").Trim().ToLower() }
function Fail($m) { Write-Host ""; Write-Host "  CHYBA: $m" -ForegroundColor Red; Read-Host "  Enter = konec"; exit 1 }

$ME = 'cz.mujtv.launcher'
$STOCK = @('com.google.android.apps.tv.launcherx', 'com.google.android.tungsten.setupwraith',
           'com.google.android.tvlauncher', 'com.tcl.waterfall.overseas')
$APPS = [ordered]@{
    'Kodi'        = @('org.xbmc.kodi')
    'Prime Video' = @('com.amazon.amazonvideo.livingroom', 'com.amazon.avod.thirdpartyclient')
    'YouTube'     = @('com.google.android.youtube.tv', 'com.google.android.youtube.googletv')
    'Oneplay'     = @('net.cme.voyo.cz')
    'Twitch'      = @('tv.twitch.android.app', 'tv.twitch.android.viewer')
}
$PROTECTED = '^(?:^(android|com\.android\.(?!.*(?:bips|printspooler|egg|wallpaper\.livepicker)).*|com\.google\.android\.(gms|gsf|tvsetup|tv\.remote\.service|katniss|inputmethod.*|packageinstaller|permissioncontroller|ext\..*|webview|tts|apps\.tv\.launcherx|tungsten\.setupwraith|tv\.frameworkpackagestubs)|com\.tcl\.(tvinput|tv|systemserver|settings|factory|devicemanager|bt|inputmethod|keyhandler|logo|hdmi.*|audio.*|picture.*|cec.*|ota.*|upgrade.*|frameworkservice|service.*|dtv.*|atv.*|mediacenter.*)$|cz\.mujtv\.launcher|com\.mediatek\..*|com\.mstar\..*|com\.realtek\..*|com\.amlogic\..*))'
$KEEP = @('com.amazon.amazonvideo.livingroom', 'com.amazon.avod.thirdpartyclient', 'com.android.vending', 'com.google.android.youtube.googletv', 'com.google.android.youtube.tv', 'net.cme.voyo.cz', 'org.xbmc.kodi', 'tv.twitch.android.app', 'tv.twitch.android.viewer')
$HOME_PKGS = @('com.tcl.launcher', 'com.tcl.waterfall', 'com.tcl.waterfall.overseas')
$GROUPS = @(
    @('Reklamy, sledování a telemetrie (doporučeno vypnout)', '(?i)(advert|\.ads?\b|\.ad\.|adservice|analytics|tracking|tracker|telemetry|logcollect|logreport|bigdata|datacollect|dataservice|usercollect|report|feedback|crashreport|acr|samba\.tvinsight|tvrecommendations|esticker|messagebox|pushservice|\.push\b|marketing|promotion|com\.google\.android\.feedback)'),
    @('TCL doplňky a kanály (TCL Channel, hry, nápověda, obchod…)', '(?i)^com\.tcl\.(waterfall|tchannel|channel|t_?channel|gamecenter|game|appmarket|store|usercenter|account|guide|help|manual|tips|weather|news|music|video|family|photo|freeview|smartalexa|alexa|sticker|screensaver\.ad|notice|notification\.ad)'),
    @('Předinstalované streamovací a partnerské aplikace (vypni jen ty, které nepoužíváš)', '(?i)(amazon|primevideo|facebook|tv\.pluto|plutotv|rakuten|deezer|tidal|twitch|wuaki|tubi|redbox|viki|accuweather|globo|aiv\.|dazn|skyshowtime|com\.google\.android\.play\.games|com\.google\.android\.videos|com\.google\.android\.youtube\.tvkids)')
)

# ------------------------------------------------------------------ 1. adb
Step '1/7  Nástroje (adb)'
$adb = $null
$cmd = Get-Command adb -ErrorAction SilentlyContinue
if ($cmd) { $adb = $cmd.Source } else { $adb = Join-Path $Root 'platform-tools\adb.exe' }
if (-not (Test-Path $adb)) {
    Write-Host '  Stahuji Android platform-tools od Googlu (asi 7 MB)...'
    $zip = Join-Path $env:TEMP 'platform-tools.zip'
    try {
        Invoke-WebRequest 'https://dl.google.com/android/repository/platform-tools-latest-windows.zip' -OutFile $zip -UseBasicParsing
        Expand-Archive $zip -DestinationPath $Root -Force
    } catch { Fail "Stažení se nepovedlo: $($_.Exception.Message)" }
}
Ok $adb

function A { $o = & $adb -s $script:Target @args 2>&1 | Out-String; return $o.Trim() }
function Sh($c) { return (A shell $c) }
function Pkgs($flag) {
    return @((Sh "pm list packages $flag") -split "`r?`n" | Where-Object { $_ -like 'package:*' } |
             ForEach-Object { $_.Substring(8).Trim() } | Sort-Object)
}

# ------------------------------------------------------------------ 2. APK
Step '2/7  Aplikace MůjTV (APK)'
$apk = Get-ChildItem $Root -Recurse -Filter 'MujTV*.apk' -ErrorAction SilentlyContinue | Select-Object -First 1
if (-not $apk) {
    $cfg = Join-Path $Root 'github.txt'
    $repo = ''
    if (Test-Path $cfg) { $repo = (Get-Content $cfg -Raw).Trim() }
    if (-not $repo) {
        Write-Host '  Ve složce není MujTV.apk. Stáhnu ho z tvého GitHubu (viz NAVOD.txt, krok A).'
        $repo = (Read-Host '  Zadej repozitář ve tvaru jmeno/MujTV').Trim().Trim('/')
        $repo = $repo -replace '^https?://github.com/', ''
    }
    if (-not $repo) { Fail 'Bez APK nelze pokračovat.' }
    Set-Content $cfg $repo
    $dest = Join-Path $Root 'MujTV.apk'
    try {
        Invoke-WebRequest "https://github.com/$repo/releases/latest/download/MujTV.apk" -OutFile $dest -UseBasicParsing
        $apk = Get-Item $dest
    } catch {
        Remove-Item $cfg -ErrorAction SilentlyContinue
        Fail "APK se nepodařilo stáhnout z github.com/$repo. Je repozitář veřejný a doběhl build v záložce Actions?"
    }
}
Ok $apk.FullName

# ------------------------------------------------------------------ 3. najít TV
Step '3/7  Hledám televizi v síti'
$saved = Join-Path $State 'tv.txt'
$Target = ''
if (Test-Path $saved) {
    $prev = (Get-Content $saved -Raw).Trim()
    if ((Ask "Použít minule uloženou TV $prev ? [a/n]") -ne 'n') { $Target = $prev }
}
if (-not $Target) {
    $found = @()
    $nets = Get-NetIPAddress -AddressFamily IPv4 -ErrorAction SilentlyContinue |
            Where-Object { $_.IPAddress -notlike '127.*' -and $_.IPAddress -notlike '169.254.*' -and $_.PrefixLength -ge 16 }
    foreach ($n in $nets) {
        $base = ($n.IPAddress -split '\.')[0..2] -join '.'
        Write-Host "  prohledávám $base.1-254 ..."
        $probes = @()
        foreach ($i in 1..254) {
            $c = New-Object Net.Sockets.TcpClient
            $probes += ,@("$base.$i", $c, $c.ConnectAsync("$base.$i", 5555))
        }
        Start-Sleep -Milliseconds 2500
        foreach ($p in $probes) {
            if ($p[2].IsCompleted -and -not $p[2].IsFaulted -and $p[1].Connected) { $found += $p[0] }
            $p[1].Close()
        }
    }
    $found = @($found | Select-Object -Unique)
    if ($found.Count -eq 1) {
        $Target = $found[0]; Ok "Nalezena TV: $Target"
    } elseif ($found.Count -gt 1) {
        for ($i = 0; $i -lt $found.Count; $i++) { Write-Host "  [$($i+1)] $($found[$i])" }
        $Target = $found[[int](Read-Host '  Číslo televize') - 1]
    } else {
        Warn 'Televizi jsem automaticky nenašel (je zapnuté Ladění USB / Síťové ladění?).'
        Write-Host '  IP najdeš na TV: Nastavení > Síť a internet > tvoje Wi-Fi.'
        $Target = (Read-Host '  Zadej IP televize, např. 192.168.1.50').Trim()
    }
}
if ($Target -notmatch ':') { $Target = "$Target`:5555" }
Set-Content $saved $Target

# ------------------------------------------------------------------ 4. připojit
Step '4/7  Připojení přes Wi-Fi'
& $adb connect $Target | Out-Null
$okc = $false
for ($i = 0; $i -lt 30; $i++) {
    $st = (& $adb -s $Target get-state 2>&1 | Out-String).Trim()
    if ($st -eq 'device') { $okc = $true; break }
    if ($i -eq 0) {
        Write-Host ''
        Write-Host '  >>> PODÍVEJ SE NA TELEVIZI: zaškrtni "Vždy povolit z tohoto počítače" a dej POVOLIT <<<' -ForegroundColor Magenta
    }
    Start-Sleep -Seconds 3
    & $adb connect $Target | Out-Null
}
if (-not $okc) { Fail "TV $Target nepovolila připojení. Zkontroluj Ladění USB a spusť znovu." }
$model = Sh 'getprop ro.product.model'
$ver = Sh 'getprop ro.build.version.release'
Ok "Připojeno: $model, Android $ver"
if ([int]($ver -replace '\D.*$', '') -lt 8) { Fail 'MůjTV potřebuje Android 8 nebo novější.' }

# ------------------------------------------------------------------ 5. launcher
Step '5/7  Instalace domovské obrazovky MůjTV'
$out = A install -r $apk.FullName
if ($out -notmatch 'Success') { Fail "Instalace selhala: $out" }
Sh "cmd package set-home-activity $ME/.MainActivity" | Out-Null
Ok 'MůjTV nainstalováno a nastaveno jako domovská obrazovka'

# ------------------------------------------------------------------ 6. aplikace
Step '6/7  Aplikace do docku'
$have = Pkgs ''
$disabled = Pkgs '-d'
foreach ($name in $APPS.Keys) {
    $pk = $APPS[$name]
    $inst = @($pk | Where-Object { $have -contains $_ })
    if ($inst.Count) {
        foreach ($p in $inst) { if ($disabled -contains $p) { Sh "pm enable $p" | Out-Null } }
        Ok "$name je nainstalované"; continue
    }
    $local = Get-ChildItem (Join-Path $Root 'apks') -Filter '*.apk' -ErrorAction SilentlyContinue |
             Where-Object { $_.Name -like "*$($name.Split(' ')[0])*" } | Select-Object -First 1
    if ($local) { Write-Host "  $name - instaluji $($local.Name)"; A install -r $local.FullName | Out-Null; continue }
    Sh "am start -a android.intent.action.VIEW -d market://details?id=$($pk[0])" | Out-Null
    Read-Host "  $name - na TV se otevřel Obchod Play: zmáčkni INSTALOVAT, pak tady Enter (nebo Enter pro přeskočení)" | Out-Null
}
Sh 'input keyevent KEYCODE_HOME' | Out-Null

# ------------------------------------------------------------------ 7. čištění
Step '7/7  Vyčištění od reklam a bloatwaru'
if ((Ask 'Vypnout reklamy, sledování a nechtěné předinstalované aplikace? [a/n]') -eq 'a') {
    $enabled = Pkgs '-e'
    $stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
    @{ model = $model; enabled = $enabled; disabled = (Pkgs '-d') } | ConvertTo-Json -Depth 3 |
        Set-Content (Join-Path $State "backup-$stamp.json") -Encoding UTF8
    Ok "Záloha: $State\backup-$stamp.json"
    $enabled = @($enabled | Where-Object { ($KEEP -notcontains $_) -and ($HOME_PKGS -notcontains $_) -and ($_ -notmatch $PROTECTED) })
    $taken = @{}; $chosen = @()
    foreach ($g in $GROUPS) {
        $cands = @($enabled | Where-Object { -not $taken.ContainsKey($_) -and $_ -match $g[1] })
        if (-not $cands.Count) { continue }
        foreach ($c in $cands) { $taken[$c] = 1 }
        Write-Host ""; Write-Host "  $($g[0]):" -ForegroundColor White
        $cands | ForEach-Object { Write-Host "     $_" }
        $a = Ask '[a] vypnout vše  [n] nic  [j] vybírat jednotlivě'
        if ($a -eq 'a') { $chosen += $cands }
        elseif ($a -eq 'j') { foreach ($c in $cands) { if ((Ask "Vypnout $c ? [a/n]") -eq 'a') { $chosen += $c } } }
    }
    $applied = @()
    foreach ($p in $chosen) {
        $r = Sh "pm disable-user --user 0 $p"
        if ($r -match 'disabled') { $applied += $p; Ok $p } else { Warn "$p : $r" }
    }
    $prev = @()
    $latest = Join-Path $State 'applied-latest.json'
    if (Test-Path $latest) { $prev = @((Get-Content $latest -Raw | ConvertFrom-Json).disabled) }
    @{ model = $model; disabled = @($prev + $applied | Select-Object -Unique) } | ConvertTo-Json |
        Set-Content $latest -Encoding UTF8
    Ok "Vypnuto $($applied.Count) balíčků (vrácení: OBNOVIT.bat)"
}

if ((Ask 'Úplně skrýt původní domovskou obrazovku Google TV / TCL? [a/n]') -eq 'a') {
    if ((Pkgs '-e') -contains $ME) {
        foreach ($p in $STOCK) { if ((Sh "pm disable-user --user 0 $p") -match 'disabled') { Ok "skryto $p" } }
    } else { Warn 'MůjTV neběží – původní domovskou obrazovku nechávám.' }
}

Sh 'input keyevent KEYCODE_HOME' | Out-Null
& $adb disconnect $Target | Out-Null
Write-Host ""
Write-Host '  HOTOVO! Na TV zmáčkni Home. Kdyby se ptala, vyber MůjTV > Vždy.' -ForegroundColor Green
Write-Host '  Pro bezpečnost teď na TV vypni Ladění USB (Nastavení > Systém > Možnosti pro vývojáře).'
Read-Host '  Enter = zavřít' | Out-Null
