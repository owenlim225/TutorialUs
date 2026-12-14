$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    $unity = 'C:/Program Files/Unity/Hub/Editor/6000.3.25f1/Editor/Data/PlaybackEngines/AndroidPlayer'
    $sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "$unity/SDK" }
    $jdk = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { "$unity/OpenJDK" }
    $env:JAVA_HOME = $jdk
    $bt = "$sdk/build-tools/36.0.0"
    $jar = "$sdk/platforms/android-35/android.jar"
    function Run($exe, [string[]]$argv) {
        & $exe @argv
        if ($LASTEXITCODE) { throw "$exe exited with $LASTEXITCODE" }
    }
    $build = Join-Path $env:TEMP ("tutorial-recorder-" + [guid]::NewGuid())
    New-Item -ItemType Directory "$build/classes","$build/dex" | Out-Null
    Run "$jdk/bin/javac.exe" @('-encoding','UTF-8','-source','8','-target','8','-classpath',$jar,'-d',"$build/classes",'Main.java','Capture.java')
    Run "$jdk/bin/jar.exe" @('cf',"$build/classes.jar",'-C',"$build/classes",'.')
    Run "$bt/d8.bat" @('--min-api','29','--lib',$jar,'--output',"$build/dex","$build/classes.jar")
    Run "$bt/aapt2.exe" @('link','-I',$jar,'--manifest','AndroidManifest.xml','-o',"$build/base.apk")
    Run "$jdk/bin/jar.exe" @('uf',"$build/base.apk",'-C',"$build/dex",'classes.dex')
    Run "$bt/zipalign.exe" @('-f','4',"$build/base.apk","$build/aligned.apk")
    $keyDir = Join-Path $env:LOCALAPPDATA 'tutorial-recorder-prototype'
    New-Item -ItemType Directory -Force $keyDir | Out-Null
    $key = "$keyDir/debug.jks"
    if (!(Test-Path $key)) { Run "$jdk/bin/keytool.exe" @('-genkeypair','-keystore',$key,'-alias','prototype','-keyalg','RSA','-validity','3650','-storepass','android','-keypass','android','-dname','CN=Tutorial Recorder Prototype') }
    Run "$bt/apksigner.bat" @('sign','--ks',$key,'--ks-pass','pass:android','--out','tutorial-recorder.apk',"$build/aligned.apk")
    Run "$bt/apksigner.bat" @('verify','--verbose','tutorial-recorder.apk')
} finally { Pop-Location }
