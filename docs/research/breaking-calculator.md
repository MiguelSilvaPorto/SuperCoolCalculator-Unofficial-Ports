# Super Cool Calculator 1.7.3 — Breaking Calculator (study)

Porting reference for the six-tier **Breaking Calculator** in the 1.7.10 GTNH port.
Original Java paths are relative to `fonte-1.7.3/de/scc/calculator/`; asset paths to
`x/` (`assets/scc/...`, `data/scc/...`). SCC 1.7.3 is MIT by XxRonaldxX; files ported or
adapted keep that credit (`licenses/SuperCoolCalculator-1.7.3-LICENSE.txt`). No game or
server was started for this note.

## 1. Original files and values

- Block/entity: `network/BreakingCalculatorBlock.java`,
  `network/BreakingCalculatorBlockEntity.java`.
- Menu/screen: `network/BreakingCalculatorMenu.java`,
  `client/screen/BreakingCalculatorScreen.java`, `client/screen/SccSettings.java`.
- Tier/overdrive: `network/BreakingGrade.java`, `network/BreakingOverdrive.java`.
- Config: `SccServerConfig.java` (`breakBlocks<Basic..Singularity>`,
  `breakTicks<...>`, `overdrive`, `overdriveMax`, `overdriveRampSeconds`,
  `overdriveCost1..4`, `power`, `requireController`, `powerFactor`).
- Drops helpers: `network/DropSampler.java`, `compat/DropEvents.java`,
  `network/ProtectedOres.java`, `network/XpRepair.java`, `compat/justdire/JustDireTools.java`.
- Recipes: `data/scc/recipe/breaking_calculator.json` and
  `data/scc/recipe/forging/breaking_calculator_<tier>.json`.
- Assets: `assets/scc/models/block/breaking_calculator*`,
  `assets/scc/models/item/breaking_calculator*`,
  `assets/scc/blockstates/breaking_calculator*.json`,
  `assets/scc/textures/block/breaking_calculator_<tier>_<face>[_active].png(.mcmeta)`.
- Tooltip/guide/perk keys: `scc.tip.breaking_calculator`,
  `scc.tip.per_check/blocks/fortune/per_second/overdrive`,
  `scc.tip.upgrade.breaking`, `scc.perk.breaking_calculator`,
  `scc.guide.special.breaking{,2,3,4}`, `scc.guide.tiers.breaking{,1,2}`,
  `scc.guide.cell.breaking_calculator`, `scc.guide.singularity.p.breaking`.

### 1.1 Tiers

`BreakingGrade` (same order as `SccTier`):

| Grade | Blocks/run | Bonus Fortune | Ticks/run | Blocks/s (defaults) | Block name |
|---|---:|---:|---:|---:|---|
| Basic | 1 | 0 | 40 | 0.5 | `breaking_calculator` |
| Red Dwarf | 1 | 1 | 20 | 1.0 | `breaking_calculator_red_dwarf` |
| Yellow Star | 1 | 2 | 10 | 2.0 | `breaking_calculator_yellow_star` |
| Blue Giant | 4 | 3 | 10 | 8.0 | `breaking_calculator_blue_giant` |
| Neutron Star | 8 | 5 | 10 | 16.0 | `breaking_calculator_neutron_star` |
| Singularity | 16 | 7 | 10 | 32.0 | `breaking_calculator_singularity` |

`configuredBlocks()`/`configuredTicks()` read the server settings; `blocksPerSecond()`
must use the configured values. The built-in `blocks()`/`ticksPerOperation()` stay for
tests/compatibility. Texture prefix is `breaking_calculator_basic` for Basic and
`breaking_calculator_<tier.id>` for the rest.

### 1.2 Block, placement, light, sound and model

- `deviceProps()`: hardness 2.0, resistance 6.0, metal step sound (no explosion-only
  special handling). No `lightLevel` property on the block; the **model** marks the
  body's north/south/up faces fullbright (`block_light`/`sky_light` 15). 1.7.10 keeps
  emitted light 0 and uses renderer brightness `0xF000F0` for those faces, as the
  Transfer Calculator renderer does.
- Facing + active: only horizontal `facing` (`north/east/south/west`), `active` boolean.
  1.7.3 `getStateForPlacement` uses `context.getHorizontalDirection().getOpposite()`
  (player horizontal look, opposite); it does **not** use the clicked face like
  Transfer/Processing. In 1.7.10 use yaw mapping `0->north(2), 1->east(5), 2->south(3),
  3->west(4)` (same as furnace placement). `active` is metadata bit 8; the active model
  swaps all faces except bottom.
