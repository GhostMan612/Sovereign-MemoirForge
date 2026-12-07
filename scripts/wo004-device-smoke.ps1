param(
    [string]$Serial = 'ZT4222BMWN',
    [string]$Root = 'D:\MemoirForge-WO004',
    [string]$Apk = 'D:\MemoirForge-WO004\build\app\outputs\apk\debug\app-debug.apk',
    [switch]$SkipInstall,
    # M-06: path to a GGUF model for the post-install cancel probe. Empty (the
    # default) skips the probe: the smoke APK on its own has no model, and a
    # cancel without a loaded GGUF engine would measure the deterministic
    # fallback, not the native abort.
    [string]$Model = '',
    # M-06: drive the real orb UI (Record -> Finish -> home) and record the
    # STT teardown-to-IDLE wall time from logcat. Off by default: it needs a
    # live mic turn on the Moto G.
    [switch]$ProbeVoiceTeardown
)
$ErrorActionPreference = 'Stop'
if ($Serial -ne 'ZT4222BMWN') { throw 'WO-004 device QA is pinned to Moto G serial ZT4222BMWN.' }
if ([IO.Path]::GetPathRoot($Root) -ne 'D:\') { throw 'WO-004 caches and temporary files must reside on D:' }
$env:GRADLE_USER_HOME = 'D:\MemoirForge-WO002\gradle'
$env:ANDROID_USER_HOME = 'D:\MemoirForge-WO002\android'
$env:TEMP = Join-Path $Root 'temp'
$env:TMP = $env:TEMP
$env:PYTHONDONTWRITEBYTECODE = '1'
New-Item -ItemType Directory -Force -Path $env:TEMP,$env:ANDROID_USER_HOME,$env:GRADLE_USER_HOME | Out-Null
$adb = 'C:\android\sdk\platform-tools\adb.exe'
if (-not (Test-Path -LiteralPath $adb)) { throw "adb was not found at $adb" }
if (-not (Test-Path -LiteralPath $Apk)) { throw "WO-004 APK was not found at $Apk" }
$repository = Split-Path $PSScriptRoot -Parent
$qa = Join-Path $repository 'docs\qa\wo-004'
New-Item -ItemType Directory -Force -Path $qa | Out-Null
$devices = & $adb devices -l
if ($LASTEXITCODE -ne 0) { throw 'Cannot enumerate ADB devices' }
$devices | Write-Output
if (-not ($devices | Where-Object { $_ -match "^$([regex]::Escape($Serial))\s+device\s" })) {
    throw 'The explicitly selected Moto G is not connected and authorized.'
}
function Invoke-Moto {
    param([string[]]$Arguments)
    $output = & $adb -s $Serial @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Targeted ADB command failed: $($Arguments -join ' ')" }
    return $output
}
$model = (Invoke-Moto -Arguments @('shell','getprop','ro.product.model') | Out-String).Trim()
$manufacturer = (Invoke-Moto -Arguments @('shell','getprop','ro.product.manufacturer') | Out-String).Trim()
if ($manufacturer -ne 'motorola' -or $model -notmatch '(?i)moto g.*2025') {
    throw "The selected device is not the expected Moto G (2025): $manufacturer $model"
}
$version = (Invoke-Moto -Arguments @('shell','getprop','ro.build.version.release') | Out-String).Trim()
$sdk = (Invoke-Moto -Arguments @('shell','getprop','ro.build.version.sdk') | Out-String).Trim()
if (-not $SkipInstall) { Invoke-Moto -Arguments @('install','-r',$Apk) | Write-Output }
$start = (Invoke-Moto -Arguments @('shell',"date '+%m-%d %H:%M:%S.000'") | Out-String).Trim()
$headings = [ordered]@{
    orb = 'Your life\. In your words\.'
    vault = 'The private vault'
    manuscript = 'Manuscript workbench'
    settings = 'Mind.*Body.*Soul'
}
foreach ($page in $headings.Keys) {
    Invoke-Moto -Arguments @('shell','am','start','-W','-a','android.intent.action.VIEW','-d',"memoirforge://$page") | Write-Output
    $remoteXml = "/data/local/tmp/memoirforge_wo004_$page.xml"
    $hierarchy = ''
    $ready = $false
    for ($attempt = 0; $attempt -lt 30 -and -not $ready; $attempt++) {
        Start-Sleep -Seconds 1
        Invoke-Moto -Arguments @('shell','uiautomator','dump',$remoteXml) | Out-Null
        Invoke-Moto -Arguments @('pull',$remoteXml,(Join-Path $qa "$page.xml")) | Out-Null
        $hierarchy = Get-Content -LiteralPath (Join-Path $qa "$page.xml") -Raw -Encoding UTF8
        $ready = $hierarchy -match $headings[$page] -and $hierarchy -notmatch 'android\.widget\.ProgressBar'
        if ($page -eq 'orb') { $ready = $ready -and $hierarchy -match 'Proust prompt deck' }
        if ($page -eq 'manuscript') { $ready = $ready -and $hierarchy -match 'New chapter' }
    }
    if (-not $ready) {
        throw "The $page screen did not finish loading. Unlock the phone or inspect the captured hierarchy."
    }
    if ($hierarchy -match 'text="Dismiss"') {
        throw "The $page screen reported an app error. Inspect the captured hierarchy."
    }
    $remoteImage = "/data/local/tmp/memoirforge_wo004_$page.png"
    Invoke-Moto -Arguments @('shell','screencap','-p',$remoteImage) | Write-Output
    Invoke-Moto -Arguments @('pull',$remoteImage,(Join-Path $qa "$page.png")) | Write-Output
    Invoke-Moto -Arguments @('shell','rm',$remoteXml,$remoteImage) | Out-Null
}
# M-06 (Pack 9 abort SLA): GGUF cancel probe, post-install. Starts one
# generation in BenchmarkActivity's cancel-only mode, cancels it, and asserts
# the GGUF_CANCELLED fallback lands within 500 ms wall time. Runs only when
# -Model supplies a GGUF file; otherwise the skip (with its reason) is
# recorded in device-smoke.json, never faked.
$cancelProbe = [ordered]@{
    status = 'skipped'
    reason = 'No GGUF model supplied (-Model); run scripts/wo003-benchmark.ps1 for the measured cancel.'
}
if ($Model -ne '') {
    if (-not (Test-Path -LiteralPath $Model)) { throw "Cancel-probe model was not found at $Model" }
    $remoteModel = '/sdcard/Android/data/com.sovereign.memoirforge/files/wo003-model.gguf'
    $remoteProbe = '/sdcard/Android/data/com.sovereign.memoirforge/files/wo003-cancel-probe.json'
    Invoke-Moto -Arguments @('shell','rm','-f',$remoteProbe) | Out-Null
    Invoke-Moto -Arguments @('push',$Model,$remoteModel) | Write-Output
    Invoke-Moto -Arguments @('shell','am','start','-W','-n','com.sovereign.memoirforge/.BenchmarkActivity',
        '--es','memoirforge.benchmark.mode','cancel-only') | Write-Output
    $probeDeadline = (Get-Date).AddMinutes(5)
    $probeReady = $false
    while ((Get-Date) -lt $probeDeadline -and -not $probeReady) {
        # Direct adb call (not Invoke-Moto): `test -f` exits 1 while the file
        # is absent, and Invoke-Moto throws on any non-zero exit.
        & $adb -s $Serial shell test -f $remoteProbe | Out-Null
        if ($LASTEXITCODE -eq 0) { $probeReady = $true }
        else { Start-Sleep -Seconds 5 }
    }
    if (-not $probeReady) { throw 'The GGUF cancel probe did not write its JSON result before the deadline.' }
    $probeLocal = Join-Path $qa 'cancel-probe.json'
    Invoke-Moto -Arguments @('pull',$remoteProbe,$probeLocal) | Write-Output
    $probe = Get-Content -LiteralPath $probeLocal -Raw | ConvertFrom-Json
    if ($probe.PSObject.Properties.Name -contains 'error') { throw "The GGUF cancel probe failed on-device: $($probe.error)" }
    if ($probe.cancel.fallback_reason -ne 'GGUF_CANCELLED') {
        throw "Cancel probe did not land on the GGUF_CANCELLED fallback: $($probe.cancel.fallback_reason)"
    }
    if ($null -eq $probe.cancel.wall_ms -or $probe.cancel.wall_ms -ge 500) {
        throw "Cancel probe wall time $($probe.cancel.wall_ms) ms breached the 500 ms abort SLA."
    }
    $cancelProbe = [ordered]@{
        status = 'pass'; sla_ms = 500; wall_ms = $probe.cancel.wall_ms
        fallback_reason = $probe.cancel.fallback_reason
    }
    Invoke-Moto -Arguments @('shell','rm','-f',$remoteModel,$remoteProbe) | Out-Null
}

# M-06: voice teardown probe (device-side only, recorded never asserted).
# Drives the real orb UI — Record, Finish (starts the STT turn), then home
# (MainActivity.onStop -> controller.onStop -> stopNow) — and reads the
# "stopNow teardown took X ms" line VoiceOrbController logs from logcat into
# device-smoke.json. A missing line, a missing button, or any UI surprise is
# recorded as inconclusive and NEVER fails the run: this probe measures, it
# does not gate. No JVM number is ever asserted here — the JVM fakes tear
# down synchronously and would prove nothing. See
# docs/qa/wo-004/voice-teardown-probe.md for the manual procedure.
$voiceProbe = [ordered]@{
    status = 'skipped'
    reason = 'Pass -ProbeVoiceTeardown on the Moto G with mic permission granted to measure STT teardown.'
}
if ($ProbeVoiceTeardown) {
    try {
        Invoke-Moto -Arguments @('shell','pm','grant','com.sovereign.memoirforge','android.permission.RECORD_AUDIO') | Out-Null
        Invoke-Moto -Arguments @('shell','am','start','-W','-a','android.intent.action.VIEW','-d','memoirforge://orb') | Out-Null
        Start-Sleep -Seconds 2
        $voiceXml = "/data/local/tmp/memoirforge_wo004_voice.xml"
        Invoke-Moto -Arguments @('shell','uiautomator','dump',$voiceXml) | Out-Null
        Invoke-Moto -Arguments @('pull',$voiceXml,(Join-Path $qa 'voice.xml')) | Out-Null
        $voiceHierarchy = Get-Content -LiteralPath (Join-Path $qa 'voice.xml') -Raw -Encoding UTF8
        function Get-NodeCenter {
            param([string]$Xml, [string]$Text)
            $m = [regex]::Match($Xml, 'text="' + [regex]::Escape($Text) + '"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"')
            if (-not $m.Success) { return $null }
            return @( ([int]$m.Groups[1].Value + [int]$m.Groups[3].Value) / 2,
                ([int]$m.Groups[2].Value + [int]$m.Groups[4].Value) / 2 )
        }
        $recordAt = Get-NodeCenter -Xml $voiceHierarchy -Text 'Record memory'
        if ($null -eq $recordAt) { throw 'Voice probe: the Record memory button was not found.' }
        Invoke-Moto -Arguments @('shell','input','tap',$recordAt[0],$recordAt[1]) | Out-Null
        Start-Sleep -Seconds 3
        Invoke-Moto -Arguments @('shell','uiautomator','dump',$voiceXml) | Out-Null
        Invoke-Moto -Arguments @('pull',$voiceXml,(Join-Path $qa 'voice.xml')) | Out-Null
        $voiceHierarchy = Get-Content -LiteralPath (Join-Path $qa 'voice.xml') -Raw -Encoding UTF8
        $finishAt = Get-NodeCenter -Xml $voiceHierarchy -Text 'Finish turn'
        if ($null -eq $finishAt) { throw 'Voice probe: the Finish turn button was not found.' }
        Invoke-Moto -Arguments @('shell','input','tap',$finishAt[0],$finishAt[1]) | Out-Null
        Invoke-Moto -Arguments @('shell','input','keyevent','3') | Out-Null
        Start-Sleep -Seconds 2
        $voiceLogs = & $adb -s $Serial logcat -d -s 'MemoirForgeVoice:I'
        $teardown = $voiceLogs | Where-Object { $_ -match 'stopNow teardown took (\d+) ms' } | Select-Object -Last 1
        if ($null -eq $teardown) { throw 'Voice probe: no stopNow teardown line in logcat.' }
        $teardownMs = [regex]::Match($teardown, 'stopNow teardown took (\d+) ms').Groups[1].Value
        $voiceProbe = [ordered]@{
            status = 'recorded'
            teardown_to_idle_ms = [int]$teardownMs
            note = 'Teardown-to-IDLE wall time on the Moto G; meaningful as an STT-teardown number only when the home press landed during an active STT turn.'
        }
        Invoke-Moto -Arguments @('shell','rm',$voiceXml) | Out-Null
    } catch {
        $voiceProbe = [ordered]@{ status = 'inconclusive'; reason = $_.Exception.Message }
    }
}

$pidText = (Invoke-Moto -Arguments @('shell','pidof','com.sovereign.memoirforge') | Out-String).Trim()
$allLogs = Invoke-Moto -Arguments @('logcat','-d','-v','threadtime','-T',$start)
$crashLogs = Invoke-Moto -Arguments @('logcat','-d','-b','crash','-v','threadtime','-T',$start)
$ids = [System.Collections.Generic.HashSet[string]]::new()
$pidText.Split(' ', [StringSplitOptions]::RemoveEmptyEntries) | ForEach-Object { [void]$ids.Add($_) }
foreach ($line in $allLogs) {
    if ($line -match 'Process: com\.sovereign\.memoirforge, PID: (\d+)') { [void]$ids.Add($Matches[1]) }
    if ($line -match 'Start proc (\d+):com\.sovereign\.memoirforge') { [void]$ids.Add($Matches[1]) }
}
$appLogs = @($allLogs | Where-Object {
    ($_ -match '^\d\d-\d\d\s+\S+\s+(\d+)\s+\d+' -and $ids.Contains($Matches[1])) -or
    $_ -match 'Process: com\.sovereign\.memoirforge'
})
[IO.File]::WriteAllLines((Join-Path $qa 'logcat.txt'), [string[]]$appLogs)
[IO.File]::WriteAllLines((Join-Path $qa 'crash-logcat.txt'), [string[]]@($crashLogs | Where-Object { $_ -match '\S' }))
$summary = [ordered]@{
    serial = $Serial
    model = $model
    manufacturer = $manufacturer
    android = $version
    sdk = $sdk
    capturedFrom = $start
    processIds = @($ids)
    fatalCrashes = @($appLogs | Where-Object { $_ -match 'FATAL EXCEPTION|Fatal signal|JNI DETECTED ERROR' }).Count
    crashBufferLines = @($crashLogs | Where-Object { $_ -match '\S' }).Count
    linkerErrors = @($appLogs | Where-Object { $_ -notmatch 'ApexCodecsLazy' -and $_ -match 'UnsatisfiedLinkError|dlopen failed|cannot locate symbol|CANNOT LINK EXECUTABLE' }).Count
    sqliteExceptions = @($appLogs | Where-Object { $_ -match 'SQLite\w*Exception|no such (table|module)|database disk image is malformed|SQLiteLog.*memoir' }).Count
    screenshots = @('orb.png','vault.png','manuscript.png','settings.png')
    cancel_probe = $cancelProbe
    voice_teardown_probe = $voiceProbe
    apkSha256 = (Get-FileHash -LiteralPath $Apk -Algorithm SHA256).Hash.ToLowerInvariant()
    apkBytes = (Get-Item -LiteralPath $Apk).Length
}
$summary | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $qa 'device-smoke.json') -Encoding UTF8
if ($summary.fatalCrashes -or $summary.crashBufferLines -or $summary.linkerErrors -or $summary.sqliteExceptions) {
    throw 'The physical-device log gate failed. Inspect docs/qa/wo-004/logcat.txt and crash-logcat.txt.'
}
$summary | ConvertTo-Json -Depth 5
