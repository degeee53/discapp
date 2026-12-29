#!/usr/bin/env bash
# Builds selfdisc.apk with the portable tools in ../.tools. No downloads, no phone access.
set -euo pipefail
cd "$(dirname "$0")"

TOOLS=../.tools
BT=$TOOLS/build-tools
JAR=$TOOLS/platform/android.jar
export PATH="$(cd $TOOLS/jdk/bin && pwd):$PATH"

mkdir -p build
OUT=$(mktemp -d build/run.XXXX)
mkdir "$OUT/gen" "$OUT/classes" "$OUT/dex"

"$BT/aapt2.exe" compile --dir res -o "$OUT/res.zip"
"$BT/aapt2.exe" link -I "$JAR" --manifest AndroidManifest.xml --java "$OUT/gen" -o "$OUT/unsigned.apk" "$OUT/res.zip"
mapfile -t SOURCES < <(find src "$OUT/gen" -name '*.java')
javac -encoding UTF-8 --release 17 -Xlint:deprecation -classpath "$JAR" -d "$OUT/classes" "${SOURCES[@]}"
jar cf "$OUT/classes.jar" -C "$OUT/classes" .
java -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --min-api 34 --lib "$JAR" --output "$OUT/dex" "$OUT/classes.jar"
jar uf "$OUT/unsigned.apk" -C "$OUT/dex" classes.dex
"$BT/zipalign.exe" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
java -jar "$BT/lib/apksigner.jar" sign --ks ../lock-test/debug.keystore --ks-pass pass:android \
    --out build/selfdisc.apk "$OUT/aligned.apk"
cp "$OUT/dex/classes.dex" build/classes.dex
echo "Built app/build/selfdisc.apk"
