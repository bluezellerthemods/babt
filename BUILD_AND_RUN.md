# Build BABT 0.9.10-dev (Minecraft 1.21.11 / Fabric)

## Requirements
- Java 21+
- 4 GB+ free RAM (Fabric Loom)
- Internet (first build downloads Minecraft + mappings)

## Build
```bash
# Install Gradle 9.2.x OR use a wrapper if you add one
gradle --no-daemon clean build -PmcVersion=1.21.11
```

JAR output:
`build/libs/bluezeller-abt-mc-1.21.11-0.9.10-dev.jar`

## Install
1. Minecraft Java 1.21.11
2. Fabric Loader 0.18.4+
3. Fabric API for 1.21.11
4. Drop the JAR into `mods/`

## New in this source (vs original handoff)
- Auto site selection (flatter ground near you)
- `/aibuilder preview` ghost blocks (Block Displays) + footprint particles
- Higher-detail houses/towers (roofs, windows, foundations)
- Smart prompt assumptions (village/cottage/castle/coast defaults)

## Quick test
```
/aibuilder plan Build a small medieval village
/aibuilder preview
/aibuilder validate
/aibuilder name TestVillage
/aibuilder confirm
```
