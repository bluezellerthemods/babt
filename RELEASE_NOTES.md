# BABT 0.9.24-max Release Notes

## Critical fix
ArchitecturePlanner was a 205-byte empty stub on GitHub. Restored full planner (~2500 lines) including:
- Victorian palace + village generation
- Style routing (Victorian, cottage, fortress, civic, sci-fi)
- Civilization district layout hooks
- Commercial size tiers

## Version
- mod_version: 0.9.24-max
- Minecraft: 1.21.11
- Fabric Loader: 0.18.4+
- Java: 21

## How to build a sellable JAR
```
gradlew.bat clean build
```
Output: build/libs/ (JAR name from build.gradle)

## Test prompts
/aibuilder plan victorian palace with grand walls and a victorian village
/aibuilder plan cottage village with market square
/aibuilder plan stone fortress with towers

## Professional checklist
- [x] Version bump in gradle.properties
- [x] Professional README
- [ ] Full ArchitecturePlanner on main (required before public launch)
- [ ] Successful local Gradle build
- [ ] In-game smoke test of Victorian palace
- [ ] Tag v0.9.24-max and GitHub Release with JAR
