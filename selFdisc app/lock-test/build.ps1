# Builds the lock test APK using portable tools in ..\.tools
# This script never downloads, installs, or talks to a phone.
$ErrorActionPreference = 'Stop'

$tools = Join-Path $PSScriptRoot '..\.tools'
$jdk = Join-Path $tools 'jdk'
$bt = Join-Path $tools 'build-tools'
$androidJar = Join-Path $tools 'platform\android.jar'
foreach ($path in $jdk, $bt, $androidJar) {
    if (-not (Test-Path $path)) { throw "Missing build tool: $path" }
}
$env:JAVA_HOME = (Resolve-Path $jdk).Path
$env:Path = "$env:JAVA_HOME\bin;$env:Path"

function Assert-Success([string]$step) {
    if ($LASTEXITCODE -ne 0) { throw "$step failed" }
}

$out = Join-Path $PSScriptRoot 'build'
New-Item -ItemType Directory -Force "$out\gen", "$out\classes", "$out\dex" | Out-Null

& "$bt\aapt2.exe" compile --dir "$PSScriptRoot\res" -o "$out\res.zip"
Assert-Success 'Resource compile'
& "$bt\aapt2.exe" link -I $androidJar --manifest "$PSScriptRoot\AndroidManifest.xml" --java "$out\gen" -o "$out\unsigned.apk" "$out\res.zip"
Assert-Success 'Resource link'

$sources = @(Get-ChildItem "$PSScriptRoot\src", "$out\gen" -Recurse -Filter *.java | ForEach-Object { $_.FullName })
& javac -encoding UTF-8 --release 17 -classpath $androidJar -d "$out\classes" $sources
Assert-Success 'Java compile'
& jar cf "$out\classes.jar" -C "$out\classes" .
Assert-Success 'Jar'
& "$bt\d8.bat" --min-api 30 --lib $androidJar --output "$out\dex" "$out\classes.jar"
Assert-Success 'Dex'
& jar uf "$out\unsigned.apk" -C "$out\dex" classes.dex
Assert-Success 'Package'
& "$bt\zipalign.exe" -f -p 4 "$out\unsigned.apk" "$out\aligned.apk"
Assert-Success 'Align'

# Keep this key: updates must be signed with the same one. Standard Android debug password.
$key = Join-Path $PSScriptRoot 'debug.keystore'
if (-not (Test-Path $key)) {
    & keytool -genkeypair -keystore $key -storepass android -keypass android -alias debug -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Android Debug'
    Assert-Success 'Key generation'
}
& "$bt\apksigner.bat" sign --ks $key --ks-pass pass:android --out "$out\lock-test.apk" "$out\aligned.apk"
Assert-Success 'Sign'

"Built $out\lock-test.apk"
