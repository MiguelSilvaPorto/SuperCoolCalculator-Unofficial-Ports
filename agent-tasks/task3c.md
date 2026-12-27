# Task: the recipe cache does not work in the real modpack (Minecraft 1.7.10, Forge)

Commit b63a5ea passes its 122 tests, but on a full GT New Horizons 2.9.3 server the preparation failed completely and autocrafting had **no recipe at all**. Measured there:

- `postInit` of our mod: 20,131 recipes in the list. `FMLLoadCompleteEvent` and `FMLServerStartedEvent`: 64,967 (49,363 came later, 4,527 were taken out). 100 ticks after the start: 60,668.
- Reading the list on the main thread: 2,450 to 2,630 ms. Converting all: 1,614 ms, 57,658 good, 84 refused, 2,926 of kinds we do not know.
- `RecipeAnalysis.keyText` threw `IllegalStateException: could not encode NBT`.

Fix:

1. **Obfuscated names.** `NbtCodec` finds the field `tagList` of `NBTTagList` by its development name. In the real game it has its SRG name, so every item with an NBT list fails. Do not depend on names
   at all where possible (public methods, or an access transformer that works in both), otherwise try both names. Search all of our code for the same mistake. Add a test that fails when a vanilla field is looked up by
   its development name only.
2. **One bad recipe must never take the others away.** An item that cannot be encoded, hashed or sorted costs only its own recipe. The analysis and the cache file are extras: when they fail, the recipes still work.
3. **No hidden failure.** When everything fails the state is FAILED, not READY; orders answer with a clear message, and the log has one line with the cause and the first stack trace. Count and log the left out recipes.
4. **Read at the right time.** Not in postInit. Read when the server is running and the list no longer changes, and notice cheaply when it changes later (scripts reloaded by CraftTweaker): then prepare again. Leaving a
   single player world and opening another one must work, and so must a dedicated server.
5. **No freeze.** Reading must be cut into small pieces, at most about 5 ms per tick on the main thread, robust when the list changes meanwhile.
6. **Foreign code on the right thread.** `IRecipe.matches`, `getCraftingResult` and `getContainerItem` of other mods now run on a background thread while the game goes on. Run them on the main thread in the same small
   pieces; only our own data (hashing, analysis, file) stays in the background.
7. **Kinds we do not know**, by number: 2304 `com.dreammaster.scripts.ScriptEFR` ShulkerNBTRecipe, 142+13 `appeng.recipes.game.ShapedRecipe` and `ShapelessRecipe`, 70 `adventurebackpack ShapedBackpackRecipe`, 69 `thaumcraft ShapelessNBTOreRecipe`,
   61 `alchemicalWizardry ShapedBloodOrbRecipe`, 40 `com.dreammaster.recipes.ShapelessUniversalRecipe`. Support Applied Energistics, ShapelessUniversalRecipe and ShulkerNBTRecipe where their inputs can be read safely, optional, never a hard dependency, and
   confirmed by the recipe itself as before. A recipe we cannot be sure of stays out.
8. Test with 65,000 invented recipes incl. NBT lists, broken items, throwing recipes and a list that changes while reading. Measure the longest single piece and write it down.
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