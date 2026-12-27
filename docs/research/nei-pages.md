# NEI recipe pages and where every SccTab item comes from

Research note for the 1.7.10 port of Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
The source of the item list is `SccTab.ORDER` and `SccTab.displayAllReleventItems`:
**210 item names**. “Original” means the 1.7.3 recipe JSON data under
`scratchpad/scc/x/data/scc/recipe` (315 files; 239 of them produce one of the 210
SccTab items: 93 `scc:star_forging`, 87 `minecraft:crafting_shaped`,
54 `minecraft:crafting_shapeless`, 5 `minecraft:stonecutting`). The original had
no recipe for 7 of the 210 items: the four sky matter items that only the Sky
Harvester makes (`sun_core`, `blue_plasma`, `neutronium`, `dark_matter`),
`star_shard` (meteorite loot), `chronon` (Stellar Cradle black hole) and
`starlight` (vanilla light block placed by the Drill’s Light module; not an item
in the original).

## 1. How each item is obtained in this port

Legend: **CT** = crafting table, **SF** = Star Forge, **SA** = Star Anvil,
**SH** = Sky Harvester, **SQ** = Star Quarry (the machine itself does not make
an SccTab item; SQ cards and the quarry tiers are crafted/forged below).

### 1.1 Crafting table, Star Forge and Star Anvil

