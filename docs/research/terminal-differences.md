# Terminal differences from Super Cool Calculator 1.7.3

This is the list of what the unofficial 1.7.10 terminal does differently from the
original 1.7.3 terminal. Everything the port could take over (colours, frame,
wells, slot background, raised buttons, scroll bar, title, count size and place,
tooltip count and stack breakdown, sort modes, block shape and textures, recipe)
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
  overlays and craftable/missing entries.
- Category filters, filter menu, hidden items, pin row and recent row.
- Resizable layout (3 to 18 rows, 9 to 18 columns). The port uses the original
  default 9 columns by 6 rows.
- Side rail tabs, "more"/wireless menus, Keep in inventory/magnet, JEI sync,
  search history and Ctrl-drag scale.
- Fluids, Mekanism chemicals, Ars Nouveau source and Industrial Foregoing
  souls, with their icons and badges.
- Wall terminal, wireless terminal, storage monitor, security terminal and
  network tool.
- Search syntax the original has but the port never implemented (`#tag`,
  `&id`, `$tooltip`, `-exclude`, `|`). The search tooltip only lists the syntax
  the port understands.
- Storage Warnings / asleep area markers and the original terminal open/close
  sounds.

## Deliberate differences

- **Window state**: fixed 194 x 228 window (9 x 6 grid, player inventory under
  the grid), matching the original default size. The original can be resized
  and remembers the size; the port does not.
- **Sort control**: original 1.7.3 has five sort modes in a side rail tab:
  Amount, Name, Mod, ID and Recently changed. The port has four in a raised
  button beside the search field (no orders, so no "Recently changed"). The
  button shows the original short labels (`123`, `A-Z`, `Mod`, `ID`) and its
  tooltip shows the full mode name and `Change sorting`.
- **Title**: the window title is the original `Network Terminal`
  (`Terminal de Rede` in pt_BR) even though the block item is still called
  Storage Terminal.
- **Empty texts**: original texts are used (`No network found.`,
  `Nothing matches this search.`, `Nothing stored yet.`). The port adds the
  dark plate and border behind both the empty search/storage message and the no
  network message, because the task named both; 1.7.3 only used the plate for
  the empty storage/search state.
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
  otherwise.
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
