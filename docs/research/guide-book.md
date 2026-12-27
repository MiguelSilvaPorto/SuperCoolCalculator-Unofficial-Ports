# The SCC Manual (guide book), 1.7.3 -> 1.7.10

Study and implementation notes for the in-game Guide Book of Super Cool Calculator **1.7.3**
(MIT, XxRonaldxX). Everything copied or adapted comes from 1.7.3 or older sources only. The
1.7.10 port is an unofficial port and the guide describes only behavior that exists in this
port.

## 1. Sources, copied files and credits

Original Java studied (under `fonte-1.7.3/de/scc/calculator/`):

- `client/guide/Guide.java` — chapter and part builders, all 28 chapters, tables, links,
  images, recipes and the add-on chapter hook.
- `client/guide/GuideScreen.java` — window geometry, palette, sidebar, scrolling, part drawing,
  recipe pictures, tooltips, links and recipe-viewer clicks.
- `client/guide/GuideRecipes.java` — crafting-table and Star Forging recipe lookup, ranking and
  alternation of ore-dictionary alternatives.
- `client/guide/GuideOpener.java` — opens the screen, optionally at a chapter or heading.
- `network/GuideItem.java` — the SCC Manual item (`stacksTo(1)`, tooltip `scc.guide.item.tip`).
- `network/GuideOpenPayload.java` — the command-to-client open payload, two strings limited to
  64 code units.
- `network/SccCommands.java` — `/scc guide [chapter] [head]`, player-only.
- `network/SccHelp.java` — the `guide` help topic (`/scc guide [chapter] [heading]`).
- `network/SccRegistry.java` — item id `scc:guide`, `item.scc.guide` name, first item in the
  creative tab, and the tab order list.
- `client/SccClientSetup.java` / `client/SccClientEvents.java` — item model property `flip`
  animated while the manual screen is open.
- `gear/StellarPocket.java` — the pocket accepts the manual as a carried item.

Original copied assets (renamed only where the 1.7.10 resource path requires it):

| 1.7.3 source | 1.7.10 destination |
|---|---|
| `x/assets/scc/models/item/guide.json` | `assets/scc_unofficial/models/item/guide.json` |
| `x/assets/scc/models/item/guide_open1.json` | `assets/scc_unofficial/models/item/guide_open1.json` |
| `x/assets/scc/models/item/guide_open2.json` | `assets/scc_unofficial/models/item/guide_open2.json` |
| `x/assets/scc/textures/item/guide.png` | `assets/scc_unofficial/textures/items/guide.png` |
| `x/assets/scc/textures/gui/guide/great_harvester.png` | `assets/scc_unofficial/textures/gui/guide/great_harvester.png` |
| `x/data/scc/recipe/guide.json` (shapeless book + redstone) | `GuideMod.postInit` shapeless recipe in code |

Original texts were adapted from the `scc.guide.*` keys and `item.scc.guide` in
`x/assets/scc/lang/en_us.json` and `pt_br.json` (1,128 `scc.guide.*` keys per language). The
port uses new files `assets/scc_guide/lang/en_US.lang` and `pt_BR.lang`; the 29 Distributor
guide keys live with that package in `assets/scc_distributor/lang/`. `scc.scc`-style item,
tab, help and command strings follow the same language scheme. The full list of copied files
is in `licenses/SuperCoolCalculator-1.7.3-LICENSE.txt`.

The new port code is under `io.github.miguelsilvaporto.sccport.guide` (common) and
`...guide.client` (client). Each adapted or new file carries a header naming the 1.7.3 source
or saying that it was written for this port.

## 2. The original 1.7.3 manual

### 2.1 Item, tab, recipe and commands

- One item, `scc:guide`, display name "SCC Manual"; maximum stack size 1.
- Tooltip: `scc.guide.item.tip` = "Right-click to open" (gray). No search or item-page hint
  existed.
- The manual item opens the screen by right-click; it has no key binding of its own and no
  first-join gift.
- Creative tab: it is added first in `SccRegistry.TAB` and excluded from the rest of the tab
  list so it appears once, at the beginning.
- Recipe: `x/data/scc/recipe/guide.json` is a shapeless recipe with one `minecraft:book` and
  one `minecraft:redstone` producing one manual.
- Command: `/scc guide` opens page one; `/scc guide <chapter>` and
  `/scc guide <chapter> <head>` jump. Chapter and head are plain word arguments and are
  shortened to 64 characters before being sent. It requires a player; the server sends
  `GuideOpenPayload(chapter, head)` to that player. `/scc help guide` lists the syntax with
  example `/scc guide quarry`.
- The original had no search field, no per-item documentation page, no item-index lookup and
  no "open NEI recipe/usage" hint on items in the book. It did let a mouse click on an item
  picture or recipe slot ask `RecipeViewers.showRecipes(stack, rightClick)`, which opens JEI/EMI
  recipe/usage when a recipe viewer is installed.

### 2.2 Window geometry and controls

The original `GuideScreen` is a centered panel over the darkened game background with:

| Constant | Value |
|---|---|
| desired panel width `WANT_W` | 352 |
| desired panel height `WANT_H` | 220 |
| header height `HEADER` | 15 |
| sidebar width `SIDE_W` | 118 |
| sidebar row height `SIDE_ROW` | 15 |
| line height `LINE` | 10 |
| icon / recipe slot size `ICON` | 18 |
| crafting grid height `GRID_H` | 60 |
| logic-plan height `PLAN_H` | 110 |
| Star Forge recipe height `FORGE_H` | 24 |

The panel is shrunk by 12 pixels when the window is smaller (`min(width - 12, 352)` and
`min(height - 12, 220)`), and is centered. Content begins at `left + 118 + 10` and
`top + 15 + 5`; content width is `panelW - 118 - 24`; content height is `panelH - 15 - 26`.
The sidebar shows `(panelH - 15 - 6) / 15` rows and scrolls by one row; the content scrolls
16 pixels per wheel step. The header shows "SCC Manual" on the left and the chapter title on
the right. The bottom shows `chapter + 1 / chapters` and two 18×13 arrow buttons at
`left + panelW - 46` and `left + panelW - 26`, bottom `top + panelH - 17`.

Part heights (`heightOf`) are exactly:

