# Stellar Modules (SCC 1.7.3 → 1.7.10 Forge)

Study of every Stellar Module of Super Cool Calculator **1.7.3** (MIT, XxRonaldxX) and how
the 1.7.10 port maps it. Only 1.7.3 sources, data and assets were read:
`de/scc/calculator/gear/{StellarModule,GearModules,ModuleInfo,StellarModuleItem,ModuleEvents}.java`,
`de/scc/calculator/client/gear/{ModuleScreen,ModuleQuickScreen,ModuleHud}.java`,
`de/scc/calculator/client/screen/ModuleSlotClient.java`,
`de/scc/calculator/network/ModuleSlots.java`, `x/data/scc/recipe/` and `x/assets/scc/lang/`.

The 11 modules named in the task (`critical`, `fortune`, `jump`, `light`, `looting`,
`quick_draw`, `regeneration`, `sharpness`, `speed`, `trash_filter`, `vitality`) already existed as
items in this port as part of the Stellar Gear package; the whole 20-module table was compared
against the original. This study records the common values and the differences, and the task
filled the remaining gaps: the module window and settings button, safe install/remove paths,
runtime Looting and the Fortune mode fix, Step Assist, and attribute cleanup.

## 1. Values and fits

All 20 modules are items with stack size 16, one level per item. Rarity follows the forge tier:
0/1 common, 2 uncommon, 3 rare. All modules are forged in the Star Forge (recipe table in §3).

| Module id | Fits | Max | Load | Forge tier | Effect per level | Energy |
|---|---|---:|---:|---:|---|---|
| `clarity` | Exo Helmet | 1 | 2 | 2 | cures Blindness and Darkness | 100 FE per cure |
| `detox` | Exo Helmet | 1 | 2 | 1 | cures Poison, Wither, Weakness | 150 FE per effect |
| `water_breathing` | Exo Helmet | 1 | 1 | 1 | air never runs out underwater | 40 FE/s |
| `star_sight` | Exo Helmet | 3 | 2 | 3 | ores and mobs glow within 8/16/24 blocks | 20 FE/s per level |
| `vitality` | Exo Chestplate | 5 | 3 | 1 | +2 hearts (4 HP) per level | 20 FE/s per level |
| `regeneration` | Exo Chestplate | 4 | 3 | 2 | Regeneration I–IV | 60 FE/s per level while hurt |
| `speed` | Exo Leggings | 4 | 2 | 1 | +15% movement speed per level | 10 FE/s per level |
| `jump` | Exo Leggings | 3 | 2 | 1 | jump velocity +0.1/level; falls 2 blocks/level softer | 20 FE per jump and level |
| `step_assist` | Exo Boots | 1 | 1 | 1 | walk up full blocks (not sneaking) | 5 FE/s |
| `water_walk` | Exo Boots | 1 | 1 | 2 | walk on water (sneak to dive) | 40 FE/s on water |
| `sharpness` | Stellar Blade | 5 | 2 | 1 | +2.5 damage per level (also Plasma Sickle) | 25 FE per hit and level |
| `armor_breaker` | Stellar Blade | 3 | 2 | 3 | ignores 25% of target armor per level | 50 FE per hit |
| `critical` | Stellar Blade | 3 | 2 | 2 | 15% chance/level of a critical hit without jumping | 50 FE per extra crit |
| `looting` | Stellar Blade, Stellar Bow | 3 | 2 | 2 | Looting at the module level; +1 with blade Red Harvest / bow Ember Shot | free |
| `fortune` | Stellar Drill | 3 | 2 | 3 | Fortune at the module level; rests while virtual Silk Touch is set | free |
| `efficiency` | Stellar Drill | 5 | 1 | 1 | mining speed +`level² + 1`; block cost +10 FE per level | 10 FE per block and level |
| `trash_filter` | Stellar Drill | 1 | 1 | 1 | voids cobblestone, dirt, netherrack, gravel, granite/diorite/andesite | free |
| `light` | Stellar Drill | 1 | 1 | 1 | places invisible Starlight (light 13) in the dark | 200 FE per light |
| `power` | Stellar Bow | 5 | 2 | 1 | +20% arrow damage per level | 20 FE per arrow and level |
| `quick_draw` | Stellar Bow | 3 | 2 | 2 | full draw 3 ticks sooner per level (minimum 5) | free |

Slots and core load per tier (`BUDGET = {4, 8, 12, 16, 20, 26}`):

