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
New-Item -Force -Type Directory "$out\classes","$out\dex" | Out-Null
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
run "$jdk\javac.exe" -encoding UTF-8 --release 17 -classpath $jar -d "$out\classes" "$out\gen\local\fold\squarebridge\R.java" bridge/HomeBridge.java bridge/Panel.java bridge/RedirectTile.java bridge/Targets.java bridge/Transition.java
run "$jdk\jar.exe" cf "$out\classes.jar" -C "$out\classes" .
run "$bt\d8.bat" --min-api 34 --lib $jar --output "$out\dex" "$out\classes.jar"
run "$jdk\jar.exe" uf "$out\base.apk" -C "$out\dex" classes.dex
run "$bt\zipalign.exe" -f 4 "$out\base.apk" "$out\aligned.apk"
run "$bt\apksigner.bat" sign --ks $key --ks-pass "file:$passwordFile" --out "$out\FoldTaskbarKeeper.apk" "$out\aligned.apk"
run "$bt\apksigner.bat" verify --verbose "$out\FoldTaskbarKeeper.apk"
Copy-Item "$out\FoldTaskbarKeeper.apk" "$PSScriptRoot\FoldTaskbarKeeper.apk" -Force