- `HEAD`: 15 (accent text and a horizontal rule).
- `TEXT`: wrapped lines × 10 + 3.
- `BULLET`: wrapped lines in `width - 8` × 10 + 2 (small accent square).
- `NOTE`: wrapped lines in `width - 10` × 10 + 8 (warning bar and alternate row background).
- `ITEM`: `max(20, 10 + wrapped description lines in width - 22 × 10) + 5`; an 18×18 slot,
  item hover name in green and description below.
- `HEADROW`: 13; `ROW`: 11; `GAP`: 6.
- `RECIPE`: 60 for a crafting-table recipe, 24 for a Star Forge recipe, 0 if no recipe was
  found.
- `LINK`: 13; `PLAN`: 126; `IMAGE`: scaled image height + 6.

Tables are laid out by contiguous `HEADROW`/`ROW` runs. Each column starts with the widest
cell text + 8; if the table is narrower than the content area the extra space is divided
equally; if wider, column widths shrink proportionally. Cells pass through the slug lookup
`scc.guide.cell.<lowercase alnum underscore>` when such a key exists, otherwise the literal
text is shown.

Controls in the original:

- Left/Right select previous/next chapter; Up/Down scroll 16; PageUp/PageDown scroll a
  content page; wheel scrolls content 16 (sidebar one row when the pointer is over it);
  `Escape` closes back to the parent screen.
- Clicking a chapter row selects it. Clicking a link jumps to a chapter. Clicking an item
  picture or recipe slot calls the recipe viewer (left = recipes, right = uses).
- Recipe pictures are drawn as a 3×3 crafting grid or as two Star Forge slots (input and
  matter) with the Star Forge name and FE cost, then an arrow and result slot. Counts are
  drawn over stacks with count > 1. Recipe slots and pictures get the same tooltip as item
  parts (first line, mod name, etc. through the recipe-viewer tooltip helper).
- Scissor clipping hides content outside the content rectangle; a scrollbar is drawn only
  when content is taller than the content area.

### 2.3 Part model, keys and add-ons

`Guide.Page` builds parts in this order:

- `head(key)`, `text(key)`, `bullet(key)`, `note(key)` — translation keys
  `scc.guide.<chapter>.<key>`; `keys(key, keybind...)` is a bullet whose format arguments are
  key names, rendered with the local key name and muted when unbound.
- `item(ItemStack/ItemLike, key)` — key `scc.guide.<chapter>.<key>`; the item name is always
  drawn as the stack's hover name and the key supplies the description.
- `recipe(ItemStack/ItemLike)` — no translation key; the picture comes from the recipe
  manager/Star Forge recipes.
- `headRow(cells...)`, `row(cells...)`, `rows(...)` — literal or `scc.guide.cell.*` cells.
- `gap()`, `link(chapterId)`, `agent`-free `image(path, width, height)`, `plan(template)`.
- `plan(template)` draws a read-only `LogicPreview` of a Logic Calculator template
  (`scc.logic.tpl.<id>`); the port has no Logic Calculator and has no `PLAN` part.

`Guide` supports add-on chapters through `Guide.addChapter(id, Supplier<Chapter>)` and
`Guide.addChapter(id, Supplier<ItemStack>, title, Consumer<Page>)`; add-on failures were
logged and skipped. The port has no add-on chapter API (no supported add-on content).

`Guide.chapters()` is cached; `Guide.invalidate()` drops the cache. Chapter titles are
`scc.guide.chapter.<id>`; in 1.7.3 the `observatory` chapter has no such key (the existing key
is `scc.guide.observatory`), a small original defect preserved in the study for reference but
irrelevant to the port because that chapter is omitted.

### 2.4 Original 28 chapters

The table lists the 28 chapters in original order, with the original headings (extracted
from `Guide.java`) and their disposition in this port. Every chapter is listed, including the
six not ported.

| # | Id | Original title | Original headings | 1.7.10 port |
|---|---|---|---|---|
| 1 | `first` | First 30 Minutes | core, power, store, craft, machine, stock, wireless, next | Ported and rewritten with the actual quick-start steps. |
| 2 | `tips` | Useful tips | keys, terminal, wireless, filters, machines, gear, tools | Ported, shortened and rewritten; no unported keybind/feature claims. |
| 3 | `overview` | Overview | what, calc, can | Ported, shortened; adds one-network description. |
| 4 | `start` | Getting Started | need, steps, toolbar | Ported and rewritten. |
| 5 | `energy` | Power Supply | why, s1, s2, s3, s4, s5 | Ported and rewritten; no Cradle/Star power table. |
| 6 | `network` | The Network | how, blocks, sky | Ported and rewritten. |
| 7 | `distributor` | Stellar Distributor | modules, range, linked, tiers, cost, list | Ported in `scc_distributor`; corrected for this port. |
| 8 | `quarry` | Star Quarry | area, surveyhead, output, cards, orbitalhead, refillhead, tiers, power, safety, redstone | Ported and rewritten; current card/energy rules. |
| 9 | `cosmos` | Meteors, Lifts & Starlight | meteors, shower, sensor, catch, lift, starlight, brush | **Omitted**; only Starlight decoration remains in `sky`. |
| 10 | `stellar_gear` | Stellar Gear | make, power, drillhead, bladehead, bowhead, exohead, modhead, gadgets, pockethead, chargehead, controls, safety | Ported and rewritten; no gadgets/pocket. |
| 11 | `cabling` | Cabling | labels | Ported and expanded (basics, panels, Toggle Bus). |
| 12 | `storage` | Storage | flow, prio, void, subnet, filter, fluids | Ported and rewritten; only Items, Fluids and Energy. |
| 13 | `terminals` | Terminals | search, toolbar, hidden, hole, storagewarn, stocktip, history, recentorders, window, order, rights | Ported and rewritten; no rights/security/history. |
| 14 | `autocraft` | Autocrafting | how, jobs | Ported and rewritten; current crafters, order tree and power. |
| 15 | `processing` | Processing | modules, enchant, anvil, altars, pick, speed | Ported, shortened; no enchanting/anvil/altars/integration machines. |
| 16 | `special` | Special Blocks | (no headings) | Ported as **Transfer Calculator**; Breaking, Gooey, Transformation and Wormhole are omitted. |
| 17 | `automation` | Automation | logic_start, logic_examples, rules | Ported and rewritten; no Logic Calculator. |
| 18 | `orderlists` | Order Lists & Farm Watch | lists, clipboard, blueprint, watch | **Omitted**; no order lists, blueprints or farm watch. |
| 19 | `tiers` | Tiers & Upgrades | ladder, stones, breaking | Ported and rewritten; no Breaking Calculator. |
| 20 | `sky` | The Sky | objects, great, lenses, prisms, bonus, photons, conjunctions | Ported and rewritten; Starlight decoration included. |
| 21 | `forge` | The Star Forge | use, upgrades, events, network | Ported and rewritten; no Cradle events. |
| 22 | `cradle` | The Stellar Cradle | great, seeds, life, hole, rules | **Omitted**; no Stellar Cradle block. |
| 23 | `singularity` | Singularity | perks | **Omitted** as a chapter; tier 5 gear/storage remain, described in their chapters. |
| 24 | `integrations` | Integrations | what, jei, jade, ae2, rs, gadgets, effortless, curios, quests, mekanism, ars, ifsouls, justdire, qed, avaritia, draconic, raven, powah, projecte, enderio, lognet, villagers, controllers, vanilla, none | **Omitted**; the port has no JEI/Jade/Mod integrations. GTNH GT/AE2-Inscriber notes are in the new `gt` chapter. |
| 25 | `tools` | Items & Tools | (no headings) | Ported and rewritten; no brush/facade/logbook. |
| 26 | `observatory` | Stellar Observatory | holo, tabs, estimate, states | **Omitted**; no Observatory block. |
| 27 | `power` | Power & Config | mode, costs, settings, designs, cmd | Ported and rewritten for this port's config/commands. |
| 28 | `recipes` | Recipes & Scan | cat, rescan, jei, block, netrules, materials, tags, why | Ported and rewritten as Recipes & NEI. |

