param(
    [string[]]$Tasks = @('testDebugUnitTest','assembleDebug','lintDebug'),
    [string]$Root = 'D:\MemoirForge-WO003'
)
$ErrorActionPreference = 'Stop'
if ([IO.Path]::GetPathRoot($Root) -ne 'D:\') { throw 'WO-003 build and cache paths must reside on D:' }
$env:GRADLE_USER_HOME = 'D:\MemoirForge-WO002\gradle'
$env:ANDROID_USER_HOME = 'D:\MemoirForge-WO002\android'
$env:TEMP = Join-Path $Root 'temp'
$env:TMP = $env:TEMP
$env:MEMOIR_BUILD_ROOT = Join-Path $Root 'build'
$env:JAVA_HOME = 'C:\Users\612co\.jdks\jbr-21.0.11'
$env:PYTHONDONTWRITEBYTECODE = '1'
$projectCache = Join-Path $Root 'project-cache'
$kotlinCache = Join-Path $Root 'kotlin'
New-Item -ItemType Directory -Force -Path $env:GRADLE_USER_HOME,$env:ANDROID_USER_HOME,$env:TEMP,$projectCache,$kotlinCache | Out-Null
$repository = Split-Path $PSScriptRoot -Parent
Push-Location (Join-Path $repository 'android')
try {
    & .\gradlew.bat @Tasks --console=plain --no-daemon --max-workers=2 --project-cache-dir $projectCache "-Pkotlin.project.persistent.dir=$kotlinCache" '-Pkotlin.compiler.execution.strategy=in-process'
    if ($LASTEXITCODE -ne 0) { throw "WO-003 Gradle gate failed: $LASTEXITCODE" }
    $apk = Join-Path $env:MEMOIR_BUILD_ROOT 'app\outputs\apk\debug\app-debug.apk'
    if (Test-Path -LiteralPath $apk) {
        $destination = Join-Path $repository 'android\app\build\outputs\apk\debug'
        New-Item -ItemType Directory -Force -Path $destination | Out-Null
        Copy-Item -LiteralPath $apk -Destination (Join-Path $destination 'app-debug.apk')
    }
} finally {
    Pop-Location
}
