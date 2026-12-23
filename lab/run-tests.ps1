param(
    [string]$Root = $PSScriptRoot,
    [string]$Only = "",
    [switch]$NoInstall,
    [string]$InstallApk = ""
)
$ErrorActionPreference = "Continue"
$pkg = "com.skyla.assistant"
$rcv = "$pkg/.debug.TestReceiver"
$devDir = "/sdcard/Android/data/$pkg/files/tests"
$stamp = Get-Date -Format "yyyyMMdd_HHmmss_fff"
$res = Join-Path $Root "results_$stamp"
New-Item -ItemType Directory -Force -Path $res | Out-Null
$logFile = Join-Path $res "runner.txt"

function Write-LabLog([string]$m) {
    $line = "[{0}] {1}" -f (Get-Date -Format "HH:mm:ss"), $m
    Write-Host $line
    for ($t = 0; $t -lt 3; $t++) {
        try { Add-Content -Path $logFile -Value $line -ErrorAction Stop; break } catch { Start-Sleep -Milliseconds 150 }
    }
}

function Find-Adb {
    $c = @()
    $cmd = Get-Command adb -ErrorAction SilentlyContinue
    if ($cmd) { $c += $cmd.Source }
    $c += "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
    $c += "$env:USERPROFILE\AppData\Local\Android\Sdk\platform-tools\adb.exe"
    $c += (Join-Path $Root "platform-tools\adb.exe")
    $c += "C:\platform-tools\adb.exe"
    $c += "$env:USERPROFILE\flutter\bin\cache\artifacts\platform-tools\adb.exe"
    foreach ($p in $c) { if ($p -and (Test-Path $p)) { return $p } }
    throw "Install Android SDK platform-tools first."
}

$adb = Find-Adb
Write-LabLog "adb: $adb"

function Invoke-LabShell([string]$cmd) {
    $out = & $adb shell $cmd 2>&1
    return ($out | Out-String).Trim()
}

function ConvertTo-LabArgument([string]$t) { return "'" + $t.Replace("'", "'\''") + "'" }

function Send-LabBroadcast([string]$action, [string]$extra) {
    $result = Invoke-LabShell "am broadcast -n $rcv -a $action $extra"
    if ($result -notmatch 'Broadcast completed' -or $result -match 'Permission Denial|Exception') {
        throw "Broadcast failed for $action"
    }
}

function Write-LabMarker([string]$m) {
    Invoke-LabShell ("log -t Skyla " + (ConvertTo-LabArgument ("STEP | " + $m))) | Out-Null
}

function Save-LabScreenshot([string]$name) {
    Invoke-LabShell "screencap -p /sdcard/Download/skyla_shot_$stamp.png" | Out-Null
    & $adb pull /sdcard/Download/skyla_shot_$stamp.png (Join-Path $res "$name.png") 2>&1 | Out-Null
    Invoke-LabShell "rm /sdcard/Download/skyla_shot_$stamp.png" | Out-Null
}

function Find-Desc([string]$desc) {
    Invoke-LabShell "uiautomator dump /sdcard/Download/skyla_ui_$stamp.xml" | Out-Null
    $local = Join-Path $res "ui_tmp.xml"
    & $adb pull /sdcard/Download/skyla_ui_$stamp.xml $local 2>&1 | Out-Null
    Invoke-LabShell "rm /sdcard/Download/skyla_ui_$stamp.xml" | Out-Null
    if (-not (Test-Path $local)) { return $null }
    try { [xml]$x = Get-Content $local -Raw } catch { return $null }
    if (-not $x) { return $null }
    $cands = @($x.SelectNodes("//node") | Where-Object { $_.'content-desc' -eq $desc -or $_.text -eq $desc -or ($desc.EndsWith('*') -and $_.'content-desc' -like $desc) })
    if ($desc.EndsWith('*') -and $cands.Count -gt 1) {
        $cands = @($cands | Sort-Object { $mm = [regex]::Match($_.bounds, "\]\[(\d+),(\d+)\]"); -[int]$mm.Groups[2].Value })
    }
    $node = $cands | Select-Object -First 1
    if (-not $node) { return $null }
    $m = [regex]::Match($node.bounds, "\[(\d+),(\d+)\]\[(\d+),(\d+)\]")
    $cx = [int](([int]$m.Groups[1].Value + [int]$m.Groups[3].Value) / 2)
    $cy = [int](([int]$m.Groups[2].Value + [int]$m.Groups[4].Value) / 2)
    return @($cx, $cy)
}

