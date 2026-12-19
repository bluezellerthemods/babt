# Bluezeller Advanced Building Technology (BABT)

**Version:** 0.9.30-galore · **Minecraft:** Java 1.21.11 · **Loader:** Fabric · **Java:** 21

Natural-language building planner for Minecraft. Describe a structure or full civilization; BABT plans, validates, previews, and places vanilla blocks.

## Highlights (0.9.30-galore)

- **Victorian palace + village** — multi-wing brick palace, towers, cottages
- **Civilization districts** — civic, commercial, residential, industrial zoning
- **Civic institutions** — courthouse, grand library, guildhall, clock tower
- **Organic landscaping** — custom trees, boulders, foundation skirts, moss drapes
- **Micro-details** — street furniture, market stalls, stoops, quoins, oriel windows
- **Regional layout** — capital, farming, underwater, hollow, prison roles
- **Commercial tiers** — small starter through mega kingdom footprints
- Local AI via Ollama (optional remote provider)

## Commands (unchanged)

| Command | Description |
|---------|-------------|
| `/aibuilder plan <description>` | Create a plan from a description |
| `/aibuilder edit <description>` | Edit the current plan |
| `/aibuilder palette` | Capture inventory as material budget |
| `/aibuilder create` / `confirm` | Start construction after validation |
| `/aibuilder tp` | Teleport to a safe view of the build |
| `/aibuilder undo` | Revert last construction snapshot |
| `/aibuilder help` | Full command list |

## Example prompts

```
/aibuilder plan victorian palace with grand walls and a victorian village
/aibuilder plan stone fortress with towers and a moat
/aibuilder plan civilization with capital library market and farms
/aibuilder plan cottage village with market square and fountain
```

## Build

```bash
# Java 21 required
./gradlew clean build
# Windows:
gradlew.bat clean build
```

Output JAR: `build/libs/`

## Install

1. Minecraft 1.21.11
2. Fabric Loader 0.18.4+
3. Fabric API matching 1.21.11
4. Drop the JAR into `mods/`

## AI (optional)

Default: [Ollama](https://ollama.com/) at `http://localhost:11434`

```bash
ollama pull llama3.1:8b
```

Config: `<world>/babt/ai-provider.properties`

## License

MIT — see [LICENSE](LICENSE)

## Status

Development release **0.9.30-galore**. Build and test on a disposable world before production use.
