# Available craftables: original SCC 1.7.3 compared with the 1.7.10 port

Original sources are the decompiled 1.7.3 tree under
`scratchpad/scc/fonte-1.7.3/de/scc/calculator` and the original language files under
`scratchpad/scc/x/assets/scc/` (MIT, XxRonaldxX). Paths below are relative to
`de/scc/calculator/`. The port keeps its own classes and networking; only the decision
rules, text keys, glyph and layout behaviour were adapted.

## 1. What the original does

### 1.1 The button and the persisted choice

- `SccConfig.onlyAvailableCraftable` defaults to `true` (`SccConfig.java:131`), beside
  `showCraftable` (`SccConfig.java:71`).
- `NetworkTerminalScreen` creates the rail entry in `buildTabs`:

  ```java
  TerminalBar.entry("available", "check", tr("scc.gui.terminal.bar.available"), () -> {
      this.onlyAvailable = !this.onlyAvailable;
      SccConfig.get().onlyAvailableCraftable = this.onlyAvailable;
      SccConfig.save();
      CraftSim.invalidate();
      this.invalidateList();
      this.buildTabs();
  }).state(TerminalBar.onOff(this.onlyAvailable)).selected(this.onlyAvailable)
    .help(tr("scc.gui.terminal.available.tip")).keepOpen()
  ```

  The rail id is `available` and its place is already in the default rail order
  (`TerminalBar.DEFAULT`: sort, category, craftable, available, jeisync, jobs).
- The screen's `onlyAvailable` field is read from `SccConfig` when the window is
  constructed (`NetworkTerminalScreen.java:277`). Toggling it calls `CraftSim.invalidate()`,
  clears cached answers and rebuilds the list.
- Texts: English `scc.gui.terminal.bar.available` = "Only with ingredients",
  `scc.gui.terminal.available.tip` = "Only show craftable items whose ingredients are
  actually available"; Portuguese = "Só com ingredientes" / "Mostra só itens fabricáveis
  cujos ingredientes estão realmente disponíveis".

### 1.2 How the filter is applied to the list

`TerminalList.buildList` (`client/screen/TerminalList.java:132-220`):

1. It collects the stored rows with `count > 0` that match the query into `rows` and
   `stored` (`var7`). Stored items are never removed by the craftable or available
   toggles.
2. `if (!showCraftable) return rows;` — when "Show craftable items" is off the available
   button has no effect at all, as in the original.
3. When `showCraftable` is on, it walks every craftable key for the query
   (`craftableFor(query)`), skipping keys already stored and hidden craftables:
   - if `onlyAvailable` is on, it calls `CraftSim.ask(key)`;
   - a `TRUE` answer marks the key shown; a `NULL` (still computing) or `FALSE` answer
     skips it unless `heldShown` keeps a previously shown key visible for 20 s
     (`HOLD_SHOWN_MS = 20000`, `TerminalList.java:44,56-82,183-214`);
   - craftable-only rows get count 0, are capped at 5000 rows, sorted with the rest, and
     later drawn with the blue plus badge and order tooltip.
4. Trades, custom recipes and AE2 craftables are added after the craftable loop and
   only the trade path checks availability (`payable` calls `CraftSim.ask`).

The list stores `answerGeneration()` and rebuilds when the answer generation changes
or every 250 ms while the filter is on and answers are pending
(`NetworkTerminalScreen.java:720-790`). The blue highlight and the order dialog use the
same craftable set (`CraftableIndex`), independent of the available filter.

### 1.3 How the original decides an item is available

`CraftSim` (`client/screen/CraftSim.java`) keeps `ONE_CACHE` per `StackKey` plus an
answer generation; all computation happens on the client thread in small time slices
(`CraftSim.step`, `backgroundOne`) and tries to stay responsive.

