# Task: fluids in the terminal, a click gives a filled bucket (Minecraft 1.7.10, Forge)

What the user wants, all fluids that exist in the game, water and lava first: the terminal shows the fluids of the network directly between the items. A click on a fluid takes an **empty bucket out of the network**, fills it with that fluid out of the network and puts it on the cursor, as in the original and as in AE2.
A click with a filled container empties it into the network.

Original, read only: `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc/fonte-1.7.3/de/scc/calculator/`: `network/FluidBuckets.java` (`fill`, `fillCarried`, `filledBucket`, `fluidOf`), `TerminalItemPayload.java` (modes 4 and 5), `NetworkTerminalScreen.java` (fluid rows, tooltip, clicks, filter and category), `TerminalBlockEntity.java` (`fluidSnapshot`), `SccGui.java` (fluid icon,
amounts), `StorageMonitorBlockEntity.java`. Texts and licence notes in `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc/x`. Behaviour, texts and look as there; where 1.7.10 forces a difference, write it down.

Another agent builds the fluid engine at this moment in `C:/Users/USER/Documents/Projetos/SuperCoolCalculator-Unofficial-Ports/.worktrees/fluids` (package `fluid`: `FluidNetwork`, `FluidKey`, `FluidContainers`, `FluidSide`; study in `docs/research/fluids.md`). **Read only, never write there, it is not finished.** Do not build a second engine: define one narrow interface `terminal/fluid/TerminalFluids` (list with
`long` amounts, drain and fill, each simulated or real) that an adapter of about 50 lines can connect to it later, and test against an invented one. Another agent changes the windows in `terminal/client` now: **change no file in that folder**. This branch has the terminal.

1. **Server**: package `terminal/fluid`: list of fluids for the player, sent only when changed, with a limit; the click. Order of a click on a fluid: is there room on the cursor or in the inventory; 1 empty bucket in the network (also the one in the player's hand or inventory, as the original does); 1000 mB really there; a filled container exists for the fluid.
   Simulate everything first, then take, and give everything back when a later step fails. Never lose or create a bucket or a drop of fluid, also when another player takes the last bucket in between, a storage throws or lies. Shift puts it into the inventory, right click and stacks as the original. The packet is checked on the server like `TerminalClickMessage` (open terminal, distance, unknown fluid, wrong amounts).
2. **All fluids**: the `FluidRegistry`, not a list of names. Fluids without a bucket: other registered containers when the player holds one (cells of GregTech, tanks as items, `IFluidContainerItem` partly filled); else a clear message as in the original (`scc.msg.fluid.nobucket`). NBT fluids. Water and lava stay correct with the vanilla buckets; milk is not a registered fluid in vanilla.
3. **Filled container on the cursor clicked into the list**: emptied into the network and the empty container comes back; when the tanks take only a part of a bucket nothing happens; a stack of buckets works one by one. The original's rule decides whether a filled bucket is stored as an item or emptied: find it and follow it.
4. **Drawing** as own classes in `terminal/fluid/client`: the fluid's still icon with its colour in the slot, amount in the original's format, tooltip with name, amount and tip, empty state, names in the player's language. Icons fetched again after every texture reload; a fluid without an icon must not crash. Show how `GuiTerminal` has to call it in at most 30 lines in
   `docs/research/terminal-fluids.md`; the reviewer joins it. Search, sorting, filter and category must find fluids: give the functions for it with tests.
5. Tests at least: water, lava, a fluid of a mod, one without a bucket, NBT, no empty bucket, last bucket, 999 mB, full inventory, full tank, cursor with another item, stack of buckets, shift, two players at the same moment, false packets, throwing and lying storage, 2,000 random steps with fixed seed and conservation of buckets and fluid.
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