The port has 23 chapters. The six original chapters that are not present are `cosmos`,
`cradle`, `singularity`, `orderlists`, `integrations` and `observatory`; the port adds one new
chapter, `gt` (GregTech & GTNH). The original `chapter.cosmos`, `chapter.cradle`,
`chapter.singularity`, `chapter.orderlists`, `chapter.integrations` and
`chapter.observatory` title keys do not exist in the port. The port order is `first, tips,
overview, start, energy, network, distributor, quarry, sky, stellar_gear, cabling, storage,
terminals, autocraft, processing, gt, special, automation, tiers, forge, tools, power,
recipes`.

### 2.5 What the original 28 chapters covered

This is the complete topic inventory by chapter. Items are the original `Guide.java` item
list entries (registry names abbreviated); windows and effects are mentioned where 1.7.3
gave them a guide section. Details of what the port keeps are in section 4.

- **first** — 13 item entries (Controller, Cable, Storage Connector, Terminal, Energy
  Storage, Basic Calculation Crafter, Basic Processing Calculator, Requester, Network
  Antenna, Wireless Terminal, Sky Harvester, Star Forge, Basic->Red Dwarf upgrade) and 10
  recipes. Topics: first network core/controller/cable/storage/terminal; power storage and
  network cost; storage connector and terminal; crafting with a Calculation Crafter and
  placing a Processing Calculator next to a furnace; Requester stock keeping; Wireless
  Terminal and antenna; next steps Sky Harvester, Star Forge, tiers and integrations. The
  port quick-start uses 8 cables from nuggets + redstone + glass (the real 1.7.10 recipe)
  and omits the old "integrations" next step.
- **tips** — Useful hints grouped under keys (key bindings: wireless terminals, guide,
  search, settings, job, lock, magnet, hole, animations, unbound keys), terminal, wireless,
  filters (slots, alt, deny, fluid, scroll, text), machines (batch, auto, custom, flow), gear
  (modules, bind, shift, settings, gauntlet, pocket, wings, exo, blade) and tools. No items.
  The port rewrite keeps the useful hints for features that exist; it drops the old key
  table and the unported gadget/key entries. The port's Tips chapter adds header search,
  item/manual key hints, terminal shortcuts and the port's actual key behavior.
- **overview** — what SCC is, the calculator (materials cost), what it can do (storage,
  wireless, autocrafting, processing, breaking, transfer, automation, sky, gear, tools) and
  clicking hint. The port keeps a shorter overview plus the one-network explanation.
- **start** — Controller, Cable, Storage Connector and Terminal items and 4 recipes;
  requirements, five placement/join steps, network scan and toolbar introduction.
- **energy** — Energy Storage, Sky Harvester, Stellar Cradle and Stellar Distributor items,
  10 recipes. Explains FE, cables/connectors, the Controller buffer, Energy Storage, network
  costs and the six storage tiers. Original Star energy table (Cradle): Red Dwarf 80 FE/t for
  24 h; Yellow Star 500 FE/t for 10 h; Blue Giant 2,500 FE/t for 3 h; Pulsar 10,000 FE/t for
  6 h+; Black Hole 40,000 FE/t while fed. Original Star Forge/Cradle notes and the Distributor
  table: Basic 2,000 FE/t / 16 blocks, Red Dwarf 8,000 / 32, Yellow Star 32,000 / 64, Blue
  Giant 128,000 / 128, Neutron Star 512,000 / 256, Singularity unlimited / 1,024.
  Port keeps only the real 1.7.10 energy blocks; its Energy chapter adds battery and cost
  details and does not repeat the unported Cradle star lifetimes.
- **network** — Controller, Cable, Antenna, Wireless Transmitter, Wireless Receiver, Item
  Collector and Chrono Dial items. Topics: blocks/cables joining, load rules, wireless
  transmitter/receiver pairing, transmitter range and window, Chrono Dial and collectibles,
  sky/wireless links. Port keeps join/controller/panel/cable rules; Chrono Dial and wireless
  remote windows are not in the 1.7.10 port.
- **distributor** — Stellar Distributor, FE Module, Source Module tag and Charging Module
  items and 4 recipes. Topics: module slots/clicking, range upgrades, linked/area mode,
  tiers table (above), cost + transfer loss, supplied-block list and reasons. Port has the
  block and FE/Charging modules; Source Module has no effect because Ars Nouveau is not in
  this port. Port chapter adds the real loss/distance and reserve rules.
