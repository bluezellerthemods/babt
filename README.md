# Bluezeller Advanced Building Technology (BABT)

**Version:** 0.9.24-max · **Minecraft:** Java 1.21.11 · **Loader:** Fabric · **Java:** 21

Natural-language building planner for Minecraft. Describe a structure or settlement; BABT plans, validates, previews, and places vanilla blocks.

## Features

- Natural-language `/aibuilder plan` and `/aibuilder edit`
- Style-aware generation (Victorian palace/village, cottages, fortresses, civic buildings)
- Regional layout for multi-structure settlements
- Local AI via Ollama (optional OpenAI endpoint)
- Inventory palette constraints and banner capture
- Vanilla-block-only construction

## Commands

| Command | Description |
|---------|-------------|
| `/aibuilder plan <description>` | Create a plan from a description |
| `/aibuilder edit <description>` | Edit the current plan |
| `/aibuilder palette` | Capture inventory as material budget |
| `/aibuilder create` / `confirm` | Start construction after validation |
| `/aibuilder tp` | Teleport to a safe view of the build |
| `/aibuilder undo` | Revert last construction snapshot |
| `/aibuilder help` | Full command list |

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
3. Fabric API 0.141.6+1.21.11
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

Development release (0.9.24-max). Not 1.0.0 until full in-game certification on target MC version.