| Items | How a player gets it in this port | Original 1.7.3 data |
|---|---|---|
| `cable`, `storage_connector`, `storage_terminal`, `crafting_terminal`, `wall_terminal`, `wall_crafting_terminal` | **CT**: port recipes in `SccRecipes`, `SccPort`, `TerminalMod` (terminal/panel shapes and shapeless wall conversions). | 6 crafting recipes (forward and `*_from_wall`/wall forms; original `terminal` = port `storage_terminal`). |
| `stellar_steel_ingot` | **SF**: netherite ingot + 4 red dwarf ember, 120,000 FE. | `scc:star_forging` |
| `star_core_red_dwarf`, `star_core_yellow_star`, `star_core_blue_giant`, `star_core_neutron_star`, `star_core_singularity` | **SF**: 2 stellar steel + 4 matter (red ember / sun core / blue plasma / neutronium / dark matter), 80k / 240k / 640k / 1.6M / 4M FE; normal/normal/normal/supernova/collapse. | 5 × `scc:star_forging` |
| `red_dwarf_seed`, `yellow_star_seed`, `blue_giant_seed` | **SF**: protostar shell + 4 red ember / red seed + 4 sun core / yellow seed + 4 blue plasma; 20k / 80k / 320k FE. | 3 × `scc:star_forging` |
| `upgrade_basic_to_red_dwarf`, `upgrade_red_dwarf_to_yellow_star`, `upgrade_yellow_star_to_blue_giant`, `upgrade_blue_giant_to_neutron_star`, `upgrade_neutron_star_to_singularity` | **SF**: redstone block + 2/2/2/2/4 tier matter; 20k / 80k / 320k / 1.28M / 5.12M FE. | 5 × `scc:star_forging` |
| `upgrade_basic_to_yellow_star`, `upgrade_basic_to_blue_giant`, `upgrade_basic_to_neutron_star`, `upgrade_basic_to_singularity` | **CT**: shapeless shortcut of the matching step stones (`SccRecipes`). | 4 × `minecraft:crafting_shapeless` |
| `omni_mining_upgrade` | **CT**: `XSX / NCN / XSX` (4 netherite ingot, 2 stellar steel, 2 neutronium, 1 neutron core); installed on a Stellar Drill in the **SA**. | `minecraft:crafting_shaped` |
| `stellar_drill`, `stellar_blade`, `stellar_bow`, `stellar_exo_helmet`, `stellar_exo_chestplate`, `stellar_exo_leggings`, `stellar_exo_boots` | **CT**: shapeless base recipes in `ForgeRecipes` (netherite tool/armour piece or bow + 2 stellar steel). Then **SA** tier 1..5 with the matching Star Core; `stellar_exo_chestplate` + elytra (fallback feather) gets Star Wings; `stellar_drill` + Omni Mining gets Omni Mining. Every tier/NBT variant of the item is the same item id with different damage/NBT. | 7 × `minecraft:crafting_shapeless` (base gear); original JEI Star Anvil category had 40 tier steps + wings + omni. |
| `star_shield` | **CT**: `GSG / GHG / S` (4 gold ingot, 2 stellar steel, center `minecraft:shield`, substituted by `etfuturum:shield`/`battlegear2:shield` when present, otherwise iron ingot). **Repaired in this task**: the item already existed but the recipe registration was missing. Then **SA** tier 1..5 with Star Cores. | `minecraft:crafting_shaped` (`star_shield.json`) |
| `star_anvil` | **CT**: 3 stellar steel + anvil + 3 obsidian (`SSS / A / OOO`). | `minecraft:crafting_shaped` |
| `star_forge` | **CT**: `OSO / DBD / OCO` (obsidian, nether star, diamond, blast furnace, cable). | `minecraft:crafting_shaped` |
| `star_forge_frame` | **CT**: `ISI / S S / ISI` -> 4 (iron ingot + smooth stone/stone substitute). | `minecraft:crafting_shaped` |
| `focus_pylon` | **CT**: ` A / GRG / I ` (amethyst/quartz, glass, lightning rod/copper, iron block). | `minecraft:crafting_shaped` |
| `protostar_shell` | **CT**: `GIG / ARA / GIG` (glass, gold ingot, amethyst/quartz, redstone block). | `minecraft:crafting_shaped` |
| `forge_overclock` | **CT**: `SRS / RPR / SRS` (sun core, redstone, focus pylon). | `minecraft:crafting_shaped` |
| `forge_regulator` | **CT**: `BQB / QPQ / BQB` (blue plasma, quartz, focus pylon). | `minecraft:crafting_shaped` |
| `stellar_module_clarity`, `stellar_module_detox`, `stellar_module_water_breathing`, `stellar_module_star_sight`, `stellar_module_vitality`, `stellar_module_regeneration`, `stellar_module_speed`, `stellar_module_jump`, `stellar_module_step_assist`, `stellar_module_water_walk`, `stellar_module_sharpness`, `stellar_module_armor_breaker`, `stellar_module_critical`, `stellar_module_looting`, `stellar_module_fortune`, `stellar_module_efficiency`, `stellar_module_trash_filter`, `stellar_module_light`, `stellar_module_power`, `stellar_module_quick_draw` | **SF**: module input + 2 tier matter (40k red / 120k yellow / 400k blue FE). The module item installs into compatible gear in the **SA** (module pages in NEI), or by sneak + right-click/Modules in the gear window. | 20 × `scc:star_forging` |
| `star_shard` | **NO WAY in this port — named bug/exception.** Original: meteorite block loot (meteors are not in this port). Nine shards make a red dwarf ember, but that ember is still obtainable from the Sky Harvester. | no recipe; meteorite loot table |
| `starlight` | **NO ITEM RECIPE — named exception.** Technical invisible light block (`BlockStarlight`) placed by the Drill’s Starlight module; it is not an item in the original either (original uses `minecraft:light`). | no recipe |
| `starlight_lamp_red_dwarf`, `starlight_lamp_yellow_star`, `starlight_lamp_blue_giant`, `starlight_lamp_neutron_star`, `starlight_lamp_singularity` | **CT**: 4 glowstone + 1 tier matter -> 4; or 8 lamps of any tier + dye -> 8. | 5 + 5 dyeing `minecraft:crafting_shaped` |
| `starlight_glass_red_dwarf`, `starlight_glass_yellow_star`, `starlight_glass_blue_giant`, `starlight_glass_neutron_star`, `starlight_glass_singularity` | **CT**: 8 clear glass + 1 tier matter -> 8; or 8 glass of any tier + dye -> 8. | 5 + 5 dyeing `minecraft:crafting_shaped` |
| `starlight_path_red_dwarf`, `starlight_path_yellow_star`, `starlight_path_blue_giant`, `starlight_path_neutron_star`, `starlight_path_singularity` | **CT**: 3 lamps -> 6 paths; or 8 paths + dye -> 8. (Original had an extra stonecutting 2-from-1 recipe; 1.7.10 has no stonecutter, the shaped recipe remains.) | 5 + 5 dyeing `minecraft:crafting_shaped` + 5 `stonecutting` |

### 1.2 Machines, storage, crafters and network blocks

