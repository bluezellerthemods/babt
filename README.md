# Bluezeller's Advanced Building Technology (BABT)

**Development source:** `0.9.10-dev` · Fabric · Java 21 · mod ID `bluezeller_abt`  
**Release target:** `1.0.0` only after a successful Fabric build and in-game tests.

BABT interprets natural-language building requests, generates a vanilla-block plan, validates its constraints, and only begins placing blocks after preview, validation, naming, and explicit confirmation. Requests for one structure (such as a castle, house, tower, library, or bridge) use a standalone structure path instead of automatically generating a settlement.

## Minecraft version compatibility

This source targets **Minecraft Java 1.21.11 only**, using Java 21, Yarn `1.21.11+build.6`, Fabric Loader `0.18.4`, and Fabric API `0.141.6+1.21.11`. Do not install the resulting JAR on another Minecraft version. Other versions need their own code port and build.

Build on a computer with Java 21, Gradle 9.2 or compatible, and internet access to the Minecraft/Fabric dependency repositories:

```sh
sh tools/build-for-version.sh 1.21.11
# Or directly:
gradle --no-daemon clean build -PmcVersion=1.21.11
```

On Windows, use `tools\build-for-version.bat 1.21.11`. The output JAR name includes `mc-1.21.11`. The GitHub Actions workflow builds only this target. This environment has no working DNS to dependency repositories, so a full Gradle/Loom build still cannot be claimed as verified here.

## Free local AI (default)

