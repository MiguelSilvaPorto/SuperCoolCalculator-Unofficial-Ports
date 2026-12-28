# Controller Map, Rules and Recipes tabs (SCC 1.7.3 study and 1.7.10 port)

This note studies the **Map**, **Rules** and **Recipes** tabs of the Calculator Controller of
Super Cool Calculator 1.7.3 (MIT, XxRonaldxX) and records how they are ported to Minecraft
1.7.10. It also covers every place where the network recipe rules change planning, the
availability filter (the terminal list of what can be made with the current ingredients),
automatic orders (standing orders, Requesters, Transfer Calculator orders and the controller's
own autocratting) and the order-tree recipe picker.

Sources (decompiled SCC 1.7.3, read only): `de/scc/calculator` relative to the original tree.
Assets/texts: `assets/scc/lang/{en_us,pt_br}.json`. No code or text from 2.0.0 or newer was read
or used.

Abbreviations: `CraftSim` = `client/screen/CraftSim.java`, `ControllerScreen` =
`client/screen/CalculatorControllerScreen.java`, `RecipeRulesClient` =
`client/RecipeRulesClient.java`, `RecipeRulePayload` = `network/RecipeRulePayload.java`,
`Rule` = `RecipeRules.Rule`, `OrderKeys` = `order/OrderKeys.java`.

---

## 1. What exists in the 1.7.3 controller window

The controller window is a 230×268 panel with five tabs at `y = 76` (`Blocks`, `Map`, `Power`,
`Rules`, `Recipes`; tab text keys `scc.gui.controller.tab.*`). The header shows title, status
dot/line, draw rate, connected block count, energy bar and tooltip, and the controller tier
badge/frame. Tabs **0 (Blocks)** and **1 (Map)** show the **upgrade footer** at `H - 30`: the
five target tiers (`Red Dwarf`, `Yellow Star`, `Blue Giant`, `Neutron Star`, `Singularity`) and
the survey/upgrade status; the other tabs hide it (`showFoot() { return tab == 0 || tab == 1; }`).
The order-patience rail button (`scc.gui.controller.timeout`) is placed on the rail on **every**
tab. The screen is read-only in remote view (`scc.gui.controller.remote.locked`), including rail
buttons, rules and recipe rules; Map stays navigable and the "full map" button opens the
Constellation screen. The screen does not pause a running game.

Every tab has its own scroll position (the screen resets `scroll` when clicking a tab) and
mouse wheel scrolls whichever tab is active (`scroll` for Blocks, `ConstellationView` for Map,
`ControllerPowerPanel.scroll`, `ControllerRulesPanel.scroll`, `ControllerRecipeRulesPanel.scroll`
/ `ControllerMaterialPanel.scroll`). Escape closes the confirm/priority dialog first, then the
rules editor's text field, otherwise closes the screen.

### 1.1 Map tab (`TAB_MAP = 1`)

- Uses `ConstellationView(pos, compact = true)` from the Stellar Observatory: the network is
  drawn as a star map: nodes (`ConstellationData.Star`) by kind (`0..` = cable, bus, storage,
  terminal, controller, machine, star machine, gate, wireless; see
  `ConstellationView.kindId`/`kindColour`/`glowColour`), links between adjacent network nodes
  (`ConstellationData.Link(a,b,bridge)`), dimension separators, constellation lines, compass,
  player marker, zoom/pan/right-drag turn. Wheel zooms, left-drag moves, right-drag turns,
  mouse click selects/highlights a node, Shift-click opens a node window when applicable.
  Rendering uses dark/light theme (`SccTheme.isLight`, background stars, glows, link colours).
