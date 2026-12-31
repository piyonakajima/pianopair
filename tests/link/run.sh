#!/bin/sh
# Host-only tests. Do not put fakes/android in the application source set.
set -eu
cd "$(dirname "$0")"
classes=$(mktemp -d "${TMPDIR:-/tmp}/pianopair-link.XXXXXXXX")
trap 'rm -rf "$classes"' EXIT
trap 'exit 1' HUP INT TERM
src=../../src/jp/piyonakajima/pianopair
set -- -encoding UTF-8 -source 8 -target 8 -Xlint:-options -d "$classes" \
    fakes/android/*/*.java fakes/android/*/*/*.java "$src/PianoLink.java" PianoLinkTest.java
if command -v javac >/dev/null 2>&1; then
    javac "$@"
else
    # Some JDK images ship the compiler module without the javac launcher.
    java -m jdk.compiler/com.sun.tools.javac.Main "$@"
fi
java -ea -cp "$classes" PianoLinkTest
