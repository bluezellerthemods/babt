#!/usr/bin/env sh
set -eu
ROOT="$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)"
OUT="$ROOT/build/smoke-test-classes"
mkdir -p "$OUT"
javac -encoding UTF-8 -d "$OUT" \
  "$ROOT/src/main/java/com/bluetruefire/aibuilder/RegionalLayoutPlanner.java" \
  "$ROOT/src/main/java/com/bluetruefire/aibuilder/BuildProfile.java" \
  "$ROOT/src/main/java/com/bluetruefire/aibuilder/AIPlannerClient.java" \
  "$ROOT/tools/ProfileSmokeTest.java" \
  "$ROOT/tools/RegionalLayoutSmokeTest.java"
java -cp "$OUT" com.bluetruefire.aibuilder.ProfileSmokeTest
java -cp "$OUT" com.bluetruefire.aibuilder.RegionalLayoutSmokeTest