- **quarry** — Basic Star Quarry and all eight Quarry Cards (Void, Silk, Fortune, Ores,
  Fluids, Fill, Orbital, Filter) plus Survey Tool, 3 recipes. Topics: six area fields and
  defaults (8×8×8, 1 ahead, 3 side), survey link/150% max side, output/buffer, cards and
  surcharges, Orbital mode, refill, six tier stats (area, blocks/s, Fortune), power/block and
  cards, safety rules, comparator/redstone. Port tables match `QuarryEngine` (Basic 2
  blocks/s for 800 FE/block, Singularity 120 blocks/s for 2,500 FE/block, up to 6 cards;
  Orbital 250,000 FE per haul; survey raises max side to 150%).
- **cosmos** — 9 item entries and 6 recipes: Meteorite, Star Shard, Sky Sensor, Gravity Lift,
  Starlight Lamps/Glass/Paths and Design Brush. Topics: meteor falls and craters, meteor
  showers on new moons, Sky Sensor redstone conditions/analog output, Sky Harvester catching
  meteors (10,000 FE, no crater, 1–3 star matter), Gravity Lift columns (64-block reach, 50 FE
  + 5 FE/block), Starlight recipes and dye colours, and the Design Brush for Stellar Gear.
  **Not ported**; only starlight decoration is in the port (`deco` package and `sky` chapter),
  no meteors, sensors, lifts, Star Shards from the sky or Design Brush.
- **stellar_gear** — 27 original item entries and 26 recipes: Drill, Stellar Steel, Star
  Cores, Star Anvil, Omni Mining upgrade, Blade, Bow, Exo armour, modules, gadgets (Gauntlet,
  Lasso, Bubble, Grenade, Formation items/orbit items/pedestals and satellites), Star Shield,
  pockets, charging and controls. Gear tier table: Netherite 250k FE, 2,000 FE/t, drill 9,
  blade 9; Red Dwarf 500k / 4,000 / 10 / 11; Yellow Star 1M / 8,000 / 11 / 14; Blue Giant 2M /
  16,000 / 12.5 / 18; Neutron Star 4M / 32,000 / 14 / 23; Singularity 8M / 64,000 / 16 / 31.
  Topics: crafting and charging, Star Cores/Omni Mining, drill and blade tiers and
  enchantments, bow draw/damage/plasma arrows, Exo armour tiers and effects (Night Vision,
  Solar Skin, Plasma Shield, Core Heat, Gravity Boots, Event Horizon, Flight), modules (level
  I/top level table), gadgets and orbit satellites, Star Pocket, charge warnings, controls and
  safety. Port keeps Drill, Blade, Bow, Star Shield, Exo armour, modules, Star Anvil and Star
  Wings; gadgets, pockets, enchantment-specific sections and orbit gadgets are not ported.
- **cabling** — Cabling labels only, plus the Toggle Bus item. Original: cable/panel labels
  and Toggle Bus. Port expands this to bundles/cable placement, panels and Toggle Bus in
  `cabling`.
- **storage** — 10 original item entries: Storage Connector, Item/Fluid/Energy/Chemical/
  Source/Soul Storage blocks, Interface, Storage Monitor, Creative Storage. Topics: own
  storage and carry, storage/chemical/source/soul tier tables, flow/priority/void, Interface
  exposure and filters, subnet, monitors, drain, compression, filters and fluids. Original
  storage tiers: Basic 4,000 items / 4×4,000 mB fluids / 1,000,000 FE / 4×64,000 chemicals /
  40,000 Source / 5,000 souls; Red Dwarf 16,000 / 6×8,000 / 4M / 256k / 160k / 20k; Yellow
  Star 64,000 / 8×16,000 / 16M / 1M / 640k / 80k; Blue Giant 256,000 / 10×32,000 / 64M / 4M /
  2.56M / 320k; Neutron Star 1,000,000 / 12×64,000 / 256M / 16M / 10.24M / 1.28M; Singularity
  unlimited. Port keeps Item/Fluid/Energy storage with the same limits; chemicals, Source and
  souls are not in 1.7.10, and the port chapter documents connector/interface/monitor/drain.
  Port storage blocks take the same item/fluid/energy tier values; huge stacks are split
  across block items and the Storage Monitor's exact clicks are documented in the port text.
- **terminals** — Terminal, Crafting Terminal, Calculator Monitor, Wall Terminal and Security
  Terminal items. Topics: search including `@mod`, search filter, toolbar sorting/category/
  craftable/available, hidden NEI items, black-hole/cosmos note, storage warnings, stock
  tooltip, history, recent orders, window controls, order dialog and rights/security. Port
  keeps search/toolbar/hidden/crafting/orders/window; Rights/Security, history and recent
  order sorting from 1.7.3 are not ported. The port adds the search-field details, order
  tree and power note.
- **autocraft** — Basic, Big and Huge Calculation Crafters. Topics: order planning from recipe
  graph, parallel jobs and machine choice, job failures, ETA and progress, chat ordering
  (`/scc order`), job UI, multiblock counts (Big 8 lattices + 4 spires = 9 units; Huge 24 + 8
  = 25 units) and upgrade stone counts. Port has crafters and the order dialog/tree/chat order;
  no Logic Calculator route and no ETA/preview features unless present in the port (the port
  chapter states what exists).
- **processing** — Basic Processing Calculator, Routing/Supply/Pattern modules, wall
  Processing Calculator, Actually Additions Reconstructor and Chisel calculators; recipes.
  Topics: machine detection and modules, custom/ordered recipes, lock/auto/batch, custom
  machinery, mod machine integrations (smithing, trading, composter, cooking pot, Create,
  casting, Immersive Engineering, etc.), enchantment, anvil, altars, pick/breaking and speed
  upgrades. The port keeps the Processing Calculator, current modules, custom recipes with
  stated limitations, GT machines and AE2 Inscriber (`gt` chapter); crafting-machine and
  altar integrations are not ported. The port explicitly marks `Reverse` and `Shared` as
  stored/UI settings the engine does not apply yet.
- **special** — Breaking Calculator, Transfer Calculator, Just Gooey Calculator, Just
  Transformation Calculator, Wormhole Gate and Wormhole Remote; recipes. Topics: breaking
  grades/overdrive, transfer modes/filters/sides, goo and transformation calculators,
  wormhole links/remote/style/redstone. Port only has the Transfer Calculator and its wall
  panel; it documents Transfer Calculator mode/filters/sides/crafting in `special`. The
  port's filters have no item-picker popup/tag/glob, and chemical/source/soul transport is
  not implemented.
