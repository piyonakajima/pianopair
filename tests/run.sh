#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p build/tests
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options -encoding UTF-8 -d build/tests src/jp/piyonakajima/pianopair/{Capture,MidiStream,MidiFiles,Score,Preview}.java tests/*.java
for suite in StreamTest CaptureTest RenderTest ScoreTest PreviewTest; do
    java -ea -cp build/tests jp.piyonakajima.pianopair.$suite
done
sh tests/link/run.sh