| Items | How a player gets it in this port | Original 1.7.3 data |
|---|---|---|
| `processing_calculator` | **CT**: `IRI / RCR / III` (redstone comparator). | `minecraft:crafting_shaped` + wall form |
| `processing_calculator_red_dwarf`, `processing_calculator_yellow_star`, `processing_calculator_blue_giant`, `processing_calculator_neutron_star`, `processing_calculator_singularity` | **SF**: previous tier + 2/2/2/2/4 matter, 20k / 80k / 320k / 1.28M / 5.12M FE; normal/normal/normal/supernova/collapse. **Repaired in this task** (the five recipes were missing registration). Wall form via crafting below. | 5 × `scc:star_forging` + 5 wall shapeless |
| `transfer_calculator` | **CT**: `IHI / RTR / III` (hopper, terminal). | `minecraft:crafting_shaped` + wall form |
| `transfer_calculator_red_dwarf`, `transfer_calculator_yellow_star`, `transfer_calculator_blue_giant`, `transfer_calculator_neutron_star`, `transfer_calculator_singularity` | **SF**: previous tier + 2/2/2/2/4 matter (same energies/events as processing). **Repaired in this task**. | 5 × `scc:star_forging` + 5 wall shapeless |
| `wall_processing_calculator`, `wall_processing_calculator_red_dwarf`, `wall_processing_calculator_yellow_star`, `wall_processing_calculator_blue_giant`, `wall_processing_calculator_neutron_star`, `wall_processing_calculator_singularity`, `wall_transfer_calculator`, `wall_transfer_calculator_red_dwarf`, `wall_transfer_calculator_yellow_star`, `wall_transfer_calculator_blue_giant`, `wall_transfer_calculator_neutron_star`, `wall_transfer_calculator_singularity` | **CT**: shapeless conversion from the full block and back (`ProcessingWallBootstrap`, `TransferBootstrap`). | 12 `minecraft:crafting_shapeless` (`*_from_wall` and wall forms) |
| `calculation_crafter` | **CT**: `IRI / RTR / IRI` (crafting table). | `minecraft:crafting_shaped` |
| `calculation_crafter_red_dwarf`, `calculation_crafter_yellow_star`, `calculation_crafter_blue_giant`, `calculation_crafter_neutron_star`, `calculation_crafter_singularity` | **SF**: previous tier + 2/2/2/2/4 matter, 20k / 80k / 320k / 1.28M / 5.12M FE. | 5 × `scc:star_forging` |
| `big_calculation_crafter`, `big_calculation_crafter_red_dwarf`, `big_calculation_crafter_yellow_star`, `big_calculation_crafter_blue_giant`, `big_calculation_crafter_neutron_star`, `big_calculation_crafter_singularity` | **SF**: base from calculation crafter + 8 sun core; then previous big tier + 18/18/18/18/36 matter. | 6 × `scc:star_forging` |
| `huge_calculation_crafter`, `huge_calculation_crafter_red_dwarf`, `huge_calculation_crafter_yellow_star`, `huge_calculation_crafter_blue_giant`, `huge_calculation_crafter_neutron_star`, `huge_calculation_crafter_singularity` | **SF**: base from big crafter + 8 blue plasma; then previous huge tier + 50/50/50/50/64 matter. | 6 × `scc:star_forging` |
| `crafter_lattice` | **CT**: `QIQ / ICI / QIQ` (quartz, iron ingot, calculation crafter). | `minecraft:crafting_shaped` |
| `crafter_spire` | **CT**: ` A / L / B ` -> 2 (amethyst/quartz, lightning rod/copper, iron block). | `minecraft:crafting_shaped` |
| `item_storage`, `fluid_storage`, `energy_storage` | **CT**: `IGI / GCG / IGI` variants (`SccRecipes`). | 3 × `minecraft:crafting_shaped` |
| `stellar_distributor`, `stellar_distributor_red_dwarf`, `stellar_distributor_yellow_star`, `stellar_distributor_blue_giant`, `stellar_distributor_neutron_star`, `stellar_distributor_singularity` | **CT** base ` A / RSR / IGI` (network antenna, energy storage, redstone block, iron/gold); **SF** previous tier + 2/2/2/2/4 matter, 20k / 80k / 320k / 1.28M / 5.12M FE. | `minecraft:crafting_shaped` + 5 × `scc:star_forging` |
| `fe_module`, `charging_module` | **CT**: shaped recipes in `DistributorRecipes` (`IGI / RBR / IGI`; `IGI / LBL / IGI`). | 2 × `minecraft:crafting_shaped` |
| `item_storage_red_dwarf`, `item_storage_yellow_star`, `item_storage_blue_giant`, `item_storage_neutron_star`, `item_storage_singularity`, `fluid_storage_red_dwarf`, `fluid_storage_yellow_star`, `fluid_storage_blue_giant`, `fluid_storage_neutron_star`, `fluid_storage_singularity`, `energy_storage_red_dwarf`, `energy_storage_yellow_star`, `energy_storage_blue_giant`, `energy_storage_neutron_star`, `energy_storage_singularity` | **SF**: previous tier + 2/2/2/2/4 matter, 20k / 80k / 320k / 1.28M / 5.12M FE; normal/normal/normal/supernova/collapse. **Repaired in this task** (all 15 recipes were missing registration). | 15 × `scc:star_forging` |
| `network_antenna`, `wireless_transmitter`, `wireless_receiver`, `calculator_controller`, `item_collector`, `toggle_bus`, `constructor`, `destructor`, `requester`, `interface`, `redstone_emitter`, `wall_redstone_emitter`, `calculator_monitor`, `storage_monitor`, `crafting_monitor` | **CT**: port recipes in `TerminalMod`, `SccPort`, `PartsRecipes` (including wall emitter shapeless conversion). | 15 × `minecraft:crafting_shaped`/`shapeless` |
| `routing_module`, `supply_module`, `pattern_module` | **CT**: `ProcessingModules` recipes (`R / I?I / G` patterns). | 3 × `minecraft:crafting_shaped` |
| `wireless_terminal`, `wireless_crafting_terminal` | **CT**: `TerminalMod` (`GEG / GTG / GGG`; shapeless with crafting table). | `minecraft:crafting_shaped` + `minecraft:crafting_shapeless` |
| `range_upgrade`, `infinite_range_upgrade`, `dimensional_upgrade` | **CT**: `SccRecipes` recipes. | 3 × `minecraft:crafting_shaped` |
| `settings_card`, `wrench`, `network_tool` | **CT**: `PartsRecipes`. | 3 × `minecraft:crafting_shaped` |

