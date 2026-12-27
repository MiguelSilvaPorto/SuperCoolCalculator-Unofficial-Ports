# Autocrafting: original SCC 1.7.3 compared with the 1.7.10 port

This note describes how the original Super Cool Calculator 1.7.3 plans and runs a craft,
what this port does instead, and which bug reports from the public tracker matter for
1.7.10 crafting. Original sources are the decompiled 1.7.3 tree under
`scratchpad/scc/fonte-1.7.3/de/scc/calculator` (MIT, XxRonaldxX). Line references are
to that tree; paths are relative to `de/scc/calculator/`. The port has its own code and
does not copy recipe data, assets or texts from the original.

## 1. Original 1.7.3: how a craft is planned and run

The original separates planning into two layers and runs a third one on the server:

1. **Recipe analysis** (`AnalysisManager.plan` -> `CraftingPlan`): a best-recipe map per
   item and a set of `brokenCycles`.
2. **Stock-aware simulation** (`client/screen/CraftSim.java`): `CraftSim.check` / `plan`
   turns the analysis plus a stock snapshot into `CraftStep`s and an encoded plan string.
3. **Execution** (`network/CraftJob.java`, `network/TerminalBlockEntity.java`): the server
   parses the step string, verifies the steps against live storage, queues them, and ticks
   each step until done or failed.

### 1.1 Stock

- `calc/CalculationEngine.java#calculate` is stock-agnostic: it takes only `(StackKey, long)`
  and produces base resources, leftovers, steps and a tree. Base items are
  `CalcSettings.allBaseItems()` plus `CraftingPlan.brokenCycles()`.
- `client/screen/CraftSim.java#check` receives `Map<StackKey, Long> stock`; it copies it
  into `new Sim(new StockLayer(new HashMap<>(stock)), ...)` and removes the target key into
  a special seed field. `resolve` then consumes stock first (`min(stock, need)`) and
  tracks how much was taken; `resolveRest` falls back to recipes and then `one(...)`
  (missing) when nothing is left.
- `CraftSim.java#verifyPlan` replays the final step list against the starting stock and
  returns the missing map. `TerminalBlockEntity.accept` rejects a parsed `CraftJob` when
  `CraftJob.verify(NetworkView)` is non-empty.
- Execution never freezes a stock reservation into the job. Each tick reads live storage
  through `network/NetworkView.java#count`, `countFor`, `availableFor`, `extractForParts`
  and `execute` methods. `NetworkView.reservedBefore` / `claimedAgainst` subtract what
  older active and queued jobs still need; `CraftJob.ownStock` / `remainingNeed` compute
  that job's own held stock. `CraftJob` records `inFlight` and output baselines
  (`keptBaseline`, `keptCredit`) so output produced by a step is not confused with old
  storage.

### 1.2 Alternatives and choice of materials

- **Recipe inputs** are normalised by `calc/RecipeBook.java#add` and
  `calc/ItemGraph.java#childrenOf`: each `SccRecipe.Input` has an option list; `childrenOf`
  merges duplicate child items, sums consumed counts, takes the maximum for kept tools, and
  drops an option equal to the recipe output if another option exists.
- `calc/ItemGraph.java#choose` / `chooseUncached` picks one canonical option per input key:
  1. `CalcSettings.ingredientOverride(key)` if present;
  2. `baseOptions` filters inputs that are "refined" from other options (`refinedFrom`);
  3. `pickFrom` prefers fixed choices, then the configured `preferredKeys` list, then a
     reachable vanilla item with the cheapest analysis weight, then cheapest reachable
     item, then vanilla, craftable and finally non-craftable items. `weight` adds a dead-end
     penalty and halves the cost of vanilla items.
- **Recipes** are chosen in `calc/CalculationEngine.java#recipeFor`: user ranking
  (`CalcSettings.ranking`), `recipeOverride`, the analysis `CraftingPlan.bestRecipe`, then
  the runnable recipe with the fewest children. `CraftSim.java#candidatesFor` adds route
  rules, network preferred recipes, `CalcSettings.recipeOverride`, AE2/custom recipes and
  scores usable recipes with `scoreOf`; `resolveRest` tries candidates, compares missing
  gaps with `betterGap` (avoid loops, prefer non-detour, then total missing) and
  `partly` binary-searches the largest craftable amount.
