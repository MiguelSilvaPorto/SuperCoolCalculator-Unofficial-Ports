# Scope

One repository, one folder per Minecraft version. Each folder under `versions/` is a complete project that
builds on its own, because the tools and the game code differ too much between versions to share one build.

## Minecraft versions

One version is finished before the next one starts.

| Order | Minecraft | Loader | Status | Notes |
|---|---|---|---|---|
| 1 | 1.7.10 | Forge | **In progress** | Made for GregTech: New Horizons |
| 2 | 1.12.2 | Forge | Planned | |
| 3 | 1.20.1 | Forge | Planned | Someone else already has the original author's OK for this one. Talk to them first |
| - | 1.16.5, 1.18.2, 1.19.2 | Forge | Only if players ask | |

**Out of scope:** 1.21.1 and 26.1.2, which the original mod already supports, and any version that gets an
official release later.

## Features

Every version follows the same steps. A step is done when it works in single player and on a server.

1. **Storage network:** joins connected chests into one storage, up to 4096 blocks like the original.
2. **Terminal:** search, store and take items.
3. **Wireless link:** a transmitter and a receiver join networks that are far apart or in another dimension.
4. **Autocrafting:** crafting table recipes, using the items in the network.
5. **Calculator:** shows the base materials an item costs.

Later, and only if the five steps above work well: fluids, wireless terminals, machine recipes.

**Not planned:** Star Forge and star tiers, Sky Harvester, armor and tools, and the integrations with mods that
only exist in newer versions.

## Fixed rules

- MIT license, keeping the original notice.
- Based on SCC 1.7.3 or older only. See [CONTRIBUTING.md](CONTRIBUTING.md).
- Always presented as an unofficial port.
