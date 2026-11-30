#!/bin/bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
DEST="$ROOT/src/main/java/com/bluetruefire/aibuilder"
mkdir -p "$DEST"
for name in BuildProfile AIPlannerClient RegionalLayoutPlanner ArchitecturePlanner AIWorldBuilder; do
  out="$DEST/${name}.java"
  rm -f "$out"
  for part in "$ROOT"/.src-payload/"${name}.java".part*; do
    [ -f "$part" ] || continue
    cat "$part" >> "$out"
  done
  echo "Restored $out ($(wc -c < "$out") bytes)"
done