- Geometry: 13 boxes, identical to the Transfer Calculator model (`[0,0,2]..[16,14,14]`
  body, back plate/feet/posts, small front posts); fullbright faces on box 0
  (front/back/top). The renderer reuses those boxes/UVs with breaking textures.
- Right-click opens the window unless the held item is a cable/connector part
  (`NetworkBlocks.placesPart`); server checks block entity first. Placement/break plays
  the metal block sound (`stepSound = soundTypeMetal`).
- Removed/upgrade behavior: 1.7.3 `onRemove` drops the tool if the block is replaced by
  a different block (not another Breaking Calculator tier). In 1.7.10 tier swaps use
  `World.setBlock` flags 3 (no `breakBlock`), so the tool stays in the upgraded tile;
  normal breaking drops the tool as an `EntityItem` and the block item carries the
  filters/settings NBT (not the tool, to avoid dupes).

### 1.3 Recipes, tab and NEI

- Crafting table: `IPI / RTR / III` -> `breaking_calculator` (I = iron ingot x5,
  P = iron pickaxe, R = redstone x2, T = `storage_terminal` item). Add to
  `SccRecipes` with `Vanilla.IRON_PICKAXE` and the terminal item argument; update
  callers and `NeiRecipePagesTest` coverage to pass the breaking item.
- Star Forge (family `breaking_calculator`): previous tier block x1 + matter:
  Red Dwarf = 2 red dwarf ember, 20,000, tier red_dwarf, event normal;
  Yellow Star = 2 sun core, 80,000, normal;
  Blue Giant = 2 blue plasma, 320,000, normal;
  Neutron Star = 2 neutronium, 1,280,000, supernova;
  Singularity = 4 dark matter, 5,120,000, collapse.
  Add `"breaking_calculator"` to `ForgeRecipes.appendMachineTierForging` families and
  `machineItem()`; `NeiRecipePages` automatically gets 5 Star Forge pages and NEI/crafting
  coverage tests count +5 recipes (+ basic recipe coverage).
- Creative tab order mirrors original registration: after all calculator tiers'
  `wall_transfer_calculator_singularity` and before `item_storage` (original registers
  the Breaking Calculator loop after the calculator loop and before storages):
  `breaking_calculator`, `_red_dwarf`, `_yellow_star`, `_blue_giant`, `_neutron_star`,
  `_singularity`.
- NEI page data (`sccport.nei`): original JEI has no dedicated Breaking Calculator
  category; only Star Forge pages plus vanilla crafting recipe. `NeiRecipePages` uses
  `ForgeRecipes.forging()`, so the 5 tier pages come for free; update exact counts.
  `NO_WAY_EXCEPTIONS` stays `star_shard`, `chronon`, `starlight`.

## 2. Original block entity behavior

### 2.1 State and NBT

- 27 filters (`String[27]`), cached `ItemFilter` matchers, `tagTurn[27]` round robin.
- One tool slot, stack limit 1.
- `status` string; `redstone` 0=ignored, 1=needs signal, 2=needs no signal; `keepTool`
  default true; overdrive: `overdriveOn`, `odStep` 0..4, `odTimer`, `odCredit`,
  `odStarved`, transient `odGrace`/`odRetry` (start at 0; set to 20 after a grace/retry
  event), cooldown, `next` filter index, `broken`, plan cache TTL 20 ticks and transient
  `lastWorkedAt`. The 1.7.10 port handles a pass's configured block count deterministically
  (no time-budget `carry`) so seeded and multi-calculator tests cannot depend on timing.
- NBT keys (original): `tool`, `state`/`status`, `redstone`, `keepTool` (missing = true),
  `overdrive` (only if on), `odStep`, `odCredit`, `odStarved`, `filterEntries` list of 27
  strings; legacy `filters` list of `{slot, id}` compounds migrated only when no
  `filterEntries`. Port also saves `tier` so a restart knows blocks/ticks before content;
  `readFromNBT` loads tier first on chunk-load (no-arg constructor), while a tile
  constructed by a block (`createNewTileEntity` target tier / upgrade swap / placement)
  keeps the block's tier instead of the old saved `tier` key, and still writes the key so
  `TierUpgrades.contentSurvived` passes.