- **Cheap proof before the exact planner**: `surelyImpossible(key, stock)`
  (`CraftSim.java:5358-5510`) does a reverse-reachability closure from the stocked
  keys: it walks `usableFor(key, book)` and `ItemGraph.childrenOf(recipe)`, options of
  each child via `proofOptions`, and checks whether every child of a recipe is either
  proven reachable or listed as an option reachable from stock, with the graph's
  `proofRuns` ignoring amounts. It has a 1 ms budget, 3000 keys and 60000 edges, and
  caches `SURE_NOT` / `MAYBE` / `NO_PROOF`. It only proves *impossibility*; anything
  that might be possible goes to the exact planner.
- **Exact check**: `computeOne(key)` calls `checkTimed(key, 1, passStock, 4000, 4, 3 ms)`
  (score/budget limits as in `CraftSim.check`), verifies the plan step by step against
  the pass stock (`verifyPlan` / `holds`) and caches `true`/`false` in `ONE_CACHE`.
  Items that look possible but are truncated move to `DEEP`, which runs a longer
  `checkTimed` with 40000 << n budget, 8 candidates and 8/14/24 ms caps on a
  `SimTask` with 5 ms slices; after three give-ups the item is left out with backoff
  (`GAVE_UP`, 120 s doubling to 1800 s). Results are invalidated when stock changes:
  `beginPass` hashes the stock, `markStale` finds changed consumed keys via `USED`,
  and `one`/`ask` return the previous answer while recomputing (the list holds shown
  keys for 20 s to avoid flicker).
- **Planning rules reused**: `CraftSim.check` consumes stock/produced pools with
  amounts (`resolve` / `resolveRest`), handles ingredient alternatives and ore
  dictionary option lists (`Ingredient`/`ItemGraph.childrenOf`), exact NBT and damage
  `StackKey`s, recipe output counts and repeats (`times = ceil(need/out)`), container
  leftovers (`RecipeUtil`, `CraftSim.Container`), kept tools and tool durability
  (`toolsFor`, `keptVariant`), self-consuming seeds (`CraftStep.seeds`, rule 7 net
  gain), fluids (`fluidsAvailable`, `fluidFor`, `useFluids`) and loops by keeping the
  active path (`var7.contains` stops recursion; `brokenCycles` are base items).
  `CraftSim.executable` also filters recipes by the network: machine categories must be
  known to the network (`netCategories`) and crafting-table recipes need a crafter
  (`netHasCrafter`); `NetworkTerminalScreen.rebuild` sets those from
  `machinesText()`/`crafterCount() > 0`.
- **Original search limits** (named because the port's test compares against the
  planner): `CraftSim.MAX_DEPTH = 40`, `MAX_STEPS = 512`, `BUDGET = 200000`,
  `SEARCH_STEPS = 8192`, quick check `4000` visited / `4` candidates, deep check
  `40000 << min(round, 2)` visited / `8` candidates, `MAX_CANDIDATES = 12`. In the
  port's own `CraftPlanner` the corresponding limits are `MAX_DEPTH = 64`,
  `MAX_STEPS = 4096`, `MAX_VISITED_NODES = 100000`, plus the shallow fallback with
  horizons `{6, 4, 2, 1}` and `SHALLOW_VISITED_NODES = 20000` when the full search
  hits the visited/depth limit.

### 1.4 Cycles

- The planner keeps the active recipe path; `ensureAvailable` fails with `cycle` when
  a key is already on the path, so block ↔ ingot and colouring loops terminate.
- A recipe whose output is also a consumed ingredient is a self-consuming recipe:
  `selfConsumedPerRun` counts those slots; only machine recipes use the seed rule;
  a recipe with `netGain <= 0` is never used (rule 7). The seed must come from stock
  (or `seedStock`), so such a recipe can never bootstrap an item from nothing.
- `CraftPlanner` keeps the active recipe path and rejects a dependency that reaches a
  key again; a cycle is never turned into a possible plan. Only the missing-material
  choice uses `Quality` (`loop`/unpack detour first, then counts) to report the root
  material rather than another member of the loop.
- The availability checker runs the same planner search rules for exact checks, so
  cycle and seed handling cannot differ between order planning and the filter.

## 2. What the 1.7.10 port implements

### 2.1 Core model (`craft` package)

