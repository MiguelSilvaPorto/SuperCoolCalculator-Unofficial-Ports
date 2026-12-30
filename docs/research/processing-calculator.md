# Super Cool Calculator 1.7.3 — Processing Calculator (study)

Short reference for the 1.7.10 port. Paths are relative to
`fonte-1.7.3/de/scc/calculator/`; asset paths to `x/` (`assets/scc`, `data/scc`).
`File.java:line` cites the decompiled 1.7.3 source. 1.7.3 runs on Minecraft 1.21.1;
`GUESS` marks an inference not proven from source or assets. No game was started for this note.

## 1. Block, six tiers, panel

- Six full blocks: `processing_calculator` (Basic) and `processing_calculator_<id>` for
  `red_dwarf`, `yellow_star`, `blue_giant`, `neutron_star`, `singularity`
  (`network/SccRegistry.java:752`, `SccRegistry.java:759`; tiers
  `network/SccTier.java:9-14`). Six matching panels `wall_processing_calculator[_<id>]`
  (`SccRegistry.java:756`, `757`, `760`).
- The block is a plain device (`deviceProps()`: hardness 2.0, resistance 6.0, metal sound),
  with facing plus `ACTIVE` state (`network/ProcessingCalculatorBlock.java:27`, `72`).
  Placing faces the clicked block: `FACING = clickedFace.getOpposite`
  (`ProcessingCalculatorBlock.java:72-74`). Right-click opens `ProcessorConfigMenu`
  (`ProcessingCalculatorBlock.java:86`); it also outputs a comparator/redstone signal
  (`isSignalSource`, `getSignal`, `ProcessingCalculatorBlock.java:113-119`).
- The modern block entity is `CustomProcessingCalculatorBlockEntity` for all six tiers
  (`network/ProcessingCalculatorBlock.java:77-79`; `SccRegistry.java:1012-1015`), built
  for both full blocks and panels (`SccRegistry.java:1012-1015`). Panels are cable parts
  (`network/WallProcessingCalculatorBlock.java:24`, `47-48`) and behave like the full block
  with the same entity/settings.
- Recipe: shaped `IRI / RCR / III` with iron ingot, redstone and comparator
  (`x/data/scc/recipe/processing_calculator.json`). Panel conversion is shapeless
  `x/data/scc/recipe/wall_processing_calculator.json` and the reverse
  `processing_calculator_from_wall.json` (per tier too). Higher tiers are Star Forge recipes
  (`processing_calculator_<tier>.json`): Red Dwarf = Basic + 2 red dwarf ember, 20,000 energy;
  Yellow Star = Red Dwarf + 2 sun core, 80,000; Blue Giant = Yellow Star + 2 blue plasma,
  320,000; Neutron Star = Blue Giant + 2 neutronium, 1,280,000, event `supernova`;
  Singularity = Neutron Star + 4 dark matter, 5,120,000, event `collapse`.
  Walls mirror the same recipes (`wall_processing_calculator_<tier>.json`).

## 2. What it does and how a recipe is taught

- A calculator faces one machine/block in front (`facing()` and `machinePos()` in
  `network/ProcessingCalculatorBlockEntity.java:479-485`). It identifies the machine from
  the block's own id (`detect()`, `ProcessingCalculatorBlockEntity.java:619`), sends the
  ingredients into that machine (items, fluids; sides when routed), waits for the result,
  pulls the result back into the network and returns leftovers
  (`docs/research/machine-crafting.md` §1).
- **Automatic recipes**: the client recipe viewer changes every machine recipe into a plan
  step (`calc/ViewerRecipeSource.java`, `calc/RecipeBook.java`, `client/screen/CraftSim.java`);
  the server receives a finished plan containing step `recipeId`, machine `typeId`/category,
  inputs, fluids, output and count (`network/CraftStep.java`, `network/CraftJob.java`). The
  server itself does not read a recipe registry for planning. The plan is kept on the job and
  checked against the machine in front (`CraftJob.machinesFor`, `CraftJob.verify`).
