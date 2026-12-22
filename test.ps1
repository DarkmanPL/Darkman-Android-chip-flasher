$ErrorActionPreference='Stop'
$PSNativeCommandUseErrorActionPreference=$true
Set-Location $PSScriptRoot
New-Item .build -ItemType Directory -Force | Out-Null
$jdk=(Get-ChildItem .build/jdk* -Directory | Select-Object -First 1).FullName
if (!$jdk) {$jdk=$env:JAVA_HOME}
$env:PATH="$jdk\bin;$env:PATH"
$api='.build/android-35/android.jar'
if (!(Test-Path $api)) {$api="$env:ANDROID_HOME/platforms/android-35/android.jar"}
$testDir='.build/tests-'+[guid]::NewGuid().ToString('N')
New-Item $testDir -ItemType Directory -Force | Out-Null
foreach ($line in Get-Content app/src/main/assets/starters.properties){
    $id,$path,$hash=$line -split '[= ]'
    $file=".build/$id$([IO.Path]::GetExtension($path))"
    if(!(Test-Path $file)){Invoke-WebRequest "https://firmware.esphome.io/esphome-web/$path" -OutFile $file}
    if((Get-FileHash $file).Hash -ne $hash){throw "Invalid fixture $id"}
}
foreach ($line in Get-Content app/src/main/assets/releases.txt){
    $url,$hash=$line -split ' '
    $file=".build/"+$url.Split('/')[-1]
    if(!(Test-Path $file)){Invoke-WebRequest $url -OutFile $file}
    if((Get-FileHash $file).Hash -ne $hash){throw "Invalid release file"}
}
$src='app/src/main/java/io/darkman/flash'
javac --release 17 -encoding UTF-8 -cp $api -d $testDir "$src/Filesafe.java" "$src/Catalog.java" "$src/Boot.java" "$src/Firmware.java" "$src/Target.java" "$src/Beken.java" "$src/Esp.java" tests/Checks.java
java -cp "$testDir;$api" io.darkman.flash.Checks
