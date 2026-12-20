$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
if (!$env:JAVA_HOME) { $env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr' }
$jdk = "$env:JAVA_HOME\bin"
$bt = "$env:ANDROID_HOME\build-tools\36.1.0"
$jar = "$env:ANDROID_HOME\platforms\android-37.0\android.jar"
$out = "$PSScriptRoot\private\build"
$key = "$PSScriptRoot\private\local-debug.jks"
$passwordFile = "$PSScriptRoot\private\local-debug.pass"
function run($exe) {
    & $exe @args
    if ($LASTEXITCODE) { throw "$exe failed ($LASTEXITCODE)" }
}
New-Item -Force -Type Directory "$out\classes","$out\dex","$out\stubs","$out\deps" | Out-Null
Get-ChildItem "$out\classes\local\fold\squarebridge" -Filter '*.class' -ErrorAction SilentlyContinue | Remove-Item
if ((Test-Path $key) -and !(Test-Path $passwordFile)) {
    throw "Missing $passwordFile for the existing signing key."
}
if (!(Test-Path $key)) {
    if (!(Test-Path $passwordFile)) {
        [guid]::NewGuid().ToString('N') | Set-Content -Encoding Ascii $passwordFile
    }
    run "$jdk\keytool.exe" -genkeypair -keystore $key -alias local -keyalg RSA -keysize 3072 -validity 3650 -dname 'CN=Fold local test' '-storepass:file' $passwordFile '-keypass:file' $passwordFile
}
run "$bt\aapt2.exe" compile --dir bridge/res -o "$out\res.zip"
run "$bt\aapt2.exe" link -I $jar --manifest bridge/AndroidManifest.xml --java "$out\gen" -o "$out\base.apk" "$out\res.zip"
# This build uses aapt2 directly, so unpack the pinned Shizuku AARs here.
Add-Type -AssemblyName System.IO.Compression.FileSystem
$hashes = @{
    api      = '4def9bde498ef8626614c2fc5db9af4749c86f16f6c33e3f5658d35e70bab59b'
    provider = 'b0f18cd9812464ec171c53cac93a819fe411718a3965c311f01eb4de265381b3'
    aidl     = '33fe7191cdd69fcb66d649264f3b0c47acb2f3d6343afc05b98dbbff6f221963'
    shared   = '4659642c9339be0a26e9c65bb8648f7ad6d8f4a465f557993ccbc78802381635'
}
$libs = foreach ($name in $hashes.Keys) {
    $aar = "$out\deps\$name.aar"
    if (!(Test-Path $aar)) {
        Invoke-WebRequest -UseBasicParsing "https://repo.maven.apache.org/maven2/dev/rikka/shizuku/$name/13.1.5/$name-13.1.5.aar" -OutFile $aar
    }
    if ((Get-FileHash $aar).Hash -ne $hashes[$name]) { throw "Invalid checksum for $name" }
    $zip = [IO.Compression.ZipFile]::OpenRead($aar)
    $lib = "$out\deps\$name.jar"
    try { [IO.Compression.ZipFileExtensions]::ExtractToFile($zip.GetEntry('classes.jar'), $lib, $true) }
    finally { $zip.Dispose() }
    $lib
}
$gen = "$out\gen\local\fold\squarebridge"
$annotations = "$out\deps\annotation-1.3.0.jar"
if (!(Test-Path $annotations)) {
    Invoke-WebRequest -UseBasicParsing 'https://dl.google.com/dl/android/maven2/androidx/annotation/annotation/1.3.0/annotation-1.3.0.jar' -OutFile $annotations
}
if ((Get-FileHash $annotations).Hash -ne '97dc45afefe3a1e421da42b8b6e9f90491477c45fc6178203e3a5e8a05ee8553') {
    throw 'Invalid AndroidX annotation checksum'
}
run "$bt\aidl.exe" "-p$env:ANDROID_HOME\platforms\android-37.0\framework.aidl" "bridge\local\fold\squarebridge\ITaskWatch.aidl" "$gen\ITaskWatch.java"
$stubs = (Get-ChildItem stubs -Filter '*.java').FullName
run "$jdk\javac.exe" --release 17 -classpath $jar -d "$out\stubs" @stubs
$sources = (Get-ChildItem bridge -Filter '*.java').FullName
run "$jdk\javac.exe" -encoding UTF-8 --release 17 -classpath "$jar;$annotations;$out\stubs;$($libs -join ';')" -d "$out\classes" "$gen\R.java" "$gen\ITaskWatch.java" @sources
run "$jdk\jar.exe" cf "$out\classes.jar" -C "$out\classes" .
run "$bt\d8.bat" --min-api 34 --lib $jar --classpath "$out\stubs" --output "$out\dex" "$out\classes.jar" @libs
run "$jdk\jar.exe" uf "$out\base.apk" -C "$out\dex" classes.dex LICENSE
run "$bt\zipalign.exe" -f 4 "$out\base.apk" "$out\aligned.apk"
run "$bt\apksigner.bat" sign --ks $key --ks-pass "file:$passwordFile" --out "$out\FoldTaskbarKeeper.apk" "$out\aligned.apk"
run "$bt\apksigner.bat" verify --verbose "$out\FoldTaskbarKeeper.apk"
Copy-Item "$out\FoldTaskbarKeeper.apk" "$PSScriptRoot\FoldTaskbarKeeper.apk" -Force
