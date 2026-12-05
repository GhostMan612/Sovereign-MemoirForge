param(
    [Parameter(Mandatory=$true)][string]$Serial,
    [string]$Root = 'D:\MemoirForge-WO002',
    [switch]$SkipInstall
)
$ErrorActionPreference = 'Stop'
if ([IO.Path]::GetPathRoot($Root) -ne 'D:\') { throw 'WO-002 caches and temporary files must reside on D:' }
$env:GRADLE_USER_HOME = Join-Path $Root 'gradle'
$env:ANDROID_USER_HOME = Join-Path $Root 'android'
$env:TEMP = Join-Path $Root 'temp'
$env:TMP = $env:TEMP
New-Item -ItemType Directory -Force -Path $env:TEMP,$env:ANDROID_USER_HOME,$env:GRADLE_USER_HOME | Out-Null
$adb = 'C:\android\sdk\platform-tools\adb.exe'
$repository = Split-Path $PSScriptRoot -Parent
$qa = Join-Path $repository 'docs\qa\wo-002'
New-Item -ItemType Directory -Force -Path $qa | Out-Null
$devices = & $adb devices -l
if ($LASTEXITCODE -ne 0) { throw 'Cannot enumerate ADB devices' }
$devices | Write-Output
if (-not ($devices | Where-Object { $_ -match "^$([regex]::Escape($Serial))\s+device\s" })) {
    throw 'The explicitly selected device is not connected and authorized.'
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
$apk = Join-Path $repository 'android\app\build\outputs\apk\debug\app-debug.apk'
if (-not $SkipInstall) { Invoke-Moto -Arguments @('install','-r',$apk) | Write-Output }
$start = (Invoke-Moto -Arguments @('shell',"date '+%m-%d %H:%M:%S.000'") | Out-String).Trim()
foreach ($page in @('orb','vault','settings')) {
    Invoke-Moto -Arguments @('shell','am','start','-W','-a','android.intent.action.VIEW','-d',"memoirforge://$page") | Write-Output
    $remoteXml = "/data/local/tmp/memoirforge_wo002_$page.xml"
    Invoke-Moto -Arguments @('shell','uiautomator','dump',$remoteXml) | Write-Output
    Invoke-Moto -Arguments @('pull',$remoteXml,(Join-Path $qa "$page.xml")) | Write-Output
    $hierarchy = Get-Content -LiteralPath (Join-Path $qa "$page.xml") -Raw -Encoding UTF8
    $heading = switch ($page) {
        'orb' { 'Your life. In your words.' }
        'vault' { 'The private vault' }
        'settings' { 'Mind.*Body.*Soul' }
    }
    if ($hierarchy -notmatch $heading -or $hierarchy -match 'text="Dismiss"') {
        throw "The $page screen was not visible and healthy. Unlock the phone or inspect the captured hierarchy."
    }
    $remoteImage = "/data/local/tmp/memoirforge_wo002_$page.png"
    Invoke-Moto -Arguments @('shell','screencap','-p',$remoteImage) | Write-Output
    Invoke-Moto -Arguments @('pull',$remoteImage,(Join-Path $qa "$page.png")) | Write-Output
    Invoke-Moto -Arguments @('shell','rm',$remoteXml,$remoteImage) | Out-Null
}
$pidText = (Invoke-Moto -Arguments @('shell','pidof','com.sovereign.memoirforge') | Out-String).Trim()
$allLogs = Invoke-Moto -Arguments @('logcat','-d','-v','threadtime','-T',$start)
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
$appLogs | Set-Content -LiteralPath (Join-Path $qa 'logcat.txt') -Encoding UTF8
$summary = [ordered]@{
    serial=$Serial; model=$model; android=$version; sdk=$sdk; capturedFrom=$start; processIds=@($ids)
    fatalCrashes=@($appLogs | Where-Object { $_ -match 'FATAL EXCEPTION|Fatal signal|JNI DETECTED ERROR' }).Count
    linkerErrors=@($appLogs | Where-Object { $_ -match 'UnsatisfiedLinkError|dlopen failed|cannot locate symbol|CANNOT LINK EXECUTABLE' }).Count
    sqliteExceptions=@($appLogs | Where-Object { $_ -match 'SQLite\w*Exception|no such (table|module)|database disk image is malformed' }).Count
    oemGraphicsHookWarnings=@($appLogs | Where-Object { $_ -match 'HWUI.*undefined symbol' }).Count
    screenshots=@('orb.png','vault.png','settings.png')
    apkSha256=(Get-FileHash -LiteralPath $apk -Algorithm SHA256).Hash.ToLowerInvariant()
}
$summary | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $qa 'device-smoke.json') -Encoding UTF8
if ($summary.fatalCrashes -or $summary.linkerErrors -or $summary.sqliteExceptions) {
    throw 'The physical-device log gate failed. Inspect docs/qa/wo-002/logcat.txt.'
}
$summary | ConvertTo-Json -Depth 5
