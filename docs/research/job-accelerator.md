# Job Accelerator (SCC 1.7.3 → 1.7.10/GTNH port)

Research and implementation note for the Job Accelerator of Super Cool Calculator 1.7.3
(MIT, XxRonaldxX), ported to Minecraft 1.7.10 Forge / GregTech: New Horizons 2.9.3 in this
repository. The original is read-only in `scratchpad/scc/fonte-1.7.3` and
`scratchpad/scc/x`; the 1.7.10 port lives in
`versions/1.7.10/src/main/java/io/github/miguelsilvaporto/sccport/accelerator`.

## 1. Original files studied

- `network/JobAcceleratorBlock.java`: block without a window; shape `BODY = 3..13` cube unioned
  with cable arms in every connected direction; `ACTIVE` block state; `panelProps()`
  (2.0 hardness, 6.0 resistance, metal sound, no occlusion); no light level property; cable
  links updated by `CableLinks`; drops itself through the loot table (with custom name).
- `network/JobAcceleratorBlockEntity.java`: server tick only; every 20 game ticks staggered by
  `(gameTime + pos.asLong()) % 20`, checks `network().accelerators() > 0` and whether any
  terminal on the network has a non-empty `activeJobs()`; calls `setWorking(working, 20)`.
  `NetworkBlockEntity.setWorking(true, 20)` sets glow 25; false decays glow by 20; active
  block state follows glow > 0. No redstone check, no window, no items, no fluids, no saved
  state besides the block state and generic network block data (facade/label).
- `network/NetworkView.java`: `MAX_ACCELERATORS = 8`, `ACCELERATOR_PERCENT = 25`,
  `accelerators` counter filled by `add(JobAcceleratorBlockEntity)` and capped at 8;
  `accelerators()` returns 0 when `offline` (no controller / no power / power off rules of
  `NetworkScanner.checkPower`) or when group `accelerators` is shed;
  `jobSpeed() = 1.0 + accelerators * 25 / 100.0` (1.0..3.0);
  `jobSpeedPercent() = accelerators * 25` (0..200).
- `network/SccPower.java`: `rawCost(JobAcceleratorBlockEntity) = 500` hundredths of FE/t
  (5 FE/t); scaled by `powerFactor / 100` in `costOf`.
- `network/SccPowerGrid.java`: power group `accelerators`, sheddable rank 50, colour
  `-6625537` (`0xFF9AE6FF`); group shedding could disable acceleration when power is short.
- `network/CraftJob.java#branchLimit`: `parallelSteps` server setting (default 8, clamped
  0..32); if `parallelSteps <= 0` no branches are made (one step after another); otherwise
  branch limit `min(32, parallelSteps + 2 * max(0, network.accelerators()))`. Branches are
  separate local `CraftJob`s for independent later steps that already have stock; the main
  job runs one step. So each accelerator adds 2 independent steps of an order.
- `network/CalculationCrafterBlockEntity.java#serverTick`: if busy and power group `crafters`
  is powered, `pace += network.jobSpeed() / max(1, speed())`, capped at 64; `rounds = (int) pace`,
  `budget = capacity() * rounds`. `capacity = max(1, tier.parallelJobs)`,
  `speed = max(1, tier.ticksPerOperation)`; Singularity instant crafts are separate.
- `network/ProcessingCalculatorBlockEntity.java#serverTick`: `cooldown =
  max(1, round(tier.ticksPerOperation / 10.0 / network.jobSpeed()))`, or 1 while
  `awaitingResult`; power group `machines` check (20-tick wait when unpowered). The machine in
  front keeps its own process time; only the calculator's insert/collect cycle speeds up.
- `network/ChiselCalculatorBlockEntity.java#tick`: `pace += 0.8 * network.jobSpeed()`; that
  calculator does not exist in this port (no Chisel/Rechiseled calculator package), so nothing
  to map.
- `network/SccOrderCommand.java#eta`: divides estimated ticks by `max(1, network.jobSpeed())`.
  The port's ETA code (`ProcessingOrderJob.updateEta`) does not have this job-speed divisor;
  the port's order ETA shows the machines' own work only. Documented as a known difference.
- `network/JobDetails.java#speedOf`: reads any terminal's `jobSpeedPercent` for the job window;
  `TerminalBlockEntity` saves/syncs `jobspeed`. The port has no terminal job-speed field; its
  job window has no speed line. Not required for the block's effects.