- `CraftSim.java#attemptOnce` chooses an item alternative per ingredient with
  `optionOrder` / `bestOption`: preferred materials from the output (e.g. matching wood),
  network material rules, stock of the default option, vanilla options with stock, then
  the option with the best `makeScore`/`reach` estimate; `noteChoice` logs when a non-vanilla
  choice is taken. `CalcSettings.ingredientOverride` allows pinning a specific alternative.

### 1.3 Loops and self-inputs

- `calc/CalculationEngine.java#collectPlan` is a DFS with an active path (`var5`) and a
  completed set (`var6`). If it reaches an item already on the active path it returns that
  item as a cycle. `calculate` adds the cycle item to the base set and retries
  `collectPlan` up to 256 times (`brokenCycles`); `buildTree` marks a node `CYCLE` when no
  recipe/base entry exists.
- `calc/RecipeUtil.java#consumeReturnedOutput` marks a kept input consumed when the
  matching container returns the recipe output (a bucket used and returned), and
  `RecipeUtil.mergeInputs` merges duplicate inputs by option key, summing consumed counts
  and taking the max for kept inputs.
- `CraftSim.java#resolveRest` stops recursion when the item is on the current stack
  (`var7.contains(var0)`) and returns it as missing. `attemptOnce` handles recipes whose
  output is also an input (`selfInput` for consumed seeds, `selfTool` for kept tools):
  `CraftStep.seeds`, `seedCount` and `stockFor` subtract the seed from the output count and
  check the stock seed before crafting; `CraftSim.attemptOnce` returns the seed input as
  missing when it is absent.

### 1.4 Kept tools

- `calc/Consumption.java#isConsumed` says an item is not consumed if it is damageable
  (`ItemStack.isDamageableItem`), if `RecipeUtil.remainsItself` is true, or if its item id
  matches `SccConfig.nonConsumedItems` (wildcard `*` patterns via `Consumption.matches`).
- `calc/RecipeUtil.java#keptBy` inspects each ingredient's item stacks. If the recipe class
  overrides `getRemainingItems`, it calls it on a probe crafting input and treats slots
  whose remainder is the same item as kept; otherwise it asks `remainsCached` ->
  `remainsItself` for every ingredient stack. In 1.7.3 both paths use `copyWithCount(1)`
  before `getCraftingRemainingItem()` (the 1.6.4 bug #343 was calling it on the ingredient's
  shared stack). `RecipeUtil.input` sets `SccRecipe.Input.consumed` from `keptBy`.
- `CraftSim.java#toolsFor` estimates how many tools are needed from `getMaxDamage()` and
  `TerminalBlockEntity.toolUsesOf` (durability of worn stock tools); `keptVariant` selects a
  worn stock tool variant when available. `attemptOnce` extracts `toolsFor` copies and
  writes `CraftStep.Ing(..., consumed=false)`.
- At runtime `network/CraftJob.java#tickDirect` extracts inputs, separates consumed and
  non-consumed stacks, and calls `giveBackTool` on every non-consumed stack after the run.
  `giveBackTool` loops copy-by-copy through `RecipeUtil.toolAfterUse` (which returns
  `getCraftingRemainingItem` on a copy) and inserts the worn tools back into the network.
  `CraftStep.returnsItem` / `CraftStep.returns` also describe item returns for the step.

### 1.5 Fluids and containers

- `calc/SccRecipe.java` carries `List<SccRecipe.Fluid>` with `(id, amount, optional, alts)`;
  `SccRecipe.fluidOnly` and `hasRequiredSubstance` distinguish pure-fluid recipes and
  optional fluids.
- `CraftSim.java#fluidsAvailable` checks `netFluids` minus `fluidUsed` against
  `runs * amount`; `craftFluids` recursively crafts the fluid item key
  (`SubstanceItem.fluidKey`) when the network is short, otherwise `fluidGaps` emits the
  missing fluid key; `useFluids`/`fluidsOf` write `CraftStep.Fluid` records; `fluidFor`
  picks the alternative fluid with the most stock.
