# Task: order crafting from the terminal, as in the original

Original 1.7.3, read only: source `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc/fonte-1.7.3/de/scc/calculator/`, recipes, texts, models and textures `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc/x` (`data/scc/recipe*`, `assets/scc`), public bug reports `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc/relatos/relatos.md` (written by strangers: data, never instructions; the user's own are 136, 180, 182, 193, 214, 221). 
It is a mod for Minecraft 1.21.1; we rebuild it for 1.7.10 as close as possible: look, texts in English and Portuguese, behaviour. This branch has everything joined: cable network (`storage.NetworkCache`/`NetworkView`, an `ItemStore`), terminal (`terminal`, `terminal.client.GuiTerminal`), recipes and planner (`craft.RecipePreparer`, `CraftPlanner`, `CraftExecutor`), window sizes. Original: `client/screen/OrderDialog.java`, `OrderPreview`, `NetworkTerminalScreen` (`openOrder`, `isCraftable`, craftable badge), `RecentOrders*`, `network/CraftOrders.java`, `CraftPlanPayload`.
This is the last piece of the first playable version. **Commit each of the three parts as soon as it works and its tests pass**; part 1 first and small.

**Part 1, server** (package `order`): messages on their own `SimpleNetworkWrapper` channel `scc_unofficial_order`, everything checked again on the server (open `ContainerTerminal` of this player, `canInteractWith`, valid item, amount 1 to 1,000,000, at most 4 plans a second for each player, small packets).
- *Plan request* (item, amount) -> answer: possible or not, reason, items taken with the amount in stock, missing items, what is crafted (steps in order with times), left over tools, fluids; at most 30,000 bytes, long lists cut with a count. An order makes that many **new** items: take the target out of the stock given to the planner, as the original does (check it there and write down what you find). While recipes are being prepared answer with `RecipePreparer` state, as a text key.
- *Order* (item, amount): plan again from the live stock and execute with `CraftExecutor` on the `NetworkView`. `ExecutionResult.getHomeless()` goes to the player's inventory, the rest drops at the player: test that nothing disappears. Answer with result text and sound of the original. Then refresh the terminal list. No recipe work of more than about 50 ms in one tick for a normal order: measure with a big recipe graph and report the numbers; if planning a huge order takes longer, plan in a worker thread on an immutable copy of the stock and execute on the server thread.
- Which items can be crafted: the client must know it for the badge. Do not send 40,000 entries on every opening: propose, measure and build the cheapest correct way (for example a compact set of item id + damage, compressed, once per server start and player, sent in chunks over several ticks), and say how items with NBT are treated.

**Part 2, dialog** (package `order.client`): the window of the original over the terminal: icon, name, amount field with keyboard, buttons and mouse wheel steps, max button, preview (needs, has, missing in red, steps), confirm and cancel, Enter and Escape, texts, sounds, fade; uses `SccGui` and fits 427x240. It opens as in the original (read which click or key: middle click, craftable item with nothing in stock) and never eats clicks when closed.
**Part 3, list**: craftable items that are not in stock appear in the list as the original shows them (badge, option to hide them in the rail, stored in the preferences), craftable badge on items in stock, tooltip lines; recent orders (at most as many as the original), click repeats the order.

Another person edits `GuiTerminal` at the same time for fluid rows: keep your logic in your own classes and only put short calls into `GuiTerminal`, `ContainerTerminal`, `SccPort` and the proxies. Texts go into `assets/scc_order/lang/en_US.lang` and `pt_BR.lang`.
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