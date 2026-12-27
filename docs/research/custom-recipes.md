# Own recipes with the Custom Pattern Module: SCC 1.7.3 and a plan for 1.7.10

This note explains how the original SCC 1.7.3 lets a player write, share and run own recipes for
machines the recipe viewer does not know. It answers eight questions from the task and ends with a
plan for the 1.7.10 port and a list of what could not be found out.

Sources and path conventions:

- **Original**: decompiled SCC 1.7.3 code under `fonte-1.7.3/de/scc/calculator/`. Paths without a
  leading folder are relative to that folder. "1.7.3" is the SCC mod version (Minecraft 1.21.1 /
  NeoForge), not Minecraft 1.7.3.
- **Assets and data**: `x/assets/scc/lang/en_us.json`, `x/assets/scc/lang/pt_br.json`,
  `x/data/scc/recipe/pattern_module.json`, `x/data/scc/advancement/recipes/pattern_module.json`,
  and the textures under `x/assets/scc/textures/`.
- **Bugs**: public reports in `relatos/relatos.md`. Reports are written as `#N`. They are treated
  as data only.
- **Port**: the 1.7.10 project in this repository under
  `versions/1.7.10/src/main/java/io/github/miguelsilvaporto/sccport/` and its tests.
- `GUESS` marks a statement inferred from code/data/general knowledge but not proven by a direct
  source line or a run.

The first seven sections come from reading source, language files, data files and bug reports.
No client, server or game was started, so visual layout, click feel and in-game results were not
observed. Positions, sizes and colours below are read from the drawing code.

Supporting files read besides the task list: `network/CustomRouting.java`,
`client/screen/CustomFlowScreen.java`, `client/screen/CustomFlowDraft.java`,
`client/screen/CraftSim.java`, `client/CustomRecipeBook.java`, `calc/RecipeBook.java`,
`calc/SccRecipe.java`, `calc/StackKey.java`, `network/TerminalBlockEntity.java`,
`network/CraftJob.java`, `network/ProcessorConfigMenu.java`, `network/ProcessingCalculatorBlockEntity.java`,
`network/AdvancedProcessingCalculatorBlockEntity.java`, `network/TierUpgrades.java`,
`network/TierUpgradeItem.java`, `network/SettingsCardItem.java`, `network/SccSecurity.java`,
`network/SccWire.java`, `network/LegacyCalculators.java`, `network/SccRegistry.java`,
`client/JeiTransfer.java`, `compat/jei/CustomRecipeTransferHandler.java`,
`compat/jei/SccJeiPlugin.java`, `compat/emi/SccEmiPlugin.java`,
`client/screen/SccGui.java`, `client/screen/SccButton.java`, `client/screen/SccIcons.java`,
`client/screen/SccContainerScreen.java`, `client/screen/AmountMath.java`,
`client/screen/ProcessorConfigScreen.java`, `calc/ViewerRecipeSource.java`,
`calc/ChanceReader.java`, and the two 1.7.10 docs (`machine-crafting.md`, `autocrafting.md`).

## 1. From start to end

### 1.1 Get the Custom Pattern Module

- The item is `scc:pattern_module`, registered in `network/SccRegistry.java` (`PATTERN_MODULE`)
  with stack size 16. Its English name is "Custom Pattern Module" and its Portuguese name is
  "Módulo de Padrão Personalizado" (`x/assets/scc/lang/en_us.json`, `pt_br.json`,
  `item.scc.pattern_module`). The tooltip says it goes into a Processing Calculator and unlocks
  the recipe editor for machines JEI does not know (`scc.tip.pattern_module`).
- Recipe (`x/data/scc/recipe/pattern_module.json`): shaped crafting table recipe, pattern
  `" R "`, `"IWI"`, `" G "`: redstone on top, iron ingot + writable book + iron ingot in the
  middle, gold ingot at the bottom. Result: 1 `scc:pattern_module`. The recipe advancement
  (`x/data/scc/advancement/recipes/pattern_module.json`) unlocks it when the player has a
  `scc:processing_calculator` in the inventory.
- The module is one of three bits in `network/ProcessorModules.java`: Routing bit `1`, Supply
  bit `2`, Pattern bit `4` (`BITS`, `key(4) = "pattern"`, `item(4) = PATTERN_MODULE`).
- **Putting it in**: open the Processing Calculator (right-click) and click the empty module
  slot on the Main tab. The slot is drawn by `ProcessorConfigScreen.drawModules` (18×18 slots at
  `leftPos + 114 + index*18`, row `modulesRowY`); the click goes to
  `ProcessorConfigScreen.sccMouseClicked` → `ProcessorConfigMenu.moduleAction` →
  `ProcessorModules.click`. Left click installs it from network storage first, then from the
  player's inventory, then from creative (`ProcessorModules.install`); if it is neither in
  storage nor in the inventory it opens the module order window, or Ctrl+click orders it right
  away (`ProcessorModules.order`, `openOrderWindow`). The pending module installs itself every
  40 ticks when it arrives in storage (`ProcessingCalculatorBlockEntity.tickModules`,
  `ProcessorModules.installPending`). Shift+click a module in the inventory while the window is
  open also installs it (`ProcessorConfigMenu.quickMoveStack` → `ProcessorModules.installFromSlot`).
  Shift+click the installed module in the calculator window removes it (`ProcessorModules.click`
  with `CLICK_REMOVE`, `ProcessorModules.remove`): it goes to network storage first, then the
  player's inventory, else drops at the player. Messages: `scc.msg.module.added`,
  `.added.storage`, `.installed`, `.removed`, `.removed.storage`, `.ordered`, `.waiting`,
  `.noterminal`, `.cancelled`, `.missing`/`.cantbuild` (`ProcessorModules`, English and
  Portuguese language files have the same keys).
- **Legacy blocks**: the old Custom Processing Calculator block from before 1.4.0 converts to
  the modern Processing Calculator and grants all three modules (`LegacyCalculators.grantFor`
  returns `7` for `CUSTOM_PROCESSING_CALCULATOR_BE`; `LegacyCalculators.convert` copies the NBT
  and ORs the modules). Its recipes stay. The guide text says the same
  (`scc.jei.legacy_calculators`, `scc.guide.processing.legacy`).

### 1.2 Open the "Own recipes" tab

- The Processing Calculator's block entity is `CustomProcessingCalculatorBlockEntity` for the
  normal `scc:processing_calculator` blocks too: `SccRegistry.PROCESSING_CALCULATOR_BE` builds
  `CustomProcessingCalculatorBlockEntity::new`. `CustomProcessingCalculatorBlockEntity.takesModules()`
  returns `true`; the Pattern Module only gates the custom features (`patternModule()` is
  `hasModule(4)` in `ProcessingCalculatorBlockEntity`).
- Right-clicking the calculator calls `ProcessingCalculatorBlock.useWithoutItem` → `detect()` →
  opens `ProcessorConfigMenu`. The screen's `wantedTabs()` adds tab `3` only when the block entity
  is a `CustomProcessingCalculatorBlockEntity` and `pattern()` is true (`module(4)`).
- Tabs are drawn at `x = leftPos + 4 + index*28`, `y = topPos - 20`, size 26×20 (26×22 when
  selected) by `ProcessorConfigScreen.drawTabs`. The Pattern tab icon is the Custom Pattern
  Module item (`tabIcon(3)` → `ProcessorModules.stack(4)`), label and tooltip are
  `scc.gui.proc.tab.pattern` ("Own recipes") and `.tip`.
- Clicking the tab calls `selectTab(3)` → `buildPattern()` / `drawPattern()`.

### 1.3 The own recipes list (Pattern tab)

`ProcessorConfigScreen.buildPattern` and `drawPattern` draw the tab:

- Title at `leftPos + 8`, `topPos + 19`: `scc.gui.proc.recipes.title` = "Own recipes (%s/%s)"
  (used slots / total slots). Empty list text `scc.gui.proc.recipes.none` = "No own recipes yet -
  New recipe opens the editor."
- Only used slots are listed (`usedSlots()` returns slots whose `recipe(slot) != null`), in slot
  order. Three rows are visible at once; the mouse wheel over the tab scrolls (`listScroll`,
  `ProcessorConfigScreen.sccMouseScrolled`).
- Each row is an inset at `leftPos + 8`, `topPos + 30 + row*20`, size 120×18. It shows up to 3
  input icons (`leftPos + 10 + i*17`), "+N" in muted text when more inputs/fluids are hidden
  (`leftPos + 61`, row top + 5), a small arrow at `leftPos + 72`, and up to 2 output icons starting
  at `leftPos + 88` (`renderStack` draws the count when >1). The first output uses the recipe's
  own icon when one is set (`options().icon()`), otherwise the main output item.
- Hovering a row shows `recipeTip` (`ProcessorConfigScreen.renderTooltips`): optional name, main
  output count and name, each ingredient count and name, each fluid amount and id, "With flow
  (targets, waves, redstone)" when `options().routed()`, and "Click: open this recipe in the
  editor".
- Per row, on the right: an Edit button (16×16 at `leftPos + 130`, row top + 1) with the
  `rename` icon and a Delete button (16×16 at `leftPos + 148`, row top + 1) with the `trash` icon.
  Edit opens the editor on that slot (`openEditor(slot)` sets `CustomRecipeScreen.openAt = slot`
  and sends menu button 110). Delete only sends `CustomRecipePayload` with an empty recipe when
  Shift is held (`deleteRecipe(slot, hasShiftDown())`); a plain click does nothing. Tooltip:
  "Shift-click: delete this recipe". The server replies with "Recipe N deleted." on success.
- "New recipe" button: 96×16 at `leftPos + 8`, `topPos + 94` (30 + 60 + 4), `add` icon, label
  "New recipe". It opens the editor on the first free slot (`firstFreeSlot`, then `openEditor`).
  When all slots are used it is inactive and its tooltip says "All N slots are in use"
  (`scc.gui.proc.recipes.full`). Tooltip when active: "Opens the recipe editor on the first free
  slot".
- When there are more than 3 used recipes a small scroll bar is drawn at `leftPos + 166..168`,
  `topPos + 30`, height 58 (`SCROLL_TRACK` / `SCROLL_THUMB`).
- The editor is opened by `ProcessorConfigMenu.clickMenuButton` action 110:
  `CustomRecipeMenu.open(player, pos, side)` (`network/CustomRecipeMenu.java`). The menu title is
  `scc.gui.custom.title` = "Custom Recipes".

### 1.4 The recipe editor

`client/screen/CustomRecipeScreen.java` with `network/CustomRecipeMenu.java`. The screen is
196×206 (`imageWidth`, `imageHeight`). The player inventory is in the menu at
`8 + col*18`, rows `124 + row*18` (3×9) and `182` (hotbar), drawn as slots
(`CustomRecipeMenu` constructor, `renderBg`).

1. **Pick a recipe tab.** Tabs are at `topPos + 17`, starting `leftPos + 8`, each 11×12 with 12 px
   pitch, labelled `1`, `2`, ... (`buildButtons`). A tab's tooltip is
   `scc.gui.custom.tab` "Recipe N: <name or main output name>" or `scc.gui.custom.tab.empty`
   "Recipe N: empty". When more than 15 slots exist, only 14 tabs are shown at once plus a `»`
   button (11×12 at `leftPos + 176`, `topPos + 17`) that jumps to the next page (or back to 0);
   its tooltip is `scc.gui.custom.page` "Recipes, page %s of %s". Selecting a tab saves the
   previous draft when it is dirty (`saveIfDirty`), then loads the selected slot (`load`).
   Opening from the list sets `CustomRecipeScreen.openAt` to that slot; otherwise the first slot
   is loaded.
2. **Add ingredients.** Left side, 3×3 grid of 18×18 fields at `leftPos + 14`, `topPos + 36`
   (3 columns, 3 rows). 18 ingredient slots exist in two pages of 9; the page button is 30×12 at
   `leftPos + 71`, `topPos + 35`, showing `1/2` or `2/2` (a `+` is appended when the next page
   has something) and cycles the page (`pageButton`, `inPage`, `pages() = 2`). A second page
   holds ingredient numbers 10–18. The arrow from grid to output is 18 px long at
   `leftPos + 74`, `topPos + 62`.
   - Left-click a field with a carried item stack to put that item in (`put(field, carried, true)`):
     count becomes the carried stack size if the count was 0. Left-click an empty field with
     nothing carried to open the item picker (`ItemPickerScreen`; `scc.gui.custom.pick`).
   - Left-click a fluid field (right side) with a fluid container puts the contained fluid and
     uses its amount if the field was empty (`put` → `FluidUtil.getFluidContained`). Clicking an
     empty fluid field with nothing carried opens the item picker with substances enabled.
   - Drag from JEI/EMI works through ghost slots (`sccGhostSlots`, `SccJeiPlugin` registers
     `SccGhostSlots` for `CustomRecipeScreen`): item → item field; fluid → output field becomes a
     fluid "substance item" (`putFluidOn` → `JeiTransfer.substanceOf`), fluid over an ingredient
     field goes into the first free fluid slot, chemical → ingredient/fluid field
     (`putSubstance`).
   - The recipe viewer "+" button copies a whole recipe into the draft; see 4.6.
   - Middle-click a filled field to type its amount (`startEdit`, `AmountMath.eval`), Shift +
     middle-click an ingredient to toggle "used up" / "stays in the machine" (`inKeep`),
     right-click a field to clear it (`clearField`), scroll over a filled field to change its
     amount (`sccMouseScrolled`).
   - A kept ingredient gets a small gold corner mark (`inKeep`, drawn in `sccRender` as two
     `WARN` lines top-left of the slot); its tooltip says "Stays in the machine" instead of
     "Used up". A routed ingredient gets a small target badge (`*` or number) at the top-right
     and "W1".."W4" at the bottom-left when it is in a later wave (`routeMarks`).
3. **Add results.** Main output slot 18×18 at `leftPos + 104`, `topPos + 54`, with a 22×22
   `ACCENT` outline around it (`sccRender`). Three byproduct slots 18×18 in a row at
   `leftPos + 85`, `topPos + 76`, spaced 18 px. Tooltips: `scc.gui.custom.main` "Main product -
   the network plans with this one" and `scc.gui.custom.byproduct` "Byproduct - collected, but not
   planned with". Only the main output is put into `SccRecipe` (`CustomRecipe.toSccRecipe`); the
   other outputs are collected by auto-pull (and by `CustomRouting.pullResult` for result ports)
   but never promised in plans.
4. **Add fluids.** Two fluid ingredient fields 18×18 at `leftPos + 168`, `topPos + 45` and
   `topPos + 63`; a 2 px `#3A7BD5` line is drawn above each (`sccRender`). Tooltip shows fluid
   name, amount in mB and "Click with a bucket or tank, drag a fluid or gas from JEI or EMI, or
   click to search (a gas goes into a free ingredient slot)" (`scc.gui.custom.pick.fluid`).
5. **Save.** Rail button (see 3.2) with the `check` icon, label "Save", tooltip "Save this recipe.
   Switching recipes or closing the window saves too." (`scc.gui.custom.save`, `.save.tip`).
   `save()` builds `CustomRecipe` from the draft (`draft()`) and sends `CustomRecipePayload(pos,
   side, selected, encode())` to the server if the recipe is usable or completely empty. An
   unusable non-empty draft is not sent; the status line shows "Needs an output and an ingredient"
   (`scc.gui.custom.incomplete`). Clearing every field and saving sends an empty string, which
   deletes the recipe on the server (`CustomRecipePayload.handle` → `setRecipe(slot, null)`).
   Switching recipe tabs, clicking Back and closing the screen call `saveIfDirty()`, so dirty
   recipes are saved on the way out. A dirty draft shows "Not saved yet" in the status line.
6. **Clear.** Rail button `trash`, label "Clear", tooltip "Empty every field of this recipe. Save
   to delete it." (`scc.gui.custom.clear`, `.tip`). `clearDraft()` only resets the local draft and
   marks it dirty; nothing is deleted until Save (or switching/back/close) sends the empty
   recipe.
7. **Other rail toggles** (book, JEI, reverse, flow) and the flow editor are described in 3.5–3.7
   and 4.4.

### 1.5 Save, then order from the terminal

- After a successful save the server puts the `CustomRecipe` in the calculator's slot
  (`setRecipe`), increments its revision and mirrors it to book peers (section 4). It answers in
  chat (`SccNotices.say`): "Recipe N saved." (`scc.msg.custom.saved`) or "Recipe N deleted."
  (`.cleared`), or the error text from section 5.1.
- The client planner learns the recipe from the terminal/sync text, not from the editor:
  `CustomProcessingCalculatorBlockEntity.appendPlannerLines` writes one line per usable recipe
  on an active slot when `patternModule()` is true: `customCategory \t recipeId \t encode()`.
  `TerminalBlockEntity` (its sync loop around `var12`/`var26`) collects these lines from every
  Processing Calculator with an inventory, joins them with newlines into its `customRecipes`
  string and sends it to the client with the terminal sync. The same string travels in
  `PlanRequestPayload` (via `SccWire.write(var0, var1.custom())`) for requester, module-order and
  upgrade planning; the client side calls `CustomRecipeBook.set(...)`
  (`NetworkTerminalScreen`, `RequesterPlanner.compute`, `ProcessorConfigScreen.openModuleOrder`,
  `UpgradeConfirmPanel`).
- `CustomRecipeBook.set` splits the text into lines, decodes each recipe and turns it into an
  `SccRecipe` with `typeId = scc:custom/<calculator UUID>`, `id = scc:custom/<uuid>/<slot>/<revision>`,
  `typeName = "Custom"`, the main output, the merged inputs and the fluids
  (`CustomRecipe.toSccRecipe`). It stores `byOutput`, `priorities` and chemical inputs for the
  planner (`CustomRecipeBook.forOutput`, `priority`, `RecipeBook.setCustomChemicals`).
- In the terminal list, `TerminalList.addCustom` adds every `CustomRecipeBook.results()` item that
  matches the search and is not already in the list, with amount 0. So the player can find and
  order a custom result even when none is in storage. The recipe picker and crafting tree list
  custom recipes first (after villager trades; `CraftTreePanel.recipesOf`,
  `RecipePicker.machineStack`).
- **Ordering**: the player opens the terminal, searches the result, selects it, sets the amount
  and confirms the order. (The exact terminal dialog button labels are outside the files read;
  GUESS that it is the same Order flow as other terminal items.) On the client, `CraftSim.check`
  / `CraftSim.plan` builds the plan: `CustomRecipeBook.forOutput` candidates are filtered by
  `executable` (`CraftSim.customFor`, `executable`) and `candidatesFor` scores them against
  found recipes. The step stores the custom category as `typeId`, the revision id as `recipeId`,
  machine category = that custom category (`CraftSim.machineFor`), and no alternative machines
  (`CraftSim.otherMachines` returns an empty list for custom steps). The plan is encoded with
  `CraftSim.encode` and sent to the server (`CraftPlanPayload.handle` → `TerminalBlockEntity.startJob`
  → `accept`; other entry points: `/scc order`, requester, standing orders).
- On the server `TerminalBlockEntity.accept` parses the job, calls
  `CustomProcessingCalculatorBlockEntity.checkPlan(steps, network)` to check every custom step
  against the calculator's current recipe (section 5.6), checks `ownRecipeAtBench`, then
  `RecipeRules.violation`, then `CraftJob.verify` checks stock. If accepted, `CraftJob` picks a
  Processing Calculator for the step:
  either the calculator whose `customCategory` equals the step's `typeId`, or (shared book) a peer
  in front of the same machine with the same encoded recipe (`CraftJob.fitsStep`,
  `buildMachinesFor`, `CustomProcessingCalculatorBlockEntity.shared` / `Shared.accepts`).