- **Player-taught recipes** (own recipes): the Pattern Module unlocks tab 3 "Own recipes" in
  the calculator window (`ProcessorConfigScreen.wantedTabs`, `ProcessorConfigScreen.java:230`,
  `292`, `309`). The player writes a recipe in `CustomRecipeMenu`/`CustomRecipeScreen`
  (`CustomRecipeScreen.java:31`): up to 18 item ingredients in two pages of 9, each marked used
  up or "stays in the machine" (`CustomRecipe.In(item, count, consumed)`,
  `network/CustomRecipe.java:307`), two fluid ingredients, one main output and three
  by-products (`CustomRecipe.java:18`, `711`), optional reversed insertion, flow/targets/waves
  and redstone options. Saving stores it in the calculator slot (`setRecipe`,
  `CustomProcessingCalculatorBlockEntity.java:88-90`); usable recipes are sent to the planner
  in `customCategory \t recipeId \t encode` lines (`appendPlannerLines`,
  `CustomProcessingCalculatorBlockEntity.java:116`) and become `scc:custom/<uuid>/<slot>/<rev>`
  recipes in `CustomRecipeBook` on the client. Calculators with the Pattern Module in front of
  the same machine type share one book unless switched to Own (`sharesBook`, `mirror`,
  `mergeBooks`; `custom-recipes.md` §4). Rules of the custom editor are in
  `docs/research/custom-recipes.md`.
- **Kept ingredients**: a "stays in the machine" ingredient is never consumed (a press, mould,
  shape, circuit); the planner sends it once and uses the one already in the machine
  (`RecipeUtil.keptBy`; `docs/research/machine-crafting.md` §1.3). This is the mechanism behind
  the fixes for reports #180 and #182.
- The export/import of results and leftovers goes through the calculator's handler on the
  facing side, with `autoPull` on by default (`ProcessingCalculatorBlockEntity.java:104`;
  `collectsResults`, `pullResults`, `pullExpected`, `pullFrom`).

## 3. Recipe slots per tier

`CustomProcessingCalculatorBlockEntity.slotsFor(SccTier)` (`CustomProcessingCalculatorBlockEntity.java:44-45`):
`SINGULARITY ? 30 : 3 * (ordinal + 1)`. Tier order is `SccTier` (`network/SccTier.java:9-14`).

| Tier | `ordinal` | Custom recipe slots |
|---|---:|---:|
| Basic | 0 | 3 |
| Red Dwarf | 1 | 6 |
| Yellow Star | 2 | 9 |
| Blue Giant | 3 | 12 |
| Neutron Star | 4 | 15 |
| Singularity | 5 | 30 |

The backing arrays always hold 30 recipes/revisions (`CustomProcessingCalculatorBlockEntity.java:35-37`);
`slots()` clamps to 30 and gates every recipe feature (`CustomProcessingCalculatorBlockEntity.java:74-90`,
`116-121`). Recipes above a lower tier stay in NBT and reappear after upgrading
(`loadAdditional`, `CustomProcessingCalculatorBlockEntity.java:818-819`).

## 4. Speed, batch, energy and sides

- **Tier speed/limits** (`network/SccTier.java:9-14`):

  | Tier | `ticksPerOperation` | `parallelJobs` | `energyRate` FE/t | `rangeBonus` |
  |---|---:|---:|---:|---:|
  | Basic | 40 | 1 | 1,000 | 0 |
  | Red Dwarf | 20 | 2 | 8,000 | 16 |
  | Yellow Star | 10 | 4 | 64,000 | 32 |
  | Blue Giant | 5 | 8 | 512,000 | 64 |
  | Neutron Star | 2 | 16 | 0 (unlimited) | 128 |
  | Singularity | 1 | 64 | 0 (unlimited) | 256 |

  The calculator's server cooldown is `max(1, round(tier.ticksPerOperation / 10 / jobSpeed))`
  ticks, forced to 1 tick while `awaitingResult` (`ProcessingCalculatorBlockEntity.java:4434-4439`);
  it does not speed up the machine itself. `parallelJobs` is used by calculation crafters; the
  Processing Calculator's own pace is the cooldown above.