BABT uses [Ollama](https://ollama.com/) by default. No paid API key is needed. Install Ollama on the computer running the Minecraft server, then download a model:

```sh
ollama pull llama3.1:8b
```

Default endpoint: `http://localhost:11434/api/generate`  
Default model: `llama3.1:8b`

The first request can take time and the model needs sufficient RAM/CPU/GPU. On a dedicated server, Ollama must be reachable from the server process. The prompt is sent to the configured AI endpoint; local Ollama keeps it on that local service.

Optional config file: `<world save>/babt/ai-provider.properties`

```properties
provider=ollama
endpoint=http://localhost:11434/api/generate
model=llama3.1:8b
```

Optional remote mode can incur charges and is disabled by default:

```properties
provider=openai
endpoint=https://api.openai.com/v1/responses
model=gpt-4.1-mini
api_key=YOUR_API_KEY
```

Never share a config containing an API key.

## Commands

- `/aibuilder help`
- `/aibuilder plan <description>` — deterministic local interpretation; no AI request
- `/aibuilder ai <description>` — use the configured AI planner
- `/aibuilder ai_status` — display AI provider and model
- `/aibuilder preview` and `/aibuilder validate`
- `/aibuilder name <name>` — required before confirmation
- `/aibuilder banner` — capture the held banner's base color/item and pattern layers
- `/aibuilder palette` — capture vanilla block types and counts from the current inventory
- `/aibuilder palette_clear` — disable the inventory palette restriction
- `/aibuilder confirm` — start construction
- `/aibuilder pause`, `/aibuilder resume`, `/aibuilder cancel`, `/aibuilder status`
- `/aibuilder speed <blocksPerTick>` — set the placement ceiling; adaptive throttling remains enabled
- `/aibuilder edit <description>`, `/aibuilder undo`
- `/aibuilder fill <from> <to> <block>` — queue a vanilla-only fill as a named, validated plan

### Inventory palette behavior

When enabled, the palette is a strict placement budget: a plan must use only vanilla block types in the captured inventory and cannot exceed the captured stack count for each type. BABT writes directly to the world and does not physically consume those stacks. The palette must include every required material, so plans may need editing to fit a limited inventory.

## Improvements in this development pass (0.9.10-dev)

- Expanded explicit footprint parsing and the configured radius ceiling to support footprints beyond the old 2,500-block cap, subject to placement/memory safety limits.
- Removed the huge solid circular foundation that consumed millions of placements before houses were built. The planner now uses a perimeter and roads instead.
- Added world-heightmap sampling so roads, the perimeter, houses, shops, lighting, and landscaping follow local surface height instead of assuming the command's Y level is flat.
- Harbor/underwater requests use a bounded cardinal survey that samples each chunk at most once (sampled chunks may be loaded during planning). If a regional or underwater-city request has no detectable nearby water, the planner builds a circular artificial basin instead of silently claiming it found an ocean.
- Added a deterministic role-based regional layout solver for a capital, farming settlement, underwater settlement, underground complex, and prison. It surveys cardinal coast approaches, checks the planned underwater footprint, places the farm center 512 blocks from the capital, targets a 100-block offshore edge gap where geometry allows, reserves a 50-block river corridor, and positions the prison 900 blocks from the underground complex.
- Added farming plots, a constructed river channel, an underwater glass atrium, optional layered capital platforms and north-facing stairs, paired glass/obsidian elevator shafts, an excavated Y=-55 underground complex with council room/20 chairs/armory/bedrooms, a 400x400 four-level prison with cells/checkpoints, and an obsidian-reinforced tunnel between Hollow and the prison.
- Portal landmarks now build an obsidian frame and ignite it, then attempt a post-build activation check/repair rather than directly placing disconnected portal blocks.
- Saves a compressed snapshot of the complete generated plan (`babt/plan.bin.gz`) and resumes from it using the saved completed-placement count instead of relying only on terrain-dependent plan regeneration. Older saves without a snapshot use the legacy regeneration fallback.
- Capped individual fortress/landmark/mountain/cavern features so footprint size does not make one structure grow to absurd dimensions.
- Corrected harbor and cavern Y-coordinate calculations that could offset structures by the world height twice.
- Captures the held banner's item/color and pattern component, persists the pattern data using registry-aware codecs, uses the held banner block for generated banners, and applies captured layers when banner block entities are placed.
- Added a flammable-only palette using vanilla combustible materials; a functional Nether portal is explicitly rejected if flammable-only rules are also active because obsidian is required.
- Persists inventory palette quantities and validates that planned placements fit the captured count.
- Hardened fill-volume arithmetic against integer overflow, rejected fills beyond dimension height, and added world-border validation.
- Added a standalone-structure route so a single castle, tower, house, library, barn, lighthouse, or bridge request does not automatically generate a surrounding settlement.
- Added an artificial-ocean placement estimator and a preflight rejection path for basins likely to exceed the placement budget.
- Made banner/palette capture require a paused plan, and preserved the previous palette when the inventory has no valid vanilla block items.
- Fixed manual-fill plans so they have a valid profile, can be named/validated/confirmed, and save a restart snapshot.

## Known limitations (this is not version 1.0.0)

- The regional solver is deterministic and role-based, but is not yet a full AI site optimizer: it uses cardinal directions and fixed spacing rules, not complete biome/terrain scoring or a collision-aware search over candidate locations.
- The artificial ocean fallback is a block-by-block basin. A preflight estimate now rejects basin sizes likely to consume the six-million-placement budget before buildings are added. Actual water-flow behavior has not been verified in-game.
- The underwater atrium is a central glass hemisphere, not a fully pressurized 350x350 glass city shell; the outer buildings rely on sealed rooms.
- The layered-capital, elevator-shaft, Hollow, prison, and tunnel layouts are source-level generators and have not been visually or functionally checked in a Minecraft world. The layered-capital path now also builds requested farm and underwater settlement roles instead of skipping them. Elevator shafts are architectural shafts, not a verified moving-entity transport system.
- Portal activation/repair is attempted after construction but has not been verified in a running game. A remaining warning count is exposed by `/aibuilder status`.
- The exact pending-plan snapshot is implemented in source. Recovery now pauses and reports a warning rather than falsely marking a broken queue complete; large snapshot size and interrupted writes still need fault-injection tests.
- Preservation mode is not a complete ownership-aware world scan. It skips occupied blocks for placements marked `onlyIfAir`, but it does not perform sophisticated conflict resolution.
- There is a six-million-unique-placement safety cap. Larger requests may be rejected; no completion-time promise is made without benchmarks.
- No successful Fabric/Loom build or in-game test has been verified in this environment because Gradle and the Minecraft/Fabric dependency graph are unavailable here. Java-only smoke tests do not establish Minecraft API compatibility.

Back up worlds before large builds. Cancelling stops pending placements; it does not roll back blocks already placed. Do not treat this archive as a verified playable release until a real Gradle build and disposable-world tests succeed.

## Build / verification

Open the source folder in IntelliJ IDEA with Java 21, let Gradle resolve the dependencies, and run the Gradle `build` task. This source archive intentionally does not include a Gradle wrapper JAR. Configured target: Minecraft 1.21.11 only. Use `tools/build-for-version.sh 1.21.11`. Loom 1.14.1 requires Gradle 9.2 and uses the `net.fabricmc.fabric-loom-remap` plugin ID for this obfuscated Minecraft target, and Java 21 is used for the build.
