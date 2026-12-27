# Terminal differences from Super Cool Calculator 1.7.3

This is the list of what the unofficial 1.7.10 terminal does differently from the
original 1.7.3 terminal. Everything the port could take over (colours, frame,
wells, slot background, raised buttons, scroll bar, title, count size and place,
tooltip count and stack breakdown, sort modes, category rules, category menu,
rail buttons, mod filter window and texts, block shape and textures, recipe)
comes from 1.7.3. Nothing from 2.0.0 or later was used.

## Not present in the 1.7.3 reference files

- The reference 1.7.3 jar has **no `textures/gui/network.png`**. Its screens are
  drawn procedurally by `client/screen/SccGui.java` with rectangles, gradients
  and text. The port does the same, so no GUI texture was copied. The six block
  textures `terminal_front`, `terminal_back`, `terminal_side_l`,
  `terminal_side_r`, `terminal_top` and `terminal_bottom` were copied.
- The model `terminal.json` maps the bottom face to `terminal_back`; the port
  keeps that mapping. `terminal_bottom.png` is copied as part of the block
  texture set but is not used by that model.

## Features left out because their systems do not exist in the 1.7.10 port yet

- Crafting terminal, autocrafting, orders, reserved stock, job strip, job
  overlays and craftable/missing entries. The original rail buttons **craftable**
  (`hammer`), **available** (`check`) and **jobs** (`list`) belong to
  autocrafting; their places in the rail are left free at the original y = 62,
  77 and 107, and no button is drawn there.
- Fluids, Mekanism chemicals, Ars Nouveau source and Industrial Foregoing
  souls, with their icons and badges, and the fluids/chemicals toggles of the
  original filter window. The category "Buckets" remains because 1.7.10 bucket
  items exist.
- Resizable layout (3 to 18 rows, 9 to 18 columns) and the per-window GUI scale
  button. The port uses the original default 9 columns by 6 rows.
- Wireless terminal, the radio/More entries for Keep in inventory, magnet,
  controller and middle-click picking, wall terminal, storage monitor, security
  terminal, network tool, recently ordered row, hidden items, black hole and
  SCC settings screen.
- Search syntax the original has but the port never implemented (`#tag`, `&id`,
  `$tooltip`, `-exclude`, `|`). The search tooltip only lists the syntax the port
  understands.
- Storage Warnings / asleep area markers and the original terminal open/close
  sounds.

## Rail of buttons

The rail uses the original 14x14 chassis tabs at x = -13 from the window at
GUI scale 2 (window 194x228), step 15. In default order:

| y | Button | State |
|---|---|---|
| 32 | Sort (`sort`) | present; tooltip shows the current sort order |
| 47 | Category (`category`) | present; selected and shows its label when not All |
| 62 | Craftable (`hammer`) | free: comes with autocrafting |
| 77 | Available (`check`) | free: comes with autocrafting |
| 92 | Search sync with NEI (`search`) | only when NEI is installed; otherwise the place stays free |
| 107 | Jobs (`list`) | free: comes with autocrafting |
| 122 | More (`more`) | present while there is a setting in it |

- Left-click runs a button. Right-click pins an entry from More to the rail, or
  moves a pinned entry back into More, as in the original. Remember search
  starts in More; its pinned state is remembered too.
- **Sort** has the original five choices in order: Amount, Name, Mod, ID and
  Recently changed (`scc.sort.amount/name/mod/id/recent`). Left-click cycles to
  the next one. Recently changed orders by the latest change the client has
  seen while the terminal screen is open, then amount and name; the port only
  syncs the list while the terminal is open, so it has no changes from before
  the screen opened.
- **Category** opens the original 134 px wide menu with the nine categories:
  Everything, Ores, Materials, Blocks, Tools & Armor, Food, Plants & Wood,
  Enchanted & Potions and Buckets. The choices are decided with 1.7.10 means:
  - Ores: OreDictionary names starting with `ore` (the 1.7.10 ore equivalent);
  - Materials: OreDictionary names starting with `ingot`, `gem`, `dust`,
    `nugget`, `plate`, `gear` or `rod`;
  - Blocks: `ItemBlock`;
  - Tools & Armor: damageable stacks (`ItemStack.isItemStackDamageable()`) or
    OreDictionary `tool`/`armor` names;
  - Food: `ItemFood`;
  - Plants & Wood: seeds, seed food and reeds (`ItemSeeds`, `ItemSeedFood`,
    `ItemReed`), saplings/flowers/double plants/logs, or OreDictionary
    `seed`/`crop` names;
  - Enchanted & Potions: `ItemEnchantedBook`, `ItemPotion` or an enchanted
    stack (`ItemStack.isItemEnchanted()`);
  - Buckets: `ItemBucket` and `ItemBucketMilk`.
  Categories can overlap as in the original rule (a log is both a block and a
  plant; a carrot is food and a plant; an ore block is a block and an ore).
