$ErrorActionPreference = 'Continue'
$pkg = 'com.skyla.assistant'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$work = Join-Path $here 'work'
New-Item -ItemType Directory -Force -Path $work | Out-Null
$home2 = $env:USERPROFILE

function Say($t, $c = 'Cyan') { Write-Host $t -ForegroundColor $c }
function Stop-Here($t) { Say ''; Say $t 'Yellow'; exit 1 }
function First-File($list) { foreach ($p in $list) { if ($p -and (Test-Path -LiteralPath $p)) { return $p } } }

Say 'Skyla 1.5 installer'
Say 'Updates Skyla in place. Your settings and voice profile stay.' 'Gray'
Say ''

$sdk = First-File @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, (Join-Path $env:LOCALAPPDATA 'Android/Sdk'))
if (-not $sdk) { Stop-Here 'Android SDK not found. Nothing was changed.' }
$adb = Join-Path $sdk 'platform-tools/adb.exe'
$signer = Get-ChildItem -Path (Join-Path $sdk 'build-tools') -Recurse -Filter 'apksigner.jar' -ErrorAction SilentlyContinue | Sort-Object FullName -Descending | Select-Object -First 1
$jhome = foreach ($d in @('E:/android studio/jbr', "$env:ProgramFiles/Android/Android Studio/jbr", $env:JAVA_HOME)) { if ($d -and (Test-Path -LiteralPath "$d/bin/java.exe" -ErrorAction SilentlyContinue)) { $d; break } }
if (-not (Test-Path -LiteralPath $adb)) { Stop-Here 'adb not found. Nothing was changed.' }
if (-not $signer) { Stop-Here 'Android build-tools not found. Nothing was changed.' }
if (-not $jhome) { Stop-Here 'Android Studio Java not found. Nothing was changed.' }
$java = "$jhome/bin/java.exe"
$keytool = "$jhome/bin/keytool.exe"

$free = (Get-Item -LiteralPath $here).PSDrive.Free
if ($free -and $free -lt 700MB) { Stop-Here 'This drive needs about 700 MB free. Move the Skyla-1.5 folder to a drive with space (E:) and run it again. Nothing was changed.' }

Say '1/6 Putting the app file together'
$raw = Join-Path $work 'skyla-unsigned.apk'
$out = [IO.File]::Create($raw)
Get-ChildItem -Path (Join-Path $here 'parts') -Filter 'skyla.part*' | Sort-Object Name | ForEach-Object {
    $in = [IO.File]::OpenRead($_.FullName)
    $in.CopyTo($out)
    $in.Close()
}
$out.Close()
$want = (Get-Content -LiteralPath (Join-Path $here 'parts/sha256.txt') | Select-Object -First 1).Trim()
if ((Get-FileHash -LiteralPath $raw -Algorithm SHA256).Hash -ne $want) { Stop-Here 'The app file is incomplete. Nothing was changed.' }

Say '2/6 Looking for your phone'
$phones = @()
for ($i = 0; $i -lt 60 -and $phones.Count -eq 0; $i++) {
    $phones = @(& $adb devices | Where-Object { $_ -match '^(\S+)\s+device\s*$' } | ForEach-Object { ($_ -split '\s+')[0] })
    if ($phones.Count -eq 0) {
        if ($i -eq 0) { Say '    Connect the phone by USB, turn on USB debugging and tap Allow. Waiting...' 'Yellow' }
        Start-Sleep -Seconds 2
    }
}
if ($phones.Count -eq 0) { Stop-Here 'No phone found. Nothing was changed.' }
if ($phones.Count -gt 1) { Stop-Here 'More than one phone is connected. Leave only one and run this again.' }
$phone = $phones[0]

Say '3/6 Reading the Skyla that is on the phone'
$path = @(& $adb -s $phone shell pm path $pkg | Where-Object { $_ -match 'base\.apk' } | ForEach-Object { ($_ -replace '^package:', '').Trim() })
if ($path.Count -eq 0) { Stop-Here 'Skyla is not on this phone, so there is nothing to update.' }
$old = Join-Path $work 'installed-before.apk'
& $adb -s $phone pull $path[0] $old | Out-Null
if ($LASTEXITCODE -ne 0) { Stop-Here 'Could not read the installed app. Nothing was changed.' }

function Apk-Cert($file) {
    $l = & $java -jar $signer.FullName verify --print-certs $file 2>$null | Where-Object { $_ -match 'certificate SHA-256 digest' } | Select-Object -First 1
    if ($l) { return ($l -split ':')[-1].Trim().ToLower() }
}
$phoneCert = Apk-Cert $old
if (-not $phoneCert) { Stop-Here 'Could not read the installed signature. Nothing was changed.' }

