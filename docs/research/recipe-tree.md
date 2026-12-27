# Recipe tree, recipe picker and fixed choices: SCC 1.7.3 study and 1.7.10 port

Original sources are the decompiled 1.7.3 tree under
`scratchpad/scc/fonte-1.7.3/de/scc/calculator` (MIT, XxRonaldxX) and the language texts under
`scratchpad/scc/x/assets/scc/lang/` (`en_us.json`, `pt_br.json`). Paths below are relative to
`de/scc/calculator/`. The port keeps its own networking, planner and UI classes and adapts only
behaviour, layout, colours, interaction rules and texts from 1.7.3.

## 1. Button in the order window

- `client/screen/OrderDialog.java` builds the buttons in `buildButtons()`. The tree button is a
  normal raised `SccButton` with an empty label, bounds `x + width - 58, y + height - 22, 50x16`
  (inside the bottom-right corner, to the right of Cancel at `x + 108`, width 60) and glyph
  `list`. Its tooltip is `scc.gui.order.tree.tip`:
  *Show the path this order would take - which recipe, which machine, what comes out of storage*.
- In 1.7.3 the button is only built while the missing list is empty. When materials are missing,
  the dialog shows the missing lines instead; clicking a missing line (`openTreeAt`) calls
  `showTree()` and focuses the tree on that item. If the tree cannot be built it shows
  `scc.gui.order.tree.none` ("No plan for this amount - there is nothing to show.").
- `showTree()` first tries `planTree()` (`CraftTree.build` from `CraftSim` plan steps and stock).
  If there is no plan it builds `wishTree()` from `CraftSim.wishPlan` and gives the tree the note
  `scc.gui.tree.wish` ("No working plan - red is missing. Right-click to pick a recipe.").
- The panel opens centred on the dialog position (`open(root, x + width / 2, y + height / 2)`)
  and is clamped to the screen. Its `onChanged` callback re-plans the dialog and replaces the tree
  with the new plan after every choice change.

## 2. The tree panel (`client/screen/CraftTreePanel.java`)

- Size `320 x 218`; header `16` px, list starts at `y + 22` with a scissor/inset of height `176`
  (`x + 4, y + 20, 312 x 180`), row height `18`, indent `10` px, nine visible rows.
- Rows are rebuilt by a depth-first walk (`walk`) from the root with path strings (`"0"`,
  `"0.1"`, ...). A row that has children and is not in `collapsed` expands its children. Each row
  stores the node, depth, path, `last` flag, ancestor rails and parent.
- Drawing of one row:
  - hover background `ROW_HOVER` across `x + 6 .. x + 310`;
  - a 2 px left strip (`x + 6 .. x + 8`) in the kind colour:
    - `TARGET` = `ACCENT` (light blue `#5FC9F8`),
    - `CRAFT` = `TREE_CRAFT` (`#4A7FB5`, blue),
    - `STORAGE` = `GOOD` (`#7BD88F`, green),
    - `MISSING` = `BAD` (`#F07178`, red);
  - tree rails (`TREE_LINE`, `#2A3345`) with vertical and elbow pieces;
  - expandable marker (5x5 pixel triangle, `ACCENT`) at `x + 12 + depth * 10`; collapsed marker
    points right, expanded points down; non-expandable lines just advance;
  - item icon (`renderItem`) and text at `iconX + 20`: `num× name` (or `num mB name` for
    substances), `(part/parts)` when split, `↵` when the item was already expanded further up
    (not expanded twice), and `scc.gui.tree.tool` ("(tool)") when it is a kept tool. Missing items
    use `BAD`, all others `TEXT`;
  - at the right edge (`x + 320 - 14 - 12`): a 12x12 raised swap button with glyph `swap` when the
    kind is not `STORAGE` and the item has more than one recipe (`hasSwap`), and a 12x12 variant
    button with glyph `category` to its left when the row's ingredient accepts at least two
    options (`hasVariants`). Hover uses `BTN_HOVER_TOP/BOT` and `ACCENT` edge, glyph turns
    `GLYPH_ON`;
  - a pin glyph (`pin`, 8x8, `WARN` gold) left of the buttons when the item has a fixed recipe
    (network preferred recipe or `CalcSettings.recipeOverride`) or the ingredient has a fixed
    choice (`CalcSettings.ingredientOverride`);
  - machine name clipped to at most 96 px in `MUTED`, right-aligned before the pin/buttons.