| Tier | 0 base | 1 red dwarf | 2 yellow star | 3 blue giant | 4 neutron star | 5 singularity |
|---|---:|---:|---:|---:|---:|---:|
| Module slots (distinct modules) | 1 | 2 | 3 | 4 | 5 | 6 |
| Core load budget | 4 | 8 | 12 | 16 | 20 | 26 |

Level cap by tier, `cap = max(1, min(max, (max*(tier+1)+5)/6))`:

| Max level | tier 0 | 1 | 2 | 3 | 4 | 5 |
|---:|---:|---:|---:|---:|---:|---:|
| 1 | 1 | 1 | 1 | 1 | 1 | 1 |
| 2 | 1 | 1 | 1 | 2 | 2 | 2 |
| 3 | 1 | 1 | 2 | 2 | 3 | 3 |
| 4 | 1 | 2 | 2 | 3 | 4 | 4 |
| 5 | 1 | 2 | 3 | 4 | 5 | 5 |

Note: for `looting` and `fortune` the original asks Apothic Enchanting for the maximum (III when it
is absent); the port has no Apothic Enchanting in 1.7.10, so both cap at III.

Each installed module has an NBT entry `{id, count, level, on}` on the gear stack's `SccGear`
compound. `count` is how many module items were installed; `level` is the active level (can be
lower than `count`); `on` is the switch. Installing a new distinct module needs a free slot;
raising a level needs a matching item and must respect `min(count, cap(tier))` and the core load
budget. When the budget is full, a new module is still installed but starts switched off. In the
port the NBT list is saved/read in `GearModules.entries/write`; no module state lives outside the
gear stack, so death, dimension travel and a full inventory cannot change or duplicate it.

## 2. Original against port

| Original 1.7.3 | 1.7.3 value | Port 1.7.10 |
|---|---|---|
| Module table | 20 modules, stacks 16, values above | Same 20 modules, IDs, max, load, forge tier, fits and costs (`StellarModule`, `ModuleInfo`) |
| Slots / budget | tier + 1 slots; `4,8,12,16,20,26` | Same (`GearModules.slots/budget`) |
| Installation | module window: click a fitting module (inventory or linked network) installs one level; remove button, socket right-click or action removes one level; toggle and level bars | Module window from the settings "Modules x/y" button; click installs from inventory, toggle, level bars, remove button and right-click socket remove one level; `ModuleActionMessage` re-checks every server action. Sneak + use on a module item still installs into the first fitting gear; use removes one level (1.7.10 convenience, guarded by `GearModules`). Installing from a linked network (original action 1) is not ported; the port installs from the player inventory only |
| Module window | 416×240 max; available list (104), stage with 6 sockets, installed list (116), core-load bar, module button in the settings header | `StellarModuleScreen`: three panels, up to 6 sockets, load/slots bar, server-synced clicks; same settings header button. The original network stock line, HUD strip and quick menu keybind (`ModuleHud`, `ModuleQuickScreen`) are not ported; installation uses the player's inventory only |
| Tooltips | module item lists description, fits, max, load, effect/cost per level; Shift shows stack/how hints; gear tooltip lists slots, load, each installed module and upkeep | Same text/keys via `StellarModuleItem.addInformation`, `ModuleInfo` and `StellarGear.tooltip`; Shift gating matches the original |
| Attributes | 1.21 attributes: max health +4/level, movement speed +15%/level, jump strength +0.1/level, safe fall distance +2/level, step height +0.5 | 1.7.10 has no jump/step/safe-fall attributes: max health and speed use `AttributeModifier` UUIDs; jump adds 0.1/level on `LivingJumpEvent`; safe fall subtracts 2/level in `LivingFallEvent`; Step Assist sets player `stepHeight` to 1.0 and restores it. `ModuleEvents` clears the attributes on removal, empty FE, death, respawn, login, logout and dimension change |
| Looting / Fortune | overrides `getEnchantmentLevel` on the Blade/Bow/Drill so vanilla loot rolls see the module level | 1.7.10 has no per-item enchantment override: Looting temporarily raises the held gear's vanilla Looting level for the `onDeath` drop roll (restored in `LivingDropsEvent`); Fortune recomputes block drops with `max(vanilla, module)` and ignores it in virtual Silk Touch. Apothic maximum is III |
| Star Sight | client world render lines on ores and mobs (8/16/24) | Port keeps range/upkeep data; no world render overlay (not in the task's missing list) |
| `charging_module` | Stellar Distributor slot 3 (charging gear/tanks); recipe `IGI/LBL/IGI` (iron, gold, lightning rod, redstone block) | Not built: the port has no Stellar Distributor block to install it in; recipe not registered |
| `fe_module` | Stellar Distributor slot 1 (pushes FE to machines); recipe `IGI/RBR/IGI` (iron, gold, redstone, redstone block) | Not built: same reason |
| `emc_link` | ProjectE storage connector block; recipe uses ProjectE dark matter/transmutation table and is conditional on `projecte` | Not built: no ProjectE dependency/integration in the 1.7.10 port; no recipe |

## 3. Recipes (Star Forge)

Every module is one Star Forge reaction: input 1, tier matter 2, energy by forge tier
(1 = 40,000 FE, 2 = 120,000 FE, 3 = 400,000 FE), event normal. Original modern inputs that do
not exist in 1.7.10 use the port's documented `ForgeIngredient.compat` fallback (Ore Dictionary
or registry name first). All fallbacks exist in 1.7.10; no two port forging recipes (modules or
other rows) resolve to the same input + matter pair (checked by `ForgeRecipesTest`).