Say '4/6 Finding the matching signing key on this PC'
function Plain($v) { return ($v -replace '\\(.)', '$1').Trim() }
function Read-Props($file) {
    $h = @{}
    foreach ($l in (Get-Content -LiteralPath $file -ErrorAction SilentlyContinue)) {
        if ($l -match '^\s*([A-Za-z0-9_.]+)\s*[=:]\s*(.*)$') { $h[$matches[1]] = Plain $matches[2] }
    }
    return $h
}
$propFiles = @()
$roots = @((Join-Path $home2 '.gradle'), (Join-Path $home2 '.android'), (Join-Path $home2 '.codex'), (Join-Path $home2 'Documents/Codex'))
$gradleProps = @((Join-Path $home2 '.gradle/gradle.properties'))
$codex = Join-Path $home2 'Documents/Codex'
if (Test-Path -LiteralPath $codex) { $gradleProps += @(Get-ChildItem -Path $codex -Recurse -Depth 5 -Filter 'gradle.properties' -ErrorAction SilentlyContinue | ForEach-Object { $_.FullName }) }
foreach ($g in $gradleProps) {
    if (Test-Path -LiteralPath $g) {
        $v = (Read-Props $g)['skylaSigningProperties']
        if ($v) { $propFiles += $v }
    }
}
if ($env:ORG_GRADLE_PROJECT_skylaSigningProperties) { $propFiles += $env:ORG_GRADLE_PROJECT_skylaSigningProperties }
foreach ($r in $roots) {
    if (Test-Path -LiteralPath $r) {
        $propFiles += @(Get-ChildItem -Path $r -Recurse -Depth 5 -Filter '*.properties' -ErrorAction SilentlyContinue | Where-Object { $_.Length -lt 20000 -and (Select-String -LiteralPath $_.FullName -Pattern '^\s*storeFile\s*[=:]' -Quiet) } | ForEach-Object { $_.FullName })
    }
}
$keys = @()
foreach ($f in ($propFiles | Select-Object -Unique)) {
    if (-not (Test-Path -LiteralPath $f)) { continue }
    $p = Read-Props $f
    if (-not $p['storeFile']) { continue }
    $dir = Split-Path -Parent $f
    $store = First-File @($p['storeFile'], (Join-Path $dir $p['storeFile']), (Join-Path $dir (Join-Path 'app' $p['storeFile'])))
    if ($store) { $keys += @{ store = $store; sp = $p['storePassword']; alias = $p['keyAlias']; kp = $p['keyPassword'] } }
}
$debugKey = Join-Path $home2 '.android/debug.keystore'
if (Test-Path -LiteralPath $debugKey) { $keys += @{ store = $debugKey; sp = 'android'; alias = 'androiddebugkey'; kp = 'android' } }

$match = $null
foreach ($k in $keys) {
    $env:SKYLA_SP = $k.sp
    $line = & $keytool -list -v -keystore $k.store -alias $k.alias '-storepass:env' SKYLA_SP 2>$null | Where-Object { $_ -match 'SHA256:\s*([0-9A-Fa-f:]{95})' } | Select-Object -First 1
    if ($line -match 'SHA256:\s*([0-9A-Fa-f:]{95})') {
        if (($matches[1] -replace ':', '').ToLower() -eq $phoneCert) { $match = $k; break }
    }
}
if (-not $match) {
    $env:SKYLA_SP = $null
    Say "    Phone key: $phoneCert" 'Gray'
    Say "    Keys checked: $($keys.Count)" 'Gray'
    Stop-Here 'None of the keys I found match the Skyla on the phone. Nothing was changed. Send this window to Claude.'
}

Say '5/6 Signing and installing'
$signed = Join-Path $work 'skyla-1.5.0.apk'
$env:SKYLA_KP = if ($match.kp) { $match.kp } else { $match.sp }
& $java -jar $signer.FullName sign --ks $match.store --ks-key-alias $match.alias --ks-pass env:SKYLA_SP --key-pass env:SKYLA_KP --out $signed $raw
$ok = $LASTEXITCODE
$env:SKYLA_SP = $null
$env:SKYLA_KP = $null
if ($ok -ne 0 -or (Apk-Cert $signed) -ne $phoneCert) { Stop-Here 'Signing did not work. Nothing was changed.' }
$res = (& $adb -s $phone install -r $signed 2>&1 | Out-String)
if ($res -notmatch 'Success') { Say $res 'Gray'; Stop-Here 'The phone refused the update. The old Skyla is still there.' }

Say '6/6 Optimising for this phone (up to two minutes)'
& $adb -s $phone shell cmd package compile -m speed -f $pkg | Out-Null
& $adb -s $phone logcat -b crash -c 2>$null | Out-Null
& $adb -s $phone shell monkey -p $pkg -c android.intent.category.LAUNCHER 1 2>$null | Out-Null
Start-Sleep -Seconds 12
$crash = (& $adb -s $phone logcat -b crash -d 2>$null | Out-String)
$running = (& $adb -s $phone shell pidof $pkg | Out-String).Trim()
Remove-Item -LiteralPath $raw, $old -Force -ErrorAction SilentlyContinue
if ($crash -match [regex]::Escape($pkg) -or -not $running) {
    $log = Join-Path $here 'skyla-crash.txt'
    $crash | Out-File -FilePath $log -Encoding utf8
    Stop-Here "Installed, but Skyla did not start cleanly. Send $log to Claude."
}
Say ''
Say 'Done. Skyla 1.5 is installed and running.' 'Green'