- `client/SccClientSetup.java`: registers `CableFacadeRenderer` for the accelerator block
  entity; in 1.7.10 the port has no facade system on the accelerator, so its renderer is the
  block model renderer and facades are not applied to it (see §5).
- `compat/jade/NewBlocksProvider.java`: Jade shows `n` (accelerators on network) and `speed`
  (job speed percent). The port has no Jade integration; Network Tool/guide and controller
  panel cover the same information in 1.7.10.
- `client/guide/Guide.java`: automation chapter item entry for the Job Accelerator and guide
  text `scc.guide.automation.accel`; guide power table row `Job Accelerator 5.0` FE/t; cell
  `scc.guide.cell.job_accelerator`. Ported text is in `scc_guide/lang`.
- Recipe `data/scc/recipe/job_accelerator.json`: shaped `IQI / QCQ / IQI`, I =
  `minecraft:iron_ingot` ×4, Q = `minecraft:quartz` ×4, C = `scc:calculation_crafter` ×1,
  result `scc:job_accelerator` ×1. 1.7.10 has no quartz item difference (`Items.quartz`), and
  the port's calculation crafter is `scc_crafters:calculation_crafter` (recipe table label
  keeps the original `scc:calculation_crafter` label). `minecraft:iron_ingot` is
  `Items.iron_ingot`.
- Assets: `assets/scc/blockstates/job_accelerator.json` (multipart: active true/false model plus
  `cable_port_3` on each connected side), `models/block/job_accelerator.json` and
  `job_accelerator_active.json` (13 boxes in 0..16 pixels; side/top/bottom textures; body from
  4..12 inside frame 3..13), `models/item/job_accelerator.json` (parent block model),
  `textures/block/job_accelerator.png` (16×16), `job_accelerator_active.png` (16×128, 8-frame
  animation, frametime 3, interpolate true), `job_accelerator_top.png`,
  `job_accelerator_top_active.png` (16×128, same animation), `job_accelerator_bottom.png`.
  `cable_port_3.json` uses `cable` and `cable_port` textures with explicit UVs; the port
  already had `cable_port.png`.
- Sounds: none specific to the accelerator in 1.7.3; only the block material's metal place/
  break/step sounds. No custom sound was invented.
- Advancement `data/scc/advancement/big_job.json` uses the job accelerator as icon; the
  1.7.10 port has no advancement system (documented gap).
- No window, no GUI, no container, no key binding, no network packet, no item form other than
  the block item. No messages/chat texts exist in 1.7.3 for this block; the only texts are the
  block name, item tooltip, guide text, Jade lines, power group label and recipe.
