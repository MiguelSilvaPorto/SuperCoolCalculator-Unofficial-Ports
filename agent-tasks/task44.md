# Task: the worn 3D armour and wings of Super Cool Calculator 1.7.3 on 1.7.10

A mod for Minecraft 1.7.10 (GT New Horizons). The player put on the Stellar Exo suit and it looks like flat vanilla armour. The original has an own 3D model for it. Read only:

- `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\fonte-1.7.3\de\scc\calculator\client\gear\ExoArmorModel.java`, `ExoModelClient.java`, `StarWingsClient.java` in the same folder, and whatever they call
- textures `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\x\assets\scc\textures\models\armor` (`stellar_exo3d_<tier>.png`, `stellar_exo3d_<tier>_design.png`) and `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\x\assets\scc\textures\entity` (star wings)

1. Study first: `docs/research/worn-armour.md` with every part (parent, box, texture offset, size, inflation, pivot, rotation), which parts show for which piece, tier, design colour, glow, energy and animation, and how 1.7.10 differs (axes, `ModelRenderer`, texture size, mirrored parts, `ModelBiped` fields, sneaking, riding, held item and bow poses).
2. Build it as a `ModelBiped` given by `getArmorModel`, texture through `getArmorTexture` (type `overlay` for the design colour). One shared model instance per piece, no allocation per frame, all pose fields copied for every entity, also on zombies and armour stands of other mods. Glowing parts at full brightness; GL state is restored. Dedicated servers must not load client classes.
3. The Star Wings on the back as in the original: folded, gliding, flying, only when installed and with the colours of the design.
4. Tests against the original: the part table of the port equals the numbers in the original source (read them from a small data file that you create from it), each piece shows exactly its parts, texture sizes fit, every tier and design texture exists, the pose fields reach every part.

Another agent makes the held drill, blade and bow (`IItemRenderer`, `gear3d`); do not touch those. Copy only the textures you use and list them in the licence file. A change in `client/gear/GearClient` and `gear/StellarExoItem` is fine, elsewhere keep changes small.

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