### 1.3 Sky, harvester, quarry and lenses

| Items | How a player gets it in this port | Original 1.7.3 data |
|---|---|---|
| `sky_harvester` | **CT**: `GDG / ICI / III` (glass, daylight detector, iron ingot, cable). | `minecraft:crafting_shaped` |
| `big_sky_harvester` | **SF**: `sky_harvester` + 8 red dwarf ember, 60,000 FE. | `scc:star_forging` |
| `huge_sky_harvester` | **SF**: `big_sky_harvester` + 8 blue plasma, 400,000 FE. | `scc:star_forging` |
| `harvester_mast` | **CT**: `B / L / B` -> 2 (iron bars, lightning rod/copper). | `minecraft:crafting_shaped` |
| `harvester_mirror` | **CT**: `GGG / IEI / IDI` -> 4 (glass, iron ingot, red dwarf ember, daylight detector). | `minecraft:crafting_shaped` |
| `lens_basic` | **CT**: `AGA / GIG / AGA` (amethyst/quartz, glass, gold ingot). | `minecraft:crafting_shaped` |
| `lens_red_dwarf`, `lens_yellow_star`, `lens_blue_giant`, `lens_neutron_star`, `lens_singularity` | **SF**: previous lens + 2 red ember / 1 solar prism / 1 plasma prism / 2 pulsar prism / 4 horizon prism; 20k / 80k / 320k / 1.28M / 5.12M FE. | 5 × `scc:star_forging` |
| `solar_prism`, `plasma_prism`, `pulsar_prism`, `horizon_prism` | **CT**: shapeless prism recipes in `ForgeRecipes` (4 sun core + 3 blaze powder + blaze rod; 8 blue plasma + dragon’s breath; 8 neutronium + echo shard; 8 dark matter + chronon). | 4 × `minecraft:crafting_shapeless` |
| `star_chart` | **CT**: `A / GMG / A` (amethyst/quartz, gold nugget, map). | `minecraft:crafting_shaped` |
| `star_quarry` | **CT**: `GLG / IDI / RPR` (gold ingot, glowstone, iron ingot, destructor, redstone, iron pickaxe). | `minecraft:crafting_shaped` |
| `star_quarry_red_dwarf`, `star_quarry_yellow_star`, `star_quarry_blue_giant`, `star_quarry_neutron_star`, `star_quarry_singularity` | **SF**: previous quarry + 2/3/4/4/6 tier matter; 20k / 80k / 320k / 1.28M / 5.12M FE. | 5 × `scc:star_forging` |
| `quarry_survey_tool` | **CT**: ` S / ICI / R ` (spyglass/compass, iron ingot, compass, redstone). | `minecraft:crafting_shaped` |
| `quarry_card_void`, `quarry_card_silk`, `quarry_card_fortune`, `quarry_card_ores`, `quarry_card_fluids`, `quarry_card_fill`, `quarry_card_orbital`, `quarry_card_filter` | **CT**: shapeless paper + redstone + card ingredients (`ForgeRecipes`). | 8 × `minecraft:crafting_shapeless` |
| `red_dwarf_ember`, `sun_core`, `blue_plasma`, `neutronium`, `dark_matter` | **SH**: a formed Sky Harvester with a lens that reaches the object harvests it from the sky (all lenses reach Red Dwarf; Red Dwarf lens+ reaches Yellow Star; Yellow Star+ reaches Blue Giant; Blue Giant+ reaches Neutron Star; Neutron Star or Singularity lens reaches Singularity). Output goes to the network, nearby inventories or its five output slots; bonuses: Yellow Star ×1.5 by day, Neutron Star ×2 on full moon (pulsing), Singularity ×2 on new moon, conjunctions ×2. `red_dwarf_ember` can also be crafted from 9 `star_shard`, but `star_shard` has no source in this port. | No recipe for `sun_core`, `blue_plasma`, `neutronium`, `dark_matter`; `red_dwarf_ember_from_star_shards.json` for ember. |
| `chronon` | **NO WAY in this port — named bug/exception.** Original: feeding a black hole in the Stellar Cradle (not ported). Used by horizon prism and blade resonance/time stop. | no recipe; Stellar Cradle black hole |
| `star_shard` | **NO WAY in this port — named bug/exception.** Original: mining a meteorite block (meteors not ported). | no recipe; meteorite loot table |