- **automation** — Requester, Logic Calculator, Redstone Emitter, Calculator Monitor,
  Constructor, Destructor, Crafting Monitor, Job Accelerator and Controller items. Topics:
  stock requests, logic editor and example programs, logic nodes/sharing, rules,
  constructor/destructor, monitors, job accelerator, logic monitor, power and remote
  controller. Port keeps Requester, Redstone Emitter (normal + wall panel), Collector,
  Constructor, Destructor, monitors, Network Tool and Settings Card; Logic Calculator and
  Job Accelerator are not ported. The port's Automation chapter also documents the real
  monitor clicks, redstone emitter modes and per-tick behavior.
- **orderlists** — Order lists (named batch orders with top-up/order-extra modes, up to 256
  lines, network-stored), Schematicannon Clipboard material checklists, blueprint imports
  (Litematica `.litematic`, Create/structure `.nbt`, WorldEdit schematics, Building Gadgets
  copies; up to 256 lines) and Farm watch (up to 32 items, history, stop messages, stock
  warnings). **Not ported**; the port's equivalent building blocks are Requester rows and
  the terminal order window/tree.
- **tiers** — No item entries. Tier ladder table (per step ticks 40/20/10/5/2/1, parallel
  jobs 1/2/4/8/16/64, range bonus +0/+16/+32/+64/+128/+256), upgrade stones (crafting and
  applying), Breaking Calculator grades and Breaking Overdrive (base and steps 0..4,
  Chronon/s, blocks/s). Port keeps tiers/upgrade stones/range and removes Breaking
  Calculator/Overdrive.
- **sky** — Sky Harvester (normal, Big, Huge), Solar/Plasma/Pulsar/Horizon Prisms, Star Chart
  and Spyglass items and 11 recipes. Topics: five sky objects (Red Dwarf, Yellow Star, Blue
  Giant, Neutron Star, Singularity) with factors, Great Harvester structure/factors (Big 8
  mirrors + 3 masts ×4; Huge 24 + 5 masts ×12), lenses (Basic to Singularity, reach and
  harvest factors), prisms, yield bonuses (day/night, height, conjunctions, events), photon
  mode (split/share range), conjunctions (table) and Star Chart. Port keeps objects, lenses,
  prisms, photons, conjunctions, Great structures and starlight decoration; the 1.7.3
  `bonus` section is replaced by the port's actual tables and no Spyglass item is ported.
  The port's photon sharing range default is 16 blocks; its Great Harvester uses the same
  mirror/mast counts and factors as the port's structure/engine.
- **forge** — Star Forge, Forge Overclock and Forge Regulator items and 5 recipes. Topics:
  multiblock structure (8 frames, ≥1 Focus Pylon, clear above core; optional pylons speed
  charging), slots/recipe list, upgrades, structure events (collapse/supernova) and network
  rules; original Star Forge events are tied to Cradle content and are omitted. Port keeps
  structure, slots, upgrades, materials and Star Anvil; its guide states the current
  structure requirement (8 frames, ≥1 pylon, clear block above) and Anvil behavior.
- **cradle** — Stellar Cradle (normal, Big, Huge), Protostar Shell, Red Dwarf/Yellow Star/Blue
  Giant Seeds and Chronon; 8 recipes. Topics: multiblock (core, 8 frames, 4 corner confinement
  coils), Big (24 Cradle Decks + 2 Obelisks each corner) and Huge (48 Decks + 2 Obelisks)
  variants, seeds/ignition costs, star lives (above table), Supernova/Neutronium,
  interference ranking (100/50/25/12.5% within 64 blocks), black hole feeding (20,000 FE/item,
  20 FE/mB, max 40,000 FE/t; Chronon every 40 food items; 30-minute starvation), merge,
  keep-burning and rules. **Not ported**; Chronon/Star Shards are creative/server-supplied in
  this port and documented in `stellar_gear`/`forge`.
- **singularity** — No item entries. Lists tier 5 perks: Breaking Calculator Stasis,
  Calculation Crafter Event Horizon, Processing Time Dilation/Never Empty, unlimited storage,
  Transfer Wormhole. Port has no Breaking Calculator/Logic/processing time-dilation perks and
  has no dedicated chapter; tier 5 storage and gear stats are documented in `storage` and
  `stellar_gear`.
- **integrations** — 157 localization keys and 16 item entries. Covers JEI/EMI, Jade,
  Applied Energistics 2, Refined Storage, Building Gadgets 2/Construction Sticks, Effortless
  Building, Curios, FTB Quests, Mekanism (chemical storage, JEI conversions, chemical
  transfer), Ars Nouveau (Source Storage/Module), Industrial Foregoing Souls, Just Dire
  Things goo/transformation, QED, Re:Avaritia tables, Draconic Evolution fusion, Apothic
  Enchanting, Powah Energizing Socket, ProjectE EMC Link, Ender IO conduits, Logistics
  Networks, Easy Villagers, storage controllers, vanilla special blocks (smithing,
  stonecutter, brewing stand, furnaces, comparator), and the "no integrations" fallback.
  **Not ported**; 1.7.10 GTNH has no JEI/Jade and none of these compat layers were built.
  The port's `gt` chapter covers only implemented GTNH-facing features (GregTech machines/
  multiblocks/EU conversion, Distributor target rules, AE2 Inscriber adapter and NEI recipe
  pages for Star Forge/Anvil/Harvester).
- **tools** — Wireless Terminal, Wireless Crafting Terminal, Range/Infinite Range/Dimensional
  upgrades, Settings Card, Network Tool, Wrench, Design Brush, Facade and Star Logbook; 3
  recipes. Topics: terminals and antenna linking, upgrades, settings card, network tool,
  wrench, Design Brush for gear, facades, Star Logbook and pocket. Port keeps Wireless
  Terminal/Crafting Terminal, Antenna, Transmitter/Receiver, Wrench, Network Tool, Settings
  Card and the SCC Manual; Design Brush, Facade and Star Logbook are not ported. The port
  also documents the antenna receiver binding and the wireless link chunk-safe behavior.
- **observatory** — Stellar Observatory item and recipe. Topics: factory analysis, hologram
  status colours, time-series recording (12×5 min, 48 h, 30 days), tabs (Overview, Machines,
  Bottlenecks, Energy, History, Map), estimate algorithm and machine states. **Not ported**;
  the port has no Observatory block or recording, and the 1.7.3 chapter title key is missing
  in that version (`scc.guide.observatory` exists instead).
