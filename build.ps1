param([switch]$LocalPack)
$ErrorActionPreference='Stop'
$PSNativeCommandUseErrorActionPreference=$true
Set-Location $PSScriptRoot
$gradle=Get-Content app/build.gradle -Raw
$version=[regex]::Match($gradle,"versionName '(v[0-9]{4}-[0-9]{2}-[0-9]{2}\.[0-9]+)'").Groups[1].Value
$code=[regex]::Match($gradle,'versionCode ([0-9]+)').Groups[1].Value
if(!$version -or !$code){throw 'Invalid version in app/build.gradle'}
New-Item .build -ItemType Directory -Force | Out-Null
$jdk=(Get-ChildItem .build/jdk* -Directory | Select-Object -First 1).FullName
if (!$jdk) {$jdk=$env:JAVA_HOME}
$env:PATH="$jdk\bin;$env:PATH"
& ./engine/prepare.ps1 -Jdk $jdk
$bt='.build/android-15'
$api='.build/android-35/android.jar'
if (!(Test-Path $api)) {$api="$env:ANDROID_HOME/platforms/android-35/android.jar"; $bt="$env:ANDROID_HOME/build-tools/35.0.0"}
$w=".build/out-$([guid]::NewGuid().ToString('N'))"
New-Item -ItemType Directory -Force "$w/classes","$w/dex",dist | Out-Null
$src='app/src/main'
& "$bt/aapt2.exe" compile --dir "$src/res" -o "$w/res.zip"
(Get-Content "$src/AndroidManifest.xml" -Raw).Replace('<manifest ','<manifest package="pl.darkman.flasher" ') | Set-Content "$w/AndroidManifest.xml" -Encoding utf8
& "$bt/aapt2.exe" link -I $api --min-sdk-version 26 --target-sdk-version 35 --version-code $code --version-name $version --manifest "$w/AndroidManifest.xml" -o "$w/base.apk" "$w/res.zip"
$files=Get-ChildItem "$src/java" -Recurse -Filter *.java
javac -encoding UTF-8 --release 17 -classpath $api -d "$w/classes" $files.FullName
jar cf "$w/app.jar" -C "$w/classes" .
java -cp "$bt/lib/d8.jar" com.android.tools.r8.D8 --min-api 26 --lib $api --output "$w/dex" "$w/app.jar" .build/android-runtime/crypto.jar
jar uf "$w/base.apk" -C "$w/dex" classes.dex -C "$src" assets
jar uf "$w/base.apk" -C .build/android-runtime assets -C .build/android-runtime lib
if($LocalPack){
    New-Item "$w/private/assets" -ItemType Directory -Force | Out-Null
    Copy-Item dist/Darkman-drivers.dmpack "$w/private/assets/Engine.dmpack"
    jar uf "$w/base.apk" -C "$w/private" assets
}
& "$bt/zipalign.exe" -f 4 "$w/base.apk" "$w/aligned.apk"
$key='.build/local-test.jks'
if (!(Test-Path $key)) {keytool -genkeypair -keystore $key -storepass android -keypass android -alias debug -keyalg RSA -keysize 2048 -validity 3650 -dname "CN=Darkman Local Test"}
$apk=if($LocalPack){"dist/Darkman-Flasher-$version-local.apk"}else{"dist/Darkman-Flasher-$version.apk"}
java -jar "$bt/lib/apksigner.jar" sign --ks $key --ks-pass pass:android --out $apk "$w/aligned.apk"
java -jar "$bt/lib/apksigner.jar" verify --verbose $apk
& "$bt/aapt.exe" dump badging $apk | Select-String 'package:|launchable-activity'
java -D"java.awt.headless=true" tests/CheckPinouts.java $apk
Get-FileHash $apk
