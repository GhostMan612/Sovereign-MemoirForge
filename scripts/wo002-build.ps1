param(
    [string[]]$Tasks = @('testDebugUnitTest', 'assembleDebug', 'lintDebug'),
    [string]$Root = 'D:\MemoirForge-WO002'
)
$ErrorActionPreference = 'Stop'
if ([IO.Path]::GetPathRoot($Root) -ne 'D:\') { throw 'WO-002 caches and temporary files must reside on D:' }
$env:GRADLE_USER_HOME = Join-Path $Root 'gradle'
$env:ANDROID_USER_HOME = Join-Path $Root 'android'
$env:TEMP = Join-Path $Root 'temp'
$env:TMP = $env:TEMP
$env:MEMOIR_BUILD_ROOT = Join-Path $Root 'build'
$env:JAVA_HOME = 'C:\Users\612co\.jdks\jbr-21.0.11'
$projectCache = Join-Path $Root 'project-cache'
$kotlinCache = Join-Path $Root 'kotlin'
New-Item -ItemType Directory -Force -Path $env:GRADLE_USER_HOME,$env:ANDROID_USER_HOME,$env:TEMP,$projectCache,$kotlinCache | Out-Null
$repository = Split-Path $PSScriptRoot -Parent
Push-Location (Join-Path $repository 'android')
try {
    & .\gradlew.bat @Tasks --console=plain --no-daemon --project-cache-dir $projectCache "-Pkotlin.project.persistent.dir=$kotlinCache" '-Pkotlin.compiler.execution.strategy=in-process'
    $code = $LASTEXITCODE
    if ($code -ne 0) { throw "Gradle gate failed with exit code $code" }
    $apk = Join-Path $env:MEMOIR_BUILD_ROOT 'app\outputs\apk\debug\app-debug.apk'
    if (Test-Path -LiteralPath $apk) {
        $destination = Join-Path $repository 'android\app\build\outputs\apk\debug'
        New-Item -ItemType Directory -Force -Path $destination | Out-Null
        Copy-Item -LiteralPath $apk -Destination (Join-Path $destination 'app-debug.apk')
    }
    if ($Tasks -contains 'testDebugUnitTest' -and $Tasks -contains 'lintDebug' -and $Tasks -contains 'assembleDebug') {
        $qa = Join-Path $repository 'docs\qa\wo-002'
        $junit = Join-Path $qa 'junit'
        New-Item -ItemType Directory -Force -Path $qa,$junit | Out-Null
        $results = Join-Path $env:MEMOIR_BUILD_ROOT 'app\test-results\testDebugUnitTest'
        $suites = @(Get-ChildItem -LiteralPath $results -Filter 'TEST-*.xml' | ForEach-Object {
            [xml]$report = Get-Content -LiteralPath $_.FullName -Raw -Encoding UTF8
            Copy-Item -LiteralPath $_.FullName -Destination $junit
            [pscustomobject][ordered]@{
                name=$report.testsuite.name; tests=[int]$report.testsuite.tests
                failures=[int]$report.testsuite.failures; errors=[int]$report.testsuite.errors
                skipped=[int]$report.testsuite.skipped
            }
        })
        [xml]$lint = Get-Content -LiteralPath (Join-Path $env:MEMOIR_BUILD_ROOT 'app\reports\lint-results-debug.xml') -Raw -Encoding UTF8
        $summary = [ordered]@{
            tasks=$Tasks; tests=($suites | Measure-Object -Property tests -Sum).Sum
            failures=($suites | Measure-Object -Property failures -Sum).Sum
            errors=($suites | Measure-Object -Property errors -Sum).Sum
            skipped=($suites | Measure-Object -Property skipped -Sum).Sum
            lintErrors=@($lint.issues.issue | Where-Object { $_.severity -in @('Error','Fatal') }).Count
            lintWarnings=@($lint.issues.issue | Where-Object { $_.severity -eq 'Warning' }).Count
            apkSha256=(Get-FileHash -LiteralPath $apk -Algorithm SHA256).Hash.ToLowerInvariant()
            capturedAt=(Get-Date -Format o); suites=$suites
            physicalDeviceGate='separate; see device-smoke.json when present'
        }
        $summary | ConvertTo-Json -Depth 6 | Set-Content -LiteralPath (Join-Path $qa 'jvm-summary.json') -Encoding UTF8
        $summary | ConvertTo-Json -Depth 6
    }
} finally {
    Pop-Location
}
