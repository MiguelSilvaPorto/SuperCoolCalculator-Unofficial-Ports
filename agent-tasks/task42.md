# Task: the 3D item models of Super Cool Calculator 1.7.3 on 1.7.10

A mod for Minecraft 1.7.10 (GT New Horizons). The player opened the creative tab and found garbled square icons: `wireless_terminal`, `wireless_crafting_terminal`, `wrench`, `network_tool`, `settings_card` show the raw texture atlas of a 3D model as a flat icon. The drill, the blade and the bow are flat in the hand and on the ground, in the original they are 3D there and the head of the drill turns.

The models of the original are JSON files, read only: `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\x\assets\scc\models\item` (also `gear3d`), textures `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\x\assets\scc\textures`, source in `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\fonte-1.7.3`.

1. Write a small loader and renderer (`IItemRenderer`, client only) for these JSON models: `parent` chains, texture variables, `elements` with uv, rotation (origin, axis, angle, rescale) and `shade`, `neoforge:composite` children, `neoforge:separate_transforms` with `base` and `perspectives`, `display` transforms for gui, ground, first and third person, animated texture strips, emissive parts at full brightness. Convert the display transforms to the matrices that 1.7.10 has already applied for each `ItemRenderType`; this is the usual mistake, derive it on paper in `docs/research/item-models.md`. Parse once when resources load, draw from cached arrays or display lists, nothing allocated per frame.
2. The five garbled items: 3D everywhere as in the original, also the opening and turning frames (`wireless_terminal_open1..4`, `wrench_spin1..3`) with the logic of the original.
3. Drill, blade and bow: in the inventory the flat 16x16 icon exactly as now, in the hand and on the ground the 3D model with tier, heat, design colours, turning head and pulled bow, as the original chooses them. No icon may leave its slot in the inventory.
4. A test over all items of the port: when the original model of an item is 3D in the gui, the port must not draw its texture as a flat icon; every model the port names exists and has only existing textures; all vertices of a model in the gui stay inside 0..16.

Textures must come from an own atlas or be bound directly; items drawn by NEI, in item frames, in the hand while the shader mod Angelica is active, and with the enchantment glint must work. GL state is restored. Copy only the model files you use into the resources of the port and list them in the licence file. Other agents and the owner change `craft`, `proxy` a little; keep changes there small.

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