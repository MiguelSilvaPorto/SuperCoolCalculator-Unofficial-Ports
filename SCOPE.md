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

The 1.7.10 port contains code and tests for the steps below; the version stays **In progress** until they are also checked in single player and on a server.

1. **Storage network:** cables, connectors and item, fluid and energy vaults, with the original 4096-node network limit.
2. **Terminal:** storage, crafting, wall and wireless terminals with search, storing, taking and fluid ordering, plus terminal panels and monitors.
3. **Wireless link:** network antenna, wireless transmitters/receivers and the wireless link between networks far apart or in another dimension.
4. **Autocrafting:** crafting-table and machine recipe plans, fluids, orders, queue, standing orders and requester orders.
5. **Calculator:** transfer, processing, breaking and logic calculators, the controller, tiers and server settings.

The goal is to play like the original mod 1.7.3, also in its look and values. Where an old Minecraft version makes that
impossible, the difference is written down.

6. **Energy:** networks and machines use RF, one to one with the FE of the original, with a server setting and a command to switch power off or change the cost. Known bugs of the original are not copied.
7. **Sky and stars:** the five sky objects, Sky Harvester, Star Quarry, Star Forge, Star Anvil, gravity tools, Stellar Cradle, Mini Sun and black hole. See `docs/research`.
8. **Commands and diagnostics:** `/scc` help, guide, network, status, report, security rights and controller settings, plus the failure log, story and report.
9. **Facades and security:** cable/facade covers, Security Terminal, rights and trusted players.

Not ported in 1.7.10: meteorites and meteor showers.

**Own addition of this port (not in SCC 1.7.3):** network tags (made from scratch).

- The player can open Security Terminal -> Tags and create/remove/rename tags, set a rule (none/allow/never/keep N pieces/keep N tool uses/keep N% tool durability), add text entries (`+mod:id`, `+ore:name`, `+search:text`, `-...`), reorder (up/down/drag handle), save, export/import text, and load the default mod tag set.
- Tags belong to the network (saved on controller) and the server checks Security Terminal management permission before changes; lengths/counts are limited.
- The Storage Terminal shows collapsible tag headings (arrow/icon/name/line); click toggles collapse and the state is remembered per player. Item tooltip shows the rule that counts and tags that lost.
- Tags with no rule are passed over; first matching tag in priority order with a rule decides automatic use. Tool wear is counted in uses across tools of the same kind; not enough allowed uses fails before taking anything.

Not done: icon/colour picker in the editor; in-game 20k-item performance measurement (a unit-level measurement exists, see report).

**Not planned:** integrations with mods that only exist in newer Minecraft versions.

Versions newer than 1.7.3 are not followed: the original author asked ports to stay at 1.7.3 or older. This changes only if
the author agrees. Own ideas may be added, made from scratch. See [CONTRIBUTING.md](CONTRIBUTING.md).

## Fixed rules

- MIT license, keeping the original notice.
- Based on SCC 1.7.3 or older only. See [CONTRIBUTING.md](CONTRIBUTING.md).
- Always presented as an unofficial port.
