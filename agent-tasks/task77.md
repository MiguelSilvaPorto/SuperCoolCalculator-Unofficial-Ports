# Task: Every sound of tools, armour and network as in the original

A Minecraft 1.7.10 mod for GT New Horizons 2.9.3, a port of Super Cool Calculator 1.7.3 (Minecraft 1.21.1). Source of the original, decompiled, read only: `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\fonte-1.7.3\de\scc\calculator`; its assets (`sounds.json`, `.ogg`, MIT): `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\x\assets\scc`.

A comparison found: 10 of the 25 sound events of the original are not in this port, and many places that play a Minecraft 1.21 sound play a poor stand-in or nothing here.

1. Study: a table in `docs/research/sounds.md` of EVERY sound the original plays (its own events and `SoundEvents.*`): place, when, volume, pitch, category, who hears it, looped or not, setting; what ours plays there today; what it must play. Features that are not ported yet are only listed (gauntlet, grenade, orbit, meteors, wormhole, lift, planetarium).
2. Bring in the author's own missing sounds whose feature exists here: `drill_whir` (`client/gear/GearLook`: the running loop of the drill, start, pitch, stop, other players hear it), `network_hum`, `job_done`, `job_stuck`, `wireless_link`, with subtitles/texts, volumes and settings as in the original. The log must not show a missing sound.
3. Tools and armour: `BladeAbilities`, `BowAbilities`, `ExoEvents`, `GearEvents`, `ModuleEvents` (critical hit), `ModuleSounds` (every module's own sound), `GearChargeWarning` (warning when the charge gets low), `PlasmaSickleEntity`, `ShieldEvents`, `StarArrowEntity`, `StellarBladeItem`, `StellarBowItem`, `StellarGear` (putting armour on), `StarAnvilMenu`. Same moment, volume, pitch, number of plays.
4. Sounds that 1.7.10 does not have (amethyst, beacon, bell, mace, respawn anchor, trident, netherite, note block chime): NO sound file of Mojang may be added. First choice is a 1.7.10 sound with a pitch and volume that comes close; where none comes close, make an own short `.ogg` by calculation (sine partials with decay for amethyst, chime, bell and beacon; noise with a falling tone for the smash) with a small script kept in the repository, if an ogg encoder is already on this computer. Download nothing. If there is no encoder, say so and use the closest game sound. Name in the study which ones are own sounds.
5. Loops (drill, hum) start once, follow the player or block, stop at once when the item is put away, the block breaks, the chunk unloads, the world is left or the setting is off; never two at a time for one source. Server code plays through packets or `playSoundEffect`; no client class in common code. A sound must not be heard twice by the player who causes it.
6. Tests: every event named in code exists in `sounds.json` and its file exists, and the other way round; table of volumes and pitches equals the original's; loop start and stop rules as plain logic; the warning comes once per threshold.
7. Write at the end what a reviewer has to listen to in the real game, step by step.

Also learnt: `mergeItemStack` ignores the limit of a slot and loses the rest; work outside the main thread must run on a thread named exactly `Server thread` when it asks items of other mods.
Traps already met this night, do not repeat:
- a tile entity must not ask the world for a block in `validate` or `readFromNBT` before `World.blockExists` (`LoadingBlocksTest`);
- the tier must be known before the content is read after a restart (`VaultReloadTest`);
- no client class in common code (`ServerSideTest`); no own interface method with the signature of a Minecraft method (`RenamedMethodsTest`);
- `@SubscribeEvent` only on methods that take an Event; server starting and stopping are no such events (`SubscribedEventsTest`);
- `posY` of the player is the height of the eyes in his own game and of the feet on the server;
- a window laid out at its real place must not be translated again; long tooltips have to be wrapped; a window must not pause the game;
- two window numbers must never be the same: look at `SccPort` and `TerminalGuiHandler`; two recipes must not have the same ingredients;
- no setting, button or text without code behind it; drawing restores light, depth, blend and texture state.

Items, fluids and energy must never be lost or doubled: full output, broken block, chunk unload, restart in the middle of work. A test for each. Commit after each step, each step has to work by itself. Leave the packages of others alone.
Hard rules, each one broke the mod before: no client class in common code (`ServerSideTest`: the dedicated server crashed); no method in an interface of ours with the name and parameters of a Minecraft method (`RenamedMethodsTest`: chests were changed without being saved); in Forge's `ISpecialArmor`-like calls check whether answers of several objects are added up; windows are drawn in front of item icons (depth); no chunk loading, no work per tick when nothing happens, icons registered on every reload, items never lost or doubled when a window closes, a block breaks or a chunk unloads. An effect or button that is shown but does nothing is a bug. Keep changes to shared files small; other agents work at the same time.

## Rules

- You work in your own git worktree. Another agent works on another branch at the same time: touch only the files your
  task needs. Change files only inside this worktree. No git push, no merge, no other branches, no git settings.
- Read `CONTRIBUTING.md`, `SCOPE.md`, `docs/WORKFLOW.md` and the `storage` package first. Reuse `ItemKey` and
  `StorageLogic`; do not copy them. Do not delete or weaken existing tests or any build check.
- Code, textures and texts of the original mod 1.7.3 may be used (MIT, XxRonaldxX). Keep the credit: a header in files that take over code, and `licenses/SuperCoolCalculator-1.7.3-LICENSE.txt` listing the files copied. Nothing from a newer version.
- Do not start the game or a server: the reviewer does that. The computer is also running the game, so run one Gradle
  build at a time and prefer `./gradlew test --console=plain` while you work.
- At the end run `./gradlew spotlessApply build` in `versions/1.7.10` until it passes, and read
  `build/test-results/test/*.xml` for the number of tests that really ran. Do not commit `build`, `run`, `.gradle`.
- Tests must be able to fail: for each important rule, break the code on purpose, see the test fail, restore it.
- Commit on the current branch with a clear message.

## Final answer

What was done, the exact number of tests (run, failed, skipped), which defects you tried and which tests caught them,
bugs found, and an honest list of what you did NOT test. A passing build is not proof that it works in the game.