- **power** — No item entries. Topics: power mode, cost table (Network Cable 0.1, Storage
  Connector/panels 0.5, Network Terminal 1.0, Crafting Terminal 1.5, Processing Calculator
  1.0, with modules 1.5, Calculation Crafter 2.0, Breaking Calculator 2.0, Antenna/wireless
  2.0, Range +4.0, Infinite +40, Dimensional +96, Sky Harvester 2.0, Wormhole Gate 3.0,
  Stellar Distributor 4.0 (+0.1 per block), Job Accelerator 5.0 FE/t), upgrades, server
  settings, designs and `/scc` commands (power, list, reloadconfig, balance, profile,
  orbitvisuals, doctor, selftest, unstick, drain, meteor, conjunction, shower jump).
- **recipes** — No item entries except one recipe block. Topics: recipe catalogue/scan,
  rescan, JEI, recipe categories, block/machine recipe rules, network rules, materials,
  tags and why a recipe is unavailable. Port rewrites this for the CraftingManager/Forge
  recipe cache, NEI pages and the guide itself.

### 2.6 Original language layout

`x/assets/scc/lang/*.json` had 1,128 keys starting `scc.guide.` in both `en_us` and `pt_br`.
The 34 key families were: `integrations` 157, `stellar_gear` 135, `tips` 75, `processing` 59,
`terminals` 57, `quarry` 51, `sky` 47, `storage` 45, `cell` 41, `cosmos` 40, `automation` 35,
`cradle` 35, `first` 32, `distributor` 28, `chapter` 27, `power` 27, `orderlists` 24,
`recipes` 24, `network` 22, `observatory` 22, `energy` 20, `special` 20, `tools` 20, `forge`
19, `overview` 14, `start` 14, `autocraft` 13, `singularity` 9, `tiers` 9, `cabling` 3 and
the single keys `item`, `next`, `prev`, `title`. Separate keys included `item.scc.guide` and
`scc.tab`.

The port keeps 591 `scc.guide.*` keys in both languages (562 in `scc_guide/lang`, 29 in
`scc_distributor/lang`), plus `item.guide.name`, `key.scc.guide`, `key.categories.scc` and
four `/scc guide` help/command keys in `scc_guide/lang`. The cell keys (`scc.guide.cell.*`)
are shared between chapters and use the same literal/slug rule as 1.7.3; the port added
cells for values and table headings that the old guide hard-coded in English.

## 3. Original behavior not in this port

The omitted original chapters are omitted because their features do not exist in the 1.7.10
GTNH port; writing them as if they existed would violate the rule that every guide sentence
must be true.

| Original chapter | Missing feature in the port | Where the port points instead |
|---|---|---|
| `cosmos` | Meteors/meteor showers, Sky Sensor, Gravity Lift, Sky Harvester meteor catching, Design Brush, sky Star Shards | Starlight decoration and Design Brush-free gear are in `sky`/`stellar_gear`; Chronon/Star Shards are creative/server supply. |
| `cradle` | Stellar Cradle (all sizes), star seeds/lives, black hole, Chronon production | Star Forge in `forge`, Star Shards/Chronon notes in `stellar_gear`/`forge`. |
| `singularity` | Breaking Calculator Stasis, Processing time dilation/never-empty, Transfer Wormhole, Logic/other Singularity-only perks | Tier 5 stats in `tiers`, `storage`, `stellar_gear`; Transfer Calculator in `special`. |
| `orderlists` | Order lists, Schematicannon clipboards, blueprint import, farm watch | Requester rows and order window/tree (`automation`, `autocraft`). |
| `integrations` | JEI/EMI, Jade, AE2/RS/ProjectE/Mekanism/Ars/IF Souls/Just Dire Things/Avaritia/ETC compat | New `gt` chapter covers only implemented GT, AE2 Inscriber, Distributor rules and NEI pages. |
| `observatory` | Stellar Observatory block, recording, hologram, tabs/estimates | Network Tool/terminal network report and `power` commands. |

The original path is worth keeping as a historical note: in 1.7.3 the item itself opened
the screen on the client and the command sent a packet to open it at a chapter/head. In this
port the item sends the same kind of open packet server-side, because 1.7.10's item use runs
on both sides and the screen is client-only. Original `/scc guide` accepted only a word
chapter and optional word head; the port keeps that argument shape and adds tab completion
for chapter and head from the live chapter table.

Omitted or reduced sections inside ported chapters (all because the underlying feature is not
implemented in the port): Breaking Calculator and Overdrive (was in `tiers`/`special`),
Chrono Dial and wireless remote windows (`network`), Source/Chemical/Soul storage and
Creative Storage (`storage`), terminal rights/security/history and recent-order sorting
(`terminals`), ETA/order-strip and chat-order details that the port does not have (the
`autocraft` chapter documents only the order window, tree, recent orders and power that
exist here), most processing mods and enchanting/anvil/altar integrations (`processing`),
Logic Calculator and Job Accelerator (`automation`), gadgets/orbit/pocket gear
(`stellar_gear`), Design Brush/Facade/Star Logbook (`tools`), Star Forge collapse/supernova
events (`forge`), Spyglass (`sky`), and old wiring of power costs for blocks that do not
exist (`power`). Each replaced section in the port has a short pointer to the real feature
rather than dead text.

## 4. The 1.7.10 port

### 4.1 Chapter map (23 chapters)

