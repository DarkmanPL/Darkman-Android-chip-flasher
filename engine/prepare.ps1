param([string]$Jdk)
$ErrorActionPreference='Stop'
$PSNativeCommandUseErrorActionPreference=$true
Set-Location (Split-Path $PSScriptRoot)
$base='.build/mono/runtimes/android-arm64'
New-Item .build/mono,.build/jni -ItemType Directory -Force | Out-Null
if(!(Test-Path .build/mono.zip)){
    Invoke-WebRequest 'https://api.nuget.org/v3-flatcontainer/microsoft.netcore.app.runtime.mono.android-arm64/8.0.22/microsoft.netcore.app.runtime.mono.android-arm64.8.0.22.nupkg' -OutFile .build/mono.zip
}
if((Get-FileHash .build/mono.zip).Hash -ne 'EF15941B47BE3841AAC3523B3559F02145A90D8913C74628303233792C21B95D'){throw 'Runtime checksum mismatch'}
tar -xf .build/mono.zip -C .build/mono
if(!(Test-Path .build/zig.zip)){
    $wheel=(Invoke-RestMethod https://pypi.org/pypi/ziglang/0.13.0/json).urls | Where-Object filename -Match 'win_amd64'
    Invoke-WebRequest $wheel.url -OutFile .build/zig.zip
}
if((Get-FileHash .build/zig.zip).Hash -ne 'B64B2AA936EBBFEECFBB2611DF331A5474EDEBE1246B98C2F56D6AE4D58B71FC'){throw 'Compiler checksum mismatch'}
if(!(Test-Path .build/ziglang/zig.exe)){tar -xf .build/zig.zip -C .build}
Copy-Item "$Jdk/include/jni.h" .build/jni
Set-Content .build/jni/stdio.h '' -Encoding ascii
Set-Content .build/jni/jni_md.h -Value '#define JNIEXPORT __attribute__((visibility("default")))','#define JNIIMPORT','#define JNICALL','typedef int jint; typedef long long jlong; typedef signed char jbyte;' -Encoding ascii
.build/ziglang/zig.exe cc -target aarch64-linux-android -ffreestanding -fPIC -nostdlib -shared -O2 -g0 -s -I.build/jni engine/bridge.c "$base/native/libmonosgen-2.0.so" '-Wl,-soname,libdarkman.so' '-Wl,-z,max-page-size=16384' -o .build/libdarkman.so
$dest='.build/android-runtime'
New-Item "$dest/lib/arm64-v8a","$dest/assets/runtime" -ItemType Directory -Force | Out-Null
Copy-Item "$base/native/*.so",.build/libdarkman.so "$dest/lib/arm64-v8a"
Copy-Item "$base/native/System.Private.CoreLib.dll","$base/lib/net8.0/*.dll",.build/mono/LICENSE.TXT,.build/mono/THIRD-PARTY-NOTICES.TXT "$dest/assets/runtime"
Copy-Item "$base/native/libSystem.Security.Cryptography.Native.Android.jar" "$dest/crypto.jar"