### 1.4 Star Anvil transformations and designs

The Star Anvil is a catalyst in NEI and has pages for every item transformation implemented in
`AnvilLogic`/`GearModules`:

- **Tier upgrades (40):** each of the 8 gear items (`stellar_drill`, `stellar_blade`, `stellar_bow`,
  `stellar_exo_helmet`, `stellar_exo_chestplate`, `stellar_exo_leggings`, `stellar_exo_boots`,
  `star_shield`) at tier n (0..4) + the Star Core of tier n+1 -> same item at tier n+1. Enchantments,
  name, energy, modules and custom NBT are kept.
- **Star Wings (1):** tier-5 `stellar_exo_chestplate` + elytra (port fallback feather) -> same
  chestplate with the wings mode bits.
- **Omni Mining (1):** `stellar_drill` (any tier) + `omni_mining_upgrade` -> drill with Omni Mining.
- **Module installs (21 item/module pairs):** each of the 20 module items + each compatible gear
  kind (`GearModules.fits`); the module goes into the gear NBT. The 21 pairs are the 20 modules on
  their fitting gear kinds (Looting fits Blade and Bow; the other modules map to one gear kind each,
  except those with no gear? Clarity/Detox/Water Breathing/Star Sight -> helmet, Vitality/Regen ->
  chest, Speed/Jump -> leggings, Step Assist/Water Walk -> boots, Sharpness/Armor Breaker/Critical ->
  blade, Fortune/Efficiency/Trash Filter/Light -> drill, Power/Quick Draw -> bow, Looting -> blade
  and bow; shield has no module).
- **Designs:** the 27 paint designs exist in code (`GearDesign`, colours and textures) but the
  original Design Brush item/UI is not ported and `AnvilLogic` has no design action. There is no
  item in `SccTab` for it and no page; this is a documented gap outside the 210 items above.
- **Chronon resonance** is a stat operation on `stellar_blade` (costs n Chronon for resonance n),
  not an item transformation and not a recipe page; Chronon itself has the gap above.

## 2. Bugs found by comparing with the original

### 2.1 Repaired in this task (only missing registrations)