| Port chapter | Title key | Icon | Main content |
|---|---|---|---|
| `first` | First 30 Minutes | Guide item | Quick-start steps, recipes, blocks to craft next, links. |
| `tips` | Useful tips | Protostar Shell | Search, manual/item pages, terminal, shortcuts. |
| `overview` | Overview | Cable | One-network overview and block list. |
| `start` | Getting Started | Controller | Controller/cable/connector/terminal steps and toolbar. |
| `energy` | Power Supply | Basic Energy Storage | Storage tiers, battery/connector/cost, links. |
| `network` | The Network | Cable | Joining, Controller, panels, cables. |
| `distributor` | Stellar Distributor | Basic Distributor | Intro, tiers, modules, linked/area, list, range, costs (texts in `scc_distributor`). |
| `quarry` | Star Quarry | Basic Star Quarry | Survey, cards, Orbital, power, safety. |
| `sky` | The Sky | Sky Harvester | Objects, lenses, photons, conjunctions, Great Harvester, power, Starlight decoration. |
| `stellar_gear` | Stellar Gear | Stellar Drill | Power, tier table, drill, blade, bow, Exo, modules, Star Anvil. |
| `cabling` | Cabling | Cable | Cable basics, panels, Toggle Bus. |
| `storage` | Storage | Basic Item Storage | Connector, Interface, Monitor, Drain, tier note. |
| `terminals` | Terminals | Crafting Terminal | Search, toolbar, window, hidden items, crafting/orders, power. |
| `autocraft` | Autocrafting | Basic Calculation Crafter | Great crafters, orders, recipe tree, recent, power. |
| `processing` | Processing | Basic Processing Calculator | What/Modules/Custom/GT with limitations. |
| `gt` | GregTech & GTNH | Star Forge | GT single/multiblock machines, power/Distributor, AE2 Inscriber. |
| `special` | Transfer Calculator | Basic Transfer Calculator | Modes, filters/limits, sides, crafting. |
| `automation` | Automation | Requester | Requester, Redstone Emitter, Collector/Constructor/Destructor, monitors, tools. |
| `tiers` | Tiers & Upgrades | Basic->Red Dwarf stone | Values, stones, range upgrades. |
| `forge` | The Star Forge | Star Forge | Structure, slots, upgrades, materials, Star Anvil. |
| `tools` | Items & Tools | Network Tool | Wireless network, tools, manual. |
| `power` | Power & Config | Controller | Costs, window, upgrade all, settings, commands. |
| `recipes` | Recipes & NEI | Calculator Monitor | Recipe lookup/prep, tree, this guide. |

Every port chapter has at least one heading. `gt` is new; `special` is now the Transfer
Calculator chapter. `distributor` continues to use `scc_distributor` localization keys so the
package owns all of its own texts; it adds only `scc.guide.distributor.intro`.

### 4.2 Port behavior added to the book

- **Header search** in `GuideScreen`: a compact field in the header (hidden only if narrower
  than 44 px). Enter jumps to the first result; Escape clears/unfocuses when focused; results
  show chapter and snippet and clicking jumps to the chapter/part. Pure logic lives in
  `GuideSearch` and is tested with accents, word order, empty/null queries and randomized
  conserved matches.
- **Item pages and NEI**: `GuideIndex` records the first ITEM or RECIPE occurrence of each
  item (identity map by Item; first occurrence wins) as a chapter+head location. The guide
  item tooltip shows the open/search hints; holding the manual's key (default `G`) while
  hovering an inventory slot or NEI item opens its page; clicking an item picture/recipe slot
  opens NEI recipe (left) or usage (right). Tooltips on item/recipe slots list recipe/usage
  hints.
- **Recipe pictures** (`GuideRecipes`): live `CraftingManager` recipes (shaped, shapeless,
  Forge `ShapedOreRecipe`/`ShapelessOreRecipe`), then `ForgeRecipes.forging()` fallback;
  shapes are normalized like 1.7.3 (1-wide/1-high offsets), ore alternatives cycle once per
  second; result stacks are copies; `Shown` exposes forge/energy/slot/option accessors. The
  cache is keyed by **Item and damage** (see bugs below) and invalidated by
  `clearCache()`.
- **Viewport** (`GuideViewport`): pure chapter selection/sidebar/content scroll clamping,
  wrap/navigation, reveal selected chapter, scroll to heading. `GuideScreen` uses it for all
  scrolling and keyboard/wheel behavior.
- **Text** (`GuideText`): translates `scc.*`, `item.*`, `tile.*`, `container.*`; supports
  formatted args, item names, table cells and slug fallback; headless tests return raw keys
  when Forge's language map is not loaded.
- **Icons** (`GuideIcons`): resolves Items/Blocks with fallbacks before preInit; `item(...)`
  entries are icon-only and take their name from the stack while their key supplies the
  description.
- **Item and registration** (`ItemGuide`, `GuideMod`): max stack 1, unlocalized name
  `guide`, texture `scc_unofficial:guide`, right-click sends the open packet server-side;
  shapeless book + redstone recipe in postInit; registered on `SccPort.tabStorage`; model flip
  property integrated into `ItemModelCatalog`/`ItemModelClient`.
- **Network** (`GuideNetwork`, `GuideOpenMessage`): channel `scc_guide`, message id 0
  client-bound, chapter/head trimmed and truncated to 64 ASCII bytes; malformed payloads are
  ignored.
- **Command**: `/scc guide [chapter] [head]` (max 3 args, player only), with chapter/head
  suggestions in `CommandNetwork`; `SccHelp` advertises the topic and `SccHelpTest` loads both
  `scc_unofficial` and `scc_guide` language files. Note that `ControllerCommandLogic` is
  reserved by another task, so the guide suggestion is appended in `CommandNetwork` rather
  than in the controller suggestion helper.
- **Language**: `scc_guide/lang/{en_US,pt_BR}.lang` loaded by `GuideLang`; all guide keys
  exist in both languages with matching placeholders. `TranslationTest` includes the new
  domain and allows the shared equal values (`key.categories.scc`, `scc.guide.cell.base`,
  `.fe`, `.fe_t`, `.ticks`, `scc.guide.storage.interface`). The large English `scc.guide.*`
  cells that are proper names/units are intentionally identical in Portuguese.
- **Creative tab reservation**: the port registers the manual on the SCC creative tab
  (`SccPort.tabStorage`), so it appears in the tab. `SccTab` is reserved by another active
  task (`breaking-calculator`), so this worktree did not edit `SccTab.ORDER`; the manual is
  therefore sorted into the tab as an unknown-order item (at the end) rather than first. The
  reservation must be respected or the first-position entry merged by whoever owns `SccTab`.
- **NEI test reservation**: `NeiRecipePagesTest` is also reserved by `breaking-calculator` and
  was not edited; its creative-tab order assertion stays at the pre-guide count (210), which
  still holds because `SccTab.ORDER` was not changed. The guide's vanilla shapeless recipe is
  registered by `GuideMod` and is visible through NEI's standard crafting recipes.

### 4.3 Verified port facts used in the guide text

The guide text was audited against the port sources after the initial copy; important
corrections made to both languages:

- Overview: most blocks/items are crafted, not "everything" (Chronon/Star Shards have no
  survival source).
