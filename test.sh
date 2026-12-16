#!/bin/bash
# Host-side unit tests for the pure-Java adaptive-interval policy.
set -euo pipefail
export JAVA_HOME="$HOME/workspace/tools/jdk17"
export PATH="$JAVA_HOME/bin:$PATH"
PROJ="$HOME/workspace/gps-keep"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
javac -encoding UTF-8 -d "$OUT" \
    "$PROJ/src/net/sharkpp/android/gpskeep/Policy.java" \
    "$PROJ/test/TestMain.java"
java -cp "$OUT" TestMain