- **Batch**: default 1, min 1, max 4096 (`ProcessingCalculatorBlockEntity.java:111-112`,
  `2480-2481`). Priority is -64..64 (`ProcessingCalculatorBlockEntity.java:170-171`,
  `1072-1074`). Order timeout is stored in ticks, default 0 = use server/default
  (`ProcessingCalculatorBlockEntity.java:148`, `448-468`).
- **Energy upkeep**: a Processing Calculator costs 100 hundredths of FE/t (1 FE/t) per tick,
  scaled by tier: Basic ×1, Red Dwarf ×3/2, Yellow Star ×2, Blue Giant ×3, Neutron Star ×4,
  Singularity ×6 (`network/SccPower.java:17`, `38-40`, `79-89`). With any module installed it
  costs 150 hundredths scaled instead (`SccPower.java:18`, `38-40`, `100`). Cost is multiplied
  by the server `powerFactor` / 100 (`SccPower.costOf`, `SccPower.java:119-125`). The Supply
  Module's FE push uses `tier.energyRate()` (0 = unlimited) (`SccTier.java:82-84`,
  `ProcessingCalculatorBlockEntity.java:4747` region, `tickEnergyFuel`); fluid/item fuel keeps
  `fuelKeep` (default 8, 1..64) and `fuelFluidKeep` (default 1000 mB, 250..64000)
  (`ProcessingCalculatorBlockEntity.java:121-126`, `136-138`, `2580-2598`).
- **Sides**: the block's facing points into the machine; the calculator uses the opposite face
  of the machine by default (`machinePos()`, `handler()`). With the Routing Module the player
  sets item/fluid/chemical sides from a cube: `SideModes.AUTO=0, IN=1, OUT=2, BOTH=3, FUEL=4,
  OFF=5` (`network/SideModes.java:12-17`), per kind and per face; the Advanced entity also
  keeps input/output/fuel masks (`network/AdvancedProcessingCalculatorBlockEntity.java:37-42`,
  `modeOf`/`setMode`). Routing adds up to 16 ports within 16 blocks
  (`AdvancedProcessingCalculatorBlockEntity.java:48-49`) and spread modes FIRST/ROUND/EVEN
  (`AdvancedProcessingCalculatorBlockEntity.java:59-61`). Custom recipes add per-ingredient
  destinations, waves and redstone start/collect options (`network/CustomRecipe.java`,
  `network/CustomRouting.java`).
- **Status**: window status keys `scc.gui.proc.status.ready`, `.noaccess`, `.handonly`,
  `.station` (`client/screen/ProcessorConfigScreen.java:2259-2263`); waiting while
  `awaitingResult` (`ProcessorConfigScreen.java:2253-2258`). Jade shows Working or Idle with a
  reason: assigned, free, handonly, nofuel, noinventory, nomachine, offline, waiting
  (`x/assets/scc/lang/en_us.json` keys `scc.jade.proc.working`, `scc.jade.proc.idle`,
  `scc.jade.proc.reason.*`, `scc.jade.proc.reserved`, lines 4548-4565). The block state
  `ACTIVE` is set while it works (`setWorking`, `ProcessingCalculatorBlock.java:27`); redstone
  output comes from `redstonePower()` (`ProcessingCalculatorBlockEntity.java:1631`).
- **Defaults/switches** (`ProcessingCalculatorBlockEntity.java:104-172`): `autoPull = true`,
  `autoDrain = false`, `lockMode = OFF` (RESULT/EMPTY/REDSTONE choices,
  `ProcessingCalculatorBlockEntity.java:5497-5500`), `reverseInsert = false`, batch 1,
  priority 0, fuel 8 / 1000 mB, modules 0; module bits Routing 1, Supply 2, Pattern 4, all 7
  (`ProcessingCalculatorBlockEntity.java:128-131`).

## 5. Advanced / Custom Processing Calculator (old blocks, only the extras)