- **Filters** is the funnel button next to the search field (at x = 157,
  y = 16, 14x15). Its window lists every mod with the number of stored entries
  from that mod, an "All mods" row and a "Reset filters" button; the selected
  mod stays listed with 0 when its items are gone. Only the mod filter exists
  in the port; the original craftable/stored chips come with autocrafting and
  the fluids/chemicals chips are left out for now.
- **Search sync with NEI** exists only when Not Enough Items is installed and
  is off by default, as in the original. The optional adapter class is only
  loaded after NEI is detected and only through reflection; it updates NEI's
  search field from the terminal search, debounced 250 ms as in the original.
  Without NEI the button is not drawn and the adapter class is never loaded.
- **More** contains only the settings that make sense in the port: Remember
  search. It remembers the search text for the next opening when on. The
  original craftable, available and jobs buttons are not shown because they
  would do nothing without autocrafting.
- Every button uses the original tooltip lines in English and Portuguese
  (`scc.gui.terminal.bar.*`, `scc.sort.*`, `scc.gui.terminal.category.tip`,
  `scc.gui.terminal.filter.*`, `scc.gui.terminal.remember.tip`,
  `scc.jeisync.tip`, pin hints and `scc.settings.on/off`), including the
  right-click pin hint of the original rail.

## Choices kept on the client

Sort mode, category, mod filter, NEI sync, Remember search, the remembered
search text and the pinned rail entries are stored for the player in the
client config folder at `config/scc_unofficial-client.properties`. Changing the
search text only marks the remembered text dirty; the file is written on a
button/filter choice or when the screen closes, never at each key press. A
broken or unknown value falls back to the default instead of failing.

## Search field and redraw cost

- The field accepts Ctrl+V (sanitised single-line paste), Ctrl+A (select all;
  typing, pasting, Backspace and Ctrl+Backspace replace the selection) and
  Ctrl+Backspace (delete the previous word). Right-click clears the field.
  Typing goes straight into the field without clicking it first, and E still
  types into the search instead of closing the screen.
- Filtering and sorting run only when the list or a criterion changes. The
  view model caches the result, so drawing frames and hovering items do not
  filter or sort again; the old per-frame linear hover lookup is gone too.
  A test covers 20,000 entries and the cached view.

## Drawing and OpenGL

Counts drawn over item icons, popup windows (category, filters, More, menus and
their item icons) and tooltips all run with `GL11.GL_DEPTH_TEST` disabled. The
overlays save and restore the OpenGL attribute state with `glPushAttrib` /
`glPopAttrib`, and the count pass restores the depth state it found.
`TerminalBlockRenderer.renderWorldBlock` never calls `Tessellator.startDrawing`;
only `renderInventoryBlock` starts a tessellator of its own.

## Deliberate differences

- **Window state**: fixed 194 x 228 window (9 x 6 grid, player inventory under
  the grid), matching the original default size. The original can be resized
  and remembers the size; the port does not.
- **Title**: the window title is the original `Network Terminal`
  (`Terminal de Rede` in pt_BR) even though the block item is still called
  Storage Terminal.
- **Empty texts**: original texts are used (`No network found.`,
  `Nothing matches this search.`, `Nothing stored yet.`,
  `Nothing matches the filters (%s).`, `Nothing under %s. Pick another category
  on the left.`). The port adds the dark plate and border behind them because
  the task named the plate for both empty search/storage and no network; 1.7.3
  only used the plate for the empty storage/search state.
- **Player inventory heading**: 1.7.3 does not draw an "Inventory" heading over
  the player slots (its overridden label renderer only draws the title); the
  port also does not draw one.
- **Networking**: 1.7.3 syncs a full NBT compound and a delta with display
  stacks. The port encodes item keys itself, sends a compressed full list on
  open, deltas (added, changed, removed) afterwards, and a full compressed list
  again when the client notices a base-version gap or requests a resync.
- **Unencodable entries**: an item whose data cannot be encoded (for example a
  string over 64 KB) is left out of both full lists and deltas, and logged once
  per item key instead of failing the whole list every tick.
- **Search field**: the port keeps the 4987970 behaviour where typing goes
  straight into the search box without clicking it first, and right-clicking
  the field clears it. 1.7.3 starts with the search unfocused unless configured
  otherwise. Remember search is a port setting backed by the client config.
- **Number display**: the original `shortNumber` (truncating K/M/B, no
  decimals), grouped comma counts in the tooltip and stack breakdown are used
  in the screen. The older `ItemCountText` formatter and its tests from commit
  4987970 were kept untouched.
- **Tooltip**: the item's normal 1.7.10 tooltip is shown, followed by the
  original `Stored: N  (stacks x size + rest)` line and two compact
  take/move hints. 1.7.3's pin, blocked, locate, order and stock-chart lines
  are absent with those systems.
- **Cache of unencodable keys**: the server remembers keys that failed once, so
  they are skipped without retrying; the client simply never receives them.
