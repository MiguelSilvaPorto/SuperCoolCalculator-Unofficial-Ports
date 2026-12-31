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

The goal is to play like the original mod 1.7.3, also in its look and values. Where an old Minecraft version makes that
impossible, the difference is written down.

6. **Energy:** networks and machines need energy as in the original, with a server setting and a command to switch it off or
   change the cost. On 1.7.10 this is RF, one to one with the FE of the original. Known bugs of the original are not copied.
7. **Sky and stars:** the five sky objects, then harvesting them, the Star Forge and what follows. See `docs/research`.
8. **Commands:** the ones for finding problems first (doctor, list, reloadconfig, profile), then the others.

Later: fluids from real tanks, wireless terminals, machine recipes.

**Not planned:** integrations with mods that only exist in newer Minecraft versions.

Versions newer than 1.7.3 are not followed: the original author asked ports to stay at 1.7.3 or older. This changes only if
the author agrees. Own ideas may be added, made from scratch. See [CONTRIBUTING.md](CONTRIBUTING.md).

## Fixed rules

- MIT license, keeping the original notice.
- Based on SCC 1.7.3 or older only. See [CONTRIBUTING.md](CONTRIBUTING.md).
- Always presented as an unofficial port.