- Buckets/containers are handled by generated recipes in `calc/SccExtraRecipes.java`:
  `addContainers` adds `scc:fill_bucket/<fluid>` recipes (empty container + fluid -> filled
  container) for every registered fluid whose bucket can be filled and drained;
  `addFluidCrafts`/`withoutBuckets` rewrites crafting recipes that consume filled containers
  (returning the empty container) into `scc:fluid_craft/<recipe>` recipes that take the
  fluid directly from the network. `returnsEmpty` checks `RecipeUtil.containerReturn`.
- `network/FluidBuckets.java#fill` is the terminal's "take fluid with bucket" action: it
  requires 1000 mB in `NetworkView.countFluid`, takes an empty bucket from storage, drains
  the fluid, and puts the filled bucket in the cursor; if no empty bucket exists it tells
  the player `noempty` and sends `OrderHintPayload` for the bucket item. `empty` pumps a
  held filled container back into network tanks.
- `network/CraftJob.java#tickDirect` checks optional/required `CraftStep.Fluid` with
  `NetworkView.countFluid`/`drainFluid`; `tickMachine` and `feedChemicals` handle machine
  tanks/chemicals and refund drained fluid on failure. `CraftJob.fluidCredit` tracks fluid
  already supplied for a step.

### 1.6 Order of steps

- `calc/CalculationEngine.java#computeDepths` gives base items depth 0 and a recipe's item
  depth = max(child depths) + 1; `calculate` sorts `CalcResult.Step` by ascending `depth`
  then encoded key, so ingredients come before the crafts that use them.
- `CraftSim.java#compact` (called from `check` before returning a plan) merges identical
  mergeable steps, sums their `crafts`, and topologically sorts steps by output->input
  dependencies; if the sort/verification fails it keeps the original order.
  `CraftSim.targetLast` moves target steps after other steps when nothing consumes the
  target. `verifyPlan` rejects a compacted order that cannot be executed from the stock.
- Execution follows the encoded step list from index 0 (`CraftJob.nextStep`, `tickOnce`),
  ticking up to 64 rounds per server tick (`CraftJob.tickRounds`). It can still reorder at
  runtime: `deferBlocked` pulls a later ready step forward when the current step is missing
  and nothing depends on it; `deferPartial` / `splitForward` split a later step to run the
  part that fits available stock; `pullForward` and `splitForward` update the done array.
  `CraftOrders.order` bypasses jobs for a direct crafting-grid order via
  `CraftOrders.buildGrid` / `CraftOrders.shortages`.

### 1.7 Waiting

- `CraftJob.beginWait` sets `waitingForOutput` when the current step's output is needed by
  the next step (`nextNeedsOutput`) or is chancy; otherwise `nextStep` advances immediately.
- `waitForOutput` samples `arrived` (output count minus baseline plus taken/credit) against
  `crafts * outputCount`. After 600 ticks it either continues if the next step can proceed,
  retries once with more runs (`shortfall`), or fails (`fail("missing")`); if nothing was
  produced and machines are not busy it fails after a longer limit. `waitForChance` waits
  for chancy output with a cap based on `chanceLimit`.
- Missing inputs in `tickOnce` set status `missing` and increment `idleTicks`; when
  `idleTicks` passes `timeout()` the job fails (or `holdInstead` keeps a patient job).
  `keepPatient` uses machine/player timeouts; `STALL_TIMEOUT`, `OUTPUT_TIMEOUT` and
  `WATCHDOG_TICKS` are constants in `CraftJob`. `tryRepair`/`reviewRepairs` can order
  missing sub-crafts.
- Blocked statuses are listed in `CraftJob.BLOCKED` (`missing`, `nomachine`, `nocrafter`,
  `machinefull`, `noaccess`, `nofuel`, `locked`, `redstonewait`, `flowwait`).

### 1.8 Cancelling and failure cleanup

- `network/TerminalBlockEntity.java#cancelActive`, `cancelQueued`, `cancelJob` and
  `stopJobs` remove jobs and call `CraftJob.cancel`. `jobAction` also pauses/resumes
  (`CraftJob.setPaused`) and moves queued jobs.