- Focus highlight (`focus(item)`, used when opening from a missing line): scrolls the item to the
  third visible row and draws a flashing gold (`WARN`) outline and fill for 2 seconds.
- Legend, bottom-left at `y + 203`: 3x7 colour swatches with labels `scc.gui.tree.legend.storage`,
  `scc.gui.tree.legend.craft`, `scc.gui.tree.legend.missing` in `MUTED`. When the tree has a note
  (for example `scc.gui.tree.wish`) the note replaces the legend in `WARN`. Right-aligned
  `scc.gui.tree.close` ("Esc closes") in `MUTED`.
- Vertical scrollbar at `x + 311, y + 22, 176` (uses `SccGui.verticalScrollbar`).
- Row tooltip (lines in order):
  1. item hover name (white);
  2. `scc.gui.tree.need` ("This branch needs %s", gray);
  3. if the node has a step: `scc.gui.tree.runs` ("%s runs, %s per run", aqua), optional chance
     line, machine name in dark aqua, recipe id in dark gray; otherwise `scc.gui.tree.kind.missing`
     (red) or `scc.gui.tree.kind.storage` (green);
  4. part/split notes (`scc.gui.tree.part.tip`, `scc.gui.tree.split.tip`, light purple);
  5. repeat note (`scc.gui.tree.repeat`, yellow), tool note (`scc.gui.tree.tool.tip`, gray);
  6. `scc.gui.tree.fixed` ("Recipe fixed by you", gold) when a fixed recipe exists, and
     `scc.gui.reciperules.applies` (light purple) when a network rule applies;
  7. recipe count hints `scc.gui.tree.pick.tip` ("%s recipes - click the swap button or
     right-click to choose") or `scc.gui.tree.pick.tip.one` ("Right-click: show the recipe");
  8. for an ingredient key: `scc.gui.tree.option.fixed` ("Ingredient chosen by you", gold) when a
     fixed ingredient exists, and `scc.gui.tree.option.tip` ("%s options for this ingredient -
     middle-click (or Shift + right-click) to choose", dark gray).

### 2.1 Mouse and keys in the tree

- **Left click a row:** toggles collapse/expand when the node has children; otherwise nothing.
- **Left click the swap button:** opens the recipe picker (`openMenu`) for the row's item.
- **Left click the variant button:** opens the ingredient option menu (`openOptions`).
- **Right click a row:** opens the recipe picker for the row's item, positioned at the click and
  clamped inside the tree panel. This is the "choose which recipe" shortcut (guide text
  `scc.guide.terminals.order3`).
- **Middle click** (button 2) or **Shift + right click** on a row: opens the ingredient option
  menu (`openOptions`). The task's "shift + right click" is exactly this gesture.
- **Ingredient option menu** (`OptionMenu`, width 220, row 18, up to 8 visible rows plus 4 px):
  - entry 0 is `scc.gui.tree.pick.auto` ("Automatic - let the calculator choose"); a pin glyph is
    drawn when no fixed ingredient is set (`fixed == null`);
  - then the accepted items sorted by stock descending, vanilla before modded, then name; each
    shows stock count right-aligned in `GOOD`, a pin glyph for the fixed item, an `ACCENT` dot for
    the item picked by the current plan, and its name (`WARN` if fixed, otherwise `TEXT`/`MUTED`);
  - clicking an item calls `CalcSettings.setIngredient(key, item)` (and `RecipeRulesClient.preferMaterial`
    on Shift-click at a terminal), closes the menu and calls `onChanged`; clicking Automatic
    clears the override;
  - wheel scrolls one entry; Escape closes the menu first.
- **Recipe picker** opens with `RecipePicker(item, amount, recipes, plannedId, stock, x+5, y+5,
  310, 208, onPick, onClose)`; clicking a card calls `CalcSettings.setRecipe(item, id)` and
  `RecipeRulesClient.pickRecipe(item, id)`, closes the picker and calls `onChanged`. Clicking the
  Automatic card passes `null`.
- **Wheel** over the tree scrolls the row list by 3 rows; over the option menu scrolls 1 entry;
  over the picker scrolls 22 px. The 1.7.3 tree has no zoom and no drag/pan: the only zoom-like
  controls are absent from `CraftTreePanel.java` and `CraftTree.java`. The order window behind it
  can be dragged by its title bar in 1.7.3 (`OrderDialog.mouseDragged`); the tree panel itself is
  fixed size and position.
- **Escape** (`keyPressed(256)`): closes the ingredient option menu if open, else the recipe
  picker if open, else the tree. Every key press is consumed while the tree is open so the
  terminal never sees it.
- **Click outside the tree panel** closes the tree. Clicking inside the panel consumes the click.

## 3. Recipe picker (`client/screen/RecipePicker.java`)

- Fills the tree panel with a 5 px margin: `left + 5, top + 5, 310 x 208`.
- Constants: header `18`, footer `14`, gap `3`, padding `3`, max columns per card row `6`,
  wheel `22`. List area starts at `top + 18`, height `h - 18 - 14 = 176`; scrollbar 4 px wide on
  the right.
- Header: panel/header strip, item icon, clipped title `scc.gui.tree.pick.title`
  ("Recipes for %s") in `ACCENT`, optional network-rule badge (`scc.gui.reciperules.badge`,
  gold), optional recipe-viewer button (`scc.gui.tree.pick.viewer`, e.g. JEI) and a 12x12 close
  button with glyph `cross` (tooltip `scc.gui.tree.close`).
- Cards, top to bottom:
  1. **Automatic** card: height 24, slot at `+14,+3` with `refresh` glyph in `ACCENT`, label
     `scc.gui.tree.pick.auto` ("Automatic - let the calculator choose"), pin glyph when no fixed
     recipe (`WARN`), tooltip `scc.gui.tree.pick.auto` + `scc.gui.tree.pick.auto.tip` (gray).
     Clicking it makes the item Automatic.
  2. **One card per recipe** (`SccRecipe`):
     - `runs = recipe.runsFor(amount)`;
     - ingredients are laid out as a crafting grid (3 columns) when the recipe is a crafting-table
       recipe and fits 3x3, otherwise as rows of 6 slots; each slot shows one accepted item
       (the option/stack with most stock, or rotating through options over time), count in a
       small overlay, and an outline coloured by state: `GOOD` (storage), `TREE_CRAFT` (blue,
       craftable), `BAD` (missing);
     - output slot after an arrow (16 px, `MUTED`, `BAD` when not runnable) with output count;
     - machine slot (18x18, `gear` glyph when no machine icon) to the right at
       `min(174, max(96, arrow right + 50))`, plus machine name and recipe type name; if the
       machine/recipe is not runnable the card is framed `BAD` and the machine slot too;
     - fixed card: outline `WARN`, pin glyph at left, subtitle `scc.gui.tree.pick.fixed`
       ("Fixed by you") in `WARN`; current plan card: outline `ACCENT`, small accent square,
       subtitle `scc.gui.tree.pick.planned` ("Used by the current plan"); hover background
       `ROW_HOVER` and outline `BORDER`; normal background `ROW_ALT`;
     - right-click / Shift+right-click / Ctrl+right-click on a card at a terminal changes network
       recipe rules (`RecipeRules`: `never`/`front`, tooltips `scc.gui.reciperules.card.keys`,
       `card.keys2`), and clicking the machine slot at a choosable recipe cycles the machine pin;
     - card tooltips: output `scc.gui.tree.pick.makes` ("Makes %s per run", aqua); ingredient:
       `scc.gui.tree.pick.need` ("Needed for this order: %s"), `have`/`craft`/`missing` lines
       (`scc.gui.tree.pick.have` green, `.craft` blue, `.missing` red), `scc.gui.tree.pick.any`
       ("Any of %s items", dark gray), and `scc.gui.tree.tool.tip` for kept tools; card itself
       `scc.gui.tree.pick.card.tip` ("Click to always use this recipe") or
       `scc.gui.tree.pick.card.chosen` ("Chosen - pick Automatic to undo");
       machine tooltip `scc.gui.tree.pick.machine.auto`/`.machine.fixed` + `.machine.cycle`,
       `scc.gui.tree.pick.nomachine` when no machine can run it, and the recipe id in dark gray.
- Footer legend: `storage`/`craft`/`missing` swatches (`scc.gui.tree.legend.*`) then right-aligned
  clipped `scc.gui.tree.pick.hint` ("Click a recipe to use it").
- A card's height is `14 + rows * 18 + 4` when it has a grid, at least `1` row * 18 + 6; the
  picker starts scrolled so the currently fixed/planned recipe is visible.

## 4. What a fixed choice does and where 1.7.3 stores it

- **Recipe override:** `CalcSettings.recipeOverride(StackKey)` in `calc/CalcSettings.java`,
  persisted per client in `config/scc/overrides.json` (`recipes` map from encoded StackKey to
  recipe id). `CraftTreePanel.openMenu` calls `CalcSettings.setRecipe(item, id)`;
  `CraftSim.candidatesFor` returns only that recipe if it exists and is runnable, otherwise it
  falls through to the normal candidate list (a silent switch — the 1.7.10 task explicitly forbids
  this and asks for the original's wording instead). `CraftTreePanel.fixedRecipe` also shows
  network preferred recipes (`RecipeRules.preferredRecipe`) as fixed.
- **Ingredient override:** `CalcSettings.ingredientOverride(String key)`, keyed by
  `RecipeUtil.keyOf(recipe.input.options())` (the `|`-joined encoded option list, or a hash for
  more than four options) and persisted in `overrides.json` (`ingredients` map key -> encoded
  StackKey). `ItemGraph.choose`/`bestOption` honour it; the tree panel option menu sets it with
  `CalcSettings.setIngredient` and Automatic clears it.
- **Missing ingredient "use any accepted item":** the order window's missing list uses
  `IngredientChoices` + `IngredientChoiceMenu`. Its popup
  (`scc.gui.choice.title` "Accepted here instead of %s") lists:
  - `scc.gui.choice.any` ("Use any accepted item", accent `category` glyph, stock count, tooltip
    `scc.gui.choice.any.tip`: "Splits the order across every accepted item in storage and starts
    it - each run uses one kind."), shown when at least two accepted kinds are stocked;
  - Automatic when a fixed ingredient exists (`scc.gui.choice.auto.tip`);
  - accepted items with their stock count (`scc.gui.choice.instock` "%s in storage") or
    `scc.gui.choice.craftable`, pinned marker for the fixed item; clicking one calls
    `IngredientChoices.pick` (`CalcSettings.setIngredient`).
  `IngredientChoices.mix` iterates accepted kinds with stock (at most 16), temporarily sets the
  ingredient override to each, binary-searches the largest craftable amount with
  `CraftSim.maxCraftable`, plans it, consumes that plan from the local stock copy and sends one
  `CraftPlanPayload` per batch when the whole amount is covered; otherwise it shows
  `scc.gui.choice.short` ("Not enough even with all accepted items: %s of %s"). `scc.gui.choice.saved`
  ("Choice saved - order again to use it.") is the notice when a pick was made from the report.
- **Network rules:** `network/RecipeRules.java` stores per-controller rules (`pick`, `front`,
  `never`, material order) that apply to every player on the network; the tree/recipe picker show
  them (`scc.gui.reciperules.applies`) and can edit them at a terminal (`RecipeRulesClient`).
  In 1.7.3 fixed recipe and network preferred recipe both count as "fixed" in the tree.
- **Original fixed-failure wording:** guide page `scc.guide.terminals.order3`:
  *"Right-click any line in the tree to choose which recipe the calculator has to use for that
  item - the pin marks lines you have fixed. Automatic hands the choice back. A fixed recipe is
  fixed: if it cannot be built, the tree says so instead of quietly taking another route. The swap
  button at the end of a line with several recipes opens the same choice. Your choice is saved and
  used for every later order of that item - like a single pattern in AE2."* The order window's
  missing list uses `scc.gui.order.missing.pinned`: *"You pinned a choice on this path. Open the
  path, middle-click the pinned line (right-click for a recipe) and pick Automatic."* and
  `scc.gui.tree.wish`: *"No working plan - red is missing. Right-click to pick a recipe."* The
  tree row tooltip marks fixed recipes with `scc.gui.tree.fixed` and fixed ingredients with
  `scc.gui.tree.option.fixed`.

## 5. What this port rebuilds (and the differences required by the task)

- **Where choices live:** 1.7.3 stores overrides on the client (`overrides.json`) and network
  rules on the controller. The port stores per-player fixed recipe and ingredient choices on the
  server in overworld `WorldSavedData` (`OrderChoicesData`, data name
  `scc_unofficial_recipe_choices`), keyed by player UUID. They survive restarts and recipe cache
  rebuilds. Fixed recipes are identified by a stable recipe identity (content fingerprint, never
  a list index). Fixed recipes are pruned lazily on the next tree, preview, max, order or choice
  request against the exact combined recipe source used for planning (so machine recipes are
  never dropped by a table-only cache change); a dropped recipe triggers the
  `scc_order.choice.dropped` chat notice. Requester orders read the same per-player store by the
  tile owner's UUID.
- **Recipes live on the server:** the client no longer has the recipe book. It requests a tree for
  the order, the recipes of one item in bounded pages (at most 6 cards, 36 ingredient slots and
  64 accepted items per slot, 30 KB compressed payloads), and the accepted items of one
  ingredient (at most 256 options). Tree, recipe and choice requests have separate per-player
  sliding-window rate limits (12 tree/option, 6 recipe and 12 choice requests per 20 ticks). Every
  packet and payload is validated again by codecs and client-side checks.
- **Planner:** `CraftPlanner` gets a small extra overload taking `RecipeChoices`; existing
  overloads delegate with no choices. The only search changes are a filter of candidate recipes
  in `ensureAvailable` (fixed recipe) and a filter of accepted items in `supplyIngredient` (fixed
  ingredient). A fixed recipe/ingredient is never replaced by another one; if it cannot be used
  the plan reports missing materials and the tree shows the pinned/red line, with the original
  pinned/wish texts. Preview, max, order and player-owned automated orders pass the player's
  choices.
- **UI:** `OrderDialog` gets the original bottom-right tree button (also available when the preview
  is impossible / materials are missing, and missing cost-grid entries open the tree focused on
  that item). `OrderTreePanel` reproduces the 320x218 tree, colours, legend, rows, swap/variant
  buttons, tooltips, option menu, recipe picker cards and Automatic/Any accepted item choices.
  Wheel scrolls rows by 3 (the 1.7.3 tree has no zoom/drag); Escape closes the picker, then the
  option menu, then the tree. Only the visible rows are drawn; the client keeps the full tree as a
  flat, lazily rebuilt row list (collapsed paths are not walked). The tree and server builders are
  bounded to 2500 nodes and depth 12; a plan with 500 crafting steps stays a flat two-level tree.
  Differences from the 1.7.3 panel kept deliberately small: the recipe picker shows server recipes
  one page at a time and omits machine-pin cycling, network "prefer" and recipe-viewer buttons;
  recipe cards do not draw fluid inputs/outputs; the ingredient option menu is a compact list
  (Automatic, Any accepted item and sorted accepted items with stock) without the original title
  and stock/craftable wording; "Use any accepted item" is stored and marked on the tree but the
  planner's accepted-item supply already spreads stock across all accepted kinds, so it does not
  create a separate mixed-batch step. Picking a fixed recipe or ingredient saves immediately and
  the answer carries the re-planned tree (there is no separate "saved - order again" notice).
- **Tests:** the port adds headless tests for the tree model/codec/limits, recipe picker model and
  paging, ingredient choice (specific, Automatic, any accepted item), server storage with
  per-player NBT, stable identity/pruning notices, network messages validation and planner
  choices (recipe/ingredient fixed, no silent fallback, preview/max/order obey choices).