- Feeding and collecting follow the normal machine job path (`docs/research/machine-crafting.md`):
  `CraftJob.pushOnce` calls `noteStepRecipe`, which in `CustomProcessingCalculatorBlockEntity`
  also calls `CustomRouting.note`; `pushInternal`/`pushFluidInternal` are overridden to route
  through `CustomRouting.push`/`pushFluid` when `routing.active()`; reversals are checked by
  `CraftJob.pushOnce` (`CustomProcessingCalculatorBlockEntity.reversedStep`); flow gates
  (`flowGate`) block `canAccept`; `countTowardsExpected` calls `routing.resultArrived()` when the
  expected output arrives (releasing a held redstone signal); `runCap` and `lockTimeout` apply
  per-recipe batch/redstone/wave rules; `scc.cmd.unstick`/leftovers work as for any machine job.
- **End-to-end summary**: craft/order the module → click it into the calculator's module slot →
  open the Own recipes tab → New recipe (or Edit) → put ingredients (left grid), fluids (right
  column) and main output + byproducts (right) → Save → open the terminal → search the result →
  set amount and order → the server re-checks the plan, the calculator feeds the machine with
  the recipe's order, routes and kept items → results are pulled into storage, byproducts are
  stored but not counted in the plan.

## 2. Slots per tier (`slotsFor`)

`CustomProcessingCalculatorBlockEntity.slotsFor(SccTier)`:

```java
return tier == SccTier.SINGULARITY ? 30 : 3 * (tier.ordinal() + 1);
```

`SccTier` order in `network/SccTier.java`: `BASIC`, `RED_DWARF`, `YELLOW_STAR`, `BLUE_GIANT`,
`NEUTRON_STAR`, `SINGULARITY`.

| Tier | `ordinal()` | `slotsFor(tier)` | `slots()` (min 30) |
|---|---:|---:|---:|
| BASIC | 0 | 3 | 3 |
| RED_DWARF | 1 | 6 | 6 |
| YELLOW_STAR | 2 | 9 | 9 |
| BLUE_GIANT | 3 | 12 | 12 |
| NEUTRON_STAR | 4 | 15 | 15 |
| SINGULARITY | 5 | 30 (special case) | 30 |

- The backing array is always `CustomRecipe[30]` (`recipes`) with `int[30] revisions` and
  `MAX_SLOTS = 30`. `slots()` = `Math.min(30, slotsFor(SccRegistry.tierOf(blockState.getBlock())))`
  (`CustomProcessingCalculatorBlockEntity.slots`), so the tier comes from the block state, not from
  stored NBT.
- What is hidden by a lower limit: `setRecipe(slot, …)` returns `false` when `slot >= slots()`;
  `mirror` ignores slots `>= slots()`; `byId` only scans `0 .. slots()-1`; `appendPlannerLines`
  only scans `0 .. slots()-1`; the editor tabs use `be.slots()`; the list uses `usedSlots()` only
  over `be.slots()`. `recipe(int)` itself returns any slot `0..29`, but every feature above
  gates on `slots()`.
- **A lower tier placed fresh** has an empty array; no recipes are created automatically.
  `setRecipe` refuses a slot above the limit and the packet handler sends no message for that
  (`CustomRecipePayload.handle` only reports on decode or `setRecipe` success).
- **Recipes above the limit arriving in a lower-tier block** (for example a Settings Card copied
  from a 30-slot calculator, or NBT edited by a tool): `loadAdditional` copies all 30 recipe
  strings and revisions unconditionally (`for (int i = 0; i < 30; i++)`), and
  `CustomProcessingCalculatorBlockEntity.pasteSettings` uses `super.pasteSettings` (which calls
  `loadAdditional`) when the source tag contains `customRecipes`, keeping the destination UUID.
  The extra recipes stay in NBT but are invisible and unusable on the lower tier (`slots()` gates
  everything above). They are not deleted. Upgrading later increases `slots()` and they reappear
  with their old revisions. A fresh lower-tier peer in a shared book also never receives them:
  `mirror` and `mergeBooks` check each peer's `slots()` and `mergeBooks` refuses to merge when the
  number of distinct recipes is larger than the smallest tier's slots (section 4.3).
- **Upgrade**: `TierUpgradeItem.useOn` requires the block family's current tier to equal the
  item's `from` tier and the target tier to equal `to` (messages `scc.msg.upgrade.already`,
  `.wrongblock`, `.wrongtier`, `.above`, `.needmany`, `.failed`, `.done` in `TierUpgradeItem`).
  `TierUpgrades.swap` saves the old block entity NBT (`saveWithoutMetadata`), swaps the block with
  `TierUpgradeItem.carryOver` (copies matching block-state properties such as facing and active),
  creates a new block entity of the same class and loads the saved NBT back
  (`loadWithComponents`); if loading fails or keys do not survive (`contentSurvived`), the swap is
  reverted. Because all Processing Calculator tiers use the same
  `CustomProcessingCalculatorBlockEntity` class, the full NBT survives: `customId`, all 30
  `customRecipes` strings and revisions, `ownBook`, `alsoJei`, and `flowStaged` (staged wave
  items). More slots become visible after reload/refresh. Older legacy blocks convert through
  `LegacyCalculators.convert`, which also saves and loads the whole NBT and ORs in the granted
  modules (`7` for the legacy Custom block).
- **Broken**: `ProcessingCalculatorBlock.onRemove` drops the items the calculator holds:
  `drainBench()`, `drainSaw()` (which includes `routing.drain()` staged wave stacks in
  `CustomProcessingCalculatorBlockEntity.drainSaw`), `drainEcTable()`, `drainStation()` and
  `drainModules()` (the three module items). The block's loot table
  `x/data/scc/loot_table/blocks/processing_calculator.json` (and the tier variants) drops the
  block item and only copies the `minecraft:custom_name` component; it does not copy block-entity
  NBT, and `ProcessingCalculatorBlock` does not override `getCloneItemStack` or add block-entity
  data to the item. So the recipe list is not in the dropped item. It is a `GUESS` (not run in
  game) that breaking the only calculator loses its own recipes; if other calculators share the
  book on the same network, they keep their mirrored copies and a new calculator placed in front
  of the same machine takes the book over (`detect`/`afterDetect`, section 4.3). Copying with a
  Settings Card first keeps the recipes (`SettingsCardItem.copySettings` copies the whole
  `saveAdditional`, including `customRecipes`; `pasteSettings` accepts it on the same kind of block).
  Note `onRemove` skips dropping when `CableBusBlock.moving()` is true (calculator panel moved as
  a cable-bus part).
- **Moved**: vanilla pistons cannot push block entities, and `ProcessingCalculatorBlock` has no
  other move handler. Replacing the block calls `onRemove` as above, so the same loss rules apply.
  This is a `GUESS` for non-vanilla movers; the only recipe-preserving moves in the code are the
  Settings Card, the shared book (peer copies), and the legacy conversion/upgrade NBT transfer.
- **Settings Card details** (`network/SettingsCardItem.java`): Shift+right-click a calculator copies
  its settings (including `customRecipes` unless absent); right-click a compatible block pastes
  them. `sameKind` compares block-entity types after mapping legacy blocks to their replacements,
  so it works across tiers of the same calculator family. `CustomProcessingCalculatorBlockEntity.pasteSettings`
  keeps the destination's UUID and, when the card has no `customRecipes` key (an empty book saves
  no key), restores the destination's own recipes and revisions instead of erasing them.

## 3. Every field and button of the editor

### 3.1 Drawings, colours and textures

- The editor (`CustomRecipeScreen`) and flow editor (`CustomFlowScreen`) use no custom PNG GUI
  textures. Panels, headers, insets, slots, buttons, tabs, arrows, badges and scrollbars are drawn
  with coloured rectangles by `client/screen/SccGui.java` (`panel`, `header`, `inset`, `slot`,
  `slotAround`, `slotsAround`, `raised`, `tab`, `arrow`, `outline`, `fluidIcon`, `count`, `wrapped`,
  `clipped`, `textField`). Icons are 12×12 (sometimes 8×8 or 16×16) ASCII pixel maps drawn as
  1×1 rectangles by `client/screen/SccIcons.java` (`ART`, `draw`, `Look.NORMAL/DIM/DISABLED`);
  they are not texture files. Item icons use the vanilla item model (`renderItem`), fluid icons
  use the vanilla fluid still texture from the block atlas with the fluid tint, falling back to
  `SccGui.FLUID_FALLBACK` (`fluidIcon`). The only files under `x/assets/scc/textures/gui/` are
  `guide/great_harvester.png` and `sprites/conduit_icon/network.png`; neither is used here.
- Shared palette (`SccGui`, hex = `value & 0xFFFFFF`, alpha in the stored signed int):
  `BG #0E1219`, `PANEL #161C27`, `HEADER #1E2634`, `BORDER #33405A`, `INSET_BG #0D1218`,
  `TEXT #E8EDF5`, `MUTED #8D97AB`, `ACCENT #5FC9F8`, `GOOD #7BD88F`, `WARN #F2C14E`,
  `BAD #F07178`, `BASE_COLOR #FFD479`, `BTN_TOP #2A3345`, `BTN_BOT #1B2130`,
  `BTN_HOVER_TOP #35405A`, `BTN_HOVER_BOT #232A3A`, `BTN_SEL_TOP #3A7CA5`,
  `BTN_SEL_BOT #23516B`, `BTN_SEL_TEXT #FFFFFF`, `TAB_SEL_FLAT #255068`,
  `TAB_SEL_EDGE #2E7EA3`, `BADGE_BG #D00E1219` (alpha D0), `COUNT_BG #C00E1219`,
  `COUNT_TEXT #F2F6FF`, `ROW_HOVER #30FFFFFF`, `SCROLL_TRACK #171D26`, `SCROLL_THUMB #4A5568`,
  `SLOT_BG #161C25`, `SLOT_HI #303A49`, `SLOT_LO #0C1017`.
- Button rendering (`client/screen/SccButton.java`): normal buttons use a vertical gradient from
  `BTN_TOP` to `BTN_BOT`, hover switches to `BTN_HOVER_*`, selected/toggled to `BTN_SEL_*` with an
  `ACCENT` edge, disabled to `BTN_OFF_*` with `MUTED` text; icon-only buttons (width < 40 or no
  label) draw the 12×12 icon centered, with `SccIcons.Look.DIM` for dimmed toggles and
  `Look.DISABLED` when inactive. Tooltips are rendered by `SccButton.renderTooltips`.
- `CustomRecipeScreen.hasRail()` is true: `SccContainerScreen` reserves 24 px on the left
  (`leftGutter`) and draws a rail panel at `leftPos - 24 .. leftPos - 2`, width 22, from `topPos`
  to `topPos + railHeight` (`railHeight` = 7 buttons × 18 + 4 = 130). `rail(button)` places each
  rail button 16×16 at `leftPos - 21`, `topPos + 3 + index*18`.

### 3.2 Editor buttons

Rail buttons, in order (`CustomRecipeScreen.buildButtons`):

| # | Button | Icon | Label / tooltip keys | Default state | Action |
|---:|---|---|---|---|---|
| 0 | Save | `check` | `scc.gui.custom.save` / `.save.tip` | — | `save()` sends the current draft (or `""` when the draft is empty) |
| 1 | Clear | `trash` | `scc.gui.custom.clear` / `.clear.tip` | — | `clearDraft()` resets the draft locally and marks it dirty |
| 2 | Recipe book | `link` when shared, `unlink` when own | `scc.gui.custom.book`; text `.book.shared` "Shared with the same machines" / `.book.own` "Own - this calculator only"; `.book.tip` | Shared (`ownBook = false`) | saves a dirty draft, then sends menu button 2 (`CustomRecipeMenu` toggles `setOwnBook` and replies `scc.msg.custom.book.*`) |
| 3 | JEI recipes of the machine | `lock` when off, `lock_open` when on | `scc.gui.custom.jei`; text `.jei.off` "Off - only the recipes here" / `.jei.on` "On - these and all JEI recipes"; `.jei.tip` | Off (`alsoJei = false`) | saves a dirty draft, then sends menu button 3 (toggles `setAlsoJei`, replies `scc.msg.custom.jei.*`) |
| 4 | Reverse insertion order | `reverse_order` | `scc.gui.custom.reverse` / `.reverse.tip` | Off (`reversed = false`) | toggles local `reversed`, marks dirty; label and selected style are updated by `labelReverse()` |
| 5 | Flow & targets | `beams` | `scc.gui.custom.flow` / `.flow.tip`; toggled `on` when `CustomFlowDraft.anySet(usedInputs())` is true | all defaults | `openFlow()` commits any text edit and replaces the screen with `CustomFlowScreen` |
| 6 | Back | `arrow_left` | `scc.gui.custom.back` | — | saves a dirty draft, sends menu button 1; `CustomRecipeMenu` reopens `ProcessorConfigMenu` with the module tabs (`advanced = true`) |

The hover text `describe(...)` for book/JEI buttons uses the first line as white title, second
line colored gold when selected / aqua otherwise, third line gray. `SccButton` renders icons only
for these 16×16 buttons; the labels exist for the tooltips/description.

Other buttons inside the editor:

- Recipe tabs (11×12) and the `»` page button (11×12) described in 1.4; `selected` tab is drawn
  selected; tooltips `scc.gui.custom.tab` / `.tab.empty` / `.page`.
- Ingredient page button (30×12 at `leftPos + 71`, `topPos + 35`): label `inPage+1 + "/2"` plus
  `+` when the next page has ingredients; tooltip `scc.gui.custom.inpage` = "Ingredients page %s
  of %s - a recipe can have up to 18 ingredients". Clicking cycles `inPage` (`pages() = 2`).

### 3.3 Fields: defaults, limits, positions, colours, interactions

The field list is `FIELDS = {0,1,2,3, 10..18, 20,21}`. Hit boxes are 18×18 (`fieldAt` tests
`x-1 .. x+17`, `y-1 .. y+17`).

| Field | Position (relative to `leftPos`,`topPos`) | Default when set | Limit | Draw / colour / marks | Clicks |
|---|---|---|---|---|---|
| Output 0 (main) | 104, 54 (18×18); `ACCENT` outline 22×22 at 101, 51 | count 1 on picker/drag; carried stack count when clicking with a carried item; 1000 for a substance item | item 1..9999; substance output 1..1,000,000 | item icon at field x,y; count text when >1 (`COUNT_TEXT` on `COUNT_BG`); tooltip "Main product - the network plans with this one" | left: put carried item/fluid container or open `ItemPickerScreen`; right: clear; scroll: amount; middle: type amount |
| Outputs 1..3 (byproducts) | 85 + i*18, 76 (i = 0..2), 18×18 | same as main | same as main | same as main; tooltip "Byproduct - collected, but not planned with" | same as main |
| Ingredients 10..18 (18 slots, 2 pages of 9) | 14 + col*18, 36 + row*18 (3×3) | count 1 on picker/drag; carried stack count on click; 1000 for a substance item (fluid/chemical) | 1..9999 | item icon; count when >1; kept mark: two `WARN` lines top-left (4×1 and 1×4); route mark: badge top-right (`*` in `BASE_COLOR`, port number in `ACCENT` on `BADGE_BG`), "W1..W4" at bottom-left scaled 0.5 in `WARN`; tooltip: name, `Nx`, "Used up" (gray) or "Stays in the machine" (gold), route target/wave, controls hint | left: put carried item or picker; right: clear; scroll: amount; middle: type amount; Shift+middle: toggle kept; ghost drop from viewer |
| Fluids 20..21 | 168, 45 + i*18 (i = 0..1), 18×18 | from a fluid container: its amount (min 1); from picker/drag: min(1000, amount) when empty | 1..1,000,000 mB | fluid icon 16×16 from vanilla fluid texture with tint (fallback `FLUID_FALLBACK`), `#3A7BD5` 2 px line above (`-12944427`), amount text; tooltip fluid name + `N mB` + scroll hint | left: fluid container / picker / drag; right: clear; scroll: +100 (Shift +1000, Ctrl +10000) |

Amount details (`CustomRecipeScreen.sccMouseScrolled`, `startEdit`, `commitEdit`, `charTyped`,
`keyPressed`, `renderEdit`, `client/screen/AmountMath.java`):

- Scroll on an item field: ±1, Shift ±8, Ctrl ±64 (`step()`), clamped 1..9999 (substance output
  up to 1,000,000). Fluid field: ±100, Shift ±1000, Ctrl ±10000, clamped 1..1,000,000.
- Middle-click starts a text field under the slot (edit box `editX`/`editY`, height 14, width at
  least 36 px growing with text and a live hint). Only `AmountMath.allowed` characters are
  accepted: digits, `+ - * / ( ) . , space`, `x`/`X`, `kKmMgG`; `AmountMath.eval` evaluates
  arithmetic and suffixes; an expression hint (result or error) is drawn to the right
  (`AmountMath.hint`). Typing is limited to 24 characters; plain numbers are limited to the
  digit count of the field's maximum unless the text is an expression (`charTyped`). Enter or
  Tab commits, Esc cancels, clicking outside commits; the result is clamped to the field's
  `editMax` (1..9999 / 1..1,000,000) (`commitEdit`).
- Putting an item on a non-empty field replaces the item; it only changes the count when the
  count was still 0 (`put`). The same is true for fluids.

### 3.4 Kept / not consumed items

- In `CustomRecipe.In` the flag is `consumed`; the editor stores the opposite in `inKeep`
  (`!consumed`). Encoding writes `+count` for consumed and `-count` for kept
  (`CustomRecipe.encode`); decode reads the sign (`var9 > 0`). The default is consumed (used up).
- Toggle: Shift + middle-click on a filled ingredient (`sccMouseClicked`: button 2 with
  `hasShiftDown()`), or click the ghost hint "Shift + middle click: used up / stays in the
  machine" (`scc.gui.custom.middle`). Tooltip shows "Stays in the machine" (`scc.gui.custom.keep`)
  or "Used up" (`scc.gui.custom.consumed`).
- Effect in planning/running: `CustomRecipe.toSccRecipe` creates an `SccRecipe.Input` with
  `consumed = false`. In `CraftSim` such inputs are kept tools (count needed in stock or held in a
  machine; `toolsFor`, `heldTool`, `CraftStep.Ing(..., false)`). In `CraftJob.pushOnce` non-consumed
  inputs are only pushed when `!var2.hasInMachine(item)` (`CraftJob.ready` accepts them when in
  the network or held by a machine via `heldInMachine`/`SccMachines.heldTools`); they are never
  extracted as consumed inputs (`if (var37.consumed())` loop) and `mayPullItem` protects them from
  auto-pull. Report `#422` is about the terminal's Order button ignoring tools held by a machine
  (`sccHeldTools`), which is the same kept-item rule.
- The editor has no kept fluids: all `CustomRecipe.FluidIn` entries are consumed ingredients.

### 3.5 Reversed order

- Per recipe boolean `reversed`, default `false`, toggled by the `reverse_order` rail button
  (label "Reverse insertion order"; tooltip "This recipe only: the ingredients go in last to
  first (the last filled field first, field 1 last). Saved with the recipe."
  `scc.gui.custom.reverse.tip`). It is stored as the `r` flag in `CustomRecipe.encode` (the
  `|r` segment) and read by `decode`.
