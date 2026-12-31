#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
R="$PWD/build/verification"
mkdir -p "$R"
mvn -B -f verification/pom.xml org.apache.maven.plugins:maven-dependency-plugin:3.8.1:copy-dependencies -DoutputDirectory="$R/deps"
for a in "$R"/deps/*.aar; do unzip -p "$a" classes.jar > "$a.jar"; done
j=android-all-instrumented-15-robolectric-12650502-i7.jar
if [[ ! -e "$R/$j" ]];then
  curl -fLsS "https://repo.maven.apache.org/maven2/org/robolectric/android-all-instrumented/15-robolectric-12650502-i7/$j" -o "$R/$j"
fi
C=$PWD/build/robot
mkdir -p "$C/com/android/tools"
echo "android_merged_manifest=$PWD/AndroidManifest.xml
android_resource_apk=$PWD/build/apk/PianoPair-1.0.0.apk
android_merged_resources=$PWD/res
android_merged_assets=$PWD/build/assets
android_custom_package=jp.piyonakajima.pianopair" > "$C/com/android/tools/test_config.properties"
mkdir -p build/assets
CP="$PWD/build/apk/classes:$C:$(printf "%s:" "$R"/deps/*.jar "$R"/*.jar)"
java -m jdk.compiler/com.sun.tools.javac.Main -proc:none -d "$C" -cp "$ANDROID_HOME/platforms/android-35/android.jar:$CP" "verification/UiCheck.java"
java --add-opens java.base/java.io=ALL-UNNAMED -Xmx1400m -Drobolectric.offline=true -Drobolectric.dependency.dir="$R" -cp "$CP" org.junit.runner.JUnitCore jp.piyonakajima.pianopair.UiCheck
