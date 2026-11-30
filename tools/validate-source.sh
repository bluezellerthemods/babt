#!/usr/bin/env sh
set -eu
ROOT="$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)"
cd "$ROOT"
printf '%s\n' '== Java-only smoke tests =='
sh tools/run-smoke-tests.sh
printf '%s\n' '== Mod metadata JSON =='
python3 - <<'PYJSON'
import json
from pathlib import Path
p = Path('src/main/resources/fabric.mod.json')
data = json.loads(p.read_text())
assert data['id'] == 'bluezeller_abt', data['id']
assert '${minecraft_version}' in data['depends']['minecraft']
assert '${version}' in data['version']
print('Metadata template is valid and version placeholders are present.')
PYJSON
printf '%s\n' '== Minecraft 1.21.11 build configuration =='
grep -q "'1.21.11'" build.gradle
grep -q "id 'net.fabricmc.fabric-loom-remap'" build.gradle
! grep -q "id 'net.fabricmc.fabric-loom' version" build.gradle
! grep -q "'1.21.1' :" build.gradle
! grep -q '1.21.1|1.21.11' tools/build-for-version.sh
! grep -q 'matrix:' .github/workflows/build.yml
test -x tools/build-for-version.sh
test -f tools/build-for-version.bat
test -f .github/workflows/build.yml
sh -n tools/build-for-version.sh
sh -n tools/validate-source.sh
printf '%s\n' 'The 1.21.11-only build profile and build helpers are present.'
printf '%s\n' 'NOTE: this script does not replace Gradle/Loom compilation or in-game tests.'

python3 tools/source-invariants.py