- Header/summary text: `scc.constellation.title`, `scc.constellation.summary` ("%s stars, %s
  lines"), `scc.constellation.truncated`, `scc.constellation.waiting`, `scc.constellation.none`,
  `scc.constellation.offline`, `scc.constellation.help`.
- Node tooltip: block/device name, `scc.constellation.kind.*`, `scc.constellation.parts`,
  position (`scc.constellation.pos` / `.pos.dim`), tier (`scc.constellation.tier`) with tier
  colour, energy/fill (`scc.constellation.energy`, `.fill`), state/reason
  (`scc.constellation.state.*`, `.reason.*`, `.legend.*`, `.legend.glow`), click hints
  (`scc.constellation.click.mark`, `.click.open`).
- Rail button (only on Map): "Constellation View" (`scc.constellation.btn.full`), tooltip
  `scc.constellation.btn.full.tip`; opens `ConstellationScreen` for the controller position
  (large map with Fit to window `scc.constellation.btn.fit`, Top view `scc.constellation.btn.top`,
  Legend, and the same view/hit testing). In remote view this rail button is locked.
- Data is requested from the server for the controller position when the view is needed
  (`ConstellationData.request(pos)`); it is refreshed every 5 s (`REFRESH_MS`).
- In the 1.7.10 port there is no Observatory block or Constellation item. The controller's Map
  tab therefore renders the same information from the live `NetworkView` snapshot (sites,
  cable/panel parts, block/tile names, kinds, coordinates, asleep count, truncated flag) in a
  pure `ControllerMapView` (`controller/client/ControllerMapView.java`) drawn inside
  `GuiCalculatorController`; the "full map" rail button opens a larger overlay in the same
  screen with Fit and Top view buttons (no separate screen class is needed in the port). There
  is no chunk loading; the map only shows loaded sites and an asleep hint uses
  `scc.gui.controller.asleep` / `.asleep.tip`.

### 1.2 Rules tab (`TAB_RULES = 3`): `ControllerRulesPanel`

**List view** (`client/screen/ControllerRulesPanel.java`):

- Empty text: `scc.gui.rules.empty` ("No standing orders yet.") and
  `scc.gui.rules.empty.tip` ("A rule turns what flows into the network into something else,
  using your autocrafting: ... Add one with + in the bar on the left.").
- Row height 24, up to `height / 24` rows. Row background `ROW_ALT`/`ROW_HOVER`.
  - Input icon at `x+2`: `iconFor(rule.input())` (item entry `i:...` or first matching item
    for tag `t:...`/pattern). Tag/pattern entries draw a `#` mark at bottom-right.
  - Arrow glyph (accent when enabled, muted when off) at `x+20`.
  - Output icon at `x+30` (`outputIcon`: item entry `i:...`, or for `@smelt` the furnace result
    of the input if known, else furnace icon) plus a flame glyph when output is `@smelt`.
  - Title line `inputName(input) + " → " + outputName(output)` plus mode suffix
    `· on arrival` (`scc.gui.rules.mode.inflow.short`) or `· above <threshold>`
    (`scc.gui.rules.mode.overflow.short`), clipped with `SccGui.clipped`.
  - Second line `stateLine(rule, gameTime)`:
    - disabled → `scc.gui.rules.status.off` "Off" (muted);
    - status `ok` or (`idle`/`busy`/empty and `lastTime >= 0`) → `scc.gui.rules.last`
      "last %s %s, %s ago" (`lastCount`, `lastItem` name, duration since `lastTime`), good;
    - other status → `scc.gui.rules.status.<status>` with colours: waiting/busy/idle → warn;
      noplanner/nocraft/noinput/loop/nooutput/rejected/noterminal/offline/noanswer → bad;
      unknown → muted. Status keys are the full list `scc.gui.rules.status.{off,idle,waiting,
      busy,ok,noplanner,nocraft,noinput,loop,nooutput,rejected,noterminal,offline,noanswer}`.
  - Two 16×16 buttons at right: on/off toggle (`scc.gui.rules.toggle`, icons `play`/`stop`,
    tooltip `scc.gui.rules.toggle.tip`) and delete (`scc.gui.rules.delete`, icon `trash`, tooltip
    `scc.gui.rules.delete.tip`).
  - Row tooltip: `input → output (mode)`, clipped state line (gray), if status `busy` and enabled
    `scc.gui.rules.status.busy` yellow, `scc.gui.rules.total` ("Ordered so far: %s") when
    `total > 0`, `scc.gui.rules.jobs` ("At most %s job(s) at once"), `scc.gui.rules.edit.tip`.
  - Vertical scrollbar at right; wheel scrolls one row.
  - Click: toggle → `rule:!<id>`, delete → `rule:-<id>`, row elsewhere opens editor for that
    rule (`startEdit`).
- **Editor view** (`editing() != null`): while the editor is open the rule search box is shown
  and focused, and the rail's "New rule" / other rail actions remain outside; switching to
  another tab closes the editor (`buildRail` closes `rulesPanel`).
  - Title `scc.gui.rules.new` ("New rule") or `scc.gui.rules.editing` ("Edit rule"); accent.
  - Input row: label `scc.gui.rules.input`, 18×18 icon slot at x+44, text field to the right
    (max length 200, placeholder `scc.gui.connector.filter.pattern`). Left-click slot opens
    `ItemPickerScreen` and sets the field to the item id; right-click clears the field. Typing
    an item id, `#oreName`/tag (`t:...`) or pattern with `*` resolves via `toEntry`:
    `i:<id>` for a known item, otherwise `t:<pattern>`; empty → null. Tooltip
    `scc.gui.rules.input` + `scc.gui.rules.input.tip`.
  - "When" row (`scc.gui.rules.when`): two toggled tab buttons half-width:
    `scc.gui.rules.mode.inflow` ("It arrives", value 0, tooltip `.mode.inflow.tip`) and
    `scc.gui.rules.mode.overflow` ("Stock above", value 1, tooltip `.mode.overflow.tip`).
  - Overflow mode shows `scc.gui.rules.threshold` ("Keep %s") and a stepper `-`/`+`
    (`scc.gui.rules.threshold.less`/`.more`, tooltip `.threshold.tip`); step = 100 ×
    (Ctrl 64, Shift 8, else 1) = 100 normal, 800 Shift, 6400 Ctrl; threshold clamped
    `0..1,000,000,000`, default 1000.
  - Output row: label `scc.gui.rules.output`, 18×18 slot (left-click opens item picker, sets
    `i:<item>`; right-click clears), and a full-width toggle `scc.gui.rules.smelt` ("Furnace
    result", icon `fuel`, tooltip `scc.gui.rules.smelt.tip`) setting output to `@smelt` (or
    clearing it when clicked again). Tooltip on slot: `scc.gui.rules.output` +
    `.output.tip`.
  - `scc.gui.rules.maxjobs` ("Jobs at once: %s") with `-`/`+` stepper
    (`scc.gui.rules.maxjobs.less`/`.more`, tooltip `.maxjobs.tip`), clamped `1..8`, default 2;
    step Ctrl 64/Shift 8/else 1 but clamped to 1..8 effectively ±1.
  - Note `scc.gui.rules.priority` ("Rule jobs come after your own orders: they never take
    ingredients a player's job needs, and at most 4 run at once.").
  - Error line uses `scc.msg.rules.<error>` (`bad`, `full`, `input`, `loop`, `output`,
    `scc.msg.rules.input`, `.output`).
  - Buttons at bottom: Save (`scc.gui.rules.save`, icon check) and Cancel
    (`scc.gui.rules.cancel`, icon close). Save builds
    `input \t output \t mode \t threshold \t maxJobs` and sends
    `rule:+<body>` for new or `rule:=<id>\t<body>` for edit. Cancel closes without sending.
  - Keys: Enter/Tab/Esc unfocus input; otherwise forwarded to the search field; typing while
    focused edits; non-focused keys leave the editor.
- **Rail actions** (right-hand rails of `CalculatorScreen`):
  - "New rule" button (`scc.gui.rules.add`, icon add, tooltip `.add.tip`) opens the editor
    (`startNew`) on the Rules tab.
  - "Auto-compress" button (`scc.gui.compress`, icon `matter`) cycles mode `0..3`
    (`scc.gui.compress.mode.{0,1,2,3}`, tooltip `.compress.tip`); sends `compress:<mode>`.
  - "Order patience (network)" button (`scc.gui.controller.timeout`, icon clock, tooltip
    `.timeout.tip`), right-click goes backwards; cycles `OrderTimeouts.CHOICES`
    (`0,30,60,120,300,600,1800,-1`), sends `timeout:<seconds>`; label uses
    `scc.settings.orderTimeout.<name>` (`default`, `30s`, `1m`, `2m`, `5m`, `10m`, `30m`,
    `never`) via `scc.gui.sides.timeout.state`.
- **Standing order behaviour** (`network/StandingOrders.java`): up to **16** rules. `tick()`
  runs every controller bill (every 40 game ticks in the original; once per second is close
  enough for the port) and only on the lead controller; it expires `waiting` answers after
  `ASK_TTL = 1200` ticks (`status = "noanswer"`), sets every enabled rule to `offline` when the
  network is offline, snapshots network contents, and primes rules after the storage count
  changes. For each enabled rule:
  - Input filter matches stack keys by item, tag (`t:`) or pattern (ItemFilter semantics);
    at most 64 matching keys are visited.
  - Mode 0 (**inflow**): primes on first tick (existing stock is not processed); afterwards
    `pending[key] += newCount - seen[key]` whenever a matching item increases. `seen` keeps
    last counts. Mode 1 (**overflow**): `excess = free(key) - threshold` for each matching key.
  - `wait` counter delays retries after failures/rejections; if `jobsOfRule >= maxJobs` status
    `busy`. Otherwise for each matching key with amount > 0: resolve output (`@smelt` uses
    furnace result for that input item; otherwise item entry), if output matches input and was
    not converted to a different item → `loop`; otherwise order `min(amount, 256)` with a
    learned ratio input/output (`ratio` map, initially 1), status `waiting`, TTL 1200, wait for
    planner answer. If no planner/terminal → `noterminal`; planner cannot plan → `noplanner`
    wait 5; plan result does not consume input → `noinput` wait 10; plan too big / empty →
    `nocraft` wait 10; plan accepted → job starts (`ok`, updates `lastItem`, `lastCount`,
    `lastTime`, `total += resultCount`), removes consumed pending. Jobs of rules run after
    player orders and at most 4 rule jobs at once (`scc.gui.rules.priority`).
  - `applyRule`: `!id` toggles enabled and clears seen/pending/wait; `+input\toutput\tmode\t
    threshold\tmaxJobs` creates (rejects when 16 rules, status `bad`; input valid item/tag,
    length 3..200, no control chars; output `@smelt` or known `i:` item else `output`; mode 0/1;
    threshold clamp 0..1e9; maxJobs clamp 1..8; `undoesAnother` rejects a loop where an enabled
    existing rule produces the new input and the new rule's output would be accepted by the old
    input → `loop`); `=id\t...` edits; `-id` removes and drops asked entries. Rule ids are
    random 4-hex digits. `encode`/`decode` save all fields tab-separated in one NBT string
    `rules` (12 fields: id,input,output,mode,threshold,maxJobs,enabled,status,lastItem,
    lastCount,lastTime,total).
- **Auto-compress** (`network/AutoCompress.java`): mode 0 off, 1 pack as high as possible, 2
  keep 64 of lower tiers, 3 keep 256. It finds reversible 9×/4× crafting pairs from the recipe
  manager, ignores items with components/NBT, excludes `scc:no_compress` tag, keeps at most 8
  nesting depth, cycles one operation per tick (8 ops/s) on the lead controller, leaves items
  reserved for orders, and unpacks automatically when taking/ordering/crafting (`virtual`,
  `unpack`, `claimedBelow`). In 1.7.10 there are no item tags or components: the port uses
  plain damage-0/NBT-less items and the Ore Dictionary name `scc_no_compress` as the exclusion,
  and implements the same reversible-pair table and pack/unpack operations with
  `StorageLogic`/`NetworkView`, never losing or duplicating an item (all-or-nothing swap).
- **Order patience**: `OrderTimeouts` `CHOICES`/`NAMES`, `next(value, backwards)`,
  `clamp[-1,604800]`, `ticks(controller, player, server)`: calculator own > controller > player
  > server default; multiply by 20, apply server `orderTimeoutMax` cap when > 0; `-1`/Never =
  `536870911` ticks. Outgoing/incoming user-visible text: `scc.gui.controller.timeout*`,
  `scc.settings.orderTimeout.*`, `scc.gui.sides.timeout*`. The port stores the controller
  value in controller NBT `ordertimeout`, shows it on the rail, resolves it for processing order
  jobs and applied it as a stall timeout (not an item-loss timeout; items are returned).

### 1.3 Recipes tab (`TAB_RECIPES = 4`): `ControllerRecipeRulesPanel` + `ControllerMaterialPanel`

**Sub-tabs** at top: Recipes (`scc.gui.reciperules.tab.recipes`) and Materials
(`scc.gui.reciperules.tab.materials`), each half width, toggled, with tooltips
`...tab.recipes.tip` / `...tab.materials.tip`. Rail button: "Add recipe rule"
(`scc.gui.reciperules.add`, icon add, tooltip `.add.tip`); in Materials it opens the material
list's `startNew()` (`pickInto("~*")`), otherwise opens the item picker and opens the editor
for the chosen item.

**Recipe rules list** (excludes material rules):

- Empty: `scc.gui.reciperules.empty` + `.empty.tip`.
- Row height 24, icon at x+2 (`iconOf`: item icon for item rules, machine icon for `@` rules),
  gear glyph at x+12 for machine rules. Title `titleOf(rule)`: item hover name, or
  `scc.gui.reciperules.machines` ("Machines for %s") using category name. Right side
  `whoLine`: `by · <duration since at>` (muted; `by` is the last player name, `at` epoch ms).
  Second line `lineOf(rule)`: summary:
  - if `pick` non-empty: `scc.gui.reciperules.prefers` ("Prefers %s") for item rules or
    `scc.gui.reciperules.machine` ("Machine: %s") for machine rules, with short recipe name
    (part after `namespace:`) or machine name; if also order/never entries, append `  ·  ` plus
    `summary`; otherwise only pick line.
  - `summary(rule, nameFn)` uses `scc.gui.reciperules.order` ("Order: %s") listing
    `1 <name>, 2 <name>...`, then `scc.gui.reciperules.never` ("never %s") listing names
    (recipe entries use `recipeEntryName` = path after first colon; type ids use category/reverse
    map); if only pick exists and no order/never → `scc.gui.reciperules.pickonly` ("Preferred
    recipe only"). Separator between order and never is `  ·  `.
  - Line colour: if never non-empty and order and pick empty → BAD, otherwise WARN.
  - Delete 16×16 button at right (`scc.gui.reciperules.delete`, icon trash, tooltip
    `.delete.tip`), locked in remote view.
  - Row tooltip: title; pick line gold; summary gray; who line dark gray; `edit.tip`.
  - Click row (except delete) opens editor for that rule key (`open`).

**Recipe rule editor**:

- Header: back 16×16 button (`scc.gui.reciperules.back`, icon arrow_left), item/machine icon at
  x+20, title `machines` for `@` rules or item hover name; delete button when existing rule
  (`del\t<key>` then close).
- "Preferred recipe:" (`pick.recipe`) or "Chosen machine:" (`pick.machine`) row, showing
  `nopick` ("none - the calculator decides") muted or pick value (machine name for `@`,
  underscored `pick` name for items) in warn; tooltip `pick.*.tip`. If pick non-empty, a 14×14
  clear button (`scc.gui.reciperules.clearpick`) sends `pick\t<key>\t` (empty pick).
- Entries list (height fills rest, row 18):
  - For item rules: recipe type ids from the recipe book for that output plus recipe-specific
    entries `=<recipeId>` (encoded comma as `%2C`), with custom recipes; for `@` machine rules:
    catalyst machines for that category; then rule's `order`, then rule's `never` (never removed
    from earlier list and appended at end). Existing rule's order entries first, then known
    recipe types sorted alphabetically, then entry rule items; any never entries stay visible.
    Empty list text `scc.gui.reciperules.noentries`.
  - Each row shows at left state: `never` (`state.never`, BAD) if in never; `#<rank+1>`
    (`WARN`) if in order; `-` muted otherwise. Then machine icon (for `@` rules, 0.875 scale)
    or nothing; name (machine name / recipe entry name / category name), clipped; tooltip with
    name, raw key dark gray, and state tip (`state.never.tip`, `state.auto.tip` with arg 0,
    `state.rank.tip` with place number).
  - Buttons at right (14×14 unless described): Up `▲` (`scc.gui.reciperules.up`, tip `.up.tip`,
    sends `move\t<key>\t<entry>\t-1`, inactive for recipe-entry entries); Down `▼`
    (`scc.gui.reciperules.down`, tip `.down.tip`, sends `move ...\t1`, or `unrank` when at last
    rank; inactive when not ranked); Never toggle (`scc.gui.reciperules.never.toggle`, icon stop,
    toggled when never, tooltip `...never.toggle.tip` for items / `...never.machine.tip` for
    machines, sends `never\t<key>\t<entry>\t1|0`).
  - Vertical scrollbar when more entries than rows.
  - Remote view locks all these buttons and appends `scc.gui.controller.remote.locked` to their
    tooltips.
- Rail "Add recipe rule" opens the item picker; picking an item opens the editor with key =
  encoded item key. The editor has no text input; entries are managed by the buttons and by the
  order-tree picker (Shift-click/front, right-click/never, Ctrl+right-click/never type).

**Materials sub-tab** (`ControllerMaterialPanel`):

- Intro `scc.gui.material.intro` (wrapped, muted).
- Cards, scrollable (`CELL = 18`, columns = max(4, (width-16)/18)):
  - First card "All interchangeable ingredients" (`scc.gui.material.all`) for rule key `~*`;
    if no rule exists it still shows an empty card without delete.
  - Then every material rule with a tag (`~#<tag>`), drawn as "Only for tag #<tag>"
    (`scc.gui.material.tag` with tag); gold accent for all-list (`0xFFD3D5B9`), lavender for
    tag lists; star glyph (`StarFx.star`) before title. Card height = 16 + rows×18 + 4 where
    rows = max(1, (entries + columns) / columns) (note integer arithmetic from original);
    inset frame and top accent line.
  - Header buttons: `+` 14×12 (`scc.gui.material.add`, icon plus, tooltip `.add.tip`) opens item
    picker and sends `move\t<ruleKey>\t<encodedItem>\t1`; delete 14×12 (trash,
    `scc.gui.reciperules.delete` / `material.delete.tip`) if rule exists, sends `del\t<key>`.
  - Entries grid: slot 18×18 with item icon, rank `1..n` in top-left overlay with accent text
    and dark backing; first entry gets an accent outline around 20×20; empty text
    `scc.gui.material.empty`. Tooltip: hover name, `scc.gui.material.rank` ("Preference #%s"),
    `scc.gui.material.controls` ("Click: move forward · Shift-click: move back · Right-click:
    remove"), and locked line in remote view.
  - Card header tooltip: title, `material.all.tip` or `material.tag.tip`, and `rule.by()` dark
    gray when present.
  - Entry click: if locked ignored; left-click `move\t<key>\t<entry>\t-1` (forward); Shift-click
    `move ...\t1` (back); right-click `unrank\t<key>\t<entry>`. Wheel scrolls one card.
- "List for one tag" button at bottom (`scc.gui.material.addtag`, icon add, tooltip `.addtag.tip`,
  width min(width-4, 150)): opens item picker, then tag chooser for that item:
  - Lists all item tags of the item sorted by id (`#<tag>`, size `%s items` via
    `scc.gui.material.tagsize`); title `scc.gui.material.choosetag` ("Tags of %s - which one?");
    back button; empty `scc.gui.material.notags`; row hover tooltip `choosetag.tip`;
    scrollbar. Clicking a tag sends `move\t~#<tag>\t<encodedItem>\t1` and returns to cards.
  - In 1.7.10 item tags are Ore Dictionary names (`OreDictionary.getOreNames` of the item);
    displayed as `#<oreName>` without namespace, and `sizeOf` uses the ore entry list size.
- All material actions send `move`/`unrank`/`del` via `RecipeRulePayload` (and preview locally
  in `CraftSim.previewRule`).

---

## 2. Network recipe rules (`network/RecipeRules.java`)

### 2.1 Data model and limits

- `MAX_RULES = 1000`, `MAX_ENTRIES = 24` (order list), `MAX_NEVER = 128`.
- `Map<String, Rule> rules` (insertion ordered); `Rule(key, pick, order, never, by, at)`:
  - `key`:
    - item rule: encoded item key (`StackKey.encode`, base64 text in the port's `ItemKey` codec);
    - machine rule: `@<category>` (`CAT = "@"`);
    - material rule: `~*` (all interchangeable ingredients, `MAT_ALL = "~*"`) or `~#<tag>`
      (one item tag, `MAT = "~"`, `MARK = '#'`).
  - `pick`: preferred recipe id for item rules; chosen machine id for `@` rules; empty = none.
  - `order`: ordered list of recipe type ids (item rules), machine ids (`@` rules) or encoded
    item keys (material rules); max 24.
  - `never`: never-used recipe type ids and encoded single-recipe entries `=<recipeId>`
    (`RECIPE = "="`, comma escaped as `%2C`) for item rules; never-used machine ids for `@`
    rules; max 128. Material rules do not use `never`.
  - `by`: last editor name (player name, or `""`); `at`: epoch ms.
  - `machineRule()`, `materialRule()`, `materialTag()`, `category()`, `item()`, `empty()`,
    `rank(entry)` (index in order or `MAX_VALUE`).
- Queries:
  - `forItem(item)`, `forCategory(category)`, `get(key)`.
  - `forbidsRecipe(item, type)`: `forItem(item).never.contains(type)`.
  - `forbidsRecipeId(item, id)`: `forItem(item).never.contains("=" + escapedId)`.
  - `preferredRecipe(item)`: `forItem(item).pick` if non-empty.
  - `categoryRank(item, type)`: rank in item rule's order.
  - `hasOrder(item)`: item rule order non-empty.
  - `forbidsMachine(category, machine)`: `forCategory(category).never.contains(machine)`.
  - `machinePick(category)`, `machineRank(category, machine)`, `hasMachineOrder(category)`.
  - `hasMaterialRules()`, `materialRules()` (tag rules in insertion order, all-ingredients
    `~*` last), `preferredMaterials(List<StackKey> options)`:
    if `options.size() < 2` or no material rules → empty. Goes through material rules in order;
    a tag list applies only when `tagCovers(tag, options)` = at least one option is in tag and
    matched×2 ≥ options.size(). Adds every ordered key present in options, deduplicated,
    preserving rule order.
  - `recipeEntry(id)`, `isRecipeEntry(entry)`, `recipeEntryName(entry)` (decodes `%2C`, returns
    part after first `:` if any).
  - `violation(List<CraftStep>)`: returns `output.encode() + "|" + typeId` of the first step
    whose output forbids its recipe type or recipe id; null when no violation (used by
    terminal orders to reject plans that break network rules).

### 2.2 Applying ops (`apply(op, by, at)`) and wire format

- Splits op on tabs (`-1`). Needs at least 2 fields; key non-empty, ≤ 4000 chars; if key is new
  and `rules.size() >= 1000` → `"full"`.
- `del\t<key>`: removes rule (returns null).
- `pick\t<key>\t<value>`: sets `pick = value` (empty clears). If non-empty and key is `@` rule,
  removes `value` from `never`; if non-empty item rule, removes `recipeEntry(value)` from
  `never`.
- `front\t<key>\t<entry>`: validates entry (non-empty, ≤ 512 chars, no comma); removes entry if
  present then inserts at index 0 of `order`; removes it from `never`.
- `move\t<key>\t<entry>\t<dir>`: validates entry; `dir` starts with `-` → -1 else +1. If not in
  `order`, appends to end and removes from `never`; else moves to clamped index.
- `unrank\t<key>\t<entry>`: removes from `order`.
- `never\t<key>\t<entry>\t<1|0>`: validates entry; `1` adds to `never`, removes from `order`
  and clears `pick` if it equals entry (or equals `recipeEntry(pick)` for items); `0` removes
  from `never`.
- Other ops → `"bad"`. After changes, if `order.size() > 24` or `never.size() > 128` → `"full"`.
  Rebuilds rule with new `by`/`at`; if `empty()` (pick, order and never all empty) removes rule.
- `importFrom(playerUuid, text, by, at)`: one-time per controller (`imported` set); returns -1
  if this UUID already imported. Parses lines of `pick\t<key>\t<value>` (≥3 parts, non-empty key
  and value, key not already present); applies each and counts new rules (max 500 listed in
  client migration; server still bounded by 1000). Returns count.
- `encode()`: one rule per line
  `urlenc(key)|urlenc(pick)|urlenc(join("," order))|urlenc(join("," never))|urlenc(by)|at`.
  `decode(text)` mirrors, ignores lines with missing fields/invalid numbers, caps 1000 rules,
  drops empty rules. `loadFrom(other)` clears and copies rules; `copy()` copies rules.
- `wireMarks(StringBuilder)` appends space-separated marks `#urlenc(key)|urlenc(pick)|
  urlenc(order)|urlenc(never)`; `readMark(mark)` strips leading `#` and reads a line. The 1.7.3
  terminal status sends these marks to the client (`CraftSim.netRules`), and the controller's
  `getUpdateTag` sends the full encoded rules to clients; `importedText`/`readImported` save
  UUIDs comma-separated in NBT `rrimported`.
- NBT keys on the controller: `reciperules` (encoded rules, only saved when non-empty) and
  `rrimported` (UUID list); `applyRecipeRule(op, playerName)` stores `by` = player name and
  `at` = current time; `recipeRulesChanged` logs, syncs, and refreshes terminals so their
  clients get the new marks. `RecipeRulePayload("import\n...")` imports only with BUILD right;
  other ops require `SccSecurity.check(BUILD)`; the controller is found from the open
  controller menu (local, in reach), else from an open terminal/crafting terminal (local, in
  reach, or remote terminal); with multiple controllers the lead controller (`controllers.get(0)`)
  owns the rules. Error texts: `scc.msg.reciperules.bad` / `.full` / `.imported` (with count).

### 2.3 How the rules count in the original planner / order paths

- **Client rules state** (`CraftSim.netRules`, parsed from terminal marks; `previewRule` applies
  the local player's own edit immediately before the server answers).
- **Executability** (`CraftSim.executable(recipe)`): returns false if item rule forbids recipe
  type or recipe id for the output; false if machine category has no known machines (`netCategories`
  includes machine categories after removing `forbidsMachine(category, machine)`), etc.
- **Recipe choice precedence** (`CraftSim.candidatesFor(output, ...)`):
  1. `CalcSettings.ingredientOverride`/`routed` (not recipe rules);
  2. **network preferred recipe** (`netRules.preferredRecipe(output)`): if the recipe exists
     and is executable → only that recipe; if missing or not executable, fall through;
  3. **player's own fixed recipe** (`CalcSettings.recipeOverride(output)`): same fallback when
     unusable;
  4. AE2 / custom / normal recipes: filter `executable`, then if `netRules.hasOrder(output)`
     sort by `netRules.categoryRank(output, recipe.typeId)` first (stable), then normal score
     (storage fills, colour chain, cost). A ranked type is tried before every lower/unranked
     type even if a lower one looks cheaper. When `hasOrder` is false, normal order applies.
     Also used in `splitEarlier`, `usableFor`, `bestOption` for recipe choice.
- **Recipe type order ranks**: `categoryRank` returns index in order or `Integer.MAX_VALUE`
  for unranked; `front` puts a type first; `move`/`up`/`down` reorder; last place `down`
  sends `unrank` (removes from order).
- **Machines** (`CraftSim.runs`, `machineForCategory`, `pinnedMachine`, `otherMachines`,
  `machinesForCategory`, `netCategories`): a machine is eligible for a category only when
  `runs(machine, category)` and not `forbidsMachine(category, machine)`. Selection:
  1. `pinnedMachine(category)`: `netRules.machinePick(category)` if that machine is in
     `netMachines` and runs category; otherwise `CalcSettings.machineOverride(category)` if
     present and valid;
  2. otherwise loop machines: ordered by `netRules.machineRank(category, machine)` (ranked
     first), then Processing Calculator priority descending, then side mode preference, etc.
     `otherMachines` returns up to 8 machines with `machineRank <= currentRank`.
  - `CraftJob.forbidden(rules, category, processor)`: processor is skipped when its machine id
    is in `forCategory(category).never`. `buildMachinesFor` tries `machinePick(category)` if
    present on the network and running category/recipe; otherwise a planned/pinned machine; the
    `forbidden` filter excludes never machines. Port: machine targets are identified by
    `machineType()` (category string), which is the same key used in recipe `machineType`;
    `MachineRules` (`@category` pick/order/never) are applied in `ProcessingOrderJob` and
    `AvailabilityChecker`/`CraftPlanner` too (a forbidden machine type is skipped; ranked
    machine type preferred; `machinePick` only counts when that machine type is available).
- **Material preference** (`CraftSim.bestOption`): if `CalcSettings.ingredientOverride` exists
  return that; then per-child preferred material; then if `netRules.hasMaterialRules()` loop
  `netRules.preferredMaterials(allOptions)` in order: if stock >= need return it; else if
  `reach(option) < 6` return it; otherwise continue normal selection (default option stock,
  vanilla stock, etc.).
- **Order execution check** (`TerminalBlockEntity` lines ~1085/1170): before executing a plan,
  `RecipeRules.of(network).violation(plan.steps)` must be null; otherwise the order is rejected
  (the plan changed/was stale relative to the network rules), never executed.
- **Picker** (`RecipePicker`): item rule badge and tooltip; card fixed if
  `netRules.preferredRecipe(item)` (if non-null) else player's override; card never/rank/machine
  pin; Shift+click/right-click/Ctrl+right-click send rule ops (see §3).
- **Controller refresh**: `RecipeRules.of(NetworkView)` returns the lead controller's rules
  (`controllers.get(0)`); controller `recipeRulesChanged` refreshes every terminal on the
  network so picker and tree receive the new rules.

---

## 3. Recipe picker interactions in the order tree (`RecipePicker`)

- Header: item icon, title `scc.gui.tree.pick.title` ("Recipes for %s"), optional "View in
  <viewer>" button (`scc.gui.tree.pick.viewer`), close button. If `netRules.forItem(item) != null`
  a gold "Network rule" badge (`scc.gui.reciperules.badge`) appears left of the viewer/close
  button; tooltip:
  - `scc.gui.reciperules.badge.title` gold;
  - `scc.gui.reciperules.prefers` (gray) when `pick` non-empty, showing the raw pick id;
  - `RecipeRulesClient.summary(rule, categoryName)` gray;
  - `scc.gui.reciperules.badge.tip` dark gray;
  - `scc.gui.reciperules.badge.open` aqua when opened from a wireless terminal (not in the
    port; click is ignored when not wireless). At a terminal the picker shows the same badge and
    tooltip; clicking when wireless opens the controller recipe rules and sends `WirelessToolPayload`.
- Cards:
  - Fixed recipe shown/outlined: `netRules.preferredRecipe(item)` if non-null, else player's
    override (port: `RecipeChoices.fixedRecipe`). Uses WARN outline, pin glyph, subtitle
    `scc.gui.tree.pick.fixed` ("Fixed by you"); network preferred still reads "Fixed by you".
  - Forbidden card: `netRules.forbidsRecipe(item, typeId)` or `forbidsRecipeId(item, recipeId)`
    → red/BAD outline, red arrow, dark dim overlay (alpha `0x66`, `1711276032` over card),
    pin hidden; subtitle `scc.gui.reciperules.card.never` ("Never (network rule)") in BAD.
  - Rank number: if `categoryRank(item, typeId) != MAX_VALUE`, top-right `#<rank+1>` in WARN.
  - Machine slot: `machineStack(recipe)` (or gear glyph), outline WARN when
    `pinnedMachine(category) != null` and choosable; red when `!runnable`; hover fills
    `GRID_HOVER`. Clicking machine slot (`choosable(recipe)` = not crafting/custom/external):
    cycles `machinesForCategory(category, book)`: auto → first machine → ... → last → auto;
    sends `RecipeRulesClient.pickMachine(category, chosen)` (network op `pick\t@category\t<id
    or empty>`) and saves the local machine override. Tooltip: machine name, category name,
    `scc.gui.tree.pick.nomachine` red when not runnable, `scc.gui.tree.pick.machine.fixed`
    (gold) or `.machine.auto` (aqua) with category name, `.machine.cycle` with category and
    machine count, recipe id dark gray.
  - Card left-click: picks recipe (`onPick`), closes picker; Automatic card picks null.
  - Card mouse actions **at a terminal** (`RecipeRulesClient.atTerminal`):
    - `Shift + left/right on any recipe card`: `front(item, typeId)` → op
      `front\t<item>\t<typeId>` (moves recipe type to front of order; also removes from never).
    - `Right-click`:
      - if Ctrl is held **or** the type is already forbidden for the item
        (`netRules.forbidsRecipe(item, typeId)`): `RecipeRulesClient.toggleNever(item, typeId)`
        → op `never\t<item>\t<typeId>\t<1|0>` (toggle whole recipe type; a type already never is
        re-allowed; with Ctrl it toggles on/off).
      - otherwise: `toggleNeverRecipe(item, recipeId)` → op
        `never\t<item>\t=<recipeId>\t<1|0>` (toggle just this recipe).
    - `Left-click`: pick this recipe. If `Shift` was held, the rule action above runs first
      (Shift+click never picks).
    - Right-click on the Automatic card or outside a card is consumed without action.
  - Card tooltip (when not over output/machine/ingredient):
    - forbidden: `scc.gui.reciperules.card.never.tip` (type-level) or `.card.never.one.tip`
      (recipe-level), red;
    - fixed: `scc.gui.tree.pick.fixed` gold else planned: `scc.gui.tree.pick.planned` aqua;
    - rank entry: `scc.gui.reciperules.card.rank` ("Network order: place %s (%s)") gold;
    - `scc.gui.tree.pick.card.chosen` if fixed else `.card.tip` gray;
    - at terminal always: `scc.gui.reciperules.card.keys` ("Shift-click: try %s first ·
      Right-click: never use it (network rule)") and `card.keys2` ("Ctrl+right-click: never use
      %s (network rule)") dark gray, formatted with category/type display name.
  - Card ingredient/output/fluid tooltips follow the normal recipe-tree texts
    (`scc.gui.tree.pick.need/have/craft/missing/any/makes`, `tool.tip`, `fluid`, `fluid_alts`).
- `RecipeRulesClient` methods: `atTerminal()`, `send(op)` (sends to server and immediately
  applies `CraftSim.previewRule(op)` locally), `pickRecipe(item,id)` (sends `pick`), `pickMachine(cat,id)`,
  `toggleNever`, `toggleNeverRecipe`, `front`, `preferMaterial` (sends `front\t~*\t<item>` and
  shows `scc.msg.material.preferred` notice), `migrateOnce(terminal)` (once per terminal loads
  client `recipeOverrides`/`machineOverrides` into up to 500 `pick` lines and sends `import\n...`
  with log `[ui] recipe rules: offered {} own choices to the network`), and `summary(rule,
  nameFn)` (used by controller, badge and material tooltips).
- Tree ingredient option menu Shift-click also calls `RecipeRulesClient.preferMaterial(item)`
  (material rule `front ~* item`); tree/order picker also shows network badges
  (`scc.gui.reciperules.applies`) in the tree panel/tooltip where `netRules.forItem` exists.

---

## 4. What exists in the 1.7.10 port and what changes

Before this task the port had:

- `craft/RecipeChoices`: per-player fixed recipe and ingredient choices (server-side in
  `order/OrderChoicesData`, keyed by UUID), persisted through `OrderChoices`, pruned on recipe
  cache changes (`OrderChoiceRules`). Fixed recipe uses stable `CraftRecipe.getId()`; fixed
  ingredient uses `RecipeIdentity.ingredientKey`; `RecipeChoices.IngredientChoice` is item or
  `any`. This is the port equivalent of the client-side `CalcSettings.recipeOverride`/
  `ingredientOverride`, but stored on the server so it applies to Requesters and every order.
- `CraftPlanner` planning with fixed choices (`RecipeChoices`), `AvailabilityChecker` with the
  craftable set, `OrderServer` (preview/max/order/tree/recipe page/ingredient page), `AvailableServer`
  (available filter), `RequesterOrders`, `TransferOrders`, `ControllerJoin` autocrafting for
  upgrades, `ProcessingOrderJob`/`ProcessingOrders` (asynchronous machine orders), and the
  order-tree recipe picker (`OrderRecipePickerModel`/`OrderTreePanel`).
- The controller tile entity and GUI had Blocks and Power tabs, upgrade confirm/priority
  dialogs, `/scc` settings (`ControllerConfig`/`ControllerConfigFile`/`ControllerCommandLogic`),
  energy, redstone, tier/upgrade engine. `GuiCalculatorController` displayed placeholder text
  for Map, Rules and Recipes tabs (`scc.gui.controller.tab.*.empty`); there was no rules model,
  standing order engine, compress engine, order timeout application, recipe picker rule
  interactions, item picker screen, or Map view/Constellation screen.
- No `RecipeRules` class, no `StandingOrders`, no `AutoCompress`, no `OrderTimeouts`.
- There is no Observatory block/Constellation item in the port; `SccPort`/`SccTab`/`SccRecipes`
  and NEI pages (`nei/NeiRecipePages`) cover the existing blocks/items; the controller block is
  already placed in `SccTab.ORDER` (`calculator_controller`, in the original tab order) and has
  its recipe/NEI coverage. This task adds no new block or item, so tab order and NEI recipe
  pages stay as they are; texts are added to `scc_unofficial` and `scc_order` languages in
  English and Portuguese (`TranslationTest`), and the adapted original files are listed in
  `licenses/SuperCoolCalculator-1.7.3-LICENSE.txt`.

Differences decided for the port:

1. **Rules live on the lead controller and are saved in its NBT** (`reciperules`, `rrimported`,
   `cmpmode`, `ordertimeout`). They are sent to a player only when that player opens the
   controller window (chunked request/sync in `ControllerNetwork`, not broadcast to the whole
   network) and, only as needed for the item being viewed, in the recipe page / tree answers
   for a terminal viewer. No rules are put in the terminal craftable item set or other
   network-wide packets.
2. **Precedence against a player's fixed choice** matches 1.7.3: a usable network preferred
   recipe overrides the player's fixed recipe; if the network forbids the player's fixed recipe
   (type or recipe id) the network wins and the planner looks at the remaining allowed recipes;
   if the network preferred recipe is missing/forbidden, the player's fixed recipe is used when
   allowed. A missing player-fixed recipe still fails as missing (existing port rule).
3. **Rule rank and preferred recipe are enforced inside `CraftPlanner` and
   `AvailabilityChecker`** (both sides share `RecipeRules.applyTo`/`recipeAllowed`):
   forbidden type/id/machine removed; preferred recipe used when present and allowed; ordered
   types ranked before cost; preferred materials ranked first among ingredient options.
   `AvailabilityChecker.Cache` includes the rules signature so a rule edit invalidates verdicts;
   `AvailableServer` detects the change every second and recomputes the available set.
4. **All order paths receive a copy of the rules snapshot** on the server thread:
   `OrderServer` (plan, max, order, tree, recipe page, ingredient page, fixed choices),
   `AvailableServer`, `RequesterOrders`, `TransferOrders`/`TransferCalculatorOrders` and
   `ControllerJoin` autocrafting. Workers only see the immutable copy.
5. **Picker**: `OrderRecipeData` carries enough rule metadata (page item rule summary, per-card
   forbidden/rank/fixed/network pick/machine choices/runnable) for the picker to draw the badge,
   red/dimmed card, rank and machine tooltips. Picker clicks send `OrderTreeRequestMessage` op
   `OP_RULE` to the terminal; the server validates the open terminal, finds the lead controller
   on the network and applies the rule op, then answers with a fresh recipe page (same nonce)
   so the picker updates immediately. Shift+click, right-click, Ctrl+right-click and machine
   cycling use the original texts and semantics.
6. **Machine rules in 1.7.10**: recipe `machineType` is the machine/category key of the port
   (`minecraft:furnace`, `gregtech:*`, custom block name). `@category` rules therefore apply to
   that key: `never` removes machines of that type from candidates; `order` ranks them;
   `pick` pins that machine type when it is available on the network. This reproduces the
   original `forbidsMachine`/`machinePick`/`machineRank` decisions for the port's machine model.
7. **Texts**: every new visible string uses the original key names (copied into the port's
   language files, translated to Brazilian Portuguese using the original `pt_br` values adapted
   to 1.7.10 where needed: Ore Dictionary instead of item tags, no AE2/players F7 wording that
   does not exist in the port, etc.). `OrderLangTest`/`TranslationTest` enforce key parity,
   placeholders and Portuguese rules.
8. **Map tab** is a real live network map (not an Observatory block): nodes, links, colours,
   tooltips, drag/zoom/fit/top view, asleep hint; the "full map" rail button opens a bigger map
   screen. It never loads chunks and shows only loaded network sites.

9. **No remote view in the port**: the 1.7.10 controller window has no remote-viewer mode, so
   there is no remote-lock button or dead control. Every action from the window is a local
   server action distance-checked against the controller tile, and only players with the window
   open receive the compressed rule/standing-order/map snapshot through `ControllerSyncMessage`.

---

## 5. Reviewer in-game checklist

Run this in a copy of a world with the mod built (`./gradlew build`); never start the game from
the porting session. Use normal game and dedicated server setups, and also a profile with no
optional mods (no GregTech, AE2, Railcraft, EnderIO, etc.).

1. **Open the controller window**
   - Place a Calculator Controller on a network with storage, a terminal and a machine; open it.
   - Check the five tabs `Blocks Map Power Rules Recipes` show real content, never the old
     placeholder sentences; the window does not pause the game and fits the screen; the rail on
     the left shows the Map full-map button, Rules/Recipes add buttons, auto-compress and the
     order-patience clock.
2. **Map tab**
   - Verify nodes appear for the controller, cables, storage connectors, terminal, machines and
     wireless parts; links connect adjacent sites; hover tooltips show block name, kind and
     coordinates; drag moves, wheel zooms, right-drag turns; Fit and Top view work in the full
     map window; the asleep count/hint appears when a linked chunk is unloaded; no chunk is
     loaded by opening the map.
3. **Rules tab**
   - Press `+` (New rule); pick Cobblestone in the input slot and Stone in the result slot (or
     type `minecraft:cobblestone` / `minecraft:stone`), leave "It arrives", Save.
   - Insert 3 Cobblestone into the network while the rule is on: it should become Stone through
     autocrafting, the row should show `Running`/`last 3 Cobblestone, ... ago` and a total; the
     input stock should not process when the rule is first primed (inflow).
   - Create a second rule "Stock above 5 Cobblestone -> Gravel"; verify only excess above 5 is
     converted, threshold `-`/`+` changes by 100 (Shift 800, Ctrl 6400), Jobs at once clamps 1..8.
   - Toggle the rule off/on, delete it, and try a loop (Stone -> Cobblestone while Cobblestone ->
     Stone exists): the editor must show the loop message and refuse to save. Try Furnace result
     for a raw ore/tag input and verify the output icon/status.
   - Verify the `Auto-compress` rail tooltip cycles Off -> everything -> keep 64 -> keep 256 and
     the `Order patience` tooltip shows Default/30 s/1 m/2 m/5 m/10 m/30 m/Never (right-click
     goes back).
   - With English and Portuguese selected, verify all labels/tooltips update.
4. **Recipes tab**
   - Sub-tabs Recipes/Materials switch; `+` (Add recipe rule) opens the item picker, search works,
     selecting an item opens the rule editor.
   - In an item rule editor: move a recipe type up/down, rank it (`#1`, `#2`), unrank the last
     entry, toggle Never, clear a preferred recipe, delete the rule; verify all buttons have
     tooltips and the list row shows `Prefers ...`, `Order: ...`, `never ...` or `Preferred
     recipe only`.
   - In Materials: add a kind to `All interchangeable ingredients`, reorder with left/Shift-left,
     right-click removes, delete the list; use `List for one Ore Dictionary name`, pick an item
     with ore names, choose one; reorder/delete; verify the planner prefers the first option in
     a recipe with multiple accepted kinds.
   - Create/edit a machine rule (`@category`) and verify never/pick/order affect planning and
     the recipe picker.
5. **Order-tree recipe picker**
   - Open the terminal order window, pick an item with several recipes, right-click it to open
     the recipe tree picker. Verify the gold `Network rule` badge and tooltip when a rule exists;
     fixed outline; rank `#n`; red outline and dimmed card for never; machine pin/red no-machine
     state.
   - Shift+left on a card: recipe type moves to the first place (`front`). Right-click: only that
     recipe is never (`=recipeId`); Ctrl+right-click (or right-click on an already forbidden
     type): whole recipe type toggles never. Click the machine slot: auto -> machine -> ... -> auto.
     Check the picker refreshes after each action and tooltips show the original texts.
   - Set a player fixed recipe (click a card) with no network rule; then create a network
     preferred recipe and a network never on the fixed recipe: network preferred must win and
     network never must force another allowed recipe; with the preferred rule removed or
     forbidden, the player fixed choice must be used when allowed and a missing player recipe
     must still fail.
6. **Enforcement everywhere**
   - With a never/type/order/preferred/material/machine rule active, verify a terminal order, the
     available filter (`Only with ingredients`), a Requester, a Transfer Calculator order and
     controller upgrade autocrafting all obey it; verify the recipe tree preview follows it.
   - Check the availability list refreshes within about a second after editing a rule.
7. **Standing orders, compress and patience**
   - Standing orders run only on the lead controller in a multi-controller network; a second
     controller shows resting and its window shows the same network rules; rules/standing orders
     survive a world reload/restart.
   - Auto-compress: feed 9/4-item reversible crafting pairs; verify modes pack only as allowed
     and modes 2/3 keep 64/256 of lower tiers; verify no item is lost or doubled when taking,
     ordering and crafting; delete/reset and check existing stacks.
   - Set network order patience to 30 s and block a Processing Order machine (no power/machine
     missing): the order waits, then gives up and returns all items to storage; set Never and
     verify it stays waiting; verify the server `/scc orderTimeout`/`orderTimeoutMax` cap.
8. **Only viewers receive rules**
   - Open the controller window with player A; player B standing nearby without the window should
     not receive rule data (no rule sync in chunk/description packets; check network/protocol
     if possible). Player B opens the controller and gets the same snapshot only then.
   - Open a terminal recipe picker: only the metadata needed for the viewed item/page is sent.
9. **Persistence and regressions**
   - Save, quit and reload; verify rules, standing orders, compress mode and order timeout are
     restored, including a controller whose chunk loads later (no loading-block exception).
   - Run `NeiRecipePagesTest`, `TranslationTest`, `ServerSideTest`, `ServerClientSeparationTest`,
     `RenamedMethodsTest`, `SubscribedEventsTest`, `LoadingBlocksTest`, `VaultReloadTest` and the
     controller/rule tests; verify energy/redstone/tiers/upgrades still work.