- `validate`/`readFromNBT`/`setWorldObj`/`onChunkUnload` must obey `LoadingBlocksTest`
  (`blockExists` before any World block/tile query).

### 2.2 Filters and plan

- Filter slots are strings compatible with `ItemFilter`; deny entries start with `!`.
  Original rejects duplicates by `ruleOf(entry)` (tags compared by `t:<tag>` without
  allow/deny; explicit entries by raw string) and caps entry length (200 in 1.7.3; 1.7.10
  `ItemFilter` allows 8000 for `x:` exact entries). Empty/blank clears.
- 1.7.10 has no item data components, so explicit block filters store exact entries
  `x:<id>|<damage>[|<nbt>]` (preserves block metadata) rather than item-only `i:`.
  Tag entries store ore dictionary pattern plus icon item/damage: `t:<pattern>@<id>`
  (optionally `|<damage>`; `ItemFilter.parse` only uses text before `@`, while the
  screen's icon helper parses the icon + damage). `ItemFilter.tagsOf(Item)` only covers
  damage 0; the Breaking Calculator uses an own stack-aware helper
  `OreDictionary.getOreIDs(stack)` sorted by name so cycling `oak_log`/`spruce_log`
  works. Plain `t:<pattern>` entries (e.g. `t:ore*`) are accepted.
- `plan()` cached for 20 ticks: empty/deny -> null; tag -> list of stock `ItemKey`s whose
  item is a block, not vetoed by any deny slot, and accepted by the tag matcher; explicit
  -> singleton key if icon is a block and not vetoed by a deny rule. Deny matcher is
  `ItemFilter` built from `ItemFilter.body(entry)` so deny matches what the body matches.
- `turn(slot, plan)` round-robins using `tagTurn[slot]` (floorMod).
- Server filter action validates slot, length, block/tag (`ItemFilter.tagOf(entry) != null`
  or icon item maps to a non-air block), duplicate prevention, and sends chat key
  `scc.msg.breaking.noblock` when an explicit entry is not a block.

### 2.3 Work loop and statuses

- Redstone check first -> `"redstone"`.
- Empty tool -> `"notool"`; with Keep tool on and durability left <= 1 -> `"spent"`.
- Output must be a storage directly above (`StorageAccess.at(..., y+1, DOWN)`) or status
  `"nooutput"`.
- Work up to the configured block count for the pass: iterate up to 27 filters from
  `next`; first successful break moves `next` to `(slot+1)%27` and increments `broken`;
  tool wear after each break; stop pass when wear fails or the tool is spent. Success sets
  `lastWorkedAt` and status `"working"` (or `"notool"` if the tool broke).
- `breakOne(key)`:
  1. Check stock count (`stock - taken`) > 0; else `"empty"` (in port use view.list()/count
     consistent with taken; avoid extracting for missing stock).
  2. `Block.getBlockFromItem(key.item)` must not be air/`null`; else `"noblock"`.
  3. Simulate real 1.7.10 drops with a **single-block fake world** and a non-`"Fake"`
     named placeholder `EntityPlayer` holding a copy of the tool with bonus Fortune
     (below). No drops -> `"nodrops"`; refused tile-entity/NBT/unsafe queries -> clear
     refusal status/reason (port: status `"unsafe"`, `refusal()` reason; never guess).
  4. Check output fits **cumulatively** with a simulation wrapper; else `"full"` and do
     not touch the source. When the output storage itself contains the source key (a
     source block inside the output chest), extract that one item before the fit check
     so its freed slot counts; if the drops still do not fit, restore it unchanged.
  5. Extract 1 source block from network; consume it; insert drops into output storage
     above sequentially. If any drop does not fit (storage misbehaved after simulation),
     roll back all inserted drops from the output and reinsert the source into readable
     network storage (or last-resort drop at calculator); rollback failure completes
     delivery of the remaining drops to readable network/ground so nothing is lost or
     duplicated.
  6. Wear/charge tool (below). If the tool broke (stack size 0), clear slot.
- Status priority intent: redstone/notool/spent/nooutput stay; failure statuses empty,
  noblock, nodrops, unsafe, full; `"noenergy"` if an energy tool could not be charged
  before the pass (original `charge()` boolean); idle if nothing filtered; working on
  success (including an energy tool that spends its last accepted FE on that block).
  Screen colors: working GOOD; full/notool/nooutput BAD; noenergy/redstone/spent/
  shed WARN; others MUTED.
- Tick pacing mirrors `serverTick`: overdrive pass adds `rate/20` to accumulator and breaks
  `floor(acc)` capped at `ceil(rate)`, glow 1 tick; normal pass uses cooldown
  `max(0, configuredTicks()-1)` (runs immediately when cooldown <=0). `"shed"` when
  network power/controller gate is offline. Active metadata bit 8 glows ~25 ticks after
  working, like the port's Transfer Calculator.

### 2.4 Overdrive and Chronon

- `BreakingOverdrive.available(grade)` = config.overdrive && grade == SINGULARITY &&
  overdriveMax > grade.blocksPerSecond(). `rate(grade, step)` = base *
  pow(overdriveMax/base, min(4,step)/4.0) if step>0 && max>base else base.
  `cost(step)` = overdriveCost(min(4,step)) for step>0 else 0. `rampTicks()` =
  max(0, overdriveRampSeconds)*20. `shown()` rounds >=10, else one decimal Locale.ROOT.
- `overdriveTick`: active while `now - lastWorkedAt <= max(20, configuredTicks()+2)`;
  grace 20 ticks; if step>0 and cannot pay cost(step): step--, timer=0, grace=20,
  starved=true; otherwise timer++; if step<4 and timer >= rampTicks and can pay
  cost(step+1): step++, timer=0, starved=false; else if step>0 starved=false. When
  inactive reset step/timer/starved. `payChronon(cost)`: credit units (1 Chronon = 20
  ticks); if credit < cost, retry counter 20 ticks then `view.extract(chrononKey, cost,
  false)`, credit += count*20; subtract cost.
- Port gating: In the 1.7.10 port `chronon` has no obtainable recipe/source (NEI exception).
  Build and test the overdrive logic and NBT fields, but hide the rail switch, overdrive
  rate/status/tooltip extras and server toggle action while Chronon cannot be obtained
  (`BreakingChronon.obtainable()` checks registered Chronon item + crafting/furnace/Star
  Forge recipes; cache reset on postInit/tests). Direct tile API remains usable for tests
  and future Chronon sources can enable the switch without code changes.
- Defaults/ranges (same names via `/scc <setting>` and
  `config/scc_unofficial_controller.cfg`):
  - `overdrive` true on/off; `overdriveMax` 128 (1..100000);
    `overdriveRampSeconds` 15 (0..3600); `overdriveCost1..4` 1/2/4/8 (0..10000).
  - `breakBlocksBasic..Singularity` 1/1/1/4/8/16 (1..1024).
  - `breakTicksBasic..Singularity` 40/20/10/10/10/10 (1..1200).
  - `power`/`requireController`/`powerFactor` already exist in `ControllerConfig` and
    apply through `CrafterPower.powered` and controller bill/energy draw.
- Network/controller: raw power cost is `scale(200, tier)` hundredths FE/t (Basic 200,
  Red Dwarf 300, Yellow 400, Blue 600, Neutron 800, Singularity 1200), group
  `UpgradeGroup.BREAKING("breaking")`; add to `NetworkBlocks.isNetworkBlock`,
  `ControllerJoin.groupFor`/`rawCost`, block `rawPowerCostHundredths`, hook fallbacks.
- Energy use: network upkeep is billed by the controller (`rawCost * powerFactor / 100`
  in hundredths FE/t). Work/progress is gated by `CrafterPower.powered` -> `"shed"` when
  offline/power shortage. Tool charging draws real FE through the port's
  `GearNetworkEnergy.draw/giveBack` (controller spare then allowed batteries) and gives
  back any energy the tool refused, so controller/battery/tool total is conserved.

### 2.5 Tool wear and energy (1.7.10)

- `toolWears()` = grade != SINGULARITY. Singularity never wears or discharges any tool
  (vanilla, energy, GT), regardless of type.
- Keep tool (default on): before work, if durability remaining <= 1 -> `"spent"`, stop.
  Off: work until the tool breaks; broken tool stack becomes empty.
- Standard damageable tools (vanilla and mod tools that use durability, including EnderIO
  Dark Steel): exactly one durability point per block via `attemptDamageItem(1, rand)`,
  which applies Unbreaking using the world/port random and calls `Item.setDamage`. If it
  returns true (damage > maxDamage), decrement stackSize to 0 and reset damage like vanilla
  `damageItem`; no broken item drop. EnderIO's `setDamage` override then absorbs damage
  with its own EnergyUpgrade NBT/energy when upgraded/configured. Before wear, if the tool
  implements CoFH `IEnergyContainerItem`, charge it from network FE (simulate receive,
  draw, receive actual, give back unused); an empty container does not stop durability
  wear (EnderIO can still wear durability), but sets `"noenergy"` for the pass if it is an
  energy container that is still at 0 when the pass starts.
- Stellar Drill (`StellarDrillItem`): FE tool in `SccGear` NBT; cost per block
  `FE_BLOCK (100) + 10 * EfficiencyModuleLevel`, discounted by
  `StellarGear.feCost` Unbreaking (`(cost+level)/(level+1)`). Charge deficit from network
  via `GearEnergy.receiveEnergy` (runs while needed/cap) before each pass/block; wear
  consumes FE with `StellarGear.use`/own `onBlockDestroyed` semantics (never breaks;
  insufficient energy sets energy to 0). It can still break blocks with 0 FE like in hand,
  but the pass reports `"noenergy"` when charging failed at the start of the pass; a block
  paid with the last accepted FE still reports `"working"`.
- IC2 electric tools (no IC2 compile dependency): detect `ic2.api.item.IElectricItem` by
  reflection; energy cost is the public `operationEnergyCost` field on `ItemElectricTool`
  (default 100 if absent). Wear in IC2's own way by calling the item's
  `onBlockDestroyed(stack, fakeWorld, block, x,y,z, placeholder)` (uses
  `ElectricItem.manager.use`, or fallback to `ElectricItem.manager.discharge`/NBT
  `charge` double) so EU is drained per block; no FE charging from SCC network. A pass
  whose electric tool has no EU at the start reports `"noenergy"`; a tool that spends its
  last EU on a successful block reports `"working"` and the next pass reports `"noenergy"`.
- GregTech tools: detect `gregtech.api.items.MetaGeneratedTool` (optional helper loaded
  only when class exists/present so the mod works without GT). Normal tools: use GT's own
  `IToolStats.getToolDamagePerBlockBreak()` amount and `MetaGeneratedTool.doDamage(stack,
  amount)` (GT stores long `Damage`/`MaxDamage` in NBT `GT.ToolStats`; handles broken item
  replacement/stack shrink). GT electric tools: `doDamage` drains GT charge via
  `MetaBaseItem.use` and has the 1/25 chance of NBT damage; same path handles them. GT
  does not use vanilla Unbreaking in its `doDamage`; keep GT's own rules.
  If GT is absent, the helper class is never loaded.
- Bonus Fortune: only applies when the tool **already has Fortune > 0**. Copy the tool
  stack (never mutate real tool during simulation), add `bonusFortune` levels to
  enchantment id 35 on the copy, and place that copy in the placeholder player's held
  slot for silk/fortune and HarvestDropsEvent. Existing Silk Touch is preserved (bonus
  Fortune does nothing while silk applies, as in game). A plain tool with no Fortune gets
  no bonus.
- Mending / liquid experience (`XpRepair` with `c:experience`) does not exist in 1.7.10
  GTNH or this port; do not fake it. Texts/guides must describe only the implemented rules.
- Just Dire Tools smelting and FTB Armory protected ores do not exist in 1.7.10; omit
  those branches and note it in the guide.

## 3. Real 1.7.10 drops via a safe single-block fake world

Original 1.7.3 calls the game loot pipeline on a fake `ServerLevel`/`FakePlayer` and then
applies `DropEvents` (NeoForge BlockDropsEvent) and `JustDireTools.smelt`. The 1.7.10 port
uses the real vanilla/Forge block harvest path rather than reimplementing loot:

1. Build a lightweight fake `World` (thread-local, never loads chunks) whose constructor
   uses a dummy `ISaveHandler` with a pre-initialized `WorldInfo`, a custom `WorldProvider`
   (no chunk manager), `createChunkProvider() == null`, and `VillageCollection(this)` is
   harmless. Copy only safe context from the real world: dimension, provider flags,
   total/world time, `GameRules` (`doTileDrops`), and `rand` (use real world's random so
   drops are deterministic under a seeded world). `isRemote=false`,
   `restoringBlockSnapshots=false`.
2. Place exactly the tested block and metadata at `origin (0,64,0)`. `getBlock`/
   `getBlockMetadata` return them only at origin. Any read at another coordinate, any
   `getTileEntity` (origin or not), access to chunk/light/biome/height/weather/entity
   queries, or block spawning a non-`EntityItem` entity marks the simulation **unsafe**
   with a reason. `setBlock*`/`setBlockToAir` at origin are allowed on the fake state
   (Snow/FlowerPot call them after computing drops); neighbor/other writes mark unsafe.
   `spawnEntityInWorld` captures `EntityItem` stacks (copy) instead of spawning; sound,
   particle, render and update calls are no-ops.
3. Placeholder `EntityPlayer` subclass (name must NOT contain "Fake" so GregTech
   `GTUtility.isRealPlayer` sees a real player): no-op `addStat`/`addExhaustion`, normal
   inventory with `currentItem=0` and main slot 0 = simulation tool copy. Position at
   block; capabilities survival non-creative. In a running game the normal `EntityPlayer`
   constructor is used; in headless tests without Minecraft Bootstrap the needed fields are
   allocated directly (normal construction would initialize vanilla crafting tables and
   poison `CraftingManager`).
4. Refusals before simulation: item without block (`noblock`), block tile entity
   (`block.hasTileEntity(meta)` or `block instanceof ITileEntityProvider` -> `unsafe`
   reason `tile_entity`), non-empty non-default NBT on the block item (`unsafe` reason
   `item_nbt`), hardness < 0 (`nodrops`), `block.canHarvestBlock(placeholder, meta)` /
   `ForgeHooks.canHarvestBlock` false (`nodrops`). Refusal returns no drops and consumes
   nothing; it does not guess a default state. A headless JVM cannot initialize
   `ForgeHooks` (its static block touches vanilla `Blocks`/`Items`); when that
   initialization fails, the simulator applies the same material/harvest-tool/level rule
   locally and still uses the real `Block.harvestBlock` pipeline. A fake-world air fallback
   exists only for headless tests where `Blocks.air` is null.
5. Harvest call: `block.harvestBlock(fakeWorld, placeholder, 0, 64, 0, meta)` reproduces
   vanilla exactly:
   - silk path: `canSilkHarvest(world, player, x,y,z, meta)` + `EnchantmentHelper.
     getSilkTouchModifier(player)` -> `createStackedBlock(meta)` -> `ForgeEventFactory.
     fireBlockHarvesting(..., silkTouch=true, player)` -> `dropBlockAsItem`.
   - normal path: sets `Block.harvesters` ThreadLocal player, `getFortuneModifier(player)`
     (includes bonus only if tool had Fortune), `dropBlockAsItemWithChance` ->
     `getDrops(world,x,y,z,meta,fortune)` -> `ForgeEventFactory.fireBlockHarvesting`
     (posts 1.7.10 `BlockEvent.HarvestDropsEvent`, including GT/Stellar Gear handlers) ->
     chance roll -> `dropBlockAsItem` -> `spawnEntityInWorld` capture.
   - `BlockLeaves.getDrops` uses `Block.captureDrops(true)` internally and adds captured
     drops; fake world still receives final items once. `BlockTallGrass`/`BlockGrass`
     call `ForgeHooks.getGrassSeed(world)` which uses `world.rand` and the seed list.
   - Vanilla glowstone (2-4 dust), clay (4 balls), redstone ore (4-5 + fortune), lapis
     ore (4-9), crops/nether wart, melon, tall grass, leaves/saplings/apples, glass
     without silk, stone/ore harvest checks, etc. all use their real drop rules.
   - Post-event checks: if fake world marked unsafe or threw, discard partial captured
     drops and return refusal (`unsafe`, reason) with no consumption. Ignore
     `EntityXPOrb`/other entities (1.7.3 calculator does not collect XP orbs).
   - Normalize captured stacks (drop null/empty, split stackSize > maxStackSize).
6. GregTech/Bartworks ores: `GTBlockOre.getDrops` and
   `BWMetaGeneratedOres.getDrops` use `Block.harvesters.get()` (set by vanilla
   `Block.harvestBlock` normal path) and `GTUtility.isRealPlayer(player)` (our
   `BreakingHarvester` passes) + `EnchantmentHelper.func_77502_d(player)` (silk) and
   `GTOreAdapter.getOreDrops(random, info, silk, realPlayer ? fortune : 0)`. They do not
   inspect the world beyond our supplied block/meta; fake world refuses only if a mod
   implementation does. Fortune is passed as the actual tool's fortune + tier bonus only
   when existing Fortune > 0 (handled by the tool copy).
7. 1.7.10 events: posting `BlockEvent.HarvestDropsEvent` through
   `ForgeEventFactory.fireBlockHarvesting` lets mods and the port's `GearEvents` change
   drops just like in world. Because the listener gets the fake world and placeholder,
   handlers that query neighbors/tile entities/light trip the unsafe flag and the block is
   refused rather than guessed. Stellar Drill module energy spent inside the event affects
   only the simulation copy; base block wear is charged separately on the real tool.

Known deliberate differences/limits:
- Tile-entity/contents blocks (chests, furnaces, backpacks, machines, flower pots,
  skulls, signs, etc.) are refused instead of dropping an empty block and destroying
  contents. Items with NBT on the block stack are refused. Blocks whose drop code reads
  neighbors/light/biome/world time or mutates other coordinates are refused with a clear
  reason. This is safer than 1.7.3's default-state loot call, which could miss contents or
  context-dependent drops.
- No `DropSampler` global cache: each break rolls once with the real world random and
  reuses that single roll result for the fit check + insertion, so there is no reroll
  duplication and seeded tests are deterministic. Drop sampling pools (1.7.3) are a
  performance optimisation, not part of the drop rule.
- No `JustDireTools.smelt`, no FTB Armory `ProtectedOres`, no `c:experience` Mending
  repair (1.7.10 tags/fluids/enchantments absent).
- No XP orb collection; only item drops enter the output storage.

## 4. 1.7.10 port architecture

Own `@Mod` `scc_breaking` (`BreakingMod`, after `scc_unofficial;after:scc_terminals`)
like the Stellar Distributor, so `SccPort` GUI ids/registration stay small. Own GUI id 0,
own network channel `scc_breaking`, own lang assets `assets/scc_breaking/lang`, textures
`assets/scc_breaking/textures/blocks/breaking_calculator_*` (copy original PNG + mcmeta
unchanged). Shared edits are limited to:
- `BlockBreakingCalculator` family implements `Upgradable`, registers in own mod;
  `BlockBreakingCalculator` included in `NetworkBlocks.isNetworkBlock`.
- `ControllerConfig`/`ControllerCommandLogic`/SccHelp lang keys: breaking settings above.
- `ControllerJoin.groupFor` -> `BREAKING`, `rawCost` -> `scale(200,tier)`; hook fallback
  in `ControllerHooks.rawCost`.
- `SccRecipes` basic recipe + `SccPort.postInit` arg; `ForgeRecipes` Star Forge family;
  `SccTab.ORDER` six names; `tier/BreakingGrade` configured methods.
- `nei`: automatic Star Forge pages; exact count tests updated.

Classes in `io.github.miguelsilvaporto.sccport.breaking`:
- `BreakingMod`, proxies, `BreakingGuiHandler`, `BreakingLang`, `BreakingBlocks`,
  `ItemBreakingCalculator`, `BlockBreakingCalculator`, `BreakingRendererIds`.
- Breaking settings live in `ControllerConfig`; `BreakingOverdrive`,
  `BreakingChronon`, `BreakingFilters` (metadata-preserving filter helpers/plan/tag
  cycling), `BreakingDropWorld`/`BreakingDropSimulator`/`BreakingHarvester`,
  `BreakingToolWear` (+ `BreakingGtTools`/IC2 reflection isolated), `BreakingTrialStorage`
  (cumulative fit simulation), `TileEntityBreakingCalculator`.
- `BreakingCalculatorMenu`, `BreakingActionMessage`, `BreakingSyncMessage`,
  `BreakingClientState`, `BreakingNetwork`.
- `client/BreakingClientProxy`, `BreakingCalculatorRenderer`,
  `BreakingCalculatorScreen`.

Tool/energy transaction rule: simulate drops and fit first; extract source; insert drops
into output; on any failure roll back output and source (track exact key/amounts); charge
only the energy actually accepted by the tool and give back the rest; wear only after the
item transaction succeeds (or roll back if wear cannot proceed). Tests sum all inventories
+ output + tool/controller/battery energy before and after every operation and assert
conservation.

## 5. Verified tests and fault injection

Deterministic + seeded random tests implemented in `breaking/*Test.java`:
- Blocks/content/config: six tiers and names, hardness/resistance/sound/light opacity,
  render flags, raw cost/fortune/network membership/Upgradable ladder, placement yaw and
  active metadata, item tooltip and hidden Chronon overdrive, creative-tab order, basic
  recipe + 5 Star Forge recipes, NEI Copilot pages, config defaults/ranges/apply/show/
  save/load/commands/help, texture/lang parity, menu layout/transfer, and action/sync
  message round-trip validation and client state.
- Drops (fake world): stone with pickaxe vs no tool, ore Fortune with/without existing
  Fortune and with tier bonus, plain-tool bonus not applied, Silk Touch glass vs plain
  glass, 120 seeded random drops with same-seed determinism and all outcomes covered,
  crop drops with Fortune, tile-entity/item-NBT/neighbor-query/throwing/unbreakable/
  wrong-tier refusals, and `doTileDrops=false` with copied time/context.
- Transactions: exact output above chest, output full leaving source/tool untouched,
  source block inside output chest freeing a slot, cumulative fit over multi-drop and
  capped storage, partial misbehaving-output rollback/delivery without loss, shared stock
  between two calculators, NBT reload/tier swap/legacy filters/block-break tool drop +
  block state without tool duplication, placement state restore, 12 seeded random
  transaction runs proving item conservation, and statuses (notool/spent/nooutput/
  noenergy/shed/full/unsafe/nodrops/redstone).
- Tools/energy: vanilla durability, Unbreaking distribution, keepTool stop/off break,
  Singularity no wear/charge/drain; Stellar Drill charge refusal/give-back, efficiency
  and Unbreaking cost, controller FE draw/spend/reserve `noenergy`; fake CoFH container
  simulate/refusal/give-back; IC2 fake `IElectricItem` active and passive NBT paths; GT
  `GT.ToolStats` NBT damage/broken/electric-flag fallback; fortune copy never mutates the
  real tool.
- Overdrive/controller: ramp from 0 to step 1 with Chronon credit, NBT persistence,
  starvation drop and hidden switch, config gate; controller online/offline, power off,
  `requireController` shed status; active metadata glow and redstone modes.
- Fault injection (each immediately restored):
  - Skipping `rollbackFailure` -> `misbehavingOutputRollsBackOrDeliversEveryDropWithoutLoss`
    failed (expected delivered cobble count 1, was 0).
  - Making `withBonusFortune` add one extra level -> `fortuneBonusOnlyAppliesWhenTheToolAlreadyHasFortune`
    failed (expected boosted level 2, was 3).
  - Making `BreakingToolWear.spent` always false -> `noOutputAndNoToolAndSpentStatuses`
    failed (expected `spent`, was `working`).
  - Making `BreakingToolWear.toolWears` always true -> `singularityNeverChargesOrDrainsAnEnergyTool`
    failed (expected energy 37, was 1037).
  - Forcing `readFromNBT` to overwrite block tier -> `nbtReloadAndTierUpgradeKeepSettingsFiltersAndTool`
    failed (expected `RED_DWARF`, was `BASIC`).
  - Returning 201 for Basic raw cost -> `sixBlocksAreUpgradableNetworkBlocksWithOriginalCostsAndFortune`
    failed (expected 200, was 201).
  - Removing fake-world neighbor `markUnsafe` -> `tileEntityItemsAndUnsafeWorldQueriesAreRefusedWithoutGuessing`
    failed (expected refusal true, was false).

## 6. What is not tested / intentionally omitted

- No live client/server launch; GUI rendering, renderer boxes/UVs and fullbright faces
  were not rendered in Minecraft. UI verification here is limited to menu/state/message
  tests; the renderer compiles with the copied Transfer geometry and textures.
- Headless tests have no Minecraft Bootstrap: vanilla `Blocks`/`Items` and the
  `OreDictionary`/`CraftingManager` tables cannot initialize normally. Vanilla loot tables
  that need those tables (e.g. tall grass seeds, leaves, real GT/Bartworks ore classes) and
  live ore-dictionary tag matching/cycling are covered by synthetic fixtures and tag
  parsing/format tests, not executed against real vanilla/GT classes. Production paths
  still call the real Forge/GT APIs in a bootstrapped game.
- Real EnderIO Dark Steel and IC2 items were not instantiated in the headless test JVM;
  the optional helpers were exercised through CoFH/IC2 interface stubs and the GT NBT
  fallback. EnderIO's actual `IEnergyContainerItem` path shares the CoFH bridge and the
  real class shapes were checked against the GTNH jars.
- Mending/liquid XP repair, Just Dire Tools smelting, FTB Armory protected ores, held
  off-hand/shield Mending semantics, XP orb drops, and global DropSampler pools are absent.
- Blocks whose loot depends on neighbor/world context are refused by design, not simulated
  against a real chunk.