- **`AvailabilityIndex`** — immutable reverse index *ingredient item/key → recipe slots*
  plus pre-analyzed `StackInfo` per accepted stack (`ToolKind`, `FluidContainerInfo`,
  empty container of a filled container). Wildcard-damage and damage-wear templates go
  into an any-damage bucket; damage-specific templates into an `(item, damage)` bucket
  and the exact `Ingredient` matcher (`regularMatch`/`ToolLogic.templateMatches`/NBT)
  is still applied when a key arrives. Every `CraftRecipe` also pre-computes
  `selfPerRun`, `netGain`, ingredient-output flags, machine tool slots and fluid
  inputs. Built once per `RecipeCache` via `RecipeCache.getAvailabilityIndex()`
  (volatile double-checked cache; verified by `AvailabilityCheckerTest` identity
  check). A small extra index can be built from the network's machine recipes
  (`AvailabilityIndex.ofRecipes`) and combined in `AvailabilityRecipes` (base recipes
  first, then machine recipes, like `MachineRecipeSource.recipesFor`).
- **`AvailabilityChecker`** — two phases over an immutable stock snapshot:
  1. **Cheap closure from stock upward** (`cheapClosure`): starting from stored keys,
     machine-held tools (tool slots only) and container remainders of consumed
     containers, propagate through the reverse index. A recipe fires when every
     ingredient slot is matched by a reachable key (alternatives included), every
     machine tool slot is present or reachable, and all of its fluid inputs exist in
     the fluid snapshot. A recipe that only needs no item slot (fluid-only, or a
     self-consuming machine recipe whose seed comes from `seedStock`) is checked up
     front. Least-fixed-point iteration means a cycle cannot bootstrap anything from
     nothing. The result is an ordered set of reachable keys; only keys in the
     existing craftable set (`RecipeCache.getOutputKeys()`) become candidates.
  2. **Exact checks with amounts (shared planner confirmation)**: the compact boolean
     `Search` stays as a fast pass without steps, item deltas or dependency ordering.
     It uses the same limits, budget and cancellation and may answer YES quickly on its
     own only for a deterministic reachable graph (`isTrivialPlan`: one recipe per
     reachable key, one plain template per slot, no tools, fluids, container choices,
     wildcard templates or self-consuming recipes), where its recursive choices match
     the planner's. Every NO that survived the closure and every non-trivial YES is
     confirmed by `CraftPlanner.plan(target, 1, ...)`, so the planner's own new rules
     (exact fallback, quality choices, tool discovery/variants, REUSABLE, batch
     crafting, wildcard damage, packed/unpacked loops, cancellation) decide the
     verdict. `AvailabilityRecipes.recipeSource()` exposes the combined index through
     `RecipeSource`; `stockFor` reduces the stock passed to the planner to items
     reachable from the candidate through recipes, tool patterns and container
     remainders (keeping all stock variants of those items), so a 5000-entry stock is
     not copied for every NO confirmation. A candidate whose key is already stored is
     YES immediately (stock covers amount 1). The checker therefore cannot drift from
     the planner again: YES/NO agreement is tested directly against
     `CraftPlanner.plan(target, 1, ...)`.
  3. **Limits, budget and cancellation**: a per-candidate search limit is reported as
     `LIMIT` by `canMake` and its key stays visible in `compute` (counted in
     `searchLimitedCount`) instead of being silently turned into NO. If the wall-clock
     budget expires during the exact phase, every surviving candidate that was not
     already confirmed NO stays visible; the result carries `budgetExceeded`. A
     cancelled pass (`CancelCheck` or interrupted worker) publishes only what was
     verified before cancellation (normally empty) and is discarded by the server.
     `PassCancel` feeds the planner's cancellation check, `CheapGuard` paces the cheap
     closure and stops inside huge slot lists; cancellation never produces a false YES.
  4. **Pass cache**: `AvailabilityChecker.Cache` remembers exact candidate verdicts per
     snapshot. `Cache.prepare` compares graph `AvailabilityIndex` part identities,
     positive stock, seed stock, machine tools, fluid option and the amounts of every
     fluid key the graph can query (`AvailabilityIndex.fluidKeys()`); any change starts
     a new generation instead of reusing stale answers. Each `AvailabilityRecipes`
     carries a default cache for repeated `compute` calls, and `AvailableServer` keeps
     one per network state; `Result` reports `confirmedNoCount` (planner-confirmed NOs
     in this pass), `plannerCheckCount` (candidates sent to `CraftPlanner.plan`) and
     `cacheHitCount` (verdicts reused from the same snapshot).
