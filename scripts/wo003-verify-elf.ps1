param(
    [string]$Root = 'D:\MemoirForge-WO003',
    [string]$Apk = (Join-Path $Root 'build\app\outputs\apk\debug\app-debug.apk')
)
$ErrorActionPreference = 'Stop'
$repository = Split-Path $PSScriptRoot -Parent
$localProperties = Join-Path $repository 'android\local.properties'
$sdk = if (Test-Path -LiteralPath $localProperties) {
    $line = Get-Content -LiteralPath $localProperties | Where-Object { $_ -match '^sdk\.dir=' } | Select-Object -First 1
    if (-not $line) { throw 'android/local.properties does not declare sdk.dir' }
    $line.Substring(8).Replace('\:', ':').Replace('\\', '\')
} elseif ($env:ANDROID_HOME) {
    $env:ANDROID_HOME
} elseif ($env:ANDROID_SDK_ROOT) {
    $env:ANDROID_SDK_ROOT
} else {
    'C:\android\sdk'
}
$ndk = Join-Path $sdk 'ndk\27.0.12077973'
$readelf = Join-Path $ndk 'toolchains\llvm\prebuilt\windows-x86_64\bin\llvm-readelf.exe'
if (-not (Test-Path -LiteralPath $readelf)) { throw "llvm-readelf was not found at $readelf" }
if (-not (Test-Path -LiteralPath $Apk)) { throw "APK was not found at $Apk" }
$staging = Join-Path $Root 'elf-check'
if (Test-Path -LiteralPath $staging) { Remove-Item -LiteralPath $staging -Recurse -Force }
New-Item -ItemType Directory -Force -Path $staging | Out-Null
Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = [IO.Compression.ZipFile]::OpenRead((Resolve-Path -LiteralPath $Apk))
try {
    $libraries = $archive.Entries | Where-Object { $_.FullName -match '^lib/[^/]+/[^/]+\.so$' }
    if (-not $libraries) { throw 'The APK does not contain any native libraries.' }
    $rows = foreach ($library in $libraries) {
        $target = Join-Path $staging ($library.FullName -replace '/', '\')
        New-Item -ItemType Directory -Force -Path (Split-Path -Parent $target) | Out-Null
        [IO.Compression.ZipFileExtensions]::ExtractToFile($library, $target, $true)
        $loads = & $readelf -lW $target | Select-String -Pattern '^\s*LOAD\s'
        if (-not $loads) { throw "No LOAD segments in $($library.FullName)" }
        $aligns = foreach ($line in $loads) {
            $match = [regex]::Match($line.Line, '0x([0-9a-fA-F]+)\s*$')
            if (-not $match.Success) { throw "Cannot parse LOAD alignment in $($library.FullName): $line" }
            [Convert]::ToUInt64($match.Groups[1].Value, 16)
        }
        $bad = $aligns | Where-Object { $_ -lt 0x4000 }
        [pscustomobject]@{
            Library = $library.FullName
            Alignments = (($aligns | ForEach-Object { '0x{0:x}' -f $_ } | Sort-Object -Unique) -join ',')
            Status = if ($bad) { 'FAIL' } else { 'PASS' }
        }
    }
    $rows | Format-Table -AutoSize
    if ($rows.Status -contains 'FAIL') { throw 'At least one packaged ELF library is not 16 KB page aligned.' }
} finally {
    $archive.Dispose()
}
$zipalign = Get-ChildItem (Join-Path $sdk 'build-tools') -Directory |
    Sort-Object { [version]$_.Name } -Descending |
    ForEach-Object { Join-Path $_.FullName 'zipalign.exe' } |
    Where-Object { Test-Path -LiteralPath $_ } |
    Select-Object -First 1
if (-not $zipalign) { throw 'zipalign.exe was not found in the Android SDK build-tools.' }
& $zipalign -c -P 16 4 $Apk
if ($LASTEXITCODE -ne 0) { throw 'APK zip alignment check failed for 16 KB page sizes.' }
Write-Output 'zipalign -P 16: PASS'