Before 1.4.0 these were separate blocks (each six tiers plus panels); today they are converted
to a Processing Calculator with modules (`LegacyCalculators`, lang `scc.tip.*_processing_calculator`).

- **Advanced Processing Calculator**: adds per-face routing of items (in/out/both/fuel/off),
  ports and resource side configuration for fluids/chemicals, spread modes, and the Supply
  Module's fuel/FE options. Sources: `network/AdvancedProcessingCalculatorBlockEntity.java:36-61`,
  `SideModes.java:12-17`.
- **Custom Processing Calculator**: everything Advanced does plus the Custom Pattern book:
  player-written recipes in the tier's slots, kept/non-consumed ingredients, fluid inputs,
  main + up to 3 byproducts, chance, reversed insertion, flow targets/waves/redstone, shared or
  own book, and a switch to also keep using found machine recipes. Sources:
  `network/CustomProcessingCalculatorBlockEntity.java:31-45`, `network/CustomRecipe.java:18`,
  `network/ProcessorModules.java`, `client/screen/CustomRecipeScreen.java`.

## 6. 1.7.10 port notes (own-recipes worktree)

The port keeps the 1.7.3 behaviour where the claimed surface exists in this branch, and records
the differences instead of pretending the missing 1.7.3 APIs exist:

- **Own recipes** are stored in the calculator's `RecipeBook` (3/6/9/12/15/30 visible slots by
  tier; all 30 are kept through tier upgrades). The editor uses 18 item slots over two pages
  (used up / stays in the machine), two fluid ingredients, one main item output and up to three
  item by-products. By-product chance is a 1.7.10 port extension (0..10000 basis points; the
  1.7.3 model has no chance field), collected when the item appears and never promised to the
  planner. Unresolved items/fluids from a removed mod stay as raw pending NBT and reappear when
  the mod returns. Server validation (`CustomRecipeValidator`, `CustomRecipeMessage`) clamps and
  rewrites forged payloads before storing.
- **Modules** are real items (`pattern_module`, `routing_module`, `supply_module`, stack 16)
  crafted at the crafting table; the main window shows module slots and only shows a tab when
  its module is installed. Routing edits item/fluid side modes per face (automatic, input,
  output, both, fuel for items, off) and applies them to the block in front. Supply keeps a
  machine's fuel slot stocked and tops up an existing fluid fuel tank while a task is active;
  it does no work while the calculator is idle.
- **Wall form**: `wall_processing_calculator` and its five tier suffixes are thin panel blocks
  with their own tile-entity family, six shapeless full<->wall conversion recipes, the same
  tile entity/settings/network group and the `scc_processing.tip.wall_processing_calculator`
  tooltip. 1.7.10 has no cable-bus panel parts in this port, so the wall form is a standalone
  block, not a cable part.
- **GregTech multiblocks** are driven as one machine through reflection behind the optional GT
  guard (`GregTechMultiTarget`, `HatchlessMultiblockTarget`, `MultiblockStructure`; study in
  `docs/research/multiblocks.md`). A calculator facing the controller or any hatch/bus resolves
  the single shared structure (shared/orphan hatches are refused, never treated as a chest).
  Normal machines place all items in one fitting input bus (tools/circuits first, each fluid in
  its own hatch); ordered assembly lines keep raw slot order, equal slots separate, each
  alternative's own count, and require the exact recipe in a data stick/controller slot or data
  access hatch; hatchless GT bricked blast furnace/coke oven and Railcraft coke oven/blast furnace
  use controller slots, tanks and the blast furnace fuel slot. Outputs are read from every
  usable output bus/hatch (main output, chance byproducts, fluid outputs); ME/void/crafting
  hatches are ignored and reported. Probing the structure checks formed/disabled/maintenance/
  energy hatch (including exotic), cleanroom (`-200`), coil heat, voltage, mode and all input/
  output capacity before moving anything; real placement is all-or-nothing with rollback and
  an exact per-part ledger persisted in engine NBT. The programmed circuit and other tools are
  kept according to the Lock setting, never consumed, and ghost circuit and machine mode are
  restored on release/cancel. A Repeat button repeats the same recipe up to the machine's real
  parallel (`getTrueParallel`/`getMaxParallelRecipes`) in one round (default off: one run).