- **Service side** (`AvailableServer`, called from `OrderServer`):
  - Open terminal sessions are tracked per `EntityPlayerMP` with coordinates/world
    (`ContainerTerminal` calls `playerOpenedTerminal`, `onContainerClosed`,
    and `terminalPolled` from its existing every-10-tick stock poll; this covers
    block, wall, cable panel, wireless and crafting terminals because all extend
    `ContainerTerminal`/`GuiTerminal`).
  - `terminalPolled` takes a positive-only copy of the stock map on the server thread.
    A changed snapshot marks the network state dirty and cancels the in-flight
    `ComputeToken` (`volatile` cancel flag checked by the worker and by the solver).
    States are keyed by the cached `NetworkView` object, so terminals on one network
    share one computation and one result, not one per player. When the last session on
    a network closes (or disconnects) the token is cancelled and the state dropped.
  - `tickServer` (server thread) enforces `MIN_INTERVAL_NANOS = 1 s` per network between
    schedules (`lastScheduledNanos`), snapshots fluids
    (`NetworkFluidStore.snapshot(new NetworkFluids(view))`) and machines
    (`NetworkMachines.scan`), and submits one job to the existing `OrderWorker` pool
    through `OrderServer.submitAvailabilityJob` (its threads are named exactly
    `Server thread`). Recipes not ready or a changed recipe cache mark the network
    dirty; a worker completion is drained by `OrderServer.tickServer` on the server
    thread before availability delivery.
  - Base index is `RecipeCache.getAvailabilityIndex()` built on the worker once per
    recipe cache, outside the per-pass budget; network machine recipes come from
    `MachineRecipeSource.extraRecipes()` and count as intermediates and for craftable
    outputs that are already in the existing craftable set (`RecipeCache` output keys).
    This matches requirement 5 and order planning: processing calculator taught,
    furnace, AE2 Inscriber and known GregTech recipes are the same extras
    `OrderServer` gives `OrderPlanning`; calculation crafters execute the same table
    recipes through `CrafterOrderRouting`.
  - A pass has `BUDGET_NANOS = 750 ms` wall clock (`AvailabilityChecker.DEFAULT_BUDGET_NANOS`)
    checked every 512 operations (plus cancellation/interruption checks). An expired
    budget or per-key search limit is neither YES nor NO: already confirmed NO keys are
    hidden, while unconfirmed survivors and search-limited keys stay visible and are
    flagged in the result (`budgetExceeded`, `searchLimitedCount`). The per-network
    `AvailabilityChecker.Cache` reuses confirmed verdicts while the snapshot is
    unchanged; the next changed snapshot starts a fresh cache generation.
