# Build a private pack using the original publisher's unmodified protocol sources.
$ErrorActionPreference='Stop'
$PSNativeCommandUseErrorActionPreference=$true
Set-Location (Split-Path $PSScriptRoot)
$dotnet=if(Test-Path .build/sdk/dotnet.exe){(Resolve-Path .build/sdk/dotnet.exe).Path}else{'dotnet'}
if((& $dotnet --version) -ne '8.0.416'){throw 'Use .NET SDK 8.0.416 for the verified pack.'}
$revision='e73f0d02ec8c507c05b66a4525dda022b3bdaf9f'
$work=".build/pack-$([guid]::NewGuid().ToString('N'))"
New-Item -ItemType Directory -Force "$work/.build","$work/engine","$work/tests",dist | Out-Null
if(!(Test-Path .build/inputs.zip)){
    Invoke-WebRequest "https://codeload.github.com/openshwprojects/BK7231GUIFlashTool/zip/$revision" -OutFile .build/inputs.zip
}
if((Get-FileHash .build/inputs.zip).Hash -ne 'AB682961D2BD328A8AC22DC128E9A6EAD8196444DC608836E0D1EE6DE3857379'){throw 'Unexpected upstream archive. Stop and review the exact revision.'}
tar -xf .build/inputs.zip -C "$work/.build"
Rename-Item -LiteralPath "$work/.build/BK7231GUIFlashTool-$revision" -NewName BK7231GUIFlashTool
Copy-Item engine/*.cs,engine/*.csproj "$work/engine"
Copy-Item tests/*.cs,tests/*.csproj "$work/tests"
& $dotnet run --project "$work/tests/ProtocolTests.csproj" -c Release -p:NuGetAudit=false
$file="$work/engine/bin/Release/net8.0/Engine.dll"
$hash=[regex]::Match((Get-Content app/src/main/java/io/darkman/flash/Extended.java -Raw),'DIGEST="([0-9a-f]{64})"').Groups[1].Value
if((Get-FileHash $file).Hash -ne $hash){throw "Build did not match the reviewed driver assembly. $((Get-FileHash $file).Hash)"}
Copy-Item $file dist/Darkman-v2026-12-22.1.dmpack
Get-FileHash dist/Darkman-v2026-12-22.1.dmpack
