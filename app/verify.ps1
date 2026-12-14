$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    $unity = "$env:ProgramFiles/Unity/Hub/Editor/6000.3.25f1/Editor/Data/PlaybackEngines/AndroidPlayer"
    $sdk = "$unity/SDK"
    $tools = "$sdk/build-tools/36.0.0"
    $bin = "$unity/OpenJDK/bin"
    $reader = "$unity/NDK/toolchains/llvm/prebuilt/windows-x86_64/bin/llvm-readelf.exe"
    $apk = 'build/TutorialUs.apk'
    $bundle = 'build/TutorialUs-unsigned.aab'
    function Assert-CommandSuccess($step) {
        if ($LASTEXITCODE -ne 0) { throw "$step failed ($LASTEXITCODE)" }
    }
    & "$bin/java.exe" -jar "$tools/lib/apksigner.jar" verify --verbose $apk
    Assert-CommandSuccess 'APK signature'
    & "$tools/zipalign.exe" -c -P 16 4 $apk
    Assert-CommandSuccess 'APK alignment'
    & "$bin/java.exe" -jar "$unity/Tools/bundletool-all-1.17.2.jar" validate "--bundle=$bundle"
    Assert-CommandSuccess 'Bundle validation'
    $badging = & "$tools/aapt.exe" dump badging $apk
    Assert-CommandSuccess 'APK inspection'
    if (!($badging -match "targetSdkVersion:'36'") -or !($badging -match "application-label:'TutorialUs'")) { throw 'Unexpected build identity' }
    if ($badging -match 'debuggable|android.permission.(INTERNET|READ_EXTERNAL_STORAGE|WRITE_EXTERNAL_STORAGE|MANAGE_EXTERNAL_STORAGE)') { throw 'Unexpected access' }
    $manifest = & "$tools/aapt.exe" dump xmltree $apk AndroidManifest.xml
    Assert-CommandSuccess 'Manifest inspection'
    if (($manifest -match 'android:exported.*0xffffffff').Count -ne 1) { throw 'Unexpected exported Android component' }
    foreach ($flag in 'allowBackup','usesCleartextTraffic') {
        if (!($manifest -match "android:$flag.*0x0$")) { throw "$flag should be disabled" }
    }
    $out = Join-Path (Resolve-Path build) 'inspection'
    New-Item -ItemType Directory -Force -Path $out | Out-Null
    tar.exe -xf $apk -C $out lib/arm64-v8a
    Assert-CommandSuccess 'Extract packaged libraries'
    $libs = @(Get-ChildItem "$out/lib/arm64-v8a" -Filter '*.so')
    if ($libs.Count -ne 5) { throw 'Unexpected native package' }
    foreach ($lib in $libs) {
        $loads = & $reader -l $lib.FullName | Select-String ' LOAD '
        Assert-CommandSuccess 'ELF inspection'
        if (!$loads) { throw "Missing program headers in $lib" }
        foreach ($row in $loads) {
            $align = ($row.Line.Trim() -split '\s+')[-1]
            if ([Convert]::ToInt32($align,16) -lt 16384) { throw "Alignment issue in $lib" }
        }
    }
    if ((Get-FileHash build/json.jar).Hash -ne '3EA61B2A06E31EDF1C91134FE9106B0EBB16628BE169F3DB75BC7A2B06B45796') { throw 'Unexpected host test dependency' }
    & "$bin/javac.exe" -encoding UTF-8 -cp build/json.jar -d build/host src/main/java/Timeline.java TimelineChecks.java
    Assert-CommandSuccess 'Test compilation'
    & "$bin/java.exe" -ea -cp 'build/json.jar;build/host' io.tutorialrecorder.prototype.TimelineChecks
    Assert-CommandSuccess 'Timeline checks'
    Get-FileHash $apk,$bundle | Format-List Path,Hash
} finally { Pop-Location }
