param(
    [string]$Serial = 'ZT4222BMWN',
    [string]$Root = 'D:\MemoirForge-WO004',
    [string]$Apk = 'D:\MemoirForge-WO004\build\app\outputs\apk\debug\app-debug.apk',
    [switch]$SkipInstall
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
    apkSha256 = (Get-FileHash -LiteralPath $Apk -Algorithm SHA256).Hash.ToLowerInvariant()
    apkBytes = (Get-Item -LiteralPath $Apk).Length
}
$summary | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $qa 'device-smoke.json') -Encoding UTF8
if ($summary.fatalCrashes -or $summary.crashBufferLines -or $summary.linkerErrors -or $summary.sqliteExceptions) {
    throw 'The physical-device log gate failed. Inspect docs/qa/wo-004/logcat.txt and crash-logcat.txt.'
}
$summary | ConvertTo-Json -Depth 5