function Fallback-Pos([string]$desc) {
    $size = Invoke-LabShell "wm size"
    $m = [regex]::Match($size, "(\d+)x(\d+)")
    if (-not $m.Success) { return $null }
    $w = [double]$m.Groups[1].Value; $h = [double]$m.Groups[2].Value
    $map = @{ "Skyla core" = @(0.5, 0.56); "Type" = @(0.3, 0.951); "Settings" = @(0.9, 0.06); "Talk" = @(0.5, 0.951) }
    if (-not $map.ContainsKey($desc)) { return $null }
    $f = $map[$desc]
    Write-LabMarker "UI_FALLBACK $desc"
    return @([int]($w * $f[0]), [int]($h * $f[1]))
}

$usb = & $adb -d get-serialno 2>$null
if ($LASTEXITCODE -ne 0 -or !$usb -or $usb -eq "unknown") { throw "Connect one authorized USB phone." }
$env:ANDROID_SERIAL = $usb
if ($InstallApk -and !$NoInstall) {
    if (!(Test-Path -LiteralPath $InstallApk -PathType Leaf)) { throw "No APK at the requested path." }
    & $adb install -r $InstallApk
    if ($LASTEXITCODE -ne 0) { throw "Install failed. Existing data was not removed." }
}
if ((Invoke-LabShell "dumpsys package $pkg") -notmatch "versionCode=(\d+)" -or [int]$Matches[1] -lt 11) {
    throw "Install Skyla build 11 or later and finish setup before running the lab."
}

$info = @(
    "model=" + (Invoke-LabShell "getprop ro.product.model"),
    "android=" + (Invoke-LabShell "getprop ro.build.version.release"),
    "sdk=" + (Invoke-LabShell "getprop ro.build.version.sdk"),
    "oneui=" + (Invoke-LabShell "getprop ro.build.version.oneui"),
    "abi=" + (Invoke-LabShell "getprop ro.product.cpu.abi"),
    "screen=" + (Invoke-LabShell "wm size"),
    "battery=" + (Invoke-LabShell "dumpsys battery | grep -m1 level"),
    "ram=" + (Invoke-LabShell "cat /proc/meminfo | grep MemTotal"),
    "assistant_before=" + (Invoke-LabShell "cmd role get-role-holders android.app.role.ASSISTANT"),
    "home_before=" + (Invoke-LabShell "cmd role get-role-holders android.app.role.HOME")
)
$info | Out-File (Join-Path $res "device.txt")
Write-LabLog ($info -join " | ")

$steps = @(Get-Content (Join-Path $Root "scenarios.txt") | Where-Object { $_ -and -not $_.StartsWith("#") })
if (!$steps.Count) { throw "No scenarios" }
$orig = @{
    brightness = Invoke-LabShell "settings get system screen_brightness"
    brightnessMode = Invoke-LabShell "settings get system screen_brightness_mode"
    rotation = Invoke-LabShell "settings get system accelerometer_rotation"
    volume = Invoke-LabShell "cmd media_session volume --stream 3 --get"
}
$orig.GetEnumerator() | ForEach-Object { "$($_.Key)=$($_.Value)" } | Out-File (Join-Path $res "original_settings.txt")

$needed = @($steps | Where-Object { $_ -match '^(AUDIO2?|LISTENAUDIO)\|' } | ForEach-Object { $_.Split('|')[1].Split(',') } | Sort-Object -Unique)
Invoke-LabShell "mkdir -p $devDir" | Out-Null
foreach ($clip in $needed) {
    if ($clip -notmatch '^[a-zA-Z0-9_.-]+\.wav$') { throw "Invalid clip name." }
    & $adb push (Join-Path $Root "clips\$clip") "$devDir/$clip"
    if ($LASTEXITCODE -ne 0) { throw "Cannot copy $clip" }
}
$logPath = Join-Path $res "logcat.txt"
$runId = "LAB_$stamp"
$lc = Start-Process -FilePath $adb -ArgumentList @("logcat", "-T", "1", "-v", "threadtime", "Skyla:I", "AndroidRuntime:E", "*:S") -RedirectStandardOutput (Join-Path $res "logcat.txt") -RedirectStandardError (Join-Path $res "logcat_err.txt") -PassThru -WindowStyle Hidden