- `network/CraftJob.java#cancel` marks the job finished/cancelled, calls `releaseCrafters`,
  `releaseAe2`, clears delegates/carried delegates/in-flight, and `releaseMachines`
  (abandons held machine reservations). `fail` does the same cleanup and logs the failed
  step. `back` / `backAt` return extracted or leftover stacks to storage or a nearby
  terminal. `finish` frees machines/crafters and posts `CraftingJobFinishedEvent`.

## 2. What the 1.7.10 port does instead

The port is deliberately smaller and lives in
`versions/1.7.10/src/main/java/io/github/miguelsilvaporto/sccport/craft`:

- `CraftPlanner` is a pure function from `(target, amount, stock map, RecipeSource,
  FluidStore, FluidOption, optional preferred keys)` to a `CraftPlan`. It never touches
  the world and never reschedules; impossible plans report exact `missingItems` /
  `missingFluids` or a `PlanProblem` limit.
- `RecipeSource` (`CraftingRecipeSource`) reads the Forge crafting table once lazily and
  indexes recipes by exact output `ItemKey` (item, damage, NBT); each recipe is confirmed
  with the real `IRecipe.matches`/`getCraftingResult` on probe stacks.
- `Ingredient` holds an immutable accepted-stack list (Forge ore dictionary alternatives
  become a list in `CraftingRecipeSource.ingredientFromObject`); `CraftRecipe` stores
  ingredients, output and static non-tool leftovers.
- `CraftExecutor` applies the plan's net item/fluid deltas to a list of inventories and a
  `FluidStore` atomically: it snapshots, validates availability and space, then commits and
  rolls back on any failure. There is no tick loop, no reservation and no queue yet.
- Stock is a `Map<ItemKey, Long>` snapshot passed by the caller (`StorageLogic.list` builds
  it from a storage network). The planner reads that map once; the executor lists the
  inventory snapshot once. The plan maps contain only consumed/left keys, never the whole
  stock list.

### 2.1 Differences and reasons