- **Client payload and delivery** (`order` / `order.client`):
  - `AvailableCodec` encodes a `Payload(full, version, baseVersion, removed, added)`
    compactly (sorted plain `(itemId, damage)` delta varints plus exact NBT keys via
    `OrderWire`, GZIP). `AvailableDelivery` is one per open terminal: the first answer
    is full; later answers contain only removed/added keys from the last *completed*
    delivery. It splits into at most 8,192-byte chunks, sends one chunk per server tick
    (`OrderAvailableMessage`), replaces an unfinished pending transfer on a new answer
    (always relative to the last completed set), and can be told to resend a full set
    (`requestFull`) after a client gap.
  - New messages are registered on `OrderNetwork` ids **7** (`OrderAvailableMessage`,
    server→client) and **8** (`OrderAvailableRequestMessage`, client→server), free after
    ids 0-6. Server and client state are in separate classes: `AvailableServer` has
    only server-side static maps/counters; `AvailableClient` is `@SideOnly(CLIENT)` in
    `order/client` with its own per-coordinate map, assembler, revision and `requestFull`.
    Common classes (`OrderAvailableMessage`, `OrderAvailableRequestMessage`,
    `AvailableCodec`, `AvailableDelivery`) hold no shared mutable side state.
    The common handlers only call the sided proxy (`CommonProxy` no-op,
    `ClientProxy` schedules on the client thread), keeping client classes out of
    common code (`ServerSideTest`).
  - Client before the first answer (and on reopening a terminal, where the state is
    reset and a full request is sent): `AvailableClient.keys` is empty, so with the
    default filter the terminal shows stored items only, never the whole game.
    Stored items are merged from the existing list state and always stay visible.
    When `showCraftable` is on and `onlyAvailableCraftable` is on, only the available
    set is merged as count-0 craftable rows; when `onlyAvailableCraftable` is off the
    full `CraftableClient.keys()` is used as before; when `showCraftable` is off
    neither is merged (both buttons work together as in the original). Blue craftable
    badges and the order dialog still use `CraftableClient` unchanged.
  - `TerminalPreferences` stores `onlyAvailableCraftable` (default `true`, missing key
    keeps default). The rail button is the real `available` entry with the `check`
    glyph, `onOff` state, selected highlight and `scc.gui.terminal.available.tip`; the
    old `TerminalBar.reserved("available")` is gone. Texts are appended to
    `assets/scc_order/lang/en_US.lang` and `pt_BR.lang` with the 1.7.3 wording.
  - The client leaves out zero-stock entries that NEI hides through
    `codechicken.nei.api.ItemInfo.isHidden(ItemStack)` (reflection only after NEI is
    loaded): craftable rows in both craftable modes (including "Only with
    ingredients"), the recent row and the pinned row. Stored items always stay
    visible, including stored hidden pins. `NeiHidden` caches each answer per item and
    NEI state and asks again when NEI finishes loading/replaces its item list or when
    its config files or hidden-item rules change; when NEI is missing or its
    `isHidden` throws, nothing is left out. This filter is client display only:
    hidden items stay in the server availability set and remain usable as
    intermediate products for order planning (`HiddenIntermediateTest`).

### 2.2 Rules the new planner had and the old checker lacked

The planner was rewritten after the availability pass was first written. These are the
rules the old checker copy did not have; they now decide both planning and availability
because every non-trivial candidate (and every NO) is confirmed by `CraftPlanner.plan`:

1. **Exact fallback search (`improveWithExactSearch`)**: after the bounded recursive
   pass, the planner runs a small exact state search over plain recipes (`16` item
   keys, `48` recipes, `6` slots, `64` stock, `64` produced, `16` crafts per step,
   `8000` states, `16` amount) that can mix several recipes for one item and protect
   scarce shared stock. It can turn a recursive plan with missing materials into a
   possible plan. The checker confirms through `CraftPlanner.plan`, which invokes the
   same method, so a NO is decided by the planner's complete rules, not by the greedy
   fast recursion alone.
2. **Recipe and outcome choice (`Quality`)**: the planner evaluates every recipe for a
   key and every tool group / filled-container / plain-template outcome, preferring
   possible plans, no path loop, no unpack detour, fewer missing materials, less
   material taken, fewer crafts and fewer steps. The old checker returned the first
   successful recipe/outcome; with scarce shared stock a locally valid first choice
   could block a later ingredient and report a false NO.
3. **Tool templates without NBT**: `ToolLogic.describe` treats a recipe-only template
   whose container callback returns null as a placeholder, not as a one-use tool
   (`describeKnown` is used only for concrete held/produced stacks). The planner
   discovers concrete tool groups from matching stock/produced stacks and from recipe
   outputs matching the template, with a holdable-stack fallback. The old checker
   treated the placeholder as a plain ingredient or a missing item.
4. **Discovery of craftable and stocked tool variants**: `discoverToolGroups` combines
   `matchingPoolStacks` and `recipesMatchingOutput` (`RecipeSource.patternMatches`,
   NBT optional, damage exact or wildcard) to find real tool outputs and stock
   variants for an ore-dictionary placeholder. Machine kept-tool slots use the same
   discovery (`representativeToolKey`) and can craft the tool; the old checker only
   checked concrete slot templates and skipped machine recipes whose tool was not
   already available.
5. **`WearMode.REUSABLE`**: a kept tool whose container callback returns itself
   unchanged has unlimited uses, is returned unchanged and costs no wear. The old copy
   simulated uses one by one and could not combine this with discovered or batch
   tool options.
6. **Batch tool crafting**: `obtainTools` computes `ceilDiv(remaining, usesPerTool)`
   and ensures all needed tool copies in one call; `consumeSelectedBlock` advances
   lifetime in blocks with arithmetic instead of one container call per use. Recipes
   that output several tools are handled without crafting one tool at a time from an
   unholdable placeholder key.
7. **Wildcard damage**: a template with `OreDictionary.WILDCARD_VALUE` matches any
   damage value, both as a plain ingredient and as a tool; the index stores such
   templates (and damage-wear tools) in an any-damage bucket and the planner discovers
   crafted/stocked variants of the wildcard pattern. The old checker's damage-0 probe
   missed a craftable variant with another damage value.
8. **Packed/unpacked loops**: the active-path cycle check, self-consuming seed rule
   with positive net gain and `soleInputKey`/`isUnpackDetour` quality stop compressed
   block ↔ item loops from bootstrapping or from being reported as a smaller missing
   item; the least-fixed-point cheap closure likewise propagates stock through a loop
   but cannot create items from nothing.
9. **Cancellation**: the planner checks a `BooleanSupplier` inside recipe loops,
   `supplyIngredient`, `supplyPlainItems`, the exact fallback and tool loops, throwing
   `CancellationException`. The checker passes `CancelCheck`, wall-clock deadline and
   interrupt state into the same check through `PassCancel`, and paces every cheap
   closure loop/slot visit through `CheapGuard`; cancellation returns LIMIT/aborted and
   never a false YES.
10. **Cheap-closure completeness checks**: the closure starts from stock, machine-held
    tools (only tool slots) and container remainders, and reaches tool outputs crafted
    from raw stock, stocked tool variants, wildcard-damage variants, fluid-container
    options and machine tool slots. Tests compare the whole `compute` set against the
    planner for tools without NBT, craftable/stocked/machine-held tools, reusable and
    wildcard tools, fluid containers in all `FluidOption` modes, packed/unpacked loops
    and scarce shared stock.

### 2.3 Search limits and agreement test

`AvailabilityCheckerTest.randomScenariosAgreeWithPlannerInBothDirections` runs 220
scenarios from seed `2026122701`; `randomScenariosAgreeWithPlannerForFiveOtherSeeds`
runs 220 scenarios for each of five further seeds. The generator now covers amounts and
repeated slots, ore-like alternatives, damage/NBT variants, tools without NBT and
crafted/stocked variants, `WearMode.REUSABLE`, wildcard damage, machine tool slots,
filled fluid containers with direct/consuming returns, fluid options, one-use tools,
mixed recipes sharing scarce stock, self-consuming machine recipes and two-item cycles.
Every recipe output is compared in both directions against
`CraftPlanner.plan(target, 1, stock, source, fluids, option, preferred=[],
seedStock=stock, machineTools)`:

- solver `YES` ⇔ planner possible with no missing items/fluids;
- `compute` set ⇔ planner set over the craftable output keys;
- any verdict `LIMIT` is counted and required to be zero in the random fixtures; the
  named limits under which a difference is allowed are `CraftPlanner.MAX_DEPTH = 64`,
  `CraftPlanner.MAX_STEPS = 4096`, `CraftPlanner.MAX_VISITED_NODES = 100000`, the
  availability pass's `BUDGET_NANOS = 750 ms` and its per-candidate same limits.
  Cancellation/tiny budget tests verify that an aborted pass publishes no false
  positives; search-limit and budget-expiry tests verify that unconfirmed items stay
  visible; the pass-cache test mutates stock and fluid snapshots and verifies stale
  verdicts are not reused. `AvailableServerTest` drives two players on one fake
  network through `playerOpenedTerminal`/`terminalPolled` and checks that they share
  one network state, that a stock change cancels the running token, and that closing
  the last terminal drops the state and cancels its token;
  `AvailableTest.availabilityPassWaitsAboutASecondBetweenSchedules` checks the 1 s
  rate-limit decision.

### 2.4 Measurements

`AvailabilityPerformanceTest` builds 60,000 recipes, 40,000 craftable outputs and 5,000
stored kinds (5,000 unreachable poison kinds; 1,000 direct outputs, 1,000 two-step
outputs, 2,000 reachable-looking outputs needing ten copies of a stored item with only
five in stock, the rest blocked by an unreachable ingredient, plus 20,000 extra blocked
recipes) and prints:

- **Index build (once per `RecipeCache`)**: 0.65–1.4 s across runs on the development
  machine (JUnit, shared with other agents' Gradle builds). This runs once on the
  worker thread, outside the per-pass wall-clock budget.
- **Cheap closure**: 194–495 ms cold, 104–239 ms warm; it leaves 4,000 of the 40,000
  craftable outputs as candidates (the 5,000 stored keys themselves are not craftable
  outputs in this fixture; 2,000 outputs fail the amount check and are confirmed NO by
  the planner rules, while the 2,000 possible outputs are quick-trivial YESes).
- **Exact checks**: 544–552 ms cold for the 4,000 candidates on the last two runs,
  with 2,000 NOs sent to `CraftPlanner.plan` (`confirmedNo=2000`,
  `plannerChecks=2000`, `cacheHits=0`); the whole cold pass took 778–788 ms. Stock,
  seed stock and held tools are reduced to the reachable item set before each planner
  confirmation, so the 5,000 stored kinds are not copied 2,000 times.
- **Warm pass with `AvailabilityChecker.Cache`**: the unchanged snapshot reuses all
  4,000 verdicts (`cacheHits=4000`, `checked=0`, `confirmedNo=0`, `plannerChecks=0`,
  exact 15–20 ms in cache bookkeeping), cheap closure 120–269 ms and total 136–290 ms
  — well below the 0.75 s target on the worker thread.
- The benchmark runs the pass through an `OrderWorker` (thread name exactly
  `Server thread`, as in production), never on the Minecraft server tick thread. The
  pass budget is 750 ms (`AvailabilityChecker.DEFAULT_BUDGET_NANOS`), so even a busy
  cold first pass publishes unconfirmed survivors visibly instead of dropping them,
  and the 1 s per-network schedule keeps a big stock from being recomputed more than
  about once a second.
- Run-to-run noise comes from other Gradle builds on the same computer; the warm
  run with the cache is the number that matters after the first pass has confirmed
  the snapshot's candidates.

## 3. Known limits / not tested in game

- The budget-expired pass keeps unconfirmed survivors visible but does not resume the
  same snapshot from where it stopped; it recomputes when the stock, open terminals or
  recipe cache change. The pass cache only reuses verdicts for the exact same graph
  parts, stock, fluids, option, seeds and machine tools.
- Machine recipe changes on an existing calculator (taught recipe edit) without a
  stock or topology change are picked up on the next stock/topology poll; the
  availability schedule does not continuously poll machines every second when nothing
  changed. A changed machine extra index is a new graph part and therefore starts a
  new cache generation.
 - The solver/planner agreement is tested headlessly with synthetic items/fluid
   containers/tools and no Minecraft bootstrap, and separate tests cover message codec,
   chunk delivery and preferences. No game or dedicated-server run was performed in
   this environment; actual terminal rendering, the check glyph, clicks and the in-game
   worker scheduling remain for the reviewer's game proof.
 - The NEI hidden-item filter is tested with test fakes of `ItemInfo`, `ItemList` and
   `NEIClientConfig`, with NEI missing/its class missing and with a throwing fake; a
   real NEI install in game was not run here.
