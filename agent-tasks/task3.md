# Task: autocrafting engine, without screen or blocks (Minecraft 1.7.10, Forge)

The engine that finds out how to craft an item from what is in the storage, and then does it. Another agent writes the
terminal; a later task connects both. So: no blocks, no GUI, no packets, no change to `SccPort.java` or the lang files.

## Behaviour, in a new sub-package `craft`

1. `CraftRecipe`: immutable. One output with count; ingredients, each with a list of accepted items (ore dictionary and
   wildcard damage give several) ; items left behind such as empty buckets.
2. `RecipeSource`: interface that gives the recipes for an item. The real implementation reads `CraftingManager`:
   `ShapedRecipes`, `ShapelessRecipes`, `ShapedOreRecipe`, `ShapelessOreRecipe` and their subclasses. Subclasses with their
   own rules (for example keeping NBT or energy) must not give a wrong result: calculate the output with the recipe itself
   (`matches` and `getCraftingResult` on an `InventoryCrafting`) and skip a recipe that does not confirm. Index recipes by
   output once, lazily: the modpack this is for has tens of thousands of recipes.
3. **Tools that wear out are a main requirement.** The owner saw this bug in the original mod: for every use it crafted a new
   tool, used it once and left it, so slightly used tools piled up in the storage. This must never happen here.
   - A tool is an ingredient whose container item (`Item.hasContainerItem(stack)` / `getContainerItem(stack)`) is the same
     item, worn a little more. The wear can be in the damage value OR only in the NBT: GregTech hammers, wrenches, files and
     saws keep it in NBT, with the damage value as the tool type. So never compare tools by `ItemKey` equality, and never
     calculate wear yourself: always ask the item for its container item, on a copy, once per use. A null or empty answer
     means that the tool broke.
   - Use the same tool again and again until it breaks, within a step, between steps and in later orders. Use tools that are
     already in the storage before crafting one, and among them the most worn one first, so that worn tools get used up.
     (If the wear cannot be compared, prefer one that was used already in this plan, then any used one, then a new one.)
   - Craft a new tool only when no usable tool is left, and only as many as the job needs: simulate every use. After any
     order there may be at most ONE more partly used tool of a kind in the storage than before, and none more when a usable
     one was there already.
   - The worn tool goes back to the storage exactly once. A tool that is an ingredient consumed for good (no container item)
     is a normal ingredient.
   - The plan shows tools apart from materials: uses needed, tools taken, tools crafted, tools that break.
   - Large orders (for example 10000 crafts with a tool of 100 uses) must finish quickly, still with the exact result.
4. `CraftPlanner.plan(target, amount, stock, source)`: changes nothing. Result: ordered steps (recipe, times, exact items
   used), items taken from stock, left over, and what is missing (base materials with exact counts) if not possible.
   - Uses stock first, crafts what is missing, any depth. Leftovers of one step are used by later steps.
   - Loops (ingot to block to ingot) must end and never create items from nothing.
   - Among accepted items prefer those in stock; among recipes prefer one that is possible, then the one with less missing.
   - Limits on depth, steps and visited nodes as named constants; when hit, the plan says so instead of hanging.
   - Amounts as `long` where they add up. Multiplication must not overflow silently.
5. `CraftExecutor.execute(plan, List<IInventory>)`: all or nothing. Check first that all inputs are still there and that
   everything that is left fits; if not, nothing changes and the reason is returned. Otherwise inputs leave and outputs and
   remains enter the storage exactly once. It must hold in every failure case that nothing is lost or duplicated.

6. **Liquids in the network replace filled containers.** Second bug the owner saw in the original mod: with the liquid already
   in the system, a recipe with a water bucket still asked for a bucket. Here:
   - A small interface `FluidStore` (amount per fluid in mB as `long`; `drain` and `fill` with simulate; fluids are the same only
     if fluid and NBT are equal). A version without fluids is the default. Reading real tanks from the world is a later task.
   - If an accepted item is a filled container (`FluidContainerRegistry` or `IFluidContainerItem`), the ingredient can also be
     paid with exactly that amount of fluid from the store: no bucket is needed, taken, crafted or returned.
   - Only allowed when the recipe gives the empty container back (the container item of the filled one is its empty one).
     If the recipe uses up the container itself, a real filled container is needed, or an empty one from the storage that is
     filled from the store. The container must never come from nothing.
   - The plan offers the choice: an option `AUTO` (fluid first when there is enough, else containers), `FLUID_ONLY`,
     `CONTAINER_ONLY`. A mix is fine when there is fluid for only some of the crafts. The plan lists the fluid used in mB and,
     when it is missing, says the fluid and the mB, not only "bucket".
   - `CraftExecutor` stays all or nothing with items AND fluids together.
## Tests

JUnit 5, with a fake `RecipeSource` and simple inventories (see `FakeInventory`). At least: log to planks to sticks to a
tool, leftovers reused, two recipes for one item, ore dictionary alternatives, ingot and block loop, a recipe that needs its
own output, empty buckets returned, exact missing list, storage without space, stock changed between plan and execution,
NBT and damage kept apart, huge amounts, limits reached, 1000 random plans with a fixed seed where the count of every item
before and after matches exactly what the recipes say. Test the real recipe reader with recipe objects made in the test.

Tools, each with a tool that keeps its wear in the damage value AND one that keeps it only in NBT: 10 crafts with one tool
use one tool; two orders in a row use the same tool; a worn and a new tool in the storage (the worn one is used first); the
tool breaks in the middle and exactly one new one is crafted; the same tool in several steps of one plan; a tool needed to
craft a tool; no space for the worn tool; 200 orders in a row leave at most one partly used tool; exact number of tools for
10000 crafts.

Liquids: a bucket recipe with only fluid in the store works without any bucket and returns none; fluid for 3 of 5 crafts plus
real buckets; not enough of both, with the exact mB missing; a recipe that uses up the container does not accept plain fluid;
the three options; a failure after the check of items changes neither items nor fluid; conservation of mB and containers in the
random plans; two fluids that differ only in NBT.

## Rules

- You work in your own git worktree. Another agent works on another branch at the same time: touch only the files your
  task needs. Change files only inside this worktree. No git push, no merge, no other branches, no git settings.
- Read `CONTRIBUTING.md`, `SCOPE.md`, `docs/WORKFLOW.md` and the `storage` package first. Reuse `ItemKey` and
  `StorageLogic`; do not copy them. Do not delete or weaken existing tests or any build check.
- No code, textures, texts or models from the original mod. Original work only.
- Do not start the game or a server: the reviewer does that. The computer is also running the game, so run one Gradle
  build at a time and prefer `./gradlew test --console=plain` while you work.
- At the end run `./gradlew spotlessApply build` in `versions/1.7.10` until it passes, and read
  `build/test-results/test/*.xml` for the number of tests that really ran. Do not commit `build`, `run`, `.gradle`.
- Tests must be able to fail: for each important rule, break the code on purpose, see the test fail, restore it.
- Commit on the current branch with a clear message.

## Final answer

What was done, the exact number of tests (run, failed, skipped), which defects you tried and which tests caught them,
bugs found, and an honest list of what you did NOT test. A passing build is not proof that it works in the game.