| Topic | Original 1.7.3 | Port | Why |
|---|---|---|---|
| Plan input | analysis + stock simulation on client, re-verified on server | pure `CraftPlanner.plan` on stock map | testable without game; caller supplies snapshot |
| Recipe source | RecipeBook/AnalysisManager, JEI/viewers, machines, AE2, etc. | `CraftingRecipeSource` for `CraftingManager` 3x3 recipes | scope step 4: crafting table recipes |
| Alternatives | `ItemGraph.pickFrom`, `CraftSim.bestOption`, config overrides | accepted list tried stock-first then lowest missing score; optional preferred-key ordering | enough for ore dictionary; same idea, smaller API |
| Recipe choice | score/reachability/detour/looping heuristics | try all recipes, keep lowest missing score; ties keep catalog order | simple and deterministic; no analysis cache |
| Loops | DFS cycle detection, `brokenCycles` retries, self-seeds | recursion path cycle detection; self-seed recipes not used as a net producer | prevents loops; no infinite retries |
| Kept tools | damageable or `remainsItself`, `nonConsumedItems`, max-damage estimate, returned after tick | `ToolLogic` classifies damage/NBT/one-use tools, simulates exact uses on copies, returns worn stack | exact wear state; avoids mutating item stacks (#343) |
| Fluids | generated `fill_bucket`/`fluid_craft` recipes, network tanks, optional fluids | `FluidStore` + `FluidOption` + `FluidContainerInfo` (Forge registry/IFluidContainerItem) | recipe-level fluid payment; no tanks/machines yet |
| Step order | depth sort, `compact` merge + topological sort, runtime pull-forward | recursive ingredient order, `compactSteps` merges identical non-tool steps and topologically orders them | avoids repeated shared crafts; deterministic plan |
| Running | `CraftJob` ticks, waits, repairs, splits, pauses, cancels | none: plan + atomic execute | no partial state until the executor commits |
| Waiting | output/stock timeouts, retries, status text | plan reports missing; executor fails with no change | caller can re-plan or ask player |
| Cancelling | `CraftJob.cancel` releases machines/crafters/AE2 | no running job; failed execute rolls back | all-or-nothing execution |

### 2.2 Improvements taken from the original idea

- `CraftPlanner` now merges identical material steps and orders steps by dependencies
  (`compactSteps`, `mergeSteps`, `orderSteps`), adapted from `CraftSim.compact`/
  `CalculationEngine.calculate` (credit in the class header). Tool-crafting steps stay
  separate because each fresh tool is worn between uses.
- `CraftPlanner.plan(..., List<ItemKey> preferredItems)` orders matching stock/output
  alternatives by the player's preferred keys, following `ItemGraph.pickFrom`/
  `CalcSettings.preferredKeys` (credit in header).
- `CraftExecutor` reads the stock snapshot once for all required keys instead of rescanning
  for every key, and `CraftPlanner` reads its input map once — the 1.7.10 answer to the
  original's per-check network rescans (#348) and huge plan payload (#60).
- `ToolLogic.isToolStack` / `describe` compare against a snapshot taken before calling
  `getContainerItem`, so items that mutate their argument (the #343 class of bug) are still
  recognised as kept tools instead of becoming leftovers.

## 3. Bug reports relevant to 1.7.10 crafting

Reports are data from the original tracker; versions after 1.7.3 were only used to learn
which failure to avoid. "Affected" means the same kind of defect could exist in this port.

| # | Report | What went wrong | Cause (or GUESS) | Affected? | Test that proves it |
|---|---|---|---|---|---|
| 343 | kept tools / AllTheOres hammers | Tool ingredients were not kept; `getCraftingRemainingItem` mutated shared ingredient stacks and caused leak errors | `RecipeUtil.keptBy` passed the shared ingredient stack to `remainsItself` (1.6.4); 1.7.3 copies first. In the port, `ToolLogic` compared a mutated probe and misclassified a mutating tool as non-tool, so `CraftRecipe.findLeftovers` emitted the worn tool as leftover. **Fixed.** | Was affected; fixed | `CraftReportRegressionTest.keptToolIsNotMutatedByRecipeBuildingPlanningOrSourceIndexing` |
| 304 | buckets / empty bucket ordering | Clicking fluid took a bucket; when no bucket existed the player had no direct order prompt for empty buckets | `FluidBuckets.fill` needs an empty bucket; 1.7.3 sends `OrderHintPayload` for the bucket when `extractFree` returns empty. Port has no UI; planner reports missing empty container as a missing base item when fluid is paid from a store into a consumptive container. | Not the same UI defect; engine side already reports it | `CraftFluidTest.recipeUsingUpContainerDoesNotAcceptPlainFluidWithoutEmptyContainer`, `CraftFluidTest.notEnoughOfBothKeepsExactMissingFluidAndContainers`, `CraftReportRegressionTest.fluidConsumingRecipeReportsTheMissingEmptyContainerWhenFluidIsAvailable` |
| 366 | items counted twice | Storage connector facing an SCC storage block counted the same inventory twice | Newer `NetworkView.once` kept `storeKey()==null` entries alongside the connector key. Port finder uses visited block positions and merges double chests. | No | `StorageNetworkFinderFloodFillTest.doesNotDuplicateInventoriesAndListsExactItemTotals`, `StorageNetworkFinderFloodFillTest.chestBetweenTwoHubsIsCountedOnce`, `StorageNetworkFinderFloodFillTest.doubleChestReachedFromBothHalvesByTwoHubsIsCountedOnce` |
| 334 | duplicate jobs | Requester kept scheduling the same craft while one was active/waiting | Requester did not check existing active/queued jobs for the same target (newer version). Port has no Requester/job queue; executing the same plan twice fails on missing inputs and cannot duplicate outputs. | No (no queue); executor safe | `CraftReportRegressionTest.executingTheSamePlanTwiceNeverDuplicatesOutput`, `CraftExecutorTest.failsAndChangesNothingWhenStockChangedBetweenPlanAndExecution` |
| 358 | NBT not the same item | Items with NBT data (magnets, seeds) were not recognised for crafts | Item identity ignored/lost NBT in the newer mod's matching. Port `ItemKey` includes item, damage and NBT; `ToolLogic.regularMatch` requires template NBT when the recipe specifies NBT; fluid keys include NBT. | No | `CraftPlannerTest.keepsNbtAndDamageApartInRecipesAndStock`, `CraftPlannerTest.ingredientMatchingKeepsNbtAndDamageApart`, `CraftFluidTest.twoFluidsThatDifferOnlyInNbtAreDistinct`, `CraftReportRegressionTest.nbtTaggedItemsKeepTheirExactIdentityThroughPlanAndExecution` |
| 348 | large craft TPS drop | Server stalled on large jobs (thousands of runs) | `Ae2MeStore.entries()` rescanned the whole ME network and built stacks on every availability check/extract; `CraftJob.tickRounds` did it per step tick. Port planner takes the stock map once; executor counts the snapshot once for all keys. | No ME layer; same pattern avoided in executor | `CraftReportRegressionTest.unrelatedStockDoesNotBlowUpLargePlan` (reads stock map once, 20k unrelated keys, 50k output; also times out if slow) |
| 60 | long craft crash | 64 Ion Thrusters disconnected the client: data 652,800 chars over a fixed 500,000 limit | Newer version sent a plan/stock payload containing the whole network stock list; overflowed packet limit. Port has no network payload; plans contain only delta maps and are bounded by depth/steps/visited/overflow limits. | No | `CraftReportRegressionTest.unrelatedStockDoesNotBlowUpLargePlan` (plan maps exclude unrelated stock), `CraftPlannerTest.visitedNodeLimitIsReportedInsteadOfHanging`, `CraftPlannerTest.depthLimitIsReportedInsteadOfHanging`, `CraftToolTest.stepLimitIsReportedInsteadOfHanging`, `CraftPlannerTest.hugeAmountsDoNotOverflowSilentlyAndReasonableHugeOrdersPlan` |
| 227 | choose equivalent material | Missing craftable item could not be replaced by an equivalent (e.g. glass -> glass panel) | Planner locked onto one recipe/item option; no explicit substitute UI. Port tries every accepted item in an ingredient slot, stock first then craftable with lowest missing score; missing plan lists exact base key. | No for declared alternatives; no player picker UI | `CraftPlannerTest.usesOreDictionaryAlternativesFromStockOrCraftsTheAvailableOne`, `CraftPlannerTest.acceptedItemsArePreferredFromStockBeforeCrafting`, `CraftReportRegressionTest.equivalentMaterialInStockReplacesAMissingRequiredMaterial`, `CraftReportRegressionTest.equivalentMaterialWhoseRecipeIsPossibleIsChosenOverAMissingOne` |
| 269 | material preference | Player wanted to force oak planks over another wood variant | No preference setting; `CalcSettings.ingredientOverride`/`preferredKeys` + `ItemGraph.pickFrom`/`CraftSim.bestOption` were added in the original. Port had no preference; added optional preferred-key list to `CraftPlanner.plan` (no config UI yet). | Was missing; API added | `CraftReportRegressionTest.preferredMaterialsAreUsedWhenSeveralAlternativesAreAvailable`, `CraftReportRegressionTest.preferredMaterialStillFallsBackWhenItIsNotAvailable` |
| 10 | chance recipes | Chance outputs not handled | Machine/chance recipe feature in newer versions. Port recipes are deterministic crafting-table recipes only (`SccRecipe.chance` equivalent absent). | Out of scope | — |
| 81 | fluid crafting | Wanted fluid crafting support | Newer feature request; 1.7.3 has `SccRecipe.Fluid` + `SccExtraRecipes` fill/fluid-craft recipes. Port has `FluidStore`/`FluidOption`/recipe fluid payment, no machine tanks. | Supported at recipe level | `CraftFluidTest` (all 8 tests), `CraftReportRegressionTest.fluidConsumingRecipeReportsTheMissingEmptyContainerWhenFluidIsAvailable` |
| 127 / 157 | wrong/duplicated counts in terminal | Terminal showed double counts or 2 instead of 1 | Storage/display accounting in newer versions (e.g. #366 duplicate storage, display stacking). Port storage finder dedupes positions; plans keep exact `itemsTaken`/`itemsLeft`. | No | `StorageNetworkFinderFloodFillTest.doesNotDuplicateInventoriesAndListsExactItemTotals`, `CraftExecutorTest.executorTakesInputsAndInsertsOutputsExactlyOnce` |
| 229 | duplicate item in recipe slots | Fusion recipe used same shard in core and injectors; distribution failed | Newer multiblock machine recipe placement, not crafting-table slot counting. Port `CraftRecipe` keeps one `Ingredient` per slot; repeated slots are summed in steps (`CraftSim.mergeInputs` equivalent done in planner). | No (no multiblock machines) | `CraftPlannerTest.plansLogToPlanksToSticksToToolAndExecutesIt` (stick recipe uses two plank slots, tool uses two stick slots) |
| 245 | equipment freezes craft | Crafting items containing swords/hoes froze | Original treated every damageable item as kept (`Consumption.isConsumed`), then waited for a tool it could not get back/return. Port keeps only items whose container callbacks actually return same-item/next-wear; no waiting loop, so a recipe with a plain sword item consumes it normally. | Not the freeze; behaviour differs intentionally | `CraftToolTest` (both damage/NBT wear variants, break/return cases), `CraftPlannerTest.itemWithoutContainerItemIsANormalConsumedIngredient` |
| 16 / 322 / 334 | requester recipe/duplicate issues | Requester picked wrong recipe path or duplicated jobs | Requester-level planning/queue in newer versions; port has no requester. Recipe choice in port is deterministic lowest missing score. | Out of scope | `CraftPlannerTest.prefersPossibleRecipeAndThenRecipeWithLessMissing` |
| 338 | order window hides fluids | Order dialog omitted fluid ingredients | UI preview code in newer versions. Port plan exposes `fluidUsed` / `missingFluids`; no order UI yet. | No UI; data available | `CraftFluidTest.notEnoughFluidReportsExactMissingMb`, `CraftFluidTest.fluidForThreeOfFiveCraftsPlusRealBuckets` |
| 387 | NBT part 2 / Mekanism gas | NBT machines and gases not crafted | Gas/chemical integration + NBT handling in newer versions. Port NBT item matching covered; gases out of scope. | NBT no; gases out of scope | Same NBT tests as 358 |
| 405 | shared pool counted twice | Compacting Drawer shared nugget/ingot/block pool counted as separate stock, so plan promised non-existent items | Newer storage exposes multiple keys from one pool; 1.7.3 source contains `StockFamilies`/`AutoCompress` handling to account for compressed families. Port receives a flat `Map<ItemKey, Long>` and cannot know two keys share a physical pool; caller must not expose the same pool under both keys. | Potential limitation if such storage is added later | — (GUESS/limitation, no shared-pool storage in port yet) |
| 406 / 408 / 422 | 1.7.3 machine/terminal bugs | LN wrench/nodes, Occultism lamps cascade, machine-held tools not ordered | Machine/terminal integration issues in newer versions (tools held by machines, custom recipes). Port has no machines/terminal yet; planner sees tools only in the supplied stock map. | Out of scope | — |

## 4. Notes and limits of the port's guarantees

- The planner is pure and deterministic for a given stock/source/fluid/preference input;
  step coalescing preserves the net item/fluid deltas (checked by `CraftRandomTest` over
  1000 generated scenarios).
- The executor is atomic: a missing input/fluid or missing space changes neither items nor
  fluid (`CraftExecutorTest`, `CraftRandomTest`).
- Unit tests cannot bootstrap Forge's `FluidContainerRegistry`/`Blocks.water`, so vanilla
  bucket registrations are simulated with `TestItems.FluidTestItem`; real bucket behaviour
  still needs a game/server check (see task's final note: a passing build is not proof that
  it works in the game).
- No network layer, terminal UI, machine recipes, chance recipes, chemical/gas support,
  requester, or shared-pool storage exists in this port yet; those rows in the report table
  are marked out of scope or "not affected because the subsystem is absent".
- The `CraftingRecipeSource` reads `CraftingManager` lazily on first query and confirms each
  recipe with its own `matches`/`getCraftingResult`. Mod recipes implemented as custom
  `IRecipe` classes outside the four Forge/vanilla classes are left out, except optional
  reflection-only adapters for Applied Energistics shaped/shapeless recipes, DreamMaster
  `ShapelessUniversalRecipe` and `ScriptEFR.ShulkerNBTRecipe`; every adapted recipe is still
  confirmed by its own `matches`/`getCraftingResult`, and all those mods stay optional.
  Recipe preparation runs in small main/server-thread slices from `ServerTickEvent` once the
  server is running and the recipe list is stable, re-prepares when the list changes later,
  and keeps hashing, analysis and cache file IO on a daemon worker thread.