| Module | Original input | 1.7.10 input / fallback | Matter | Energy |
|---|---|---|---|---:|
| `armor_breaker` | `minecraft:netherite_scrap` | netherite scrap, fallback quartz | 2 blue plasma | 400,000 |
| `clarity` | golden carrot | golden carrot | 2 sun core | 120,000 |
| `critical` | blaze powder | blaze powder | 2 sun core | 120,000 |
| `detox` | honey bottle | honey bottle, fallback milk bucket | 2 red dwarf ember | 40,000 |
| `efficiency` | redstone | redstone | 2 red dwarf ember | 40,000 |
| `fortune` | lapis block | lapis block | 2 blue plasma | 400,000 |
| `jump` | rabbit foot | rabbit foot, fallback slime ball | 2 red dwarf ember | 40,000 |
| `light` | glowstone dust | glowstone dust | 2 red dwarf ember | 40,000 |
| `looting` | emerald | emerald | 2 sun core | 120,000 |
| `power` | arrow | arrow | 2 red dwarf ember | 40,000 |
| `quick_draw` | string | string | 2 sun core | 120,000 |
| `regeneration` | ghast tear | ghast tear | 2 sun core | 120,000 |
| `sharpness` | quartz | quartz | 2 red dwarf ember | 40,000 |
| `speed` | sugar | sugar | 2 red dwarf ember | 40,000 |
| `star_sight` | spyglass | spyglass, fallback compass | 2 blue plasma | 400,000 |
| `step_assist` | scaffolding | scaffolding, fallback ladder | 2 red dwarf ember | 40,000 |
| `trash_filter` | hopper | hopper | 2 red dwarf ember | 40,000 |
| `vitality` | golden apple | golden apple | 2 red dwarf ember | 40,000 |
| `water_breathing` | nautilus shell | nautilus shell, fallback fish | 2 red dwarf ember | 40,000 |
| `water_walk` | lily pad | lily pad | 2 sun core | 120,000 |

`charging_module`, `fe_module` and `emc_link` have no 1.7.10 recipe for the reasons in §2.

## 4. Port files

- `gear/StellarModule.java`, `gear/GearModules.java`, `gear/ModuleInfo.java`,
  `gear/StellarModuleItem.java`: table, NBT, level/cost text and item tooltip.
- `gear/ModuleEvents.java`, `gear/GearEvents.java`, `gear/GearLooting.java`: runtime effects,
  attributes, upkeep, Looting/Fortune bonuses and looting NBT restoration.
- `gear/ModuleActionMessage.java`, `gear/GearInventory.java`: server-checked module actions and
  safe inventory transfer/drop.
- `client/gear/StellarModuleScreen.java`, `client/gear/StellarGearScreen.java`,
  `client/gear/GearPanel.java`: module window, settings "Modules x/y" button and tooltips; the
  module item tooltip gates its install/how hints on Shift like the original.
- Tests: `GearModulesTest`, `GearModuleActionsTest`, `GearModuleEffectsTest`, `GearModuleUiTest`,
  `GearLanguageAndTextureTest`, `GearRecipesTest`, `StarAnvilContainerTest`.
