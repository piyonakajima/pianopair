#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
if [[ -n "${ANDROID_HOME:-}" ]]; then
    tools="$ANDROID_HOME/build-tools/35.0.0"; platform="$ANDROID_HOME/platforms/android-35"
else
    tools="$PWD/tooling/android-15"; platform="$PWD/tooling/android-35"
fi
jar="$platform/android.jar"
out=build/apk
mkdir -p "$out"
rm -rf "$out/classes" "$out/gen"
rm -f "$out/app.jar" "$out/unsigned.apk" "$out/classes.dex"
mkdir -p "$out/classes" "$out/gen"
"$tools/aapt2" compile --dir res -o "$out/resources.zip"
"$tools/aapt2" link -I "$jar" --manifest AndroidManifest.xml --java "$out/gen" -o "$out/unsigned.apk" "$out/resources.zip"
mapfile -t sources < <(find src "$out/gen" -name '*.java' | sort)
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -encoding UTF-8 -bootclasspath "$jar:$tools/core-lambda-stubs.jar" -d "$out/classes" "${sources[@]}"
(cd "$out/classes" && zip -rq ../app.jar .)
"$tools/d8" --release --min-api 31 --lib "$jar" --output "$out/" "$out/app.jar"
(cd "$out" && zip -q -0 unsigned.apk classes.dex)
"$tools/zipalign" -f 4 "$out/unsigned.apk" "$out/aligned.apk"
ks="${PIANOPAIR_SIGNING_DIR:-$PWD/private}"
if [[ ! -e "$ks/pair.p12" ]]; then
  umask 077
  mkdir -p "$ks"
  openssl rand -hex 24 > "$ks/pass.txt"
  keytool -genkeypair -alias pianopair -keystore "$ks/pair.p12" -storetype PKCS12 -keyalg RSA -keysize 3072 -validity 10950 -dname "CN=PianoPair Android" -storepass:file "$ks/pass.txt" -keypass:file "$ks/pass.txt"
fi
"$tools/apksigner" sign --ks "$ks/pair.p12" --ks-key-alias pianopair --ks-pass "file:$ks/pass.txt" --v4-signing-enabled false --out "$out/PianoPair-1.0.0.apk" "$out/aligned.apk"
"$tools/apksigner" verify --verbose --print-certs "$out/PianoPair-1.0.0.apk"
"$tools/zipalign" -c 4 "$out/PianoPair-1.0.0.apk"
