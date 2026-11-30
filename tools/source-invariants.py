#!/usr/bin/env python3
"""Static safety checks for source paths that can be tested without Minecraft dependencies."""
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parent.parent
main = (ROOT / 'src/main/java/com/bluetruefire/aibuilder/AIWorldBuilder.java').read_text()
architecture = (ROOT / 'src/main/java/com/bluetruefire/aibuilder/ArchitecturePlanner.java').read_text()
profile = (ROOT / 'src/main/java/com/bluetruefire/aibuilder/BuildProfile.java').read_text()

assert 'entity.setComponents(source.getComponents())' in main, 'Banner component API call missing'
assert 'entity.readComponents(source)' not in main, 'Protected BlockEntity API must not be called externally'
assert 'BlockStateArgumentType.getBlockState(c,"block")' in main, 'Manual fill must use the 1.21.11 BlockStateArgumentType accessor'
assert 'getBlockStateArgument' not in main, 'Unknown BlockStateArgumentType accessor would fail compilation'
assert 'int placed=0,processed=0' in main, 'Tick budget must count skipped placements too'
assert 'Count every dequeued entry, including stale duplicate-position entries.' in main, 'Stale queue nodes must count against the per-tick budget'
assert main.index('processed++;', main.index('Count every dequeued entry')) < main.index('Placement latest=planned.get(p.pos());if(latest!=p)continue;', main.index('Count every dequeued entry')), 'Stale entries must consume budget before the stale-node continue'
assert 'buildWorld.getWorldBorder().contains(p)' in main, 'World-border safety check missing'
assert 'recoveryWarning="saved plan could not be recovered' in main, 'Recovery failure must be surfaced'
assert 'saved build dimension is unavailable' in main, 'Saved plans must not silently fall back to the overworld'
assert 'total=regeneratedTotal; done=savedDone; skipCompleted(savedDone)' in main, 'Legacy recovery progress accounting is wrong'
assert 'if (layout.layeredCapital() && site.role() == RegionalLayoutPlanner.Role.CAPITAL) continue;' in architecture, 'Layered capital must not skip other regional roles'
assert 'placeIfAirPlanned(BlockPos pos,BlockState st){enqueue(pos,st,profile!=null&&profile.preserveExisting());}' in main, 'Normal plans must be able to excavate interiors'
assert 'Palette.flammable(profile.style())' in architecture, 'Flammable-only requests need a combustible palette'
assert 'A functional Nether portal requires non-flammable obsidian' in main, 'Contradictory portal/flammable-only constraints need a clear error'
assert 's.contains("gothic") || s.contains("dark")' in architecture, 'Generic fantasy style must not silently become gothic'
assert 'mod_version=0.9.10-dev' in (ROOT / 'gradle.properties').read_text()
assert 'gradle-version: "9.2"' in (ROOT / '.github/workflows/build.yml').read_text(), 'Loom 1.14.1 requires Gradle 9.2 in CI'
assert 'Gradle 9.2' in (ROOT / 'tools/build-for-version.bat').read_text(), 'Windows build helper must use compatible Gradle'
assert 'loom_version=1.14.1' in (ROOT / 'gradle.properties').read_text(), 'Use a published Loom release'
assert "id 'net.fabricmc.fabric-loom-remap'" in (ROOT / 'build.gradle').read_text(), 'Minecraft 1.21.11 is obfuscated and requires the remapping Loom plugin ID'
assert "id 'net.fabricmc.fabric-loom' version" not in (ROOT / 'build.gradle').read_text(), 'Do not use the non-remapping Loom plugin for Minecraft 1.21.11'
assert '1.21.11' in (ROOT / 'build.gradle').read_text()
assert not re.search(r"'1\.21\.(?!11\b)[^']*'\s*:", (ROOT / 'build.gradle').read_text()), 'Only Minecraft 1.21.11 should be configured'

# Count constructor arguments while respecting nested calls and string literals.
def count_call_args(source: str, start: int) -> int:
    open_paren = source.find('(', start)
    depth = 0
    commas = 0
    in_string = False
    in_char = False
    escaped = False
    for i in range(open_paren, len(source)):
        c = source[i]
        if escaped:
            escaped = False
            continue
        if c == '\\' and (in_string or in_char):
            escaped = True
            continue
        if c == '"' and not in_char:
            in_string = not in_string
            continue
        if c == "'" and not in_string:
            in_char = not in_char
            continue
        if in_string or in_char:
            continue
        if c == '(':
            depth += 1
        elif c == ')':
            depth -= 1
            if depth == 0:
                return commas + 1
        elif c == ',' and depth == 1:
            commas += 1
    raise AssertionError('Unclosed BuildProfile constructor call')

calls = []
for path in (ROOT / 'src/main/java').rglob('*.java'):
    text = path.read_text()
    token = 'new BuildProfile('
    pos = 0
    while True:
        pos = text.find(token, pos)
        if pos < 0:
            break
        argc = count_call_args(text, pos + len('new BuildProfile'))
        calls.append((str(path.relative_to(ROOT)), argc))
        pos += len(token)
assert calls, 'No BuildProfile constructor calls were checked'
bad = [(path, argc) for path, argc in calls if argc != 19]
assert not bad, f'BuildProfile constructor arity mismatch (expected 19): {bad}'
print(f'Critical source invariants passed; checked {len(calls)} BuildProfile constructor calls.')
