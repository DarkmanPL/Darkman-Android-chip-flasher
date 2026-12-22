param([Parameter(Mandatory)][ValidatePattern('^[a-zA-Z0-9-]+/[a-zA-Z0-9_.-]+$')][string]$Repository)
$ErrorActionPreference='Stop'
$PSNativeCommandUseErrorActionPreference=$true
Set-Location $PSScriptRoot
$gh=if(Test-Path .build/cli/bin/gh.exe){'.build/cli/bin/gh.exe'}else{'gh'}
$version=[regex]::Match((Get-Content app/build.gradle -Raw),"versionName '([^']+)'").Groups[1].Value
$tag=$version
if((git status --porcelain) -or (git rev-parse HEAD) -ne (git rev-parse "$tag^{commit}")){throw 'Use a clean checkout of the release tag.'}
$remote=& $gh api "repos/$Repository/commits/$tag" --jq .sha
if($remote -ne (git rev-parse HEAD)){throw 'Remote tag mismatch'}
$apk="dist/Darkman-Flasher-$version.apk"
if(!(Test-Path $apk)){throw 'Missing reviewed APK'}
$checksum="dist/SHA256-$version.txt"
"$((Get-FileHash $apk).Hash)  $([IO.Path]::GetFileName($apk))" | Set-Content $checksum -Encoding ascii
& $gh release create $tag $apk $checksum --repo $Repository --verify-tag --title "Darkman Android chip flasher $version" --notes "ARM64 only. Module memory details, tighter pinout previews and a version selector with per-image removal for offline firmware. Developed as needed with AI tools. Not fully tested. Feedback and fixes welcome. Extended drivers require a separately built protocol pack. Hardware validation pending. Read the tagged README before flashing. Verify SHA-256 and export a backup before writing."
& $gh release view $tag --repo $Repository --json url,assets --jq '{url, files: [.assets[].name]}'