function Read-LabState {
    $token = [guid]::NewGuid().ToString("N")
    Invoke-LabShell "log -t Skyla $token" | Out-Null
    Send-LabBroadcast "com.skyla.test.STATE" ""
    for ($i = 0; $i -lt 20; $i++) {
        Start-Sleep -Milliseconds 150
        $tail = (Get-Content -LiteralPath $logPath -Tail 100 -ErrorAction SilentlyContinue) -join "`n"
        $index = $tail.LastIndexOf($token)
        if ($index -ge 0 -and $tail.Substring($index) -match 'STATE \| .*?service=true .*?dry=(true|false)') {
            return $Matches[1]
        }
    }
    throw "Could not confirm the Skyla service state. Open Skyla and complete setup."
}
$restoreDry = $false
try {
Start-Sleep -Milliseconds 500
Write-LabMarker $runId
$before = Read-LabState
if ($before -eq "false") {
    $restoreDry = $true
    Send-LabBroadcast "com.skyla.test.DRYRUN" "--ez on true"
}
if ((Read-LabState) -ne "true") { throw "Safe mode not confirmed." }
$n = 0
$executed = 0
$section = ""
foreach ($line in $steps) {
    $n++
    $p = $line.Split("|")
    $kind = $p[0]; $arg = $p[1]; $wait = [double]$p[2]; $expect = $p[3]; $after = ""
    if ($p.Length -gt 4) { $after = $p[4] }
    if ($kind -eq "MARK") { $section = $arg }
    if ($Only -and ($section -notmatch $Only)) { continue }
    if ($kind -in @("AUDIO","AUDIO2","LISTENAUDIO","TEXT","TYPE") -and (Read-LabState) -ne "true") { throw "Safe mode lost." }
    $executed++
    Write-LabMarker ("$n | $kind | $arg | expect=$expect")
    Write-Host ("[{0}/{1}] {2} {3}" -f $n, $steps.Count, $kind, $arg)
    switch ($kind) {
        "MARK" { Copy-Item (Join-Path $res "logcat.txt") (Join-Path $res "logcat_copy.txt") -ErrorAction SilentlyContinue; Write-LabLog $arg }
        "TEXT" { Send-LabBroadcast "com.skyla.test.TEXT" ("--es text " + (ConvertTo-LabArgument $arg)) }
        "AUDIO" { Send-LabBroadcast "com.skyla.test.AUDIO" ("--es path " + (ConvertTo-LabArgument "$devDir/$arg")) }
        "AUDIO2" { foreach ($f in $arg.Split(",")) { Send-LabBroadcast "com.skyla.test.AUDIO" ("--es path " + (ConvertTo-LabArgument "$devDir/$f")) } }
        "LISTENAUDIO" { Send-LabBroadcast "com.skyla.test.LISTEN" ""; Start-Sleep -Milliseconds 700; Send-LabBroadcast "com.skyla.test.AUDIO" ("--es path " + (ConvertTo-LabArgument "$devDir/$arg")) }
        "PREF" { $kv = $arg.Split("="); Send-LabBroadcast "com.skyla.test.PREF" ("--es key " + $kv[0] + " --es value " + (ConvertTo-LabArgument $kv[1])) }
        "STATE" { Send-LabBroadcast "com.skyla.test.STATE" "" }
        "CANCEL" { Send-LabBroadcast "com.skyla.test.CANCEL" "" }
        "SHOT" { Start-Sleep -Milliseconds 900; Save-LabScreenshot $arg }
        "KEY" { Invoke-LabShell "input keyevent $arg" | Out-Null }
        "START" { Invoke-LabShell "am start -n $arg" | Out-Null }
        "TAPDESC" { $c = Find-Desc $arg; if (-not $c) { $c = Fallback-Pos $arg }; if ($c) { Invoke-LabShell "input tap $($c[0]) $($c[1])" | Out-Null } else { Write-LabLog "UI element not found: $arg"; Write-LabMarker "UI_NOT_FOUND $arg" } }
        "LONGDESC" { $c = Find-Desc $arg; if (-not $c) { $c = Fallback-Pos $arg }; if ($c) { Invoke-LabShell "input swipe $($c[0]) $($c[1]) $($c[0]) $($c[1]) 900" | Out-Null } else { Write-LabLog "UI element not found: $arg"; Write-LabMarker "UI_NOT_FOUND $arg" } }
        "SWIPE" {
            $size = Invoke-LabShell "wm size"
            $m = [regex]::Match($size, "(\d+)x(\d+)")
            $w = [int]$m.Groups[1].Value; $h = [int]$m.Groups[2].Value
            if ($arg -eq "up") { Invoke-LabShell ("input swipe {0} {1} {0} {2} 300" -f [int]($w / 2), [int]($h * 0.75), [int]($h * 0.3)) | Out-Null }
            else { Invoke-LabShell ("input swipe {0} {1} {0} {2} 300" -f [int]($w / 2), [int]($h * 0.3), [int]($h * 0.75)) | Out-Null }
        }
        "TAPXY" {
            $size = Invoke-LabShell "wm size"
            $m = [regex]::Match($size, "(\d+)x(\d+)")
            $w = [double]$m.Groups[1].Value; $h = [double]$m.Groups[2].Value
            $f = $arg.Split(",")
            Invoke-LabShell ("input tap {0} {1}" -f [int]($w * [double]$f[0]), [int]($h * [double]$f[1])) | Out-Null
        }
        "DRAG" {
            $size = Invoke-LabShell "wm size"
            $m = [regex]::Match($size, "(\d+)x(\d+)")
            $w = [double]$m.Groups[1].Value; $h = [double]$m.Groups[2].Value
            $f = $arg.Split(",")
            Invoke-LabShell ("input swipe {0} {1} {2} {3} {4}" -f [int]($w * [double]$f[0]), [int]($h * [double]$f[1]), [int]($w * [double]$f[2]), [int]($h * [double]$f[3]), [int]$f[4]) | Out-Null
        }
        "TYPE" { Invoke-LabShell ("input text " + (ConvertTo-LabArgument ($arg.Replace(" ", "%s")))) | Out-Null; Start-Sleep -Milliseconds 400; Invoke-LabShell "input keyevent 66" | Out-Null }
        "WAIT" { }
        default { throw "Unknown scenario step $kind" }
        "PERF" {
            Invoke-LabShell "dumpsys meminfo $pkg" | Out-File (Join-Path $res "meminfo.txt")
            Invoke-LabShell "dumpsys gfxinfo $pkg" | Out-File (Join-Path $res "gfxinfo.txt")
        }
        "IDLE" {
            $secs = [int]$arg
            Invoke-LabShell "input keyevent 3" | Out-Null
            Start-Sleep -Seconds 3
            $samples = @("== home screen on")
            for ($i = 0; $i -lt 3; $i++) { $samples += (Invoke-LabShell "top -b -n 1 -d 5 -p `$(pidof $pkg) -o %CPU,RES,ARGS"); $samples += (Invoke-LabShell "top -H -b -n 1 -d 5 -p `$(pidof $pkg) -o TID,%CPU,CMD -s 2 | head -10") }
            Invoke-LabShell "input keyevent 223" | Out-Null
            Start-Sleep -Seconds 4
            $samples += "== screen off"
            $samples += (Invoke-LabShell "dumpsys battery")
            Start-Sleep -Seconds ([Math]::Max(1, $secs))
            $samples += (Invoke-LabShell "dumpsys battery")
            for ($i = 0; $i -lt 3; $i++) { $samples += (Invoke-LabShell "top -b -n 1 -d 5 -p `$(pidof $pkg) -o %CPU,RES,ARGS"); $samples += (Invoke-LabShell "top -H -b -n 1 -d 5 -p `$(pidof $pkg) -o TID,%CPU,CMD -s 2 | head -10") }
            Invoke-LabShell "input keyevent 224" | Out-Null
            $samples | Out-File (Join-Path $res "idle_cpu.txt") -Encoding utf8
            Invoke-LabShell "dumpsys meminfo $pkg" | Out-File (Join-Path $res "meminfo_idle.txt") -Encoding utf8
            Invoke-LabShell "dumpsys power | grep -i skyla" | Out-File (Join-Path $res "wakelocks.txt") -Encoding utf8
        }
    }
    if ($wait -gt 0) { Start-Sleep -Milliseconds ([int]($wait * 1000)) }
    if ($after -eq "HOME") { Invoke-LabShell "input keyevent 3" | Out-Null; Start-Sleep -Milliseconds 800 }
    if ($after -eq "BACK") { Invoke-LabShell "input keyevent 4" | Out-Null; Start-Sleep -Milliseconds 800 }
}

if ($executed -eq 0) { throw "No steps executed." }
"Completed $stamp" | Out-File (Join-Path $res "done.txt")
} finally {
Write-LabLog "restoring settings"
try { Send-LabBroadcast "com.skyla.test.CANCEL" "" } catch { Write-Warning $_ }
if ($orig.volume -match 'volume is (\d+)\b') { Invoke-LabShell "cmd media_session volume --stream 3 --set $($Matches[1])" | Out-Null }
if ($orig.brightnessMode -match "^\d+$") { Invoke-LabShell "settings put system screen_brightness_mode $($orig.brightnessMode)" | Out-Null }
if ($orig.brightness -match "^\d+$") { Invoke-LabShell "settings put system screen_brightness $($orig.brightness)" | Out-Null }
if ($orig.rotation -match "^\d+$") { Invoke-LabShell "settings put system accelerometer_rotation $($orig.rotation)" | Out-Null }
if ($restoreDry) { try { Send-LabBroadcast "com.skyla.test.DRYRUN" "--ez on false" } catch { Write-Warning $_ } }
Start-Sleep -Milliseconds 700
if ($lc -and !$lc.HasExited) { Stop-Process -Id $lc.Id -ErrorAction SilentlyContinue }
Remove-Item -LiteralPath (Join-Path $res "ui_tmp.xml") -ErrorAction SilentlyContinue
Write-LabLog "Results in $res"
}
if (Get-Command python -ErrorAction SilentlyContinue) {
    & python (Join-Path $Root "analyze.py") $res
    exit $LASTEXITCODE
}
