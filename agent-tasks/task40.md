# Task: every window readable in Portuguese and English

A mod for Minecraft 1.7.10 (GT New Horizons). Pictures of the real game show cut texts and misplaced parts. The texts of the player are Portuguese (`pt_BR.lang`), which are longer than the English ones. Repair the windows, change no game rule and no network message.

Seen in pictures, repair all of these:
1. Processing Calculator (`processing/client/ProcessingCalculatorScreen`): the title runs into the tier name, "Maquina: scc_unoffi." shows an id instead of the block's display name and is cut, "Pagina 1." is cut and overlaps the module slots, "Cancela.", "Coleta.", "Drena.", "Invert." are cut, "Prioridade: 0" stands outside the frame, the heading "Modulos" lies on the inventory. Compare with the original window and lay it out again.
2. Requester (`parts/client/GuiRequester`): the minus, plus and status buttons are empty boxes, the count on the item icon is cut.
3. Interface: both captions cut. Redstone Emitter: "No armazenam." and "Sinal" cut. Destructor: "Frente virada para: Bai." cut, "-." and "+." should be "-" and "+".
4. Storage Connector and storage blocks: "Travado em: qualquer c.", "Capacidade 4,000 i", "Toca Controlador de Rede em ." cut; numbers must follow the language of the game.
5. Transfer Calculator: tabs "Filtro de impor." and "Filtro de expo." cut.
6. Calculator Monitor: the button "Relatorio da rede" covers the title.
7. Order dialog (`order/client`): the label "Quantidade" is covered by its field; button texts are not centred. Upgrade confirmation of the Star Anvil: squeezed detail line. Great crafter: "Formada - equivale a 9 calculadoras" runs over the frame.
8. The Crafting Terminal is drawn very small at 854x480 while other windows are not.

Ways to repair, in this order: move or widen, a shorter good translation, two lines, and only then a cut text with the full text as tooltip. Never a smaller font below 0.75. Write one helper for fitting text and use it everywhere. Add a test that measures: for every window, language `en_US` and `pt_BR`, and the sizes 854x480 and 1920x1080, all texts and buttons lie inside the frame, no two overlap, and no text is cut without a tooltip. For that the layout has to be computed in a class without Minecraft client classes; Minecraft's font widths belong into the test as a table.
Do not change `sky` and `gear`.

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