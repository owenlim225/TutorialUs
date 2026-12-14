# Only for local development. Preserve the key on existing installations.
$ErrorActionPreference = 'Stop'
$directory = Join-Path $env:LOCALAPPDATA 'tutorial-recorder-prototype'
$key = Join-Path $directory 'debug.jks'
if (Test-Path -LiteralPath $key) {
    Write-Output 'Keeping existing development key.'
    return
}
$javaHome = $env:JAVA_HOME
if (!$javaHome) {
    $javaHome = "$env:ProgramFiles/Unity/Hub/Editor/6000.3.25f1/Editor/Data/PlaybackEngines/AndroidPlayer/OpenJDK"
}
New-Item -ItemType Directory -Force -Path $directory | Out-Null
& "$javaHome/bin/keytool.exe" -genkeypair -keystore $key -alias prototype -keyalg RSA -keysize 2048 -validity 3650 -storepass android -keypass android -dname 'CN=TutorialUs Local Development'
if ($LASTEXITCODE -ne 0) { throw 'Development key generation failed.' }