1. **25 Star Forge recipes for machine/storage tiers were missing from `ForgeRecipes`** although the
   result blocks and items were registered and in `SccTab`:
   `processing_calculator_*` (5), `transfer_calculator_*` (5), `item_storage_*` (5),
   `fluid_storage_*` (5), `energy_storage_*` (5). Added to `ForgeRecipes.buildForging()` with the
   original inputs/matter/energy/tier/event.
2. **`star_shield` recipe was missing** even though `StarShieldItem` was registered and in `SccTab`.
   Added the original `GSG / GHG / S` shaped recipe with the documented 1.7.10 shield substitution
   (OreDictionary/mod lookup for `minecraft:shield`, `etfuturum:shield`, `battlegear2:shield`, then
   iron ingot fallback; see `docs/research/star-forge.md` §4.3).

### 2.2 Open, named bugs/exceptions

- **`star_shard`**: no way in the port; original way is meteorite loot (meteors/meteorite block are
  not implemented here, so this is not only a registration). It is listed in the test exception set.
- **`chronon`**: no way in the port; original way is the Stellar Cradle black hole (cradle is not
  implemented here). It is listed in the test exception set.
- **`starlight`**: technical block placed by the Drill’s Starlight module; no item recipe in the
  original either. It is listed in the test exception set.
- **Designs / Design Brush**: `GearDesign` data and textures exist, but no Design Brush item/action
  exists in the port; original painting is not reachable. Not an item in `SccTab`, documented here
  for the “designs” part of the task.

After the repairs every one of the 210 SccTab items has a way in the port except the three named
exceptions; all 203 items that had an original recipe have a port recipe or an equivalent 1.7.10
translation (the 5 stonecutting path recipes are covered by the shaped path recipe; the 25+1
missing registrations above, the three Big/Huge harvester and mirror recipes and the 8 Stellar
Distributor items are now added).

## 3. NEI pages checked in this task

The NEI integration is client-only and optional (`NeiRecipeBridge`/`NeiRecipeAdapter`, reflection
onto NEI 2.8.178-GTNH; nothing loads without `Loader.isModLoaded("NotEnoughItems")` and nothing loads
on a server or without NEI):

- **Star Forging** page per `ForgeRecipe`: input slot (with count), matter slot (with amount/count),
  energy text, tier colour/name, event name, result slot; arrow opens all Star Forge recipes;
  Star Forge block item is the catalyst.
- **Star Anvil** page per transformation: gear slot, core/addon/module slot, colored arrow, result
  slot and tier/name label; arrow opens all Star Anvil recipes; Star Anvil block item is the
  catalyst.
- **Sky Harvester products** page per (sky object, lens that reaches it): lens slot, object/color
  and rate/ticks label, matter result slot; arrow opens all harvester pages; Sky Harvester block
  item is the catalyst.
- **R/U lookup** uses the same immutable page index. R finds pages by result item ignoring stack
  damage/NBT (all variants of gear tiers and NBT-bearing gear), U finds pages by every ingredient
  (fixed items, ore-dictionary alternatives via `ForgeIngredient.matches`, and gear/items with
  damage/NBT), and U on a catalyst block shows every page of its kind. NEI runs handler lookups in
  parallel; the template handler is stateless and each lookup returns a fresh immutable handler,
  with per-handler UI caches only.
- **Crafting table visibility**: every port table recipe is registered through
  `GameRegistry.addRecipe`/`addShapedRecipe`/`addShapelessRecipe` as vanilla `ShapedRecipes` /
  `ShapelessRecipes` or Forge `ShapedOreRecipe` / `ShapelessOreRecipe`. NEI 2.8.178’s
  `ShapedRecipeHandler`/`ShapelessRecipeHandler` explicitly recognize all four classes (checked in
  the supplied NEI jar with `javap`); the port has no custom `IRecipe` classes. The NEI page classes
  never add anything to `CraftingManager` or to the port’s recipe cache/calculators: Star Forge,
  Star Anvil and Sky Harvester pages are separate read-only data and are not crafting-table recipes.

Texts for the pages are appended to the language files in both languages, reusing the original
`scc.jei.star_forging`, `scc.jei.star_forging.tip`, `scc.jei.star_anvil`,
`scc.jei.harvester_build` and `scc.jei.matter` strings where they exist in the 1.7.3 data.