- **Refusals and the window**: before an order is accepted, `MachineTarget.refusal(recipe)`
  checks the multiblock (present, formed, enabled, maintenance, mode, cleanroom, heat, voltage,
  energy hatch, ordered data stick/data hatch, input bus/hatch room/filter and combined output
  room). `ProcessingEngine` also checks it when picking a machine, so an order that becomes
  impossible fails without consuming ingredients. The window shows `FAILED_IMPOSSIBLE` with the
  localized reason (new refusal keys live in both `en_US.lang` and `pt_BR.lang`); hover the
  status line to see a long reason in full. The always-visible Info tab shows the controller
  block, structure state and every resolved part with role, number, coordinates and flags
  (wheel to scroll). Looking at a bus/hatch/controller with a Processing Calculator item or
  Network Tool shows its role/number in a crosshair HUD via a throttled server probe.
  `ProcessingOrderJob` fails with the same reason instead of waiting.
- **Resource safety**: pending returned items, returned fluid, placed fluid, tools, ghost/mode
  restoration and the exact per-part structured ledger are saved in engine NBT
  (`ProcessingEngine.writeToNBT`), flushed on restart/reload and reconciled with what remains in
  each bus/hatch. A broken formed structure or unloaded chunk pauses the order without losing
  loaded inputs and resumes when repaired/reloaded; cancelling while unloaded waits with the
  ledger intact and returns exact items/fluids after reload. When the controller is destroyed the
  order ends and what lies in buses and hatches that still stand is taken back once; the content
  of a destroyed bus was dropped with its block and is not returned. Fuel top-up and each engine transfer move only amounts the destination accepted. The
  calculator never touches machine EU.

### 6.1 Impossible or unsupported parts (what the player sees)

- **Impossible multiblock setups** are refused with a reason in the window (and never consume
  inputs): controller missing, structure not formed, machine disabled, maintenance incomplete,
  no input bus when items/tools are needed, no output bus, no input hatch for fluid inputs, no
  output hatch for fluid outputs, no energy hatch, output bus full or output hatch full.
- **GT recipe shapes that are skipped by the converter** (they are not offered as plans and so
  cannot be ordered): recipes with no deterministic item main output (including fluid-only or
  chance-only outputs), alternative fluid inputs (`mAltFluidInputs`), chancy fluid inputs,
  disabled/hidden/fake recipes, amounts above the 1,000,000 mB recipe limit, and low-gravity
  special values `-100`/`-300`. Cleanroom `-200` recipes are converted and refused unless a
  valid cleanroom is attached; positive special values are checked as coil heat minimums.
- **Not provided**: the calculator does not generate its own GT hatch or replace GT's structure
  validation (see `docs/research/multiblocks.md` §8), does not supply EU itself (it checks
  voltage and stored power and relies on GT's own energy hatches/cables to run the recipe),
  does not emulate ME/void/crafting input or output hatches (they are ignored and reported
  instead of being fed), does not prevent external players/AE2 from sharing the same
  buses/hatches (input separation/recipe lock are not toggled), and does not separate
  single-block GT fluid-output tanks. Chance fluid collection beyond the expected amount is
  still best-effort. The engine waits for the GT machine's own progress; it does not
  reimplement GT recipe matching or parallel processing.
- **Single-block / other machines**: beside the GT multiblock adapter, `GregTechMachineTarget`
  keeps the existing single-block slot layout (special slot, circuit slot, input/output
  slots); custom recipes on GT machines still rely on the machine's own recipe map to consume
  the inserted items. The port's own recipes never invent missing outputs.
- **NEI interaction** uses a reflective bridge (`NeiCustomRecipeBridge`) because the NEI API is
  not a test dependency; the drag/overlay path is untested without NEI in a dev client.
