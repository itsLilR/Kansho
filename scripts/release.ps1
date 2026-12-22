# Kansho release build: runs every module's unit tests, builds the release APK and signs it with the key in ~/.kansho.
# Usage: .\scripts\release.ps1
# Output: dist\Kansho-<version>-arm64-v8a.apk
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$props = Join-Path $env:USERPROFILE '.kansho\keystore.properties'
if (-not (Test-Path $props)) { throw "Missing $props (release key)." }
$p = @{}
Get-Content $props | ForEach-Object { if ($_ -match '^(\w+)=(.*)$') { $p[$matches[1]] = $matches[2] } }

if (-not $env:JAVA_HOME) { $env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr' }
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
$bt = Get-ChildItem (Join-Path $sdk 'build-tools') | Sort-Object { [version]$_.Name } | Select-Object -Last 1

Push-Location $root
try {
    # Gradle prints warnings on stderr; don't treat them as failures (exit code decides).
    $ErrorActionPreference = 'Continue'
    & .\gradlew.bat testReleaseUnitTest assembleRelease --console=plain
    $ErrorActionPreference = 'Stop'
    if ($LASTEXITCODE -ne 0) { throw 'Gradle build or unit tests failed.' }

    $version = (Select-String -Path app\build.gradle.kts -Pattern 'versionName = "(.+)"').Matches[0].Groups[1].Value
    $unsigned = Get-ChildItem app\build\outputs\apk\release -Filter '*arm64-v8a*.apk' | Select-Object -First 1

    # Android leaves out folders starting with "_" by default, and the browser then has no ad blocker.
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $zip = [IO.Compression.ZipFile]::OpenRead($unsigned.FullName)
    try { $packed = $zip.Entries.FullName -contains 'assets/extensions/ublock/_locales/en/messages.json' } finally { $zip.Dispose() }
    if (-not $packed) { throw 'The ad blocker is incomplete: _locales is missing from the APK.' }

    New-Item -ItemType Directory -Force dist | Out-Null
    $aligned = "dist\aligned.apk"
    $out = "dist\Kansho-$version-arm64-v8a.apk"
    Remove-Item $aligned, $out -ErrorAction SilentlyContinue

    & (Join-Path $bt.FullName 'zipalign.exe') -p -f 4 $unsigned.FullName $aligned
    & (Join-Path $bt.FullName 'apksigner.bat') sign --ks $p.storeFile --ks-key-alias $p.keyAlias `
        --ks-pass "pass:$($p.storePassword)" --key-pass "pass:$($p.keyPassword)" --out $out $aligned
    if ($LASTEXITCODE -ne 0) { throw 'Signing failed.' }
    Remove-Item $aligned
    & (Join-Path $bt.FullName 'apksigner.bat') verify $out
    Write-Host "Release APK: $(Resolve-Path $out)"
} finally { Pop-Location }
