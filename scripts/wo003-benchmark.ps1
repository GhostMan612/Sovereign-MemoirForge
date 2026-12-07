param(
    [string]$Serial = 'ZT4222BMWN',
    [string]$Model = 'D:\MemoirForge-WO003\models\qwen2.5-0.5b-instruct-q4_k_m.gguf',
    [string]$Root = 'D:\MemoirForge-WO003',
    [string]$Apk = (Join-Path $Root 'build\app\outputs\apk\debug\app-debug.apk'),
    [string]$Evidence = (Join-Path $Root 'benchmark')
)
$ErrorActionPreference = 'Stop'
if ([IO.Path]::GetPathRoot($Model) -ne 'D:\') { throw 'The benchmark model must remain on D:' }
if (-not (Test-Path -LiteralPath $Model)) { throw "The benchmark model was not found at $Model" }
if (-not (Test-Path -LiteralPath $Apk)) { throw "The APK was not found at $Apk" }
New-Item -ItemType Directory -Force -Path $Evidence | Out-Null
function Invoke-Adb {
    param([Parameter(ValueFromRemainingArguments = $true)][string[]]$Arguments)
    & adb -s $Serial @Arguments
    if ($LASTEXITCODE -ne 0) { throw "adb -s $Serial $($Arguments -join ' ') failed" }
}
$state = & adb -s $Serial get-state
if ($LASTEXITCODE -ne 0 -or $state.Trim() -ne 'device') { throw "Device $Serial is not connected" }
Invoke-Adb install '-r' $Apk
Invoke-Adb shell am force-stop com.sovereign.memoirforge
Invoke-Adb shell "mkdir -p /sdcard/Android/data/com.sovereign.memoirforge/files"
Invoke-Adb push $Model /sdcard/Android/data/com.sovereign.memoirforge/files/wo003-model.gguf
$remote = '/sdcard/Android/data/com.sovereign.memoirforge/files/wo003-benchmark.json'
Invoke-Adb shell "rm -f $remote"
Invoke-Adb logcat '-c'
Invoke-Adb logcat '-G' '16M'
Invoke-Adb shell 'am start -W -n com.sovereign.memoirforge/.BenchmarkActivity'
$deadline = (Get-Date).AddMinutes(10)
while ((Get-Date) -lt $deadline) {
    $probe = & adb -s $Serial shell test -f $remote
    if ($LASTEXITCODE -eq 0) { break }
    Start-Sleep -Seconds 5
}
if ($LASTEXITCODE -ne 0) { throw 'The benchmark did not write its JSON result before the deadline.' }
$local = Join-Path $Evidence 'wo003-benchmark.json'
Invoke-Adb pull $remote $local
$utf8 = New-Object System.Text.UTF8Encoding($false)
$benchmarkLog = Invoke-Adb logcat '-d' '-s' 'MemoirForgeLlama:I' 'MemoirForgeLlamaNative:I' 'MemoirForgeLlamaNative:E' 'MemoirForgeBenchmark:I' | Out-String
[IO.File]::WriteAllText((Join-Path $Evidence 'wo003-benchmark-logcat.txt'), $benchmarkLog, $utf8)
$crashLog = Invoke-Adb logcat '-d' '-b' 'crash' | Out-String
[IO.File]::WriteAllText((Join-Path $Evidence 'wo003-crash-logcat.txt'), $crashLog, $utf8)
$fullLog = Invoke-Adb logcat '-d' | Out-String
[IO.File]::WriteAllText((Join-Path $Evidence 'wo003-full-logcat.txt'), $fullLog, $utf8)
$payload = Get-Content -LiteralPath $local -Raw | ConvertFrom-Json
if ($payload.PSObject.Properties.Name -contains 'error') { throw "The on-device benchmark failed: $($payload.error)" }
# M-06 (Pack 9 abort SLA): a mid-generation cancel must land in under 500 ms
# wall time with the GGUF_CANCELLED fallback. Fail the run otherwise, so the
# number in prose can never drift from the committed artifact again — the
# artifact pins sla_ms: 500 next to the measured wall_ms (currently 168 ms).
if (-not ($payload.PSObject.Properties.Name -contains 'cancel')) { throw 'The benchmark JSON has no cancel block.' }
if ($payload.cancel.fallback_reason -ne 'GGUF_CANCELLED') {
    throw "Cancel did not land on the GGUF_CANCELLED fallback: $($payload.cancel.fallback_reason)"
}
if ($null -eq $payload.cancel.wall_ms -or $payload.cancel.wall_ms -ge 500) {
    throw "Cancel wall time $($payload.cancel.wall_ms) ms breached the 500 ms abort SLA."
}
Invoke-Adb shell 'rm -f /sdcard/Android/data/com.sovereign.memoirforge/files/wo003-model.gguf'
Get-Content -LiteralPath $local