- Energy: Controller buffer 4,000,000 FE / 100,000 FE/t, bills every 20 ticks; energy
  storage 1/4/16/64/256M/unlimited FE; network cost is separate from machine operation;
  `powerFactor` scales only the Controller running-cost bill; `/scc power off` waives SCC
  costs.
- Quarry cards: Void +10%, Silk +50%, Fortune +100%, Ores +10%, Filter +10% on per-block
  cost; Fill charges 25% of base cost per filled spot; Fluids charges half base cost per
  fluid removed; Orbital pays 250,000 FE per haul (not a 25% surcharge). This matches
  `QuarryEngine` rather than repeating the old card tooltip alone.
- Quarry safety/power/survey: 120 blocks/s and 2,500 FE/block at Singularity, six cards,
  survey raises allowed side to 150%, safety/never-load-chunks rules.
- Stellar gear: higher tiers add the stats in the table and unlock tier effects where listed
  (not every tier of every piece has an effect); Exo armour defense is fixed per armour slot
  while toughness and FE hull capacity rise; Star Shield and Star Wings behavior as
  implemented.
- Storage: no fixed slot limit vs total capacity, huge counts split across block items, exact
  monitor click/fluid behavior, no fluid/chemical/source/soul claims.
- Terminals/orders: order assignment and no internal buffer, pending jobs stay stored, order
  tree and picker behavior, terminal crafting grid refill/clear, no fake right/security
  features.
- Processing: machine detection/recipe maps, routing manual cycles and Supply toggles,
  Reverse/Shared settings stored but not applied by the engine (explicitly stated), GT
  single/multiblock/AE2 rules, Distributor EU rules.
- Special: Transfer filters have no picker popup/tag/glob; cursor/Shift-click adding,
  right-click clear/fluid toggle, Shift+left deny, Shift+right exact; side modes and energy
  mode; no chemical/source/soul transport.
- Sky/forge/automation: photon share range 16 by default, no "every other second" invented
  pulse timing, unique window numbers/links, no dead settings; Forge structure and Anvil
  rules; Star Anvil accepts any gear including Star Shield; Chronon/Star Forge recipes and
  Chronon costs; Red Dwarf Seed 120,000 FE, Stellar Steel 20,000 FE in forged recipes.
- Distributor: Source Module inert because Ars Nouveau is absent from 1.7.10 GTNH; FE and
  Charging modules real; loss/distance rules and reserve from config.
- Network/cabling: panels are separate blocks dropped separately; cables don't host panels;
  winding/labels wording matched to current blocks.

## 5. Tests and verification notes

New tests (under `src/test/java/io/github/miguelsilvaporto/sccport/guide/`):

- `GuideContentTest` — unique chapter ids/heads/links/icons/images; every `scc.guide.*` key in
  `scc_guide`/`scc_distributor` exists in both languages with matching placeholders; cell
  keys exist; `GuideIndex` maps items and the guide item points to `tools#guide`.
- `GuideSearchTest` — case/accent/word-order search, empty/null queries, snippets, stable
  order and live document indices.
- `GuideRandomTest` — seeded random search compared with a reference implementation, and
  seeded random viewport 500-step runs checking clamping/wrap/no out-of-bounds invariants.
- `GuideRecipesTest` — shaped 2×2/1×1 offsets, shapeless/invalid targets, ore alternatives
  and 1s cycling, cache invalidation, result copy, Star Forge fallback energies, damage-keyed
  cache and damage ranking.
- `GuideWindowTest` — viewport behavior, open-message trimming/truncation/roundtrip and
  malformed payloads, guide item max stack/tooltips, `GuideText` fallback/cells and chat
  translation sanity.

Related existing tests updated or exercised: `TranslationTest` (new domain and allowed equal
keys), `SccHelpTest` (new help topic and loads guide language), `ItemModelResourcesTest`
(three new model paths), `SccTabTest` (reverted to original because `SccTab` is reserved),
`NeiRecipePagesTest` (untouched, original count still valid), `CommandSuggestionsTest`
(controller helper unchanged), `ControllerCommandLogicTest` (unchanged). Tests can fail:
deliberate rule breaks were run and reverted during development (see final validation log).

Limitations of this verification: unit tests run headless; they do not open a GL window,
exercise Forge's `LanguageRegistry` at runtime, or send the packet to a live client. The
client-only `GuideScreen`, `GuideClientEvents`, `GuideHover` and `NeiRecipeOpener` reflection
paths compile and their pure logic is tested, but a real client/server reviewer must test
the visual window, NEI hover/click, item flip model, language switching and `/scc guide`
tab completion in game. In addition, two files needed for the original-first tab order and
its NEI count assertion (`SccTab`, `NeiRecipePagesTest`) are reserved by another task and
were deliberately not modified here; the guide remains in the SCC creative tab sorted last
until that owner/merge places it first.

## 6. Reviewer steps in game (suggested pyramid)

1. Creative tab: SCC Manual exists in the SCC tab (currently last because `SccTab` is
   reserved); take it and check max stack 1 and tooltip lines (`Right-click to open`,
   search/open hint).
2. Craft shapeless book + redstone -> SCC Manual; verify recipe appears in NEI; verify guide
   item model exists and flips while screen open.
3. Right-click the manual and `/scc guide`; check header title, sidebar chapters, prev/next,
   wheel/keys, chapter links, item tooltips and recipe picture grids (including the Great
   Harvester picture in The Sky).
4. Type in header search (case/accent/word order), Enter first result, Escape clear, click
   result; click an item picture / recipe slot to open NEI recipe/usage; hover an indexed item
   in inventory or NEI and press G to open its page; click an item without a page (no crash).
5. `/scc guide quarry`, `/scc guide quarry cards`, `/scc guide bad bad`; run from console
   (player-only refusal); Tab complete `/scc ` -> guide, chapter and head; `/scc help guide`.
6. Switch language en_US <-> pt_BR (F3+T or options) and reopen; check both languages for
   missing keys/raw keys, placeholder order, and long text clipping.
7. Spot-check corrected facts in game: Distributor Source inert, Quarry card costs, Exo
   tough/hull, Storage Monitor clicks, Terminal search/crafting, Transfer filter clicks,
   Star Anvil/Forge recipes and NEI pages, GT machine/Inscriber notes.
8. Ensure no errors/NPE, no chunk loads while guide is open or command opens pages, and GL
   state/window draw is restored after closing/dragging/scrolling.