- At run time `CraftJob.pushOnce` reverses the item input order when
  `CustomProcessingCalculatorBlockEntity.reversedStep(network, step)` returns true (it looks up
  the step's custom recipe through `shared(...)`, decodes it and returns `reversed()`), in
  addition to the calculator-wide `reverseInsert` flag and ritual bowls
  (`if (var2.reverseInsert() || var2.ritualBowl() || reversedStep(...))`). Report `#175` asked
  for this toggle; the per-recipe flag plus the calculator Main-tab "Reverse insertion order"
  switch address it.

### 3.6 Flow & targets: layout, destinations, waves, redstone, energy, batch, priority, name, icon

`CustomFlowScreen` (`client/screen/CustomFlowScreen.java`) is opened by the `Flow & targets` rail
button (`CustomRecipeScreen.openFlow`). It edits `CustomFlowDraft` (`client/screen/CustomFlowDraft.java`),
which is loaded from/saved to `CustomRecipe.Options`.

**Panel layout** (`sccInit`): width `max(280, min(width-12, 440))`, height
`max(196, min(height-12, 262))`, centered. Inside:

- Header (18 px) at top: `scc.gui.flow.title` "Recipe flow", recipe number
  (`scc.gui.flow.recipe` "Recipe %s"), and the recipe name in quotes if set; two 16×14 buttons at
  the top right: Done (`check`, `scc.gui.flow.done`, returns to the editor via `onClose`) and
  Templates (`pattern`, `scc.gui.flow.templates`, opens a popup).
- Sequence pane on the left (`seqX = left + 6`, `seqY = top + 20`, about 56 % of the inner
  width, height `insY - 4 - seqY`) and map pane on the right (`mapX = left + 6 + 56 %`,
  `mapW` fills the remainder, same height). `tabsY = top + panelH - 46`, `chipsY = tabsY + 19`,
  `insY = tabsY - 27` (inspector bar).
- Inspector bar: inset at `left + 6`, `insY`, width `panelW - 12`, height 24. With no selection it
  shows `scc.gui.flow.pick` ("Click an ingredient, then a block on the map - or change it
  below."). With a selected ingredient it shows icon, `count x name`, and chips Target / Slot /
  Wave; with a selected fluid it shows the fluid icon, name and a Target chip (`buildInspector`).
  For 5 seconds after a template it shows a `check` icon and the template notice.
- Five tabs at the bottom (`TABS = {"flow", "targets", "time", "energy", "look"}`; English labels
  `scc.gui.flow.tab.*`: Flow, Targets, Redstone, Energy, Look), each width
  `(panelW - 12 - 4*3) / 5`, height 17, at `left + 6 + i*(w+3)`, `tabsY`. A small `BASE_COLOR`
  square marks tabs with an option turned on. Hover tooltips are `scc.gui.flow.tab.<name>.tip`.
- Chips in the active tab: width `min(170, (panelW-12-(n-1)*4)/n)`, height 22, y = `chipsY`,
  centered with 4 px gaps (`layoutChips`). Chips are raised buttons in `BTN_TOP/BOT` (hover
  `BTN_HOVER_*`, on-state `BTN_SEL_*` with `TAB_SEL_EDGE` border), 12×12 icon at x+4, title
  in `MUTED` (short key `<opt>.short` when the full title does not fit), value in `TEXT` (white
  in on-state) right-aligned (`renderChips`). Left click / scroll up increases, right click /
  scroll down decreases, Shift multiplies the step (`scc.gui.flow.chip.hint`). Tooltips use
  `<opt>` (title, white), the current value (white), `<opt>.tip` (gray) and
  `scc.gui.flow.chip.hint` (dark gray), except name/icon which have their own hints.
- Map bottom row (y = `mapY + mapH - 19`), 18×16 buttons at `mapX + 3`, `+23`, `+43`, `+63`:
  Link blocks (`link`/`unlink`, `scc.gui.flow.linkmode`), Rotate view (`cycle`,
  `scc.gui.flow.rotate`, 90°), One each (`area`, `scc.gui.flow.spread`), To the machine
  (`place`, `scc.gui.flow.tomachine`). Each has a tooltip `.tip`.

**Ingredients and fluids → targets** (`CustomRecipe.Route` and `Options.routes`,
`CustomRecipe.Options.fluidTargets`):

| Setting | Default | Range | Meaning / runtime |
|---|---|---|---|
| Ingredient target | `0` | `-1`, `0..16` | `0` = machine in front (normal `pushInternal`); `1..16` = linked block #N (`portHandler(target-1)`, face of that port); `-1` = spread ("one each"): one item into each empty linked input port in port order, skipping ports already used in this push (`CustomRouting.insertNow`) |
| Ingredient slot | `-1` (any) | `-1`, `0..255` | Only for machine (`0`) or a linked block (`1..16`): inserts directly into that handler slot if it exists (`CustomRouting.insertNow`), otherwise returns the stack; displayed as `Slot N+1` |
| Ingredient wave | `0` | `0..3` (`MAX_WAVES-1`) | `0` = placed with the main batch (display "W1"); `1..3` = staged until that wave (display "W2".."W4"). `CustomRouting.push` stages `wave() > 0` items in `staged` and the job extracts them from storage immediately; waves are released by `releaseWaves` after `waveDelay` (and optionally `waitEmpty`) |
| Fluid target | `0` | `0..16` | `0` = normal machine fluid push; `1..16` = fill the fluid handler of linked block #N (`CustomRouting.pushFluid`); no slot or wave for fluids |

**Options** (`CustomRecipe.Options`, defaults, limits and editor controls):

| Option | Field | Default | Limit (decode/constructor) | Flow chip / control | Runtime effect (where) |
|---|---|---|---|---|---|
| Wave delay | `waveDelay` | `0` | `0..12000` ticks | Flow tab, `clock`, "Wave delay": step 10 ticks (Shift 100), display seconds; `0` = "0 s" | `CustomRouting.releaseWaves`: `now - lastWaveAt >= waveDelay`; drawn as `+Xs` above the wave arrow and in status summary |
| Wait until processed | `waitEmpty` | `false` | boolean | Flow tab, `lock_empty`, "Wait until processed": toggle on/off | With waves: `previousGone()` must be true (every item placed in the previous wave no longer matches in machine or port slots) before the next wave; limited by `maxWait` |
| Timeout | `maxWait` | `0` | `0..3600` seconds | Flow tab, `lock_result`, "Timeout": step 5 s (Shift 60), `0` = "No limit" | With `waitEmpty`: after `maxWait * 20` ticks the next wave goes in anyway (`releaseWaves`); `CustomRouting.timeoutTicks` is also used by `lockTimeout` (`max(super, maxWait*20)`); tooltip says no limit = calculator order timeout |
| Result from | `resultFrom` | `0` | `0..16` | Targets tab, `dir_out`, "Result from": wraps 0..portCount, display "Machine" or "#N" | `CustomRouting.tick` calls `pullResult(resultFrom - 1)` every tick: pulls from that port's item handler into storage, credits the expected output (`pullResultFrom` → `pullFrom` → `countTowardsExpected`), calls `releaseIfComplete`, then for each byproduct (outputs 1..) extracts matching stacks from the same port (up to 64 per slot) and gives them back to storage |
| Redstone out | `redstoneOut` | `0` | `0..2` | Redstone tab, `rs_high`, "Redstone out": 0 None, 1 Pulse, 2 Until result (`scc.gui.flow.rsout.*`) | `CustomRouting.fire` when the set is placed: pulse sets power 15 for 6 ticks (`PULSE_TICKS`), hold sets power 15 until `resultArrived` or 6000 ticks (`HOLD_LIMIT`). `CustomProcessingCalculatorBlockEntity.redstonePower` → `ProcessingCalculatorBlock.isSignalSource/getSignal` (only as a block, not a cable-bus part). `routing.locks()` true → one set at a time and shorter lock timeout (`lockTimeout`, default 12000 when locked) |
| Redstone in | `redstoneIn` | `0` | `0..2` | Redstone tab, `rs_ignore`/`rs_high`/`rs_low`, "Redstone in": 0 Ignore, 1 Needs signal, 2 Needs no signal (`scc.gui.flow.rsin.*`) | `CustomRouting.gateInfo`: 1 waits while `!hasNeighborSignal(calculator)`, 2 waits while `hasNeighborSignal(calculator)`; gate blocks `canAccept` with status `redstonewait` / text "flow: waiting for a redstone signal" or "flow: waiting until the redstone signal is off" |
| Min. energy | `energy` | `0` | `0..2,000,000,000` FE | Energy tab, `energy`, "Min. energy": discrete steps `{0,1000,5000,10000,50000,100000,250000,500000,1M,5M,10M,50M,100M,500M,1B}` (`energyStep`), 0 = Off | `gateInfo` reads the `EnergyStorage.BLOCK` capability of `machinePos()` (the machine block in front); if the capability exists and stored < `energy`, waits with "flow: waiting for energy (X / Y FE)"; missing capability returns `-1` and does not block (`CustomRouting.energyAt`) |
| Runs per set | `batch` | `0` | `0..64` | Energy tab, `clock`, "Runs per set": step 1 (Shift 8), display "Auto" or "xN" | `CustomProcessingCalculatorBlockEntity.runCap`: if batch > 0 return it; otherwise if waves, spread target, redstone out or cycle > 0 return 1; else use calculator batch. `routing.locks()` also forces one batch at a time |
| Cycle time | `cycle` | `0` | `0..12000` ticks | Redstone tab, `clock`, "Cycle time": step 10 ticks (Shift 100), display seconds; 0 = Off | `gateInfo`: waits while `now - lastStart < cycle`, text "flow: cycle time, next set in N s"; `locks()` true |
| Priority | `priority` | `0` | `-9..9` | Energy tab, `flag`, "Priority": step 1 (Shift 3), display signed | Not part of `routed()` (no flow behavior by itself); `CustomRecipeBook.priority(recipeId)` is read by `CraftSim.scoreOf`: custom item recipes subtract `30 + 3*priority` from their cost (lower is better) |
| Name | `name` | `""` | 32 chars after trimming; tab/newline/CR replaced by space (`Options` constructor) | Look tab, `rename`, "Name": click to type, Enter/Tab confirm, Esc cancel, right click clear (`scc.gui.flow.name.hint`); typing stops at 32 chars | Shown on recipe tab tooltip (`scc.gui.custom.tab`), recipe list tooltip, flow window title; not part of `routed()` |
| Icon | `icon` | `null` (auto) | A `StackKey` or null | Look tab, `eye`, "Icon": click opens `ItemPickerScreen`, right click clears (`scc.gui.flow.icon.hint`); the chosen item is drawn instead of the text value | Used as the icon of the first output in the Own recipes list (`drawPattern`); default = main output; not part of `routed()` |
| Link blocks | — | off | boolean | Targets tab, `link`, also map button; same as `scc.gui.flow.linkmode` | Client-only map mode: scans and shows blocks with block entities around the calculator to link/unlink (section 3.6 map) |
| Reset all targets | — | — | — | Targets tab, `trash`, "Reset all targets" | Sets `target[0..17] = 0` and `fluidTarget[0..1] = 0`; slots, waves and all other options stay (the code only clears the targets, not the slot/wave parts of a route) |

`Options.routed()` is true when any route is non-default, a fluid target is non-zero, or
`resultFrom`, `redstoneOut`, `redstoneIn`, `energy`, `batch`, `cycle`, `waveDelay` or `waitEmpty`
is non-zero (`CustomRecipe.Options.routed`). `maxWait`, `priority`, `name` and `icon` alone do
not make routing active (`CustomRouting.active` checks `routed()`), though the flow button can
still look toggled because `CustomFlowDraft.anySet` includes them.

**Flow summary** in the editor status line (`CustomRecipeScreen.flowSummary`, used when
`options().routed()`): "Flow: %s" with parts "N waves" (if last wave > 0), "X linked blocks" or
"spread to linked blocks", the redstone out/in names, and "→ #N" for resultFrom; if nothing else
it shows "custom settings" (`scc.gui.custom.flow.summary`).

**Sequence pane** (`CustomFlowScreen.renderSequence`): wave columns (current last wave + 1, plus
one dashed "+ Wave" column while last wave < 3); each column shows the ingredient/fluid nodes
for that wave as 18×18 slots with item/fluid icon, count, kept mark, colour strip at the bottom
(`targetColor`), target badge "→M", "→*" or "→#n" at top-left, slot number "sN" at bottom-left
scaled 0.5. Selected node gets a pulsing outline (`ACCENT`), hover gets a `BORDER` outline.
Machines node (22×22 at the right end, item icon of the block in front; 22×22 raised with
`ACCENT` edge) with redstone out icon (pulsing `rs_high`), redstone in icon (`rs_high`/`rs_low`),
an arrow down to an 18×18 output slot showing the main output and a "→ #N" badge when
`resultFrom` is set. Wave arrows between columns are `ACCENT` (dim when the next column is the
empty "+ Wave" column), with the delay text in `WARN` and a `lock_empty` icon when `waitEmpty`.
Drag a node onto a wave column to change its wave (`sccMouseReleased`); scroll over a node cycles
its target (`sccMouseScrolled`); right-click resets the node's route (`clearInput`), Delete
(`261`) resets the selected node's route too.

**Map pane** (`renderMap`, `scan`, `toggleLink`): isometric diamonds of the calculator (`-2`),
the machine in front (`-1`, badge "M", `ACCENT`), linked ports (`0..15`, badge `#N`,
`portColor` = `SccGui.GOOD`, so all ports are green; the `PORT_COLORS` array exists but is not
used), and, while `linkMode` is on, nearby block entities (`100 + i`, transparent, item icon,
`GOOD` outline on hover). `scan` looks in a 6-block cube around the calculator, skips the
calculator and machine and any `scc:` block, requires a block entity, sorts by distance and
keeps 48; it rescans every 20 ticks while link mode is on. The map legend shows "→M machine",
"→#n linked", "→* one each" in `ACCENT`, `GOOD`, `BASE_COLOR`. Left-click a map node: with no
link mode, clicking the machine sets the selected ingredient's target to 0; clicking a port sets
the selected ingredient's target to `port+1` or, when nothing is selected, selects the first
ingredient currently targeting that port (`sccMouseClicked`, `renderMap`; `selectedTargets`
controls the drawn beams). In link mode (or when no target selection applies), clicking a block
sends the menu link action with the block offset
(`CustomRecipeMenu.linkButton(offset)`; offset limited to ±16 on each axis → action id
`1000 + ((x+16)*33 + y+16)*33 + z+16`, ids 1000..36936). The map is drawn with the optional
rotation (`Rotate view`), tooltips show block name, port number and relative offset
(`scc.gui.flow.map.*`). Linking works the same as Shift + right-clicking with the Network Tool
(which accepts a calculator that has the Routing **or** Pattern module,
`DistributorLinks` checks `routingModule() || patternModule()`, and reports
`scc.msg.ports.basic` if neither is installed).
- Server-side `CustomProcessingCalculatorBlockEntity.toggleLink(BlockPos)` (called from
  `CustomRecipeMenu` action and the Network Tool) finds an existing port at that offset and
  cycles its face/mode until removed, or tries faces in order UP, NORTH, SOUTH, EAST, WEST, DOWN
  and adds the first accessible one. New ports start at mode 3 (input + output), then click
  cycles input (1) → output (2) → fuel (4) → removed. Limits: 16 ports
  (`AdvancedProcessingCalculatorBlockEntity.MAX_PORTS`, message `scc.msg.ports.full` "At most 16
  ports"), offset within 16 blocks (`PortResult.RANGE`, `scc.msg.ports.range`), SCC blocks cannot
  be ports (`OWN`, `scc.msg.ports.own`), and no inventory/tank on the face gives `NOACCESS`
  (`scc.msg.ports.noaccess`). Port messages are in `CustomRecipeMenu.clickMenuButton` and the
  language files (`scc.msg.ports.*`). Flow routing uses the port's item/fluid handler on that
  face (`portHandler`, `portFluidHandler`).

**Templates** (`CustomFlowDraft.TEMPLATES`, `CustomFlowDraft.apply`, `CustomFlowScreen.applyTemplate`,
`renderTemplates`, Ctrl+Z `undoTemplate`): a popup at the top-right of the flow panel, 190 px
wide, rows 15 px high, each with an icon and tooltip `scc.gui.flow.tpl.<name>.tip`. Applied to
the currently used inputs and the port count:

| Template | What it sets |
|---|---|
| `fusion` ("Fusion Crafting: core + injectors") | every used input except the first gets target `-1` (one each); `redstoneOut = 1` (pulse); `batch = 1` |
| `pedestals` ("Pedestal ring: center + one each") | every used input except the first gets target `-1`; `batch = 1` |
| `center_last` ("Pedestals first, center last") | every used input except the first gets target `-1`; the first used input gets wave 1; `waveDelay = 10`; `batch = 1` |
| `redstone` ("Altar with redstone start") | resets routes; `redstoneOut = 2` (hold until result); `batch = 1` |
| `two_waves` ("Two waves: last ingredient later") | resets routes; the last used input gets wave 1; `waveDelay = 20`; `batch = 1` |
| `reset` ("Reset flow") | resets everything except `name` and `icon` |

Applying a template saves an undo copy; Ctrl+Z restores it; the notice is
`scc.gui.flow.tpl.applied` / `.undone`. Templates overwrite routes/options as shown; they act on
`used` (fields with an item/fluid set) so they are meant to be applied after ingredients are
added.

### 3.7 Chance results

There is **no chance field** in the custom recipe editor or in `CustomRecipe`. `CustomRecipe.Out`
is only `(StackKey item, int count)` (`network/CustomRecipe.java`); `CustomRecipe.toSccRecipe`
uses the 7-argument `SccRecipe` constructor, which sets `chance = 1.0F` (`calc/SccRecipe.java`).
`CustomRecipe`, `Options`, `CustomRecipeScreen`, `CustomFlowDraft`, `CustomFlowScreen` and
`CustomRouting` contain no chance setting. Report `#10` asks for chance ("receitas de fabricação
com probabilidade", "adicionar porcentagem aos resultados das receitas") and is closed in the
data without a comment; nothing in the custom-recipe code implements it. Chance exists only for
recipes taken from the recipe viewer: `calc/ChanceReader.java#chanceOf` uses reflection on the
viewer's recipe object to fill `SccRecipe.chance` (`ViewerRecipeSource` etc.); `SccRecipe.chancy`
and `CraftSim` handle those. A port that claims "exactly like the original" should either leave
chance out of custom recipes or add it as a separate, clearly documented extension; it must not
silently promise chance outputs in plans.

### 3.8 Machine choice

Machine choice is **not** part of a custom recipe or the editor. The recipe text (`CustomRecipe`)
has no machine field; the recipe is stored on the calculator and tied to that calculator's
`customCategory()` = `scc:custom/<uuid>` (`CustomProcessingCalculatorBlockEntity.uuid`,
`customCategory`). Which machine it serves is the calculator's detected/manual machine:

- `ProcessingCalculatorBlock.useWithoutItem` calls `detect()` when the window is opened;
  `neighborChanged` calls `detect()` when a neighbor changes. `detect()` sets `machineId` and
  `category` from the block in front (or worker above / surface below; see
  `docs/research/machine-crafting.md`).
- The Main tab also has a manual machine picker (`ProcessorConfigScreen` Main tab, actions 103
  detect / picker; `ProcessorConfigMenu` `machinePick`/`detect`); manual picks work on blocks
  without an inventory, then the calculator throws ingredients in front
  (`manualThrower`, `throwing`). A manual pick is stored in the block entity as
  `manualMachine`/`manualCategory`.
- Sharing uses `machineId()`: `sharesBook()` requires `machineId() != null` and
  `!isPlainStorage(machineId)`. A change of detected machine triggers `detect()`/`afterDetect()`
  book merge or takeover (4.3).
- When planning, `CraftSim.machineFor` returns the custom category for a custom step, and
  `CraftSim.otherMachines` returns an empty list (no alternative machines in the step);
  `CraftJob` can still run it on a shared-book peer in front of the same machine (4.3).

### 3.9 Status line and tooltips

In `CustomRecipeScreen.sccRender`, the line at `leftPos + 8`, `topPos + 100`, width
`imageWidth - 16` = 180, up to 2 lines of 10 px (`SccGui.wrapped`), colour depends on state:

- unusable non-empty draft: `scc.gui.custom.incomplete` "Needs an output and an ingredient", `WARN`;
- dirty: `scc.gui.custom.unsaved` "Not saved yet", `MUTED`;
- empty draft: `scc.gui.custom.empty` "Empty - ingredients on the left, result on the right, or
  \"+\" in JEI or EMI", `MUTED`;
- routed options: `scc.gui.custom.flow.summary` "Flow: %s", `ACCENT`;
- otherwise: `scc.gui.custom.slots` "Recipe %s of %s" (selected slot + 1 / `slots()`), `MUTED`.

Tooltips over fields (`renderTooltips`) show: fluid name, mB and hints; ingredient name, `Nx`,
"Used up"/"Stays in the machine", route target/wave, scroll/middle hints; output name, `Nx` or
`mB` for substance outputs, "Main product"/"Byproduct", scroll hint; empty slots show the
picker hint; all show "Right click: clear" (`scc.gui.custom.clearfield`). The field text editor
shows a live expression hint (`AmountMath.drawHint`).

## 4. The shared recipe book

### 4.1 What is stored, who owns it

- Each `CustomProcessingCalculatorBlockEntity` owns its own `recipes[30]` array, revisions,
  UUID and `ownBook`/`alsoJei` flags. NBT stores its own copy (`customId`, `customRecipes`,
  `ownBook`, `alsoJei`, `flowStaged`; section 7.1). There is no separate master book block or
  server-side global book.
- A recipe's identity is `recipeId(slot)` = `"scc:custom/" + uuid + "/" + slot + "/" + revision`.
  `setRecipe` and `mirror` increment the slot's revision; `revisions` is an `int[30]` saved as
  `r0`..`r29`. Editing or deleting a recipe changes its id, so old plans stop matching (5.6).
- `customCategory()` = `scc:custom/<uuid>`, used as the `typeId` of the recipe in the planner and
  in `CraftStep`.
- The client-side `CustomRecipeBook` (`client/CustomRecipeBook.java`) is only a parsed cache of
  the text lines the server sends with terminal/plan data (4.3, section 7.3). It holds
  `byOutput` (list of `SccRecipe`), `priorities` (by recipe id) and sets chemical inputs in
  `RecipeBook` (`RecipeBook.setCustomChemicals`). It is not owned by one machine.

### 4.2 Sharing rules

`CustomProcessingCalculatorBlockEntity.sharesBook()`:

```java
return !ownBook && machineId != null && !isPlainStorage(machineId);
```

- `ownBook` defaults to `false` (shared). `isPlainStorage(ResourceLocation)` returns true if the
  block is in the NeoForge `Tags.Blocks.CHESTS`, `Tags.Blocks.BARRELS` or
  `BlockTags.SHULKER_BOXES` tags, or if the block id path contains `chest`, `barrel`, `crate`,
  `shulker`, `drawer` or `storage` (`STORAGE_WORDS`, `isPlainStorage`). So a calculator facing a
  plain storage block never shares its book even with `ownBook = false`.
- `bookPeers()` returns the other calculators that share the book with this one: the same
  server level, this calculator must have the Pattern Module and `sharesBook()`; it iterates
  `this.network().processors()` (computers on the same connected SCC network) and keeps each
  other `CustomProcessingCalculatorBlockEntity` that also has the Pattern Module, `sharesBook()`,
  and the **same `machineId()`**. It does not compare recipe categories, only the block id of
  the machine in front.
- So a shared book belongs to calculators on the same network with a Pattern Module in front of
  the same kind of machine (same block id). It does not cross to other networks or other
  dimensions, and does not apply to plain storage blocks. If no machine is detected (`machineId
  == null`), `sharesBook()` is false and the calculator keeps its own recipes. The English
  tooltip (`scc.gui.custom.book.tip`) summarises this as "every calculator with the Custom
  Pattern Module in front of the same kind of machine keeps the same recipes, and an order may
  use any of them. Own: this one keeps its own list, and only it runs these recipes - for
  machines with a template inside, like an Inscriber with its press."
- Book ownership: every peer has its own full copy and NBT; there is no master. All copies are
  kept the same by `mirror`; a new peer or a changed machine merges/takes over copies (4.3).

### 4.3 Mirroring, joining, merging and takeover

- `setRecipe(slot, recipe)`: if `slot` is in `0..slots()-1`, stores the recipe, increments that
  slot's revision, marks dirty, syncs, then calls `mirror(slot, recipe)` on every `bookPeers()`
  entry. `mirror` checks the peer's `slots()`, stores `CustomRecipe.decode(recipe.encode())`,
  increments the peer's revision and syncs. Then `NetworkCache.invalidate(level)`.
- `mirror` only writes slots the peer has (`slot < peer.slots()`). A lower-tier peer silently
  misses recipes in higher slots; `mergeBooks` handles the general alignment.
- `joinBook()` runs when `setOwnBook(false)` is called on a calculator that was Own: if its book is
  not empty it calls `mergeBooks()`; if it is empty it copies slots from the first peer with a
  non-empty book (`for slot < min(this.slots(), peer.slots())`, `mirror`).
- `mergeBooks()` collects this calculator plus all `bookPeers()`; if there are at least two:
  1. It computes `limit = min(slots)` across the group, and a `LinkedHashMap` of distinct
     recipes by `encode()` string, in order: this calculator first, then peers in network order,
     slots ascending (`putIfAbsent`, so identical encodings are deduplicated).
  2. If the distinct list is non-empty and its size `<= limit`, it rewrites every group member's
     slots `0..slots-1` with the same ordered list (same list positions across all calculators,
     slots beyond the list become null via `mirror`). If anything changed it invalidates the
     network cache and logs `"recipe books of N Custom Processing Calculators in front of
     <machineId> merged: M recipes"` (`SccLog.info("custom", ...)`).
  3. If the distinct list is empty, or its size is **larger than the smallest member's slots**,
     nothing is merged and no message is sent. So a lower-tier calculator in the group can block
     merging of a book that does not fit its slots (GUESS: the user sees no error; only a log
     line is missing).
- `detect()` (called on use and neighbor change) checks if `machineId` changed. If it did and the
  calculator has the Pattern Module: when its book is non-empty it calls `mergeBooks()`; when its
  book is empty it finds the first peer with a non-empty book, copies slots up to the smaller
  `slots()` with `mirror`, invalidates the cache, and logs `"Custom Processing Calculator at
  <pos> took over the recipe book of <other pos>"` (`SccLog.info("custom", ...)`). `afterDetect()`
  runs `mergeBooks()` once after placement when the network has processors (`booksChecked`).
- Execution sharing: `CustomProcessingCalculatorBlockEntity.shared(network, typeId, recipeId)`
  finds a calculator with the Pattern Module whose `customCategory().toString()` equals the
  step's `typeId`, then looks up `byId(recipeId)`. It returns
  `Shared(sharesBook() ? machineId() : null, encoded)`, or null if not found. `Shared.accepts(calc)`
  is true when the shared recipe's `machine` is non-null, the candidate calculator has the
  Pattern Module, `sharesBook()`, the same `machineId()`, and has a recipe whose encoded form
  equals the stored one (any slot). `CraftJob.fitsStep` and `buildMachinesFor` use this so an
  order for a custom step can run on any peer sharing the same machine and recipe; an Own book
  yields `machine == null` in `Shared`, so it cannot be accepted by a peer. `reversedStep` uses
  the same lookup to read the reversed flag on the server.
- `mergeBooks` deduplicates identical recipe text across peers, but the planner still sees one
  `SccRecipe` per calculator category (their `recipeId`s differ by UUID). The score/order decides
  which category is picked; execution can then use any peer.

### 4.4 Own vs Shared and "JEI recipes of the machine"

- **Recipe book toggle**: rail button #2. `ownBook = true` means this calculator keeps its own
  list and only runs those recipes (for machines with a template inside, e.g. an Inscriber with
  its press; language `scc.gui.custom.book.tip` and guide `scc.guide.processing.custom_book`).
  Toggling sends `CustomRecipeMenu` action 2; `CustomRecipeMenu.clickMenuButton` checks BUILD
  permission (`SccSecurity.check`), then calls `setOwnBook`, which changes the flag, calls
  `joinBook()` when turning shared (on a server level), syncs and invalidates the cache; reply
  `scc.msg.custom.book.own` "This calculator now
  keeps its own recipes" / `.shared` "This calculator now shares its recipes with the same
  machines". The button icon is `link` when shared and `unlink` when own; its `selected` style is
  `!ownBook`.
- **JEI recipes toggle**: rail button #3. `alsoJei` is stored (default `false`). When it is off
  and the calculator has the Pattern Module and at least one non-null usable recipe,
  `customOnly()` returns true. `runsStep(typeId, recipeId)` then returns false for every
  non-custom category, so the calculator only runs its own recipes; its machine id is removed
  from the normal machine list (terminal sends `%<machineId>`, parsed as `netOwnOnly` in
  `CraftSim`, not as a normal machine). When `alsoJei` is on, the calculator runs both its own
  recipes and all recipes found for the machine by the recipe viewer (`runsStep` falls back to
  `super.runsStep`). Toggling sends menu action 3; `CustomRecipeMenu.clickMenuButton` checks
  BUILD, then calls `setAlsoJei`, which changes the flag, syncs and invalidates the cache;
  replies `scc.msg.custom.jei.off` "This calculator now runs only its own recipes" / `.jei.on`
  "This calculator now also runs the machine's JEI recipes". Toggling either button first calls
  `saveIfDirty()` in the editor, so pending edits are saved before the toggle.
- In `ProcessorConfigScreen` the editor's book/JEI buttons show these states live via `labelBook`
  and `labelJei` (icons `link`/`unlink`, `lock`/`lock_open`, `describe` lines).

### 4.5 Bug reports tied to the shared book

- **#235 "Custom recipes are shared between different Process Calculators connected to the same
  machine type"** (24 Oct 2026, scc-1.4.10, FTB StoneBlock 4): two Processing Calculators in front
  of two separate Ars Nouveau Imbuement Chambers (same block type) on the same network; the
  player wrote an Abjuration Essence recipe on the first and the second automatically inherited
  it, preventing a different recipe for the second chamber. The code's `bookPeers()`/`mirror()`/
  `mergeBooks()` explain that behavior exactly: same network, same `machineId()`, shared by
  default. The report is closed; the data has no resolution comment. The code now has the
  `ownBook` ("Own - this calculator only") toggle (section 4.4) which gives the requested
  per-calculator list; whether that toggle was the exact fix for #235 is a `GUESS` (not stated in
  the report data).
- **#19 "Add option to diferent custom to same block"** (28 Sep 2026): machines that need a
  template inside (AE2 Inscriber, Modern Packer, Tinkers casting table) need different custom
  recipes on the same block; the reporter names `mirror()` as the problem. This is the same
  sharing mechanism; the per-calculator Own mode described in 4.4 and the guide text
  (`scc.guide.processing.custom_book`) address it. Closed, no resolution text in the data.
- **#20 "reuse materials not configurable"** describes a config toggle for Mystical Agriculture
  crystals that could not be changed back; no custom-recipe code or message is tied to it in the
  files read.
- **#65 "The Custom Payload error is back"** (2 Oct 2026, 1.2.9) has an empty body and no logs in
  `relatos/relatos.md`; it cannot be tied to a specific check in `CustomRecipePayload` from the
  data (see "What I could not find out").
- **#339** mentions custom recipes not being recognized and Mekanism gas recipes flickering in
  1.6.4; the report has no logs in the data, so the exact cause is not provable here; the custom
  book parsing/`CustomRecipeBook.set`/`chemicalNotes` path is the relevant code (section 4.6,
  5.5).

### 4.6 Copying recipes from the recipe viewer into the editor

- **JEI** (`compat/jei/SccJeiPlugin.java#registerRecipeTransferHandlers`) registers
  `CustomRecipeTransferHandler` as a universal transfer handler for `CustomRecipeMenu` (among
  other menus): `new CustomRecipeTransferHandler<>(CustomRecipeMenu.class,
  SccRegistry.CUSTOM_RECIPE_MENU)`. JEI calls
  `CustomRecipeTransferHandler.transferRecipe(menu, recipe, slotsView, player, maxTransfer, doTransfer)`:
  - when `doTransfer` is false (preview), it returns `StockTransferError.of(slotsView)`; that
    helper checks the player's known stock (`MissingIngredients.stockKnown`) and returns a
    cosmetic missing-ingredient error or null (`compat/jei/StockTransferError.java`).
  - when `doTransfer` is true, it walks the JEI slot views with role INPUT or OUTPUT. A displayed
    item stack is copied to the output list (`var7`) for OUTPUT or input list (`var9`) for INPUT.
    A displayed fluid on OUTPUT is converted to a substance item via `JeiTransfer.substanceOf`
    and added to the output list (`var8`, then appended to `var7`); a fluid on INPUT is copied
    as a `FluidStack` into the fluid input list (`var10`); an empty INPUT slot adds
    `ItemStack.EMPTY` to the input list to keep slot positions. Finally it calls
    `JeiTransfer.offer(new JeiTransfer.Recipe(containerId, outputs, inputs, fluids,
    Screen.hasShiftDown()))` and returns null (no error).
- **EMI** (`compat/emi/SccEmiPlugin.java`): an `EmiRecipeHandler` ("Offer") with `craft(...)`
  collects item outputs, converts non-item outputs to substance items with
  `JeiTransfer.substanceOf`, collects item inputs (empty placeholders for empty inputs) and fluid
  inputs, and calls `JeiTransfer.offer(new JeiTransfer.Recipe(containerId, outputs, inputs,
  fluids, Screen.hasShiftDown()))`. It returns true after offering; the exact EMI "+" trigger is
  EMI's own screen handling (GUESS on the exact click path; the offer path is read).
- **How it reaches the editor**: `CustomRecipeScreen.containerTick` calls
  `JeiTransfer.take(menu.containerId)` and, if a recipe is pending for this menu, calls
  `takeFromJei(outputs, inputs, fluids)`:
  - It cancels any text edit, preserves `reversed` and the current flow options
    (`flow.build(List.of(), List.of())` then `flow.load(...)`), resets the rest of the draft
    (`resetDraft`), sets `inPage = 0`.
  - It fills up to 4 outputs from the output list: `outKey[i] = StackKey.of(stack)` and
    `outCount[i] = max(1, stack.getCount())` (so the display count is used, not 1).
  - If `inputs.size() <= 18`, it writes each non-empty input stack at the same index with count
    `max(1, stack.getCount())`; empty placeholders leave gaps. If there are more than 18 inputs,
    it merges duplicates into existing slots (summing counts, capped 1..9999) and fills the
    first free slots, dropping whatever does not fit.
  - It fills up to 2 fluids with `fluidId[i] = registry name`, `fluidMb[i] = max(1, amount)`.
  - It sets `dirty = true`. Nothing is sent to the server: the player reviews the draft and must
    click Save (or switch/close/back).
- **Ghost drag** (`CustomRecipeScreen.sccGhostSlots` + `compat/jei/SccGhostSlots.java`): dragging
  a single item/fluid/chemical from JEI onto a field calls `put` / `putFluidOn` / `putSubstance`
  (3.3). Dragging a single item sets count 1 (`var3=false`); dragging a fluid onto an output
  turns it into a substance item (`JeiTransfer.substanceOf`, amount clamped 1..1000 when set on
  the output; `putFluidOn`); onto an ingredient it goes to the first free fluid slot
  (`putFluid`).
- The server never sees JEI/EMI: the transfer only fills the client draft; saving sends the
  compact recipe text (section 7.3), which the server validates and clamps.

## 5. Rules

### 5.1 Which recipes are refused, and the message

**Editor / save rules**

- `CustomRecipe.usable()` = `!outputs.isEmpty() && (!inputs.isEmpty() || !fluids.isEmpty())`
  (`network/CustomRecipe.java#usable`). It does not require a specific machine, name, or
  options. A recipe with only an output, or only ingredients, is not usable. A chemical-only
  custom recipe is usable (chemical inputs are `CustomRecipe.In` entries; `toSccRecipe` moves
  consumed substances to fluids/chemical notes).
- Client: `CustomRecipeScreen.save()` sends nothing when the draft is neither usable nor empty;
  the status line shows `scc.gui.custom.incomplete` "Needs an output and an ingredient"
  (3.9). An empty draft sends `""` (delete). `save()` clears `dirty` immediately after sending,
  without waiting for the server result; switching tabs, Back or closing while an unusable
  non-empty draft is dirty calls `saveIfDirty()`, which does nothing, and `load`/`onClose` then
  discards those edits (no message). If the server rejects a sent recipe (incomplete, too long,
  no permission, wrong block/module), the client still considers it no longer dirty and shows the
  server's message.
- Server (`CustomRecipePayload.handle`), in order:
  1. Player must be a `ServerPlayer`; `SccSecurity.inReach(player, pos)` must be true (position
     loaded, `distSqr(player.blockPosition(), pos) <= 144`, i.e. 12 blocks;
     `network/SccSecurity.java#inReach`). Failure: silent.
  2. `SccParts.at(level, pos, side) instanceof CustomProcessingCalculatorBlockEntity` and
     `patternModule()` must be true. Failure: silent (wrong block, part side, or no module).
  3. `SccSecurity.check(player, network, Right.BUILD)` must pass. With security on, an
     unprivileged non-owner/non-op receives `scc.msg.security.denied` with right `build`
     (`SccSecurity.may/check` checks `SccServerConfig.security`, op level 2, controller owner and
     rights). Failure: no recipe change.
  4. `recipe != null && recipe.length() > 16000` → message `scc.msg.custom.toolong` "Not saved:
     this recipe is too long (items with very large data)." (`CustomRecipePayload.MAX_LENGTH`).
  5. Blank or null string → `recipe = null` (delete); non-blank → `CustomRecipe.decode(text)`.
     If decode returns null on a non-blank string → message `scc.msg.custom.incomplete` "Not saved:
     a recipe needs an output and at least one ingredient."
  6. `setRecipe(slot, recipe)` must return true: slot must be `0 <= slot < slots()`. Failure: no
     message. Note `setRecipe` itself does not check `patternModule` or permission; the payload
     handler is the gate.
  7. Success messages: `scc.msg.custom.saved` "Recipe %s saved." (slot+1) or
     `scc.msg.custom.cleared` "Recipe %s deleted.".
- Decode is forgiving: invalid entries inside the text are skipped rather than rejected
  (invalid item ids, zero counts, invalid fluid ids/amounts, too many entries). The remaining
  result is checked by `usable()`; if false, decode returns null → the "incomplete" message.
  Counts are clamped (outputs 1..9999, substance outputs 1..1,000,000; inputs 1..9999; fluids
  1..1,000,000 mB; limits in `CustomRecipe` and `Options`); options are clamped as listed in
  3.6, and routes/fluid targets are remapped to the kept ingredient/fluid entries
  (`Options.decode(...).remap(...)`). Unknown option keys are ignored. Name is cleaned
  (`\t\n\r` → space, cut to 32 chars). A copy with a valid output/ingredient but silly content
  (e.g. dirt → diamond) is accepted; that is the feature.
- `CustomRecipeMenu.quickMoveStack` does not install modules (this menu only has player slots);
  modules are installed from the Processing Calculator window (`ProcessorConfigMenu`).

**Plan / execution rules** (see 5.6): a plan step that claims a custom recipe must match the
calculator's current recipe; otherwise `TerminalBlockEntity.accept` says
`scc.msg.job.badplan` "The plan was unusable - please run the analysis again." and logs
`"rejected: custom recipe step does not match its calculator: <recipeId>"`. A network recipe
rule forbidding the step gives `scc.msg.job.ruleblocked` "Not started: a network recipe rule says
never %2$s for %1$s - please plan again."

**Flow gate waiting** (`CustomRouting.gateInfo`): `gate()` returns the human text (used by
`refusalReason`/`machineWait`), `gateStatus()` returns the short code `flowwait`/`redstonewait`
(used by `flowStatus` and as the job status in `CraftJob.pushOnce`, around `flowGate`/
`flowStatus`). It is not a permanent refusal, but the calculator's `canAccept` returns false
while a gate is set:

- "flow: wave N of M still to place" while staged items wait for their wave;
- "flow: cycle time, next set in N s";
- "flow: waiting for a redstone signal" (redstoneIn = 1, no neighbor signal) or "flow: waiting
  until the redstone signal is off" (redstoneIn = 2, signal present);
- "flow: waiting for energy (X / Y FE)" (energy capability present and stored < min energy);
- "flow: redstone held until the result arrives" (redstoneOut = 2 holding; released by
  `resultArrived` when the expected output arrives or after 6000 ticks).
- `CraftJob` marks the job `flowwait`/`redstonewait` using `flowStatus`; these status names are
  in `CraftJob.BLOCKED`. A wave that does not fit for 1200 ticks
  (`CustomRouting.STUCK_LIMIT`) returns its staged stacks to network storage or drops them at the
  calculator (`dropStaged`).

**Other refusals / messages in this area**

- Module: `ProcessorModules.click` refuses install/remove without `BUILD` (via
  `SccSecurity.check`, message `scc.msg.security.denied`); missing order right gives
  `scc.msg.module.noterminal` or waits; `scc.msg.module.installed` if already installed.
- Ports: `scc.msg.ports.basic` (Network Tool on a calculator with neither Routing nor Pattern),
  `.full` (16 ports), `.range` (beyond ±16), `.own` (SCC block), `.noaccess` (no item/fluid
  handler on the face); `CustomRecipeMenu` sends `.added`, `.removed`, `.input`, `.output`,
  `.fuel` for mode changes (`CustomRecipeMenu.clickMenuButton`, `ProcessorConfigMenu`).
- Security: `scc.msg.security.denied` with the right name for BUILD/ORDER/TAKE/PUT when the
  controller has security on (`SccSecurity.check`).

### 5.2 Circles: a recipe that needs its own result

- `CraftSim` treats a recipe whose consumed input equals its own output specially when the output
  count is larger than the consumed self input (`CraftStep.seeds(Ing)`: `consumed && count > 0 &&
  item.equals(output) && outputCount > count`; `selfInput`/`selfTool` in `CraftSim`). Example
  from the code logic: 1 seed + 1 iron → 2 seeds is a seed recipe (needs 1 seed in stock,
  produces a net +1). If `outputCount <= selfInput` (for example 2 seeds → 1 seed, or 1 → 1),
  `CraftSim.attemptOnce` computes `var17 = outputCount - selfInput <= 0` and returns the target
  as missing: such a recipe cannot produce a net gain and is not used as a producer (stock is
  used first by `resolve` before recipes are considered, so existing seeds still satisfy an
  order). `CraftStep.seeds` agrees: it only marks a self-input as a seed when `outputCount >
  count`.
- With a seed (`selfInput > 0` and `outputCount > selfInput`), `CraftSim.attemptOnce` checks
  `stock + lentItem + seed >= selfInput` (the order's target stock is temporarily removed into
  the `seed` field in `CraftSim.check`). If not enough, it records
  `NEEDS.put(output, "@seed:" + missing)` and returns the target still missing. The order window
  shows `scc.gui.order.needs.seed` "Needs %sx %s in storage to start - the recipe uses its own
  result and gives more back" (`CraftSim.seedLines`; `scc.gui.order.needs.seed`; `CraftSim.check`
  sets `seedItem`/`seed`). If enough, it adds a consumed self input of `selfInput` and computes
  runs for the net gain (`var17 = outputCount - selfInput`). `CraftStep.seedCount()` and
  `CraftStep.stockFor` treat the seed input as needing only `selfInput` for the whole step (not
  multiplied by crafts); `CraftSim.verifyPlan` (`if var5.seeds(var9)`) checks `stock >=
  var9.count()` and adds `promised - count * crafts` of the output to stock. At execution
  `CraftJob` uses `stockFor` and the input stays in the batch, so the seed is consumed and the
  output is produced as planned.
- A **kept** input equal to the output (`selfTool`, e.g. a catalyst that is the same item as the
  result) also requires one (or `selfTool` count) in stock or held by a machine; otherwise the
  same `@seed:` missing message appears (`CraftSim.attemptOnce` lines around `selfTool`). In
  `CustomRecipe` this means an ingredient marked "stays in the machine" whose item equals the
  main output. The `selfTool` branch does not check the output count against the tool count.
- A true circle between different recipes (A needs B, B needs A) has no special custom message.
  `CraftSim.resolveRest` stops when the item is already on the current recursion stack
  (`var7.contains(item)`) and returns it as missing; `CraftSim.betterGap`/`loops` prefer gaps
  without active-path loops; the stock-agnostic analysis in `calc/CalculationEngine.java`
  detects cycles with a DFS active path and adds the cycle item to `brokenCycles`, retrying the
  plan up to 256 times (`collectPlan`, `calculate`; summarised in
  `docs/research/autocrafting.md` §1.3). In practice a pure circle with nothing in stock is
  reported as missing items/needs, not planned; the exact user text is the normal
  missing-ingredient text (GUESS: no dedicated "circle" message was found; the only explicit
  "uses its own result" text is `scc.gui.order.needs.seed`).
- `CraftSim.splitEarlier`/`partialChemRuns` skip recipes with `selfInput > 0` or `selfTool > 0`
  (and chancy recipes) when splitting runs; they are handled whole.

### 5.3 Two recipes for the same result

- `CustomRecipeBook.byOutput` is a `Map<StackKey, List<SccRecipe>>`; `set()` rebuilds it each time
  the recipe text changes and appends every usable custom recipe for the exact output `StackKey`
  (identity includes item, damage, components/NBT). Two custom recipes for the same result (on
  the same or different calculators) both stay in the list; their `SccRecipe.id` values differ
  (`scc:custom/<uuid>/<slot>/<revision>`). `CustomRecipeBook.results()` returns the output keys
  for the terminal list.
- `CraftSim.candidatesFor` merges custom candidates first (`customFor` filtered by `executable`),
  then the viewer's usable recipes (`RecipeBook.recipesFor` / `USABLE`), and scores/sorts them
  (`scoreOf`). Ties keep list order: custom recipes come before found ones. If the viewer has no
  recipe for the output, custom candidates are returned directly (up to the candidate limit). If
  a custom recipe is not executable (machine category not present, blocked by rule, missing
  storage room for a substance, etc.) it is dropped; the viewer recipes may still be used.
- The recipe picker (`RecipePicker`) and crafting tree (`CraftTreePanel.recipesOf`) list villager
  trades, then custom recipes, then viewer recipes; the player can pin one through
  `CalcSettings.setRecipe` and `RecipeRules` (preferred recipe): `CraftSim.candidatesFor` checks
  network `preferredRecipe(item)` and `CalcSettings.recipeOverride(item)` before scoring and
  returns only that recipe if it is executable. `ControllerRecipeRulesPanel` lists custom
  recipe categories for a result alongside viewer recipes. `RecipePicker.choosable` returns
  false for custom recipes (machine cycling is not offered); the recipe itself can still be
  picked (the picker uses `recipeById`/the list).
- Identical recipes copied across shared-book peers have different categories and ids in the
  planner; `Shared.accepts` treats identical encoded text on a peer with the same machine and
  shared book as acceptable for execution (4.3), and `mergeBooks` deduplicates identical encoded
  text when aligning books. If a recipe is edited or deleted, the revision changes, so old plan
  ids no longer resolve (`recipeById` fails, `checkPlan` fails → 5.6).

### 5.4 Priority against found recipes

- The client planner rate: `CraftSim.scoreOf` returns a cost where lower is better and sorts
  candidates ascending. In the normal item branch it subtracts
  `30 + 3 * CustomRecipeBook.priority(recipe.id())` for custom recipes
  (`if (CustomRecipe.isCustomCategory(typeId)) var11 -= 30 + 3 * priority`). `priority` is
  `Options.priority` (-9..9) stored by `CustomRecipeBook.set` only when non-zero. So a custom
  recipe with priority 0 gets a base bonus of 30 and still beats a comparable viewer recipe;
  positive priority (1..9) adds 3 per point; negative priority reduces the bonus down to 3 at
  -9 (it cannot become worse than the base bonus). In the `fluidOnly` branch custom recipes get a
  flat `-30` and `priority` is not used; the `chemOnly` branch has no custom bonus in the code
  (a quirk to preserve or fix deliberately).
- Ordering before score: when the player has a network recipe rule order for the item
  (`netRules.hasOrder`), candidates are first sorted by `netRules.categoryRank`; then by
  `fillsContainer`; then recipes in `colorChainFirst`; then by score. `preferredRecipe`,
  `CalcSettings.recipeOverride`, and a custom recipe route (`ROUTE_WISH` from `LogicPlan`) bypass
  the candidate list and return that one recipe if executable. A machine preference/override
  (`machineFor`, `pinnedMachine`) chooses the machine for a normal category; for custom recipes
  `machineFor` returns the custom category, `otherMachines` is empty, and the calculator choice
  among shared peers is made by the server job (4.3).
- Machine priority (`+machine=priority` from the terminal, `ProcessorConfigScreen` priority
  buttons) feeds `machinePriority` in `scoreOf` and `CraftSim.machineFor`; it is separate from
  per-recipe `Options.priority`.
- `customOnly` (section 4.4) removes the calculator from normal machine categories when
  `alsoJei` is off and a custom recipe exists; then found recipes cannot use that calculator at
  all, and the missing-machine text uses `scc.gui.order.needs.ownonly` "Needs another %s to make
  %s - the only one on the network has a Custom Pattern Module without this recipe" instead of
  `scc.gui.order.needs` "Needs %s to make %s" (`CraftSim.missingLines`, `netOwnOnly`). With
  `alsoJei` on, both custom and found recipes can use the calculator and the score decides.

### 5.5 Plan checks and stale recipes (summary; details in 7.5)

- `CustomProcessingCalculatorBlockEntity.checkPlan(steps, network)` returns null or the first
  custom step recipe id that fails; `TerminalBlockEntity.accept` then rejects the job
  (`scc.msg.job.badplan`). `matches(recipe, step)` requires: same main output and count; the
  same set of non-self, non-substance inputs with same consumed/kept counts (kept counts use
  max, consumed sum); fluids equal (recipe fluids + consumed fluid substances); chemicals equal
  (`chemicalNotes`); it does not compare `reversed` or options (those are read by the job from
  the recipe id). The recipe id includes revision, so any edit/deletion invalidates plans.
- During execution, `CraftJob.fitsStep`/`buildMachinesFor` accept a calculator whose category
  matches the step or a shared peer whose `Shared.accepts` is true; `CustomRouting.resolve`
  looks up the recipe by id on the calculator or via `shared(...)`; `reversedStep` likewise.
  If the recipe is deleted while a job is already running, `checkPlan` is not repeated; the
  calculator whose category string matches the step still passes the category check in
  `fitsStep`/`buildMachinesFor` (`var4.equals(customCategory)`), `routing` stops being active
  (resolve returns null) and the job would feed as a plain machine step (GUESS: the exact
  in-game outcome of editing a recipe mid-job was not run or traced beyond this).

## 6. Found by itself or written by hand

### 6.1 What SCC 1.7.3 finds alone, and where from

- Recipe knowledge lives **on the client** in 1.7.3. `calc/RecipeBook.java` stores recipes by
  output, by id, catalysts by recipe type and categories; `calc/ViewerRecipeSource.java` is the
  base for viewer-backed sources (`compat/jei/JeiRecipeSource.java`,
  `compat/emi/EmiRecipeSource.java`) and reads recipe categories, item/fluid/chemical
  ingredients, outputs, workstations as catalysts, and chance via `calc/ChanceReader.chanceOf`.
  `calc/VanillaRecipeSource.java` converts server-synced vanilla recipe types (crafting,
  smelting, blasting, smoking, campfire, stonecutting, smithing) and adds vanilla catalysts.
  `api/SccRecipeProviders.java` lets add-ons add recipes/catalysts/chances.
- A machine is usable for a recipe type when `RecipeBook.addCatalyst(typeId, machineId)` links
  that machine block to the type and `CraftSim.runs(machine, type, book)` is true
  (`book.catalystsOf(type).contains(machine)` and no forbidding rule/limit). `CraftSim.machineFor`
  picks the machine by recipe category/catalysts, then namespace fallback
  (`unknownToViewer`, namespace prefix) for machines the viewer does not know; custom machinery
  gets its own path (`compat/custommachinery/CmMachines`, `CraftSim` special case for
  `custommachinery:custom_machine_block`, guide `scc.guide.processing.custom_machinery`).
- Tools/kept items from viewer recipes are found by `RecipeUtil.keptBy` and `Consumption`;
  chance by `ChanceReader`; special converters/extras (brewing, containers, etc.) live in
  `ViewerRecipeSource`/`SccExtraRecipes`. The analysis cache is built by `AnalysisManager`; the
  recipe book is client-side and only the resulting `CraftStep` plan reaches the server.
- Details of the viewer pipeline and machine planning are in `docs/research/machine-crafting.md`
  §1.1 and §5.1. The short version: if a viewer (JEI/EMI) shows it and a Processing Calculator
  detects a machine the viewer links to that recipe type, SCC finds it without custom recipes.

### 6.2 Exactly when the player has to write a custom recipe

From the code and the user-facing guide/lang keys (`scc.guide.processing.custom`,
`.custom_flow`, `.custom_book`, `.pick4`, `scc.tip.pattern_module`):

- **Machine the recipe viewer does not know**, or whose recipes are not bound to a machine
  category the calculator recognizes. `scc.guide.processing.pick4`: "Machine JEI does not know,
  or a recipe you want to write yourself - Custom Pattern Module." Custom recipes use the
  calculator's own category (`scc:custom/<uuid>`), which `CraftSim` accepts as a category for
  the recipe (`executable` checks `netCategories.contains(typeString)`; the terminal adds the
  category when `patternModule()` is on). `RecipePicker` shows the custom category (there is no
  item/machine icon unless one exists) and `CraftSim.runs` is not used for the category; the
  calculator still needs `hasInventory()` and a machine/inventory to accept items (or manual
  thrower).
- **The recipe needs ingredients on separate blocks, pedestals, injectors, hatches**: linked
  ports + flow targets / "one each" / slot targets; `scc.guide.processing.custom_flow`, guide
  `altars2`/`altars3` ("A recipe JEI does not show, or one with more than 9 ingredients: write it
  yourself with the Custom Pattern Module (up to 18 ingredients)"), and reports `#235`, `#19`.
- **More than 9 ingredients or fluids not handled by the viewer**: the editor holds 18 item
  slots and 2 fluid slots; `scc.guide.processing.custom_more` ("A recipe can have up to 18
  ingredients"); the tooltip `scc.tip.pattern_module` says "with fluid results"; the guide says
  results can be fluids (`scc.guide.processing.custom`). Ingredient/result fluids come through
  `SubstanceItem` (fluid/chemical items) and `CustomRecipe.toSccRecipe`/`chemicalNotes`. Report
  `#194` describes a workaround with the Custom Pattern Module for fluid recipes the viewer/
  converter mishandles.
- **Special order / catalysts / timing**: kept items (press, mold), reversed order (`#175`),
  waves, wait-until-processed, redstone start (pulse or hold), wait for redstone/energy, result
  from a linked block, cycle time, per-recipe batch (`#325`), per-recipe priority, name/icon.
  Templates cover common altar setups (`CustomFlowDraft.TEMPLATES`; `scc.guide.processing.custom_flow2`).
- **Machines with a template inside need separate recipe lists** (Own book): an Inscriber with a
  press, a packer with a mold, etc.; `scc.guide.processing.custom_book`, `#19`, `#235`.
- **Restricting a machine to specific recipes**: once at least one custom recipe exists and
  `alsoJei` is off (default), `customOnly()` makes the calculator run only its own recipes for
  that machine (4.4); turning "JEI recipes of the machine" on adds all viewer recipes back. A
  player can deliberately write custom recipes to mirror a template-specific recipe (e.g. one
  press) and keep the calculator from picking other viewer recipes for the same block.
- Not provided by custom recipes: chance results (3.7); chemical-only recipes are possible only
  through substance items and `chemicalNotes`; recipe viewer recipes already with chance do not
  need a custom recipe (viewer `ChanceReader` supplies the chance), though custom recipes cannot
  express chance.
- The custom recipe editor/calculator does not depend on JEI/EMI being installed to run saved
  recipes, but the player usually needs a viewer to copy recipes (4.6) or to know ids; custom
  recipes work from the list/editor alone.

## 7. Storage and network

### 7.1 NBT (`CustomProcessingCalculatorBlockEntity.saveAdditional` / `loadAdditional`)

| Key | Type | Written when | Read / behaviour |
|---|---|---|---|
| `customId` | UUID (`putUUID`/`getUUID`) | always if `uuid != null || patternModule()` (calls `uuid()`, generating a random UUID lazily and marking dirty) | read if `hasUUID("customId")`; otherwise `uuid` stays null and a new random UUID is generated on next `uuid()` |
| `customRecipes` | CompoundTag | only if non-empty | keys `"0"`..`"29"`: strings from `CustomRecipe.encode()`; keys `"r0"`..`"r29"`: revision ints; read with `decode`/`getInt` for all 30 slots (even above the tier limit; section 2) |
| `ownBook` | boolean | only if true | `getBoolean("ownBook")` default false (shared) |
| `alsoJei` | boolean | only if true | `getBoolean("alsoJei")` default false |
| `flowStaged` | ListTag of CompoundTag | by `CustomRouting.save` when `staged` is not empty (called from `saveAdditional` only indirectly via `routing.save(var1, var2)` — `saveAdditional` calls `this.routing.save(var1, var2)` unconditionally) | `loadAdditional` calls `routing.load` only `if (var1.contains("flowStaged"))`; each entry has `item` (`ItemStack` via `stack.save(provider)` in 1.21), `t` target, `s` slot, `w` wave; `CustomRouting.load` rebuilds `Staged(stack, Route(t, s, w))` using `ItemStack.parseOptional` (drops empty/invalid items) |

- `saveAdditional` first calls `super.saveAdditional` (network/facade/modules/tier etc.), then
  writes these keys, then `routing.save`. `loadAdditional` reads `super`, `customId`, booleans,
  all 30 recipe strings/revisions, then `flowStaged` if present.
- `pasteSettings` (Settings Card and legacy/tier fallback) keeps the destination UUID; when the
  source tag has no `customRecipes`, it restores the destination's previous recipes/revisions
  (so pasting an empty settings card does not erase a book); otherwise `loadAdditional` replaces
  them from the card.
- `CustomRouting` runtime state otherwise is transient: `fed` (counts of already fed items used
  to round-robin duplicates), `placingNow`, `lastPlaced`, wave timestamps and redstone hold state
  are not saved in NBT; only staged wave stacks are saved. On load, `staged` is restored and the
  calculator can release those waves later (`releaseWaves`); redstone/cycle timers restart
  (GUESS: no persisted `lastStart`/hold).
- `recipeId(slot)` = `scc:custom/<uuid>/<slot>/<revision>`; `byId` checks `recipeId(slot).equals(id)`
  for `slot < slots()`; revisions increment on `setRecipe` and `mirror`, so ids are stable until
  an edit.

### 7.2 Recipe text format (`CustomRecipe.encode` / `decode`)

`outputs|inputs|fluids|r|options` (the last two groups only when needed):

- Outputs: `;`-separated `count,stackKeyEncode`, main first. Decode keeps at most 4 entries,
  skips entries without a valid `StackKey` or with count <= 0, caps count to 9999 (or 1,000,000
  for `SubstanceItem` outputs).
- Inputs: `;`-separated `signedCount,stackKeyEncode`. Positive count = consumed, negative count =
  kept (`-count`); zero and invalid entries are skipped; at most 18; count `min(9999, abs)`;
  `var15`/`var20` record original positions for option remapping.
- Fluids: `;`-separated `amount,fluidId`; amount > 0 and `ResourceLocation.tryParse(id)` must be
  valid; at most 2; amount capped 1,000,000.
- `r`: the 4th `|` segment contains `r` when `reversed` is true (`encode` writes `|r` or an empty
  segment plus the options segment).
- Options (5th segment, `Options.decode(segment, 72, 8)`, later `.remap(var15, var20)`):
  `key=value` pairs separated by `;`. Keys: `t` routes (slash-separated, each
  `target:slot:wave` with `s` for target -1, e.g. `s::1`, `0::0`, `3:4:2`), `f` fluid targets
  (slash-separated ints), `d` waveDelay, `e` `1` for waitEmpty, `m` maxWait, `o` resultFrom, `ro`
  redstoneOut, `ri` redstoneIn, `en` energy, `b` batch, `p` priority, `c` cycle, `n` name
  (`URLEncoder`/`URLDecoder` UTF-8), `i` icon (`StackKey` encoded + URL-escaped). Decode ignores
  unknown keys and non-positive key positions; clamps routes/fluid targets to 18/2 (after
  remap), waveDelay 0..12000, maxWait 0..3600, resultFrom 0..16, redstone 0..2, energy
  0..2,000,000,000, batch 0..64, priority -9..9, cycle 0..12000, name cut to 32 and control
  characters replaced by space. `Options` trims trailing default routes (`Route.isDefault` =
  target 0, slot < 0, wave 0) and trailing zero fluid targets; `isDefault()` also checks
  priority/name/icon/maxWait. Default options encode to `""`.
- `decode` returns null if the text is null/blank, has fewer than 2 `|` parts, or the resulting
  recipe is not `usable()` (`!outputs.isEmpty() && (!inputs.isEmpty() || !fluids.isEmpty())`).
  It never throws on bad numbers (`parseInt` returns 0) and skips bad entries; the whole recipe
  string is what gets length-checked on save (16,000 chars).

### 7.3 Packets and size limits

- **Save/delete**: `CustomRecipePayload(BlockPos pos, int side, int slot, String recipe)`
  (serverbound), `CustomRecipePayload.CODEC` writes `pos`, `side + 1` as VarInt, `slot` as
  VarInt, then the recipe string through `SccWire.write`; `SccWire.read` reads it back. On
  read, `SccWire` rejects strings with raw byte length > 16,777,216 ("SCC text too long") and
  supports a raw form (≤ 512 bytes) or a deflated form (`flag 1`, raw length, compressed length,
  bytes; text > 512 bytes is deflated on write). The server handler additionally checks
  `recipe.length() > 16000` (`MAX_LENGTH`) and replies `scc.msg.custom.toolong`; a client cannot
  send a valid recipe longer than 16,000 characters, but the wire can carry a longer string
  that the handler rejects. No other serverbound custom-recipe packets exist; the same
  `CustomRecipePayload` is used for save, overwrite and delete (empty text).
- **Sync to client**: `TerminalBlockEntity` builds `customRecipes` in its terminal snapshot:
  a `TreeMap` (`var12`) keyed by `customCategory` string, values are `appendPlannerLines` output
  (one line per usable recipe: category + `\t` + recipeId + `\t` + encode); joined with
  `\n` into `customRecipes` (`String.join("\n", var12.values())`, around line 2290). It is part
  of the terminal sync payload (`TerminalBlockEntity` snapshot; `NetworkTerminalScreen` calls
  `CustomRecipeBook.set(var1.customRecipes())`), and the same string is sent to a player for
  planning in `PlanRequestPayload` (`SccWire.write(var0, var1.custom())`;
  `FuelOrders`/`RequesterBlockEntity` fill it from `var10.customRecipes()`), in
  `ModuleOrderOpenPayload`, `ModuleSlotOpenPayload`, `MachineTierInfoPayload`,
  `UpgradePreviewPayload` (`custom()`), and the `FuelOrders.PlanContext` has `custom()` used by
  `RequesterPlanner.compute`/`offer` and module ordering. All of these use `SccWire` text
  (16 MiB read limit, deflate above 512 bytes); there is no per-recipe sync packet and no
  cap on the total number of lines beyond the 30 slots per calculator and the 16 MiB wire read
  limit.
- **Client parser** (`client/CustomRecipeBook.java#set`): splits text on `\n`, each line on `\t`
  with limit 3 (`var10 = line.split("\t", 3)`); needs 3 non-empty parts, valid
  `ResourceLocation` category, `CustomRecipe.decode`, non-null `main()`. It rebuilds `byOutput`,
  `priorities`, calls `RecipeBook.setCustomChemicals`, stores `lastText` and calls
  `CraftSim.switchContext(old, new)` to invalidate planner caches. `raw()` returns the last text
  (shown in a `/scc` report, `CraftSim` line 786). It is client-side only; a client that received
  a tampered string only affects its own planner preview — the server re-checks on order
  acceptance (`checkPlan`, `verify`; 7.5).
- **Layout line format**: `category\trecipeId\tencodedRecipe`; `category` = `scc:custom/<uuid>`,
  `recipeId` = `scc:custom/<uuid>/<slot>/<revision>`.

### 7.4 Server-side checks against wrong or forged packets

The only entry point that writes recipes is `CustomRecipePayload.handle` (server thread via
`enqueueWork`). Checks, in order (7.3, 5.1):

1. `player instanceof ServerPlayer`; `SccSecurity.inReach(player, pos)` = position loaded and
   `distSqr <= 144` (12 blocks from player block position). Silent if false.
2. `SccParts.at(level, pos, side)` must resolve to a `CustomProcessingCalculatorBlockEntity`
   (this checks the block/address and for cable-bus parts the side) and `patternModule()` must be
   true. Silent if false.
3. `SccSecurity.check(player, network, BUILD)` — with security enabled, ops (level 2) pass,
   otherwise the controller owner passes, otherwise the controller's effective rights for the
   player must include bit `BUILD` (8). If denied, the player gets `scc.msg.security.denied` and
   nothing changes.
4. String length `<= 16000` characters, else `scc.msg.custom.toolong`.
5. Blank → delete (`null`); otherwise `CustomRecipe.decode` (validates and clamps every field:
   list sizes 4 outputs / 18 inputs / 2 fluids / 18 routes / 2 fluid targets; counts 1..9999 or
   1..1,000,000; mB 1..1,000,000; waveDelay 0..12000; maxWait 0..3600; resultFrom 0..16;
   redstone 0..2; energy 0..2e9; batch 0..64; priority -9..9; cycle 0..12000; name length 32;
   route target -1..16, slot -1..255, wave 0..3; valid `ResourceLocation` fluids and valid
   `StackKey` items). An invalid non-blank recipe gives `scc.msg.custom.incomplete` (when decode
   returns null) or is saved in its clamped/skipped form (when what remains is usable).
6. Slot range: `setRecipe(slot, recipe)` returns false for slot < 0 or slot >= `slots()`;
   no message is sent. `setRecipe` also refuses (false) if the block was removed/replaced between
   checks; `setChanged`, `sync`, `mirror` peers, `NetworkCache.invalidate`.
7. On success, the server sends `scc.msg.custom.saved`/`.cleared`. There is no length/NBT/size
   check on item components beyond the string cap; a large item component encoding is what the
   16,000-character limit and the "items with very large data" message protect against.

**Plan acceptance** (server side; protects against forged plan strings, not just packets):

- `CraftJob.parse(plan)` decodes the encoded step list (invalid strings rejected with
  `scc.msg.job.badplan`); `TerminalBlockEntity.accept` then calls
  `CustomProcessingCalculatorBlockEntity.checkPlan(steps, network)`. For every custom step it
  finds a Pattern Module calculator with that category in the network, looks up
  `byId(recipeId)` (must match slot + current revision) and `matches(recipe, step)` (same main
  output/count, inputs, consumed flags, fluids, chemicals; section 5.5). Any failure rejects the
  whole job with `scc.msg.job.badplan` and logs `"rejected: custom recipe step does not match its
  calculator: <recipeId>"`.
- `CraftJob.verify(network)` then checks the plan's stock changes against live storage and
  reserved amounts (`docs/research/machine-crafting.md` §1.1); missing items reject the job with
  the missing list (`CraftOrders.tellMissing`). `RecipeRules.of(network).violation(steps)` rejects
  forbidden recipes/machines (`scc.msg.job.ruleblocked`).
- `CraftJob.machinesFor`/`fitsStep` accept only calculators with the Pattern Module whose
  category matches or a shared peer whose `Shared.accepts` is true (same machine id, shared book,
  identical encoded recipe); `reversedStep` and `CustomRouting.resolve` resolve the recipe by id
  on the calculator or via `shared`. A forged step with a made-up category/recipe id fails
  `checkPlan`; a step pointing to another calculator's category can only use that calculator's
  current recipe; a step whose recipe was edited after planning fails because revision changed.
- `CustomRecipePayload` is the only path that changes recipes; no server command or client
  packet bypasses these checks found in the code. The `SettingsCardItem` paste path is server
  side (`useOn` checks the block is a `NetworkBlockEntity` and not a cable bus, then `paste`
  checks `sameKind`); **no BUILD/permission check is visible inside `SettingsCardItem.use`/
  `paste` in the code read**. It can copy and paste `customRecipes` from any calculator the
  player can use the card on; whether another layer (controller/claim mod) covers this is a
  `GUESS` to verify before porting (the 1.7.10 plan should add the same validator checks on the
  card path).

### 7.5 Flow-stage items and leftovers

- Items for later waves are extracted from storage during `pushOnce` (the job sees the push as
  successful) and stored in `CustomRouting.staged` inside the calculator; they are saved in NBT
  as `flowStaged` (7.1) so a server restart keeps waiting items. `CustomRouting.busy()` returns
  true while staged is non-empty; `stillWorking()` and `ingredientLoad()` include them
  (`CustomProcessingCalculatorBlockEntity` overrides). `CraftJob.takeBack` calls
  `CustomRouting.takeBack` first to return staged items on failure/abandon before asking the
  machine; `dropStaged` gives them back to network storage (`NetworkView.giveBack`) or drops them
  at the block when no network exists. When the block is broken, `drainSaw` adds
  `routing.drain()` (staged stacks). `place` with a wave > 0 returns `ItemStack.EMPTY` on the
  simulate pass too (so the dry run counts them as accepted) and stages only on the real pass.

## 8. Plan for 1.7.10

### 8.1 Starting point and relation to other plans

- This branch's 1.7.10 port has: `craft/CraftPlanner`, `CraftRecipe`, `Ingredient`, `CraftPlan`,
  `CraftStep`, `CraftExecutor`, `CraftingRecipeSource`, fluid/`FluidStore` support, storage hub
  and `StorageNetworkFinder`/`StorageLogic` (`docs/research/autocrafting.md` §2). It has no
  machine package, no GUI/container, no network layer and no terminal yet (`autocrafting.md`,
  "Notes and limits"). The machine order layer (saved orders, targets, write-ahead journal,
  fake machine tests) is planned in `docs/research/machine-crafting.md` §7–8; this section adds
  the custom-recipe pieces on top of that plan and states which parts can be built and tested
  first without a terminal.
- Rules: based on SCC 1.7.3 only; no original code/assets/texts copied (`CONTRIBUTING.md`,
  `autocrafting.md` header). The port writes its own classes, GUI drawing code (rectangles and
  its own icons, no copied PNGs) and its own language keys. Use Java 8-compatible syntax
  (`enableModernJavaSyntax = jabel`; existing code uses old style). JUnit 5 tests run with real
  1.7.10 Minecraft classes (`ItemStack`, `NBTTagCompound`, etc.) in the test runtime; no game
  launch is needed for pure model/NBT/validator tests.
- Tiers: introduce `CalculatorTier` (BASIC, RED_DWARF, YELLOW_STAR, BLUE_GIANT, NEUTRON_STAR,
  SINGULARITY) with the same `slotsFor(tier)` values in section 2 (3/6/9/12/15/30), either via
  block metadata/variants or a tier field copied into the TE; keep one
  `TileEntityProcessingCalculator` class for all tiers so NBT survives upgrades, like 1.7.3.

### 8.2 Classes and data model (proposed packages under `io.github.miguelsilvaporto.sccport`)

| Class (proposed) | Job | Key methods / fields |
|---|---|---|
| `machine/CustomRecipe` | Immutable recipe: outputs (main + up to 3 byproducts, `ItemStack` templates + counts), inputs (up to 18: exact `ItemStack` **or** ore dictionary name, count, consumed), fluids (up to 2: `FluidKey` / fluid name, mB — fluids are always consumed ingredients, and fluid results are an optional extra field or substance-free fluid output), `reversed`, `Options`, `name`, `icon`; limits/constants from `CustomRecipe` (4/18/2, 9999, 1,000,000, waves 4, slot 255) | `usable()`, `main()`, `inputs()`, `outputs()`, `fluids()`, `options()`, `encode()`/`decode` in codec; no chance field (3.7); chemical notes only if the later port adds gases |
| `machine/CustomRecipe.Options` / `Route` | Flow options: routes per ingredient (target 0 machine / -1 spread / 1..16 port, slot -1..255, wave 0..3), fluid targets 0..16, waveDelay, waitEmpty, maxWait, resultFrom, redstoneOut/In, energy, batch, priority, cycle, name, icon; same defaults/clamps as 3.6 and `routed()` | Reuse the exact clamp helpers; no dependency on Minecraft GUI |
| `machine/CustomRecipeCodec` | Text encode/decode of 7.2, with `MAX_LENGTH` (16,000 chars), list caps, number clamps, forgiving skips, URL-escaped name/icon, validation of item/fluid/ore dict names; never throws on malformed text; `decode` returns null when unusable. For 1.7.10 items, encode an `ItemStack` as `registryName:damage` plus NBT hash/string (see 8.3) and ore dict as `ore:<name>`; fluid as `fluidRegistryName`; use `ItemKey` for exact identity | `encode(CustomRecipe)`, `decode(String)`; keep one forgiving decoder, with a test helper for strict checks |
| `machine/CustomRecipeStore` | Per-calculator slots: `CustomRecipe[30]`, `int[30] revisions`, UUID, `ownBook`, `alsoJei`; `slotsFor(CalculatorTier)`; `slots()`, `recipe(slot)`, `recipeId(slot)`, `byId(id)`, `setRecipe(slot, recipe)`, `mirror`, `bookPeers`, `sharesBook`, `isPlainStorage`, `joinBook`, `mergeBooks`, `takeOverBook`, `ownBook()`, `setOwnBook`, `alsoJei()`, `setAlsoJei`, `customOnly()`; world/network/peer access through a small `CalculatorHost`/`BookNetwork` interface so the store is unit-testable without a world | Pure logic; the TE delegates; tests cover slots, mirror, merge limits, own book, plain storage exclusion, revision ids |
| `machine/CustomRecipeNbt` (or methods on TE/codec) | Defensive NBT read/write mirroring 7.1: `customId` (UUID as two longs or string), `customRecipes` compound `"0".."29"` strings + `"rN"` ints, `ownBook`, `alsoJei`, `flowStaged` (list of item + t/s/w); never throws on a wrong tag type/truncated data; caps string lengths and counts; ignores invalid slots/items | Tested directly with hand-built broken `NBTTagCompound`s (8.11) |
| `machine/CustomRecipeValidator` | Pure server validation for save/delete and toggle requests: given `(playerId/reachOk, target exists, patternModule, buildRight, slot, rawText, tierSlots)`, applies the 7.4 order and returns `Result` (saved/cleared/too long/incomplete/no change + message key) and the clamped recipe; separate `CheckPlan`/`Matches` pure functions for plan steps versus stored recipes | `validateSave(...)`, `validateToggleBook(...)`, `validateToggleJei(...)`, `checkPlan(steps, resolver)`, `matches(recipe, step)`; unit tests feed forged slots/strings/recipes without needing a server |
| `network/MessageCustomRecipe` (FML `IMessage`) | Client→server save/delete: x,y,z, side byte, slot int, recipe string; `fromBytes`/`toBytes` with a UTF-8 byte cap (e.g. 32,000 bytes; reject/ignore overlong before decoding) and the server handler calls `CustomRecipeValidator` then `TileEntityProcessingCalculator` store; replies with chat messages (`scc_unofficial.msg.custom.*` own lang keys) | Handler is thin; the validator is tested; message class tested for roundtrip and overlong input (pure byte buffer) |
| `network/MessageCustomLinkPort` (or same message with an action byte) | Client link/unlink request from the flow map (offset within ±16, face/cycle) — same reach/BE/module/BUILD checks as 1.7.3 `CustomRecipeMenu` link action; keeps ports in the TE (`List<Port>` offset/face/mode, max 16) | Same validator pattern for reach/slot/range checks |
| `block/TileEntityProcessingCalculator` | The calculator: modules bitmask (pattern = 4), `CustomRecipeStore`, `CustomRouting` state (`Map<ItemKey,Integer> fed`, `List<Staged>`), ports list, flow redstone/cycle/energy gate; `hasModule(PATTERN)`, `patternModule()`, `customCategory()`, `appendPlannerLines`, `detectMachine()` (machine block in front via `ForgeDirection` from block metadata), `writeToNBT`/`readFromNBT`; implements the `MachineTarget`/calculator interface from `machine-crafting.md` | Reads machine via `IInventory`/`ISidedInventory`/`IFluidHandler` adapters; `detectMachine` uses `worldObj.getTileEntity(x,y,z)`; plain-storage check by block instance/registry name |
| `client/CustomRecipeBook` | Client cache of the server-sent text lines (`category\trecipeId\tencoded`), turning each into planner entries keyed by output `ItemKey`; priorities; change detection/context invalidation; never mutates server state | Mirrors `client/CustomRecipeBook.java#set/forOutput/priority/results/raw` without components |
| `craft/CustomRecipePlanner` / `machine/MachineRecipe` + `machine/CustomRecipeStep` | Turn a `CustomRecipe` into planner/executor data: main output + count; consumed item inputs (ore dict expanded to `Ingredient` alternatives via `OreDictionary.getOres`/`itemMatches`); kept inputs (not in deltas, tracked as required helpers); fluids; byproducts outside guaranteed deltas; machine step containing machine block/category, recipe id, inputs with concrete item chosen for ore dict, kept items, fluids, outputs, reversed/options. Reuse `CraftPlanner` for the base items (or the `MachineRecipe`/`CraftPlan` extension from `machine-crafting.md`) and `CraftExecutor`/`TransferJournal` for atomic moves | See 8.7, 8.8, 8.9; custom recipes should appear as explicit steps in `CraftPlan.getSteps()`/the machine order plan, never as hidden side effects |
| `machine/CustomRouting` + `machine/MachineOrderRunner` (from `machine-crafting.md`) | Server runner: reserve machine, dry-run, push inputs in recipe order (respecting reversed and per-input route/slot/wave), feed fluids, fire redstone, wait for outputs (expected/count, timeout), collect main and byproducts, return leftovers/staged items; status strings mirroring 5.1's `flow: ...`; saved order journal. First version can be limited to simple recipes without flow (Phase 1/2), then add flow (Phase 5) | Use the fake machine/journal harness from `machine-crafting.md` §8 |
| `client/gui/GuiCustomRecipe` + `ContainerCustomRecipe` | 1.7.10 `GuiContainer` (player inventory container with no machine slots) drawing the 1.7.3 editor layout in 1.7.10 style: recipe tabs, 3×3 ingredient page (2 pages = 18), main output + 3 byproducts, 2 fluid slots, rail (save/clear/book/JEI/reverse/flow/back), status line; fields accept carried stack, item/fluid picker, ghost drag; amount scroll/middle-click text; kept toggle; sends `MessageCustomRecipe` on Save/Delete; own dark panel drawn with `Gui.drawRect`/`fontRenderer`, no copied textures | Client only; calls `TileEntityProcessingCalculator` on client for display (as original client `be()` does); server is authoritative through packets |
| `client/gui/GuiCustomFlow` + `CustomFlowDraft` | 1.7.10 screen for flow: 5 tabs (Flow/Targets/Redstone/Energy/Look), chips, sequence pane, map pane (calculator/machine/ports/nearby blocks), inspector, template popup, same defaults/limits as 3.6; draw with rectangles/icons; links via `MessageCustomLinkPort` | Phase 5; keep `CustomFlowDraft` pure so template/route logic is unit-tested without a screen |
| `compat/nei/CustomRecipeNeiHandler` + `client/CustomRecipeTransfer` | Client-only NEI "+" button: convert the hovered recipe's input/output item and fluid lists into a draft (same rules as 4.6: up to 4 outputs, 18 inputs with duplicates merged/overflow dropped, 2 fluids, preserve empty input positions; keep reversed/flow; mark dirty); optional EMI/NEI ghost drag; NEI classes only loaded when `Loader.isModLoaded("NotEnoughItems")`; the pure converter is tested without NEI | Phase 4; exact NEI 1.7.10 hook is a GUESS (see end) |
| `compat/gt5u/GregTechCircuitCompat` (optional, compileOnly) | Helpers for the GT programmed circuit: build the integrated circuit stack (`GTUtility.getIntegratedCircuit(n)` / `ItemList.Circuit_Integrated` damage 1..24), check whether a machine already holds it in its circuit/controller slot, find the circuit slot for a basic machine (`getCircuitSlot()`, 4) or multiblock controller/bus, insert it as a kept item, never consume/pull it | Guarded by `Loader.isModLoaded("gregtech")`; without GT the helper is absent and a recipe can still mark any item kept |

The ordering of work: (1) pure model/codec/NBT/store/validator + their tests; (2) TE + packets
+ planner/executor integration + fake-machine tests; (3) editor GUI (no NEI yet: carried item,
simple picker, scroll/text amounts, kept, save/delete, tier tabs); (4) NEI transfer + ore
dictionary selection + optional GT circuit helper; (5) flow options/targets/waves/redstone/
templates/ports and their tests. This matches `machine-crafting.md` Phase 2 (custom pattern
recipes as generic machine recipes) and keeps every phase testable.

### 8.3 NBT and text codec for 1.7.10

- `TileEntityProcessingCalculator.writeToNBT(NBTTagCompound)` / `readFromNBT(NBTTagCompound)`:
  same keys as 7.1. 1.7.10 has no `putUUID`: store `customId` as a string (validated with
  `UUID.fromString` in a try/catch) or `customIdMost`/`customIdLeast` longs. `customRecipes` is
  a compound of `"0"`..`"29"` strings and `"rN"` ints; `ownBook`/`alsoJei` booleans; `flowStaged`
  list. `CustomRecipeNbt.read` wraps every tag read in type checks
  (`hasKey(name, Constants.NBT.TAG_COMPOUND/STRING/INT/LIST)`) and catches `RuntimeException`,
  logging once and skipping bad entries — never throw out of `readFromNBT` (a bad world save must
  not crash chunk loading).
- `CustomRecipeCodec` can keep the compact text grammar of 7.2 for NBT strings and packet text.
  For 1.7.10:
  - item identity: `Item.itemRegistry.getNameForObject(item)` (registry name, not numeric id) +
    `":" + damage` + optional NBT. To keep recipes readable/bounded, encode NBT with
    `NBTTagCompound.toString()`? That is not stable/canonical and can be huge. Better encode NBT
    as a count of bytes/base64 of `CompressedStreamTools.write` or a short hash plus raw data
    only for small tags; simplest safe rule for the first version: encode NBT using
    `CompressedStreamTools` → base64 URL-safe and cap the total recipe text at 16,000 characters
    (same limit as 1.7.3) so forged/oversized NBT cannot be stored; decode re-validates
    base64/gzip size and rejects over-cap data instead of inflating unbounded data (zip-bomb
    guard; GUESS on exact cap; 16 KiB is generous for a recipe).
  - `ItemKey` (already in the port) is the in-memory identity; `decode` turns the string back
    into `ItemStack` with `Item.getItemById`/`getItemFromBlock`? Use `Item.itemRegistry.getObject(name)`
    (1.7.10 registry) and `new ItemStack(item, 1, damage)`; set `stackTagCompound` after size cap;
    reject unknown items/ore names, negative counts, bad damage.
  - ore dictionary entries: encode as `ore:<name>` instead of an item key; validate
    `OreDictionary.getOreName` format `[A-Za-z0-9_]+` and non-empty; resolve at plan/execution
    time. Ores with no entries yet are kept in NBT but marked unusable at plan time (message
    "unknown ore dictionary entry" or treat as not executable).
  - fluids: `FluidRegistry.getFluidName(fluid)` / `FluidRegistry.getFluid(name)`; `FluidKey` in the
    port; amounts in mB capped 1..1,000,000 (for both ingredient and result fluids).
- The `NBT` for `flowStaged` items: store item stack via `stack.writeToNBT(tag)` and read with a
  defensive `ItemStack.loadItemStackFromNBT`; validate t/s/w with `Route` clamps; drop invalid
  entries. Cap the list (e.g. 18 inputs × 64 waves… in 1.7.3 each staged entry is a stack; limit to
  a sensible count and total item count; exact cap is a design choice, GUESS against the 1.7.3
  code which has no explicit cap beyond slots) and never loop unbounded on a forged list.
- Explicit rejection messages (port's own lang keys, English + Portuguese, to be added to
  `assets/scc_unofficial/lang/en_US.lang` and `pt_BR.lang`): recipe saved/deleted, needs output
  and ingredient, too long, security denied, module missing, port errors, flow waiting strings,
  needs seed. Keep them short; no texts copied from the original (write your own wording).
- Broken NBT cases to handle: `customRecipes` present as int/string/list; `"0"` not a string;
  `"r0"` not an int; huge strings; missing `customId`; invalid UUID string; `flowStaged` wrong
  list element type; null/unknown item ids; NBT tag with huge byte array; negative revisions,
  revisions wrapping. All must leave the TE usable and the valid parts intact (or empty store)
  without throwing.

### 8.4 Network packet and forged-packet checks (1.7.10)

- FML `SimpleNetworkWrapper` channel (`SccPort` preInit/init): register `MessageCustomRecipe`
  (discriminator 0) and later `MessageCustomLinkPort` (1) and any sync message once a terminal
  exists. No NeoForge `StreamCodec`; `IMessage.fromBytes(ByteBuf)` reads x/y/z ints, side byte,
  slot int, then a length-prefixed UTF-8 string; **check the string byte length before allocating**
  (e.g. reject > 32,000 bytes and let `CustomRecipeValidator` enforce the 16,000-character text
  limit), and handle buffer underflow/`DecoderException` without crashing the server thread.
- Server handler (`IMessageHandler.onMessage` on `Side.SERVER`, then schedule on the server
  thread if the message arrived on netty): take `EntityPlayerMP player =
  ctx.getServerHandler().playerEntity`; build a `CustomRecipeValidator.Request` with position,
  side, slot, raw text, and target snapshot (world loaded, block at pos/side, BE instance,
  `patternModule()`, `slots()`, `player.getDistanceSq(x+0.5,y+0.5,z+0.5) <= 144.0`, permission
  via a `Security` hook if one exists later; for now owner/op check or always allow single-player
  as in 1.7.3 with security off). Call the same pure validator; apply to `CustomRecipeStore`;
  send the result message with `player.addChatComponentMessage` (the repo's `BlockStorageHub`
  comment notes that `addChatMessage` crashes for the fake players other mods use to click
  blocks). Never trust
  client-side tier/slots/ownBook/permissions; re-read the TE on the server.
- Forged-packet cases the validator must reject or clamp (tested in 8.11): slot negative/above
  current tier slots/above 30; raw text > 16,000 chars (server message too long, no store
  change); blank text deletes only the requested slot; text with 100 outputs/inputs/fluids/
  routes (clamped to 4/18/2/18/2, not stored beyond); counts 0/negative/overflow/`Long.MAX`-style
  numbers (clamped/ignored); fluid id unknown; item id unknown; ore name invalid or empty; name
  > 32 chars/control characters; icon bad; resultFrom > ports; wave > 3; slot > 255; energy
  negative/over 2e9; batch > 64; priority outside -9..9; a packet for a position with no
  calculator, wrong side, no Pattern Module, player too far, BUILD denied, or a replaced
  calculator between checks (BE re-read) → no change (and a short error/denial message only
  where the 1.7.3 code sends one). Also verify the client never uses the server's clamped text
  for its own draft silently (it waits for the saved/cleared message or requests a resync; GUESS
  — the 1.7.3 client does not update the draft from the server response; keeping the draft
  client-side as 1.7.3 does is acceptable for parity).
- Plan strings (if the port later accepts client-built plans): re-run the equivalent of
  `checkPlan`/`matches` on the server against the TE store before accepting any job, and
  `CraftJob.verify`-style stock checks; never trust a client-sent recipe or machine step.

### 8.5 Screen (editor) in 1.7.10

- `ContainerCustomRecipe extends Container` holds only the player inventory (27 + 9 slots at
  `8 + col*18`, y=124/182 as in 1.7.3) so a `GuiContainer` can show carried stacks and NEI's
  ghost handler can target the GUI; `GuiCustomRecipe extends GuiContainer` draws the editor:
  - Layout: copy the 196×206 structure of 3.1–3.3 with 1.7.10 drawing (`drawRect`,
    `drawTexturedModalRect` only for vanilla slots if desired, `fontRendererObj.drawString`,
    `ItemStack` render via `renderItemAndEffectIntoGUI`/`renderItemOverlayIntoGUI`), own palette
    (dark panels, accent blue, good green, warn gold, muted), no original PNGs/texts. Recipe tabs
    up to 14 with `»` page for >15 slots; 3×3 ingredient grid with page button; main + 3
    byproducts; 2 fluid slots (render fluid still icon with tint from `Fluid.getIcon()` /
    `IIcon` or a colored fallback); status line; right/left rail buttons (save, clear, book,
    JEI, reverse, flow, back) 16×16 with 12×12 pixel icons drawn from the port's own icon tables
    (do not copy `SccIcons.ART` from the original; draw simple glyphs/rect icons or use item
    icons where suitable).
  - Interactions mirror 1.7.3: left-click field with carried stack puts the item (count =
    carried stack size when empty); empty click opens `GuiItemPicker` (searchable list of
    `Item.itemRegistry` entries + fluids; or a simple picker screen); right-click clears;
    scroll changes amount (1/8/64 or 100/1000/10000); middle-click (button 2) opens a text
    field with a simple integer/expression evaluator (reuse/copy the idea of `AmountMath`, own
    code, cap 24 chars, clamp 1..9999/1,000,000); Shift+middle toggles kept; click recipe tab
    or Back/close saves if dirty; Clear + Save sends empty text to delete; Save sends
    `MessageCustomRecipe`; book/JEI toggles send a small toggle message (or reuse the save
    message with a type byte) after saving dirty draft.
  - The 1.7.10 port has no player inventory slot under the mouse for field clicks unless the
    container is open; putting carried items works naturally with `ContainerCustomRecipe`.
  - Item/fluid identity tooltips: show registry name, display name (`ItemStack.getDisplayName` /
    `StatCollector.translateToLocal`), count, NBT presence; ore dictionary entries show
    `"Ore dictionary: ingotIron"` and alternatives count.
- `GuiCustomFlow`: same panel idea (width 280..440, height 196..262, tabs Flow/Targets/
  Redstone/Energy/Look, chips with icons and values, sequence pane, map pane with ports and
  nearby blocks, templates popup); pure logic in `CustomFlowDraft` (same defaults/limits/templates
  as 3.6). Linking a port in the map sends `MessageCustomLinkPort`; the server cycles/adds/removes
  a `Port(offset, ForgeDirection face, mode)` with the same ±16/16/own/noaccess checks as
  1.7.3 (`AdvancedProcessingCalculatorBlockEntity.cyclePort` logic ported to 1.7.10
  `ForgeDirection`/`IInventory`/`IFluidHandler`).
- Screen registration: client proxy `GuiHandler`/`IModGuiFactory` or direct open when the server
  tells the client (e.g., a small `MessageOpenCustomRecipe` or use `player.openGui` with container
  id and TE id); the editor needs the client TE (`worldObj.getTileEntity`) and the player
  inventory. Because the port has no terminal yet, the Processing Calculator's own GUI can be a
  simple `GuiContainer` with the Main tab (module slot, detect, batch/priority later) and the
  Own recipes list, opened via `BlockProcessingCalculator.onBlockActivated`/`player.openGui`.

### 8.6 Copying a recipe from NEI (client only) into the editor

- NEI is a client mod; the server never sees NEI calls. Put the handler in
  `compat/nei/CustomRecipeNeiHandler` and load it only when NEI is installed
  (`Loader.isModLoaded("NotEnoughItems")`); compile against NEI as `compileOnly` (or reflection
  if no dependency is added yet). When the player presses NEI's transfer/"+" button while
  `GuiCustomRecipe` is open, read the current recipe handler's inputs/outputs (item stacks and
  fluid stacks, using NEI's API for the hovered recipe; exact 1.7.10 NEI interface/class name is
  a `GUESS` — verify against the NEI build in the target pack, GTNH NEI) and call the pure
  `client/CustomRecipeTransfer.fromViewer(outputs, inputs, fluids, currentDraft)`:
  - rules identical to 4.6: keep reversed/flow options, reset the rest; outputs up to 4 with
    stack counts; inputs up to 18 (direct index while ≤18, preserving empty slots; merge
    duplicates/overflow when >18); fluids up to 2 with amounts; keep item damage/NBT (via
    `ItemKey`); never mark inputs kept by default; if NEI exposes an ore dictionary ingredient,
    optionally store its ore name instead of the displayed item (offer both in the picker).
  - then set `dirty = true` and show the draft; the player reviews and clicks Save (which sends
    `MessageCustomRecipe`). No server packet is sent by the transfer itself.
- Ghost drag: if NEI/EMI-style drag is supported in the target NEI version, implement an input
  handler that calls the same `put`/`putFluid`/`putSubstance` methods on `GuiCustomRecipe` for the
  dragged stack; if the API differs, defer ghost drag and keep the "+" transfer plus carried-item
  click (report exact NEI API gap in the PR, not silently claim support).
- Test: pure `CustomRecipeTransfer` unit tests with synthetic stacks/fluids (no NEI classes):
  4 outputs, 18 inputs, >18 merge/drop, empty placeholders, 2 fluids, counts, reversed/flow kept,
  ore dict input preserved, oversized inputs ignored.

### 8.7 Ore dictionary instead of tags

- 1.7.3 `SccRecipe.Input` has a list of alternative `StackKey`s (from tags/platform components);
  custom recipes in 1.7.3 themselves store exact items only, but 1.7.10's equivalent alternatives
  are Forge's **ore dictionary**. Model an ingredient as a choice:
  `IngredientChoice.exact(ItemStack)` or `IngredientChoice.ore(String oreName)`.
- Planning: convert `ore(name)` to `Ingredient.of(OreDictionary.getOres(name))` (use
  `OreDictionary.getOres(name, false)`? exact API: `OreDictionary.getOres(String)` exists in
  1.7.10; filter null/empty; each stack size 1; match with `OreDictionary.itemMatches(stack, other, false)`
  or existing `ToolLogic.templateMatches`/`Ingredient.matches`); the existing planner already
  picks accepted alternatives stock-first and plans making the one chosen (`Ingredient`,
  `CraftPlanner`). The chosen concrete `ItemKey` goes into the step (`CustomRecipeStep`),
  together with the ore name for server re-check.
- NBT/codec: save `ore:ingotIron` in the ingredient string; on decode validate
  `[A-Za-z0-9_]+`; at plan time if `OreDictionary.getOres(name)` is empty, the recipe is not
  executable; show a clear message ("ore dictionary entry X has no items") instead of planning
  an empty ingredient (GUESS: 1.7.3 has no exact equivalent). If the player wants one exact
  stack (e.g. a specific damage/NBT), use the exact choice.
- Editor: ingredient tooltip shows either "Ore dictionary: name (N items)" or item name + NBT;
  a small "Ore" picker (or right-click/secondary action on the field) lists `OreDictionary.getOreNames()`
  filtered by search; NEI transfer uses exact displayed stacks unless the user switches to ore.
  Execution: keep the concrete `ItemKey` in the job/transfer journal so the machine receives
  the exact item that was planned; the server re-validates `CustomRecipeValidator.matches`:
  step input must match the recipe's exact choice or be in `OreDictionary.getOres(name)` with
  `OreDictionary.itemMatches`.
- Tests: ore alternatives chosen from stock before crafting; ore alternative crafted when not
  in stock; step stores chosen concrete item; forged step with an item not in the ore list is
  rejected; unknown ore name recipe is not executable; NBT roundtrip; broken ore strings.

### 8.8 GregTech programmed circuit as a kept item

- In 1.7.3 a custom ingredient can be marked "stays in the machine"; in 1.7.10 GT5U recipe
  maps use a programmed integrated circuit in the circuit slot/controller slot as a
  non-consumed selector (`GTUtility.getIntegratedCircuit(n)` → `ItemList.Circuit_Integrated`
  with damage `n`, 1..24; `MTEBasicMachine.getCircuitSlot()` = 4; multiblock controller slot /
  input-bus circuit slot). The port plan:
  - Treat a circuit as an ordinary **kept** custom ingredient in the recipe model (`consumed =
    false`) whose exact item is `ItemList.Circuit_Integrated` with damage `n` (1..24). No new
    recipe field is required; the GT helper only fills it.
  - Editor helper (visible only when GT is loaded, behind `GregTechCircuitCompat`): a "GT
    circuit" button/field on an ingredient or in the flow/inspector sets the item to the
    integrated circuit with a number 1..24 (spinner/text) and marks it kept; the route target is
    the machine and slot = the circuit slot found by the machine adapter (for a basic machine
    `getCircuitSlot()`; for a multiblock the controller slot or input-bus circuit slot, chosen by
    the adapter — default slot 4 for basic machines, `-1` = adapter decides). The user can still
    edit the slot via the normal slot field.
  - Planning: the circuit is a kept input: it does not count as consumed in item deltas; the
    planner requires one in stock **or** already held in the target machine (addresses `#422`:
    check `MachineTarget.heldItems()`/circuit slot; `MachineOrder` decides to take one from
    storage only if absent). Because GT recipe matching uses the circuit to pick a recipe, if
    the order uses a GT recipe adapter the circuit number is part of the `MachineRecipe`
    identity (kept input matching the GT recipe's circuit).
  - Execution: `MachineTarget` inserts the circuit into the circuit/controller slot only if
    that slot is empty or already holds the same circuit; it never consumes it, never counts it
    as output, protects it from auto-pull (`mayPullItem` equivalent), and returns it only if the
    port itself inserted it and the job fails (if it was already in the machine, leave it).
    For a GT basic machine, input slots start at `getInputSlot()` = 5, not 0; for multiblocks use
    the controller slot/input bus; do not let the slot field accept a non-circuit kept item in
    a slot that the machine does not expose.
  - Tests: `FakeGtMachine` / adapters: recipe with kept circuit absent in machine → plan demands
    one circuit in stock, executor inserts it in slot 4, machine runs, circuit remains after run
    and is never pulled into storage; circuit already in machine → plan does not demand another;
    circuit number mismatch → recipe not matched (adapter refuses, no inputs consumed); forged
    step with wrong circuit rejected; GT absent → helper disabled, kept arbitrary item still
    works (test uses fake items). If GT5U API is not on the test classpath, compile the adapter
    behind `compileOnly`/reflection and test the non-GT kept-item path + a fake circuit item.

### 8.9 Steps with a result the player can see

- The plan/order layer must expose custom machine steps as data the UI can show, not hide them
  in the executor. Extend the planned step model (or `machine/MachineStep`) with: machine block/
  category name, recipe name/id, runs, consumed inputs (concrete `ItemKey` + count, with ore
  name if used), kept inputs (circuit/tool), fluid inputs, outputs (main + byproducts, chance
  flags if GT adapter adds them), reversed/flow settings, and a human-readable `describe()`
  using the port's lang keys (e.g. "1x Iron Ingot -> 1x Iron Plate in the Alloy Smelter"). The
  existing `CraftPlan.getSteps()` / `CraftStep` are for crafting-table recipes; either add a
  parallel `List<MachineStep>` to the plan/order or make a common `Step` interface so the
  terminal/order window can list both. `docs/research/machine-crafting.md` §7.1 already plans
  `machine/MachineRecipe` + `CraftStep`/`CraftPlan` extension; implement that extension here for
  custom recipes.
- Running status visible to the player: `MachineOrderRunner`/`MachineOrder` keeps a status
  (`queued`, `waiting: <reason>`, `running`, `done`, `failed: <reason>`, `cancelled`) where
  reasons include the 1.7.3-like texts (storage/file missing, machine full, no fuel, flow
  waiting for redstone/cycle/energy/wave, locked, etc.); a simple order window/command can show
  the plan steps and the live status. Because this branch may not have a terminal yet, the
  first player-visible version can be the Processing Calculator screen's own "custom recipe"
  tab/list + an order preview/confirmation showing the steps and the final chat message
  after completion ("Ordered 1x X: done; stored 1x X; byproducts: ..."). After a successful
  run, collected outputs must appear in storage and (if a GUI is open) refresh; a `CraftingJob`
  completion event/notice can notify the player (the port has no event bus yet; use a chat
  message/`ChatComponentTranslation` from the runner).
- Tests (headless): `MachineStep.describe()` contains machine/output/input counts; a simple
  recipe plan has a visible step for the custom recipe, not only the base crafting steps; the
  order runner reports waiting/done/failed states with the expected reasons; outputs/byproducts
  are collected exactly once and visible in the returned result summary; kept items stay out of
  the stored-item summary. Visual layout is checked in a dev client later (the repo's workflow
  requires an in-game check before claiming a feature done).

### 8.10 Modules, tiers, shared book in 1.7.10

- Add the Custom Pattern Module item (`ModItems`/registry in `SccPort.preInit`):
  `pattern_module`, max stack 16, own texture, recipe `" R "`, `"IWI"`, `" G "` (redstone, iron,
  writable book, gold; register with `GameRegistry.addRecipe` or a shapeless? shaped 3×3 as in
  `x/data/scc/recipe/pattern_module.json`). Tooltip/lang in `en_US.lang`/`pt_BR.lang` (port's
  own keys, e.g. `item.scc_unofficial.pattern_module.name`).
- Module storage on TE: `modules` bitmask (pattern 4; routing 1 and supply 2 reserved for later),
  shift-click module item into the calculator window installs it (port this behavior from
  `ProcessorModules.installFromSlot`), click module slot installs/removes; keep the module
  settings after removal (per 1.7.3 guide `scc.guide.processing.modules2`: taking a module out
  keeps its settings). The Processing Calculator TE always holds `CustomRecipeStore`; features
  are gated by `patternModule()` (`hasModule(4)`), exactly as in 1.7.3 so removing the module
  hides the tab and stops using custom recipes but keeps the stored recipes. A Settings Card
  equivalent is optional later; if added, copy `customRecipes` like `SettingsCardItem`.
- Tiers: `CalculatorTier` enum + block/TE tier; `slotsFor` values 3/6/9/12/15/30; upgrades via
  the port's future tier upgrade mechanism should preserve the TE NBT (full save/load or
  `pasteSettings`), keeping all 30 slots hidden/visible by `slots()`. Until tier blocks exist,
  tests use a `CalculatorHost` with a chosen tier; the first block can start at a single tier
  (use BASIC 3 slots or make the tier future-proof).
- Shared book in 1.7.10: implement `CustomRecipeStore.sharesBook()` with `machineId` from
  `detectMachine()` (block registry name of the block in front) and a plain-storage check by
  block class/registry name (chests, trapped chests, barrels from mods by registry path
  contains words, etc.; use Forge's `OreDictionary`? no — 1.7.3 checks block tags/names; in
  1.7.10 check `block instanceof BlockChest`, `BlockBarrel`? mods vary; use registry name path
  contains chest/barrel/crate/shulker/drawer/storage and known vanilla chest/ender chest).
  Peers need network membership; since the port has no SCC network graph yet, implement a
  `BookNetwork` interface with a simple "same dimension, connected via Storage Hub/cable later"
  provider; for the first version test with a fake network and, in game, scan connected
  calculators later (or temporarily use a small radius list, clearly marked as a temporary
  GUESS until the network layer exists). Keep the exact 1.7.3 rules: same network + same
  machine + pattern module + sharesBook + not plain storage; mirror on set; join/merge on
  toggle/takeover; refuse merge when distinct recipes exceed the smallest tier's slots; no
  message on refused merge (or add a log + clear chat message as an improvement, documented).
- Own/Shared and JEI toggles: add both to the editor rail with the same defaults (`ownBook`
  false, `alsoJei` false, so after the first custom recipe the calculator uses only its own
  recipes unless JEI recipes are enabled — preserve this exact behavior!). In 1.7.10 "JEI
  recipes" means the machine recipe adapter list (GT `RecipeMap`/future viewer), not NEI itself;
  the server/planner uses the machine's discovered recipes (like 1.7.3's `runsStep`/catalyst
  model). Document that NEI is only the client display/recipe transfer, never the execution
  recipe source (matching 1.7.3 where viewer data is client-side and the server re-checks the
  custom recipe).

### 8.11 Tests (JUnit 5; all headless, real 1.7.10 classes where possible)

Package `io.github.miguelsilvaporto.sccport.machine` and `.../network` under
`versions/1.7.10/src/test/java/...`. Reuse `CraftTestUtil`, `TestItems`, `TestInventory`,
`MapFluidStore`, `CraftPlannerTest` patterns; add `FakeMachineTarget`/`FakeWorld`/`FakeNetwork`
from `machine-crafting.md` §8.

- **`CustomRecipeCodecTest`**: roundtrip a full recipe (4 outputs, 18 inputs incl. kept and ore
  dict, 2 fluids, reversed, all options, name with spaces/Unicode, icon); defaults encode to the
  same text; `usable()` rules (output only, input only, empty, output+fluid, chemical/ore-only);
  decode clamps: counts 100000 → 9999/1,000,000, 25 inputs → 18, 5 outputs → 4, 3 fluids → 2,
  waveDelay/cycle 99999 → 12000, maxWait → 3600, resultFrom → 16, energy → 2e9, batch → 64,
  priority → 9/-9, name 100 chars → 32 with tab/newline replaced, route target 99 → 16, slot 999
  → 255, wave 9 → 3; invalid entries skipped (bad item, bad fluid, zero count, bad ore name) and
  route/fluid index remapping keeps options on the right remaining entries; malformed strings
  (no `|`, empty, garbage options, negative counts, overflow numbers, bad URL escapes) never
  throw; unknown option keys ignored; 16,000-char limit handled by validator.
- **`CustomRecipeNbtTest`** (broken NBT): save/load roundtrip of store (UUID, 30 recipes,
  revisions, ownBook, alsoJei, flowStaged with item+route); handwritten broken tags:
  `customRecipes` as int, `"0"` as int, `"r3"` as string, huge string, invalid item id, invalid
  fluid id, negative amount, `flowStaged` as string / list of ints / item with huge NBT / bad
  t,s,w, missing `customId`, invalid UUID string, unknown extra keys, 100 recipes keys; assert
  no exception, valid entries kept, invalid skipped, store not corrupted; revisions survive and
  missing revision defaults 0; reading twice is stable.
- **`CustomRecipeStoreTest`**: `slotsFor` 3/6/9/12/15/30 and `slots()` cap; setRecipe rejects
  negative/slot >= slots; revision increments and changes `recipeId`; `byId` is revision-exact;
  mirror copies to shared peers only within slots; own book never mirrors and is never accepted
  by peers (`Shared.accepts`); plain storage machine id disables sharing; `mergeBooks` unions
  and dedupes identical encodings and aligns positions, refuses when unique count > smallest
  slots (no change), `joinBook` empty-joins first peer and non-empty merges, machine change
  takeover copies peer book; lower-tier paste hides high slots, upgrade reveals them without
  loss; `alsoJei` off + recipe → `customOnly` true and `runsStep` rejects other categories; no
  recipe → `customOnly` false; toggles preserve recipes.
- **`CustomRecipeValidatorTest`** (forged packets): slot -1/30/above tier; text over 16,000
  chars; blank text clears requested slot only (not others); non-blank invalid text → incomplete,
  no change; valid text with forged oversized counts/list sizes is stored clamped; player too
  far (distSq > 144), wrong block/side, no Pattern Module, BUILD denied, unloaded world, BE
  replaced between check and write → no change and correct message/silence; permission message
  uses the port's "denied" key; port/toggle requests with invalid offset/range/mode.
  Also test the byte-level `MessageCustomRecipe.fromBytes` with truncated/overlong strings
  returning a failure/not throwing out of netty.
- **`CustomRecipePlanCheckTest`**: `checkPlan` accepts a step matching the saved recipe (main
  output/count, inputs with kept/consumed, fluids, ore dict concrete item, chemical notes if
  present); rejects wrong output count, missing/extra input, wrong consumed flag, wrong fluid
  amount, wrong chemical, unknown category, deleted recipe, edited recipe (old revision),
  recipe on a lower slot hidden by tier; forged step with made-up recipe id/category; verifies
  `matches` ignores `reversed`/options as 1.7.3 does; `verify`/stock shortage rejects with
  missing list; rule-forbidden step gives rule message.
- **`OreDictionaryCustomRecipeTest`**: ore ingredient plans an available ore alternative from
  stock, crafts an alternative when needed, chooses the concrete `ItemKey` in the step, rejects
  a forged step item not in the ore list, unknown ore name is not executable with message, exact
  item choice keeps damage/NBT identity.
- **`CustomRecipeEditorLogicTest`** (pure draft logic without GUI): `CustomFlowDraft` load/build/
  reset/templates (all six templates and undo), options clamps, `CustomRecipeTransfer` from
  viewer lists (4 outputs, 18 inputs, >18 merge/drop, empty placeholders, 2 fluids, counts,
  reversed/flow preserved), ghost/drag put rules and amount parsing/ clamps, kept toggle,
  right-click clear, save/delete payload selection (empty vs unusable vs usable), dirty
  save-on-switch/close. (No rendering assertions.)
- **`CustomRecipeMachineOrderTest`** (with `FakeMachineTarget`/journal from `machine-crafting.md`):
  simple custom recipe order feeds inputs in order, collects main output once, stores
  byproducts without counting them in the plan, kept helper stays in machine/never pulled, a
  second job does not re-send the helper if still there; reversed order reverses input order;
  route targets/slots place items in the right fake ports/slots and waves delay/timing; redstone
  pulse/hold and wait-for-redstone/energy/cycle gates block and release; `resultFrom` pulls
  from a port including byproducts; missing/failed job returns staged/leftover items exactly
  once; journal crash points around item/fluid moves (per `machine-crafting.md` test 5);
  `#422`-style test: kept tool held by the machine is recognized by planning/order and no extra
  copy is demanded.
- **`GregTechCircuitTest`** (optional/with fake circuit item if GT classes are unavailable):
  kept circuit planned/inserted into circuit slot 4 and not consumed/pulled; already-present
  circuit not duplicated; wrong circuit number doesn't match; circuit is never returned as
  output; GT absent path compiles/tests without GT (use `@EnabledIf` or fake class).
- **`CustomRecipeNeiTransferTest`**: pure converter (no NEI classes) for the NEI "+" payload as
  above; if a NEI compile dependency is added, one integration-light test that the handler only
  activates when `GuiCustomRecipe` is open and does not send packets (can be done with a test
  double for the screen check).
- Run `./gradlew test` (or `./gradlew :test`) in `versions/1.7.10`; keep the code style
  consistent with existing files (Java 8, JUnit 5, no mocked Minecraft registry bootstraps where
  real 1.7.10 classes work). In-game validation is still required by `docs/WORKFLOW.md` (place
  calculator, install module, save recipe, reopen world, break/upgrade, order; check counts
  before/after and with a second client/server) — report it as "not tested" until done.

## What I could not find out

- **No runtime check**: SCC 1.7.3 was not launched; all behavior above is from source, language
  files, data files and bug reports. Button positions/sizes/colours and flow map appearance were
  computed from drawing code, not seen on screen; some visual details (font widths, overlaps at
  unusual GUI scales, 1.7.3's `SccTheme.isLight()` variants) were not verified.
- **Bug #65 ("The Custom Payload error is back")** has no details, log or crash report in
  `relatos/relatos.md`; I could not determine what the payload error was or which check in the
  custom-recipe code it concerned. The code's `CustomRecipePayload` clamping/size checks are
  read, but a link to #65 is a `GUESS` at best.
- **Resolution of #19 and #235**: the report entries are closed but contain no resolution
  comment. The code has `ownBook`/the Own/Shared toggle and guide text that address them; that
  this was the official fix is a `GUESS`.
- **Break/move/upgrade in game**: the loot table and `onRemove` imply that breaking the only
  calculator loses its recipes and only shared peers/Settings Cards preserve them; this was not
  run in game. Piston/non-vanilla movers and cable-bus panel moving were not exercised; exact
  in-game behavior of `TierUpgrades.swap` for every tier pair was not run (read only). My
  statement about `SettingsCardItem` lacking its own BUILD check is from code reading, not a
  security test; verify before porting.
- **Editing a recipe while an order is running**: `checkPlan` is checked when a job is accepted,
  not continuously; the code suggests a running job on the matching category keeps going with
  routing disabled after deletion/edit, but this was not run or fully traced. Exact behavior is
  a `GUESS`.
- **Chance results**: I could not find any chance field in custom recipes in this 1.7.3 source
  (only viewer recipes via `ChanceReader`); report #10's closure has no comment, so whether the
  author intended to add or declined it is unknown. The port plan chooses parity (no chance in
  custom recipes) unless the user asks for an extension.
- **JEI/EMI orchestration details**: the `CustomRecipeTransferHandler`/`SccEmiPlugin` offer path
  and `takeFromJei` were read, but the exact JEI/EMI call order (`doTransfer` preview vs
  transfer) and the visual "+" button behavior are JEI/EMI internals not read in full; marked
  `GUESS` where assumed. The `shift` flag in `JeiTransfer.Recipe` is ignored by
  `takeFromJei` in this source; I did not find a use for it in the editor.
- **`SccEmiPlugin` screen eligibility** and `SccJeiPlugin` universal handler behaviour for
  other menus (`TerminalMenu`, `RequesterMenu`, etc.) were only skimmed; the custom editor
  path is the one described.
- **`ProcessorConfigScreen` full visual/layout** (other tabs, inventory Y with trader/station)
  was read only for the Pattern tab; Main-tab module/machine picker details beyond the clicks
  are in `ProcessorConfigScreen`/`ProcessorConfigMenu` and partially in
  `docs/research/machine-crafting.md`.
- **Other mods' viewer recipes and conversions**: `ViewerRecipeSource`/`VanillaRecipeSource`
  details, `CmMachines` custom-machinery handling, brewing/chance reflection, and add-on API
  were summarized from `machine-crafting.md` and a skim of `ViewerRecipeSource`; I did not read
  all viewer/compat classes, so "what SCC finds alone" may miss special integrations.
- **NEI 1.7.10 API exact names** for the "+" transfer/ghost handler are a `GUESS`; the local
  repo's 1.7.10 build has no NEI or GT5U dependency yet (`dependencies.gradle` has only JUnit),
  so the exact NEI/GT classes and coordinates for optional compileOnly dependencies must be
  chosen against the GTNH versions used by the target pack. The port's GT circuit helper and
  NEI handler must be guarded by `Loader.isModLoaded` and tested in a pack with those mods.
- **Port integration for tiers/network/terminal**: the 1.7.10 port on this branch has no
  network layer, terminal, GUI framework or machine layer yet; the plan's class names and
  hooks are proposals consistent with `docs/research/machine-crafting.md` and the existing
  `craft` package, not existing APIs. How the future terminal will obtain/cache custom recipes
  (client planning like 1.7.3 vs server planning) is left open; the plan describes both the
  1.7.3-compatible client sync path and the smaller server-side first version.
- **Inventory/energy/fluid capability differences in 1.7.10** (GT machine slots, `IFluidHandler`
  sides, Forge `IInventory` limits) are taken from `machine-crafting.md` §6; the custom flow
  target/slot semantics on 1.7.10 `ISidedInventory`/GT machines were not tested against a real
  GT machine. The "slot 4" circuit slot and controller-slot/bus details come from
  machine-crafting.md's GT reading (GUESS on exact slot for each multiblock type until checked
  against the target GT5U build).
- **Exact text of missing/loop messages for pure cycles** (A→B→A) was not found as a dedicated
  key; only the seed message (`scc.gui.order.needs.seed`) is explicit. Visual/tooltip texts in
  the table are translations from the English language file; `pt_br.json` has all the same keys
  for the custom, flow and recipe-list entries (verified by key comparison) but the actual
  Portuguese wording was not reviewed line by line beyond spot checks.

## 9. 1.7.10 port implementation notes (own-recipes worktree)

- **Own recipes**: `CustomRecipeDraft`/`CustomRecipeScreen`/`CustomRecipeMenu` implement the
  18-slot, two-page editor with ghost item/fluid fields, kept flags, main output, up to three
  by-products and reversed insertion. `RecipeBook` stores the tier's 3/6/9/12/15/30 visible
  slots (all 30 kept through upgrades). `CustomRecipeValidator` is the server-side sanitizer:
  it clamps counts/amounts and by-product chance (0..10000 basis points; an explicit 1.7.10
  extension because 1.7.3 has no chance field), enforces reach (12 blocks), forces the recipe
  id to `custom:<slot>` and uses the machine type of the calculator's target. Unresolved
  items/fluids from a removed mod are kept as raw pending NBT and reappear when it returns.
  By-products are collected when they appear, never promised in planner output; chance fluid
  results are collected best-effort up to the declared amount.
- **Modules and tabs**: pattern, routing and supply modules are real items (stack 16) with
  recipes; the window's tabs appear only when the matching module is installed. Routing applies
  per-face item/fluid modes to the machine in front (automatic, input, output, both, fuel for
  items, off), and the supply module tops up a machine's fuel slot or existing fuel tank only
  while a task is active.
- **Wall forms**: the six `wall_processing_calculator[_<tier>]` blocks are thin panel blocks
  with their own tile-entity family and shapeless full<->wall conversion recipes; they are
  standalone blocks rather than 1.7.10 cable parts. Their tooltip and tier names are in both
  language files.
- **NEI**: the editor exposes a reflective `NeiCustomRecipeBridge`/`NeiCustomRecipeAdapter` for
  recipe drag and overlay transfer because NEI is not a test dependency. Only the pure
  `CustomRecipeDraft.applyViewer` rules are covered by headless tests; the real NEI call path is
  unverified without a dev client with NEI installed.
- **Unsupported/impossible**: flow targets, ports, waves, redstone start/collect, custom
  chemical recipes and remote machine targets from the 1.7.3 Advanced/Custom entity are not
  implemented in this branch. A custom recipe for a GregTech multiblock still depends on GT's
  own recipe map matching the inserted items/fluids/circuit; an unformed/incomplete multiblock
  or missing bus/hatch is refused with a reason in the window instead of consuming ingredients
  (see `processing-calculator.md` §6.1).