- Server setting `parallelSteps` (`SccServerConfig`, default 8, range 0..32): "Independent
  steps of one order that run at the same time as their own orders; every Job Accelerator adds
  2 (0 = one step after another)." Ported to `ControllerConfig.parallelSteps` and `/scc
  parallelSteps`.

## 2. What exists in this port already (git grep) and what was built on

`git grep` in the 1.7.10 tree showed no accelerator block/tile/item and no `jobSpeed` /
`accelerators` usage, but several matching systems existed:

- `NetworkScanner`/`NetworkView`/`NetworkCache` scan loaded cable nodes, record every loaded
  site, follow wireless links and drop cached topology on block changes. The port's
  `NetworkView` does not store counts of block types; the accelerator package counts
  `TileEntityJobAccelerator` over `view.sites()` (never loading chunks) with a per-view cache
  keyed by a topology revision, capped at 8. This works on joined cable/wireless networks and
  on sites in more than one `World` when a view contains them (real cross-dimension scanning
  is a separate limitation of `NetworkScanner`, see §5).
- `NetworkBlocks.isNetworkBlock` is the single list of cable-connected blocks; the accelerator
  was added there so cables connect to it and `CableWiring.armMaskForRender` draws its ports.
- `BlockRedstoneEmitter.MODEL_BOXES` is already the exact 13-box geometry of the original
  Job Accelerator model (both use `3..13` frame plus `4..12` core). Reusing it avoids a second
  copy of the box table. The new renderer uses `BlockModelRenderer` (the same box/UV helper
  as the emitter, toggle bus and distributor) and the existing `cable_port.png` texture.
- `PartsBlockRenderer` / `BlockModelRenderer` / `CableWiring` provided the port box/UV and
  connection rules; `ItemPartsBlock` provided wrapped tooltips; `SettingsBlockContainer`
  provided block drops and placement handling; `ForgeCrafting`/`ForgeIngredient` provided the
  standard 1.7.10 shaped recipe registration (recognised by NEI, as `nei-pages.md` requires).
- `TileEntityCalculationCrafter.tickJobs` already had `pace += 1.0 / speed()` and cap 64; it
  was changed to `pace += jobSpeed / speed()` and got a 4-argument overload for tests.
- `TileEntityProcessingCalculator.cooldownTicks` already had `max(1, (ticks+5)/10)` and
  WAITING_OUTPUT fast path; it now uses the original
  `max(1, round(ticks / 10.0 / jobSpeed))` (identical at speed 1.0).
- `ProcessingOrderJob` already runs several independent steps of one order at the same time
  (multiple `MachineUse`s across steps/machines). Its `scheduleMachines` now limits distinct
  simultaneously active steps to `JobAccelerators.parallelSteps(parallelSteps, accelerators)`:
  default 8, +2 per effective accelerator, capped 32, and 1 when the setting is 0. This is
  the clear single method for the "+2 steps per accelerator" rule.
- `ControllerConfig`/`ControllerCommandLogic`/`SccHelp`/`ControllerConfigFile` already carry
  `/scc` server settings; `parallelSteps` was added there (default 8, range 0..32, file key
  `parallelSteps`, help key `scc.help.setting.parallelSteps`).
- `ControllerHooks.rawCost` / `ControllerJoin.LiveTierAccess.rawCost` compute block upkeep and
  `TileEntityCalculatorController.recount` groups costs; the accelerator was added with raw
  cost 500 (5 FE/t) and power group `accelerators`. `ControllerText.groupName` and
  `GuiCalculatorController.groupColour` know the group (original colour `0xFF9AE6FF`).
  `ControllerEnergy.costOf(500, 100) = 500`, and the controller bill charges it every second
  as 5 FE/t. Power shedding (`PowerLedger.shed`) is not implemented in this port; offline
  controller power is the available "no energy" state and returns effective count 0.
- `SccTab.ORDER` has the original creative tab order; `job_accelerator` sits after `toggle_bus`
  and before `constructor`, matching the original registry order (`TOGGLE_BUS`,
  `JOB_ACCELERATOR`, `OBSERVATORY`, `WORMHOLE_GATE`, `CONSTRUCTOR`; unported Observatory and
  Wormhole Gate are absent).
- `NeiRecipePagesTest` checks every SccTab name has a way and that all crafting recipes are
  standard `ShapedRecipes`/`ShapedOreRecipe` etc.; the accelerator recipe is in
  `AcceleratorRecipes` and included in that coverage check (no custom `IRecipe`; vanilla
  NEI crafting handler displays it).
- `TranslationTest`, `GuideContentTest` and the fixture scans (`WrenchAllBlocksTest`,
  `BlockSettingsRoundTripTest`) were updated for the new block/item/recipe rather than
  weakened.

## 3. Numbers and rules, original and port

| Rule | Original 1.7.3 | 1.7.10 port |
|---|---|---|
| Max counted accelerators per network | 8 | 8 (`JobAccelerators.MAX_ACCELERATORS`) |
| Speed each | +25 % | +25 % (`PERCENT_EACH`) |
| Speed range | ×1.0 .. ×3.0, +0..+200 % | same (`jobSpeed(int)`, `speedPercent(int)`) |
| Upkeep | 500 hundredths FE/t = 5 FE/t | `RAW_COST_HUNDREDTHS = 500` = 5 FE/t |
| Power group | `accelerators`, sheddable rank 50, colour `-6625537` | group `accelerators`, colour `0xFF9AE6FF`; rank/shedding not present in port power system |
| Independent steps | `min(32, parallelSteps + 2*accelerators)`, 0 disables branches | `JobAccelerators.parallelSteps(configured, placed)`; 0 = one step after another (1 active step), +2 per accelerator, cap 32 |
| Calculation Crafter speed | `pace += jobSpeed / max(1, speed)`, cap 64 | same (`TileEntityCalculationCrafter.tickJobs`) |
| Processing Calculator cooldown | `max(1, round(ticksPerOperation / 10.0 / jobSpeed))`, 1 while awaiting result | same (`TileEntityProcessingCalculator.cooldownTicks`; WAITING_OUTPUT = 1) |
| Machine in front | keeps its own process speed | untouched; only calculator polling/insert/collect speeds up |
| Glow while a job runs | active block state + animated active texture; glow 25 ticks, checked every 20 ticks | active metadata bit + animated active textures + light 7; glow 25, checked every 20 ticks staggered |
| No power / offline | `NetworkView.accelerators()` 0 => no speed, no glow; no error | `JobAccelerators.activeCount()` 0 when offline => ×1.0, no speed/steps/glow; no error |
| Redstone | none; accelerator ignores redstone | none; block has no redstone code and ignores signals |
| Window / GUI | none | none |
| Capacity / stored contents | none | none |

## 4. Texts

Original `en_us.json` and `pt_br.json` texts for the accelerator (copied into the port's
`scc_unofficial/lang` and `scc_guide/lang` where relevant):

- `block.scc.job_accelerator` → port `tile.job_accelerator.name`: `Job Accelerator` /
  `Acelerador de Tarefas`.
- `scc.tip.job_accelerator`: full original English and Portuguese tooltip (25 % faster, up to
  8, +200 %, 5 FE/t, lights while a job runs, 2 more independent steps).
- `scc.guide.automation.accel`: full original English and Portuguese guide paragraph, placed in
  the manual's Automation chapter next to the block/recipe.
- `scc.power.group.accelerators`: `Job Accelerators` / `Aceleradores de Tarefas` in the
  controller power breakdown.
- `scc.help.setting.parallelSteps`: original setting help sentence (English) and its
  Portuguese translation.
- `scc.guide.cell.job_accelerator` exists in 1.7.3 as a table cell; the port guide has no
  accelerator table, so the name is carried by `tile.job_accelerator.name` and the chapter text.
- No original messages exist for this block. No sound texts exist.

## 5. What cannot exist in 1.7.10 / GTNH and what takes its place

- **NeoForge block state properties / waterlogging / facades**: 1.7.10 has metadata, not
  block states; the active flag is metadata bit 0. Waterlogging does not exist (block is dry).
  The port's facade system (`FacadeItem`) applies to cables/network parts in existing blocks;
  the Job Accelerator is rendered by its own ISBRH and has no facade rendering (original had
  `FacadeFaces`); documented difference.
- **MapCodec / deferred registry / BlockEntityType**: replaced by Forge 1.7.10
  `GameRegistry.registerBlock`, `GameRegistry.registerTileEntity`, `TileEntity` and
  `ISimpleBlockRenderingHandler`.
- **`.mcmeta` animation**: 1.7.10 supports animated `.mcmeta` atlases (the port already uses
  them for active textures); the two active textures are copied with their `.mcmeta`.
- **Block state `ACTIVE` and model multipart**: 1.7.10 metadata bit plus an ISBRH that picks
  active/inactive icons and draws the cable port on every `CableWiring`-connected side, using
  the same box coordinates and UVs as `cable_port_3.json`.
- **Jade / JEI custom category**: no Jade in the 1.7.10 port; block information is shown by
  the guide, Network Tool/controller and the block's text. The recipe is displayed by NEI's
  standard crafting handler because `AcceleratorRecipes` registers a `ForgeCrafting` shaped
  recipe (`ShapedOreRecipe` via `GameRegistry.addRecipe`); no custom NEI category is needed.
- **Advancement `big_job`**: 1.7.10 has no advancement API; not ported (documented gap).
- **Power group shedding**: 1.7.3's `SccPowerGrid` can shed optional groups (rank 50 for
  accelerators) when the network cannot pay. The port's controller has one online/offline
  state and no per-group shedding; effective accelerator count is 0 when the controller is
  offline / no controller (with `requireController`), which is the "energy missing" rule.
  With power on and energy available the full 8-cap applies.
- **Cross-dimension network scanning**: the port's `NetworkScanner` currently follows wireless
  endpoints only when `link.dimension() == world.dimension()` (see `docs/research/network-blocks.md`);
  1.7.3 can join across dimensions. The accelerator count function iterates `view.sites()`
  and resolves each site in its own `World` when the view contains sites from several worlds,
  so the 8-cap would apply across any joined dimensions once the scanner joins them; this
  task did not change scanner dimension support (existing `WirelessScannerTest` pins that
  behaviour).
- **Server settings storage**: 1.7.3 JSON config vs port `config/scc_unofficial_controller.cfg`
  key/value file (`ControllerConfig`). `parallelSteps` is saved/loaded there and exposed by
  `/scc parallelSteps`, `/scc list`, `/scc help settings` and tab completion.
- **Tiers / upgrades**: the original Job Accelerator has no tier, no upgrade stone support and
  no range upgrade; the port matches (not `Upgradable`, no recipe tiers). A tier upgrade stone
  on it is refused like any non-upgradable block; network range upgrades affect only wireless
  parts, and if they join networks those accelerators share the same 8-count cap.
- **Chisel calculator**: not present in this port; no equivalent speed hook needed.
- **Order ETA and job window**: port ETA is machine time only and has no job-speed percent
  display; original divided ETA by job speed and showed speed percent in job details. Not
  required for the block's speed/step rules; documented difference.

## 6. Implementation map (port)

- `accelerator/JobAccelerators.java`: constants and pure rules (`effectiveCount`,
  `speedPercent`, `jobSpeed`, `parallelSteps`), cached live network count capped at 8,
  online check, active job check (crafter job or persistent processing order), topology
  revision and cache clearing.
- `accelerator/BlockJobAccelerator.java`: block, metadata active bit, light 7 while active,
  3..13 bounds and 13 collision boxes, metal sound/hardness/resistance 2/6, no window,
  redstone ignored, drops itself as damage 0, invalidates network caches.
- `accelerator/TileEntityJobAccelerator.java`: 20-tick staggered server check, glow 25/decay
  20, active metadata update, chunk-unload/load cache invalidation without loading chunks.
- `accelerator/ItemJobAccelerator.java`: block item with wrapped `scc.tip.job_accelerator`.
- `accelerator/AcceleratorRecipes.java`: original shaped recipe definition.
- `accelerator/AcceleratorBlocks.java`, `AcceleratorMod.java` (`scc_accelerator`, after
  `scc_unofficial` and `scc_crafters`), `AcceleratorCommonProxy`,
  `accelerator/client/AcceleratorClientProxy.java` and `AcceleratorRenderer.java` (13-box
  body + `cable_port_3` cable ports on connected sides).
- Shared hooks: `SccTab.ORDER`, `NetworkBlocks`, `ControllerConfig`,
  `ControllerCommandLogic`, `ControllerHooks`, `ControllerJoin`,
  `TileEntityCalculatorController`, `ControllerText`, `GuiCalculatorController`,
  `TileEntityCalculationCrafter`, `TileEntityProcessingCalculator`,
  `ProcessingOrderHost`, `WorldOrderHost`, `ProcessingOrderJob`, `Guide`, language and
  license files.
- Assets copied from 1.7.3: the five block textures and two `.mcmeta` files into
  `assets/scc_unofficial/textures/blocks/`.

## 7. Tests and known limits

- `AcceleratorRulesTest` / `AcceleratorContentTest`: pure limits (8 cap, 25 %, 3.0 max,
  2 steps, 32 cap, 0 = one step), power cost 500 = 5 FE/t, block shape/light/metadata,
  recipe pattern and ingredients, config setting default/range/persistence, texts in both
  languages, network block registration and creative tab position.
- `AcceleratorNetworkTest`: counts across joined cable networks, caps at 8, ignores unloaded
  sites without reading them, offline controller gives 0 effect, active job detection
  (crafter job / processing order), glow decay, chunk invalidation and redstone ignored.
- `AcceleratorSpeedTest`: crafter pace uses job speed and never loses/doubles items across
  random plans and accelerators; processing calculator cooldown formula matches the original
  with speed 1.0..3.0.
- `OrderParallelStepsTest` (in processing tests): a multi-step order runs at most
  `parallelSteps + 2*accelerators` independent steps at once; with 0 setting one step at a
  time; more accelerators never change delivered amounts; random runs conserve all items.
- Existing whole-mod guards: `ServerSideTest` (no client classes in common code),
  `LoadingBlocksTest` (tile load never reads world blocks), `WrenchAllBlocksTest`,
  `BlockSettingsRoundTripTest`, `TranslationTest`, `GuideContentTest`, `NeiRecipePagesTest`.
- Not tested here: actual game rendering/animation visual verification, dedicated server
  start with the full GTNH pack (only static/unit tests in this environment), cross-dimension
  wireless scanner joining (not implemented in this branch), power group shedding (not in
  port), and real GregTech machine processing with accelerators in a live world.
