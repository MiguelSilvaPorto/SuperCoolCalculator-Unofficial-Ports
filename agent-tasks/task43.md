# Task: the whole mod in Brazilian Portuguese

A Minecraft 1.7.10 mod, an unofficial port of Super Cool Calculator 1.7.3. The player uses pt_BR and wants every text of the mod in Brazilian Portuguese.

The original's own translation, read only: `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\x\assets\scc\lang\pt_br.json` with `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\x\assets\scc\lang\en_us.json`. Where the original has a Portuguese text for the same thing, use exactly that wording, also for the names of items and blocks, so that one thing has one name everywhere.

1. Compare every `en_US.lang` with its `pt_BR.lang` in `versions/1.7.10/src/main/resources/assets` (also `gear_lang`): missing keys, values still in English, wrong or stiff wording, missing accents, different names for one thing, different placeholders (`%s`, `%d`, order).
2. Find text shown to the player that is written in the Java code (windows, buttons, tooltips, chat, errors, NEI, Waila, config comments shown in game) and move it into the language files with keys in both languages. Log messages and internal names stay as they are.
3. A name that is a proper name may stay the same in both languages: list these in a test.
4. Tests: each English key exists in Portuguese and the other way round, same placeholders, no value equal to English except the listed ones, every key used in the code exists in both, files are UTF-8 without BOM. Portuguese texts are longer: the window layout tests (`WindowLayoutTest`) must still pass, no text may be cut or overlap.
5. Write `docs/research/translation.md`: a short glossary of the names used.

Do not change registry names, unlocalized names or recipes. Another branch renames `tile.interface.name` and `tile.requester.name`, changes the `itemGroup.*` keys and `SccPort`, `parts/client`, `crafter/client`; leave those alone.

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