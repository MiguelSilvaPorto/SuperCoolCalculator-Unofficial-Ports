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
