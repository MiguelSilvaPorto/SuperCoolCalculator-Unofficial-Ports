# Terminal differences from Super Cool Calculator 1.7.3

This is the list of what the unofficial 1.7.10 terminal does differently from the
original 1.7.3 terminal. Everything the port could take over (colours, frame,
wells, slot background, raised buttons, scroll bar, title, count size and place,
tooltip count and stack breakdown, sort modes, category rules, category menu,
rail buttons, mod filter window and texts, opening fade, moving frame light,
empty-state stars, tooltip colours, button/open/close/item sounds, resize grip,
window size formulas, pinned items row, search history, window dragging/pinning,
title shrink, block shape and textures, recipe) comes from 1.7.3. Nothing from
2.0.0 or later was used.

## Not present in the 1.7.3 reference files

- The reference 1.7.3 jar has **no `textures/gui/network.png`**. Its screens are
  drawn procedurally by `client/screen/SccGui.java` with rectangles, gradients
  and text. The port does the same, so no GUI texture was copied. The six block
  textures `terminal_front`, `terminal_back`, `terminal_side_l`, `terminal_side_r`,
  `terminal_top` and `terminal_bottom` were copied. The five interface sounds
  `terminal_open.ogg`, `terminal_close.ogg`, `ui_click.ogg`, `item_stored.ogg`
  and `item_taken.ogg` were copied.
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
- Wireless terminal, the radio/More entries for Keep in inventory, magnet,
  controller and middle-click picking, wall terminal, storage monitor, security
  terminal, network tool, recently ordered row, hidden items, black hole and
  SCC settings screen. The generic GUI-scale grip now lives in `SccContainerScreen`
  (with Ctrl + grip on the terminal for its own scale); other windows are not
  wired to it yet because they are not in this port.
- Search syntax the original has but the port never implemented (`#tag`, `&id`,
  `$tooltip`, `-exclude`, `|`). The search tooltip lists the syntax the port
  understands plus the history line.
- Storage Warnings / asleep area markers, the original item-family/recent-order
  rows and job/order pins of the pinned row (only manual item pins exist here).

## Rail of buttons

The rail uses the original 14x14 chassis tabs at x = -13 from the window at
GUI scale 2 (default window 194x228), step 15. In default order:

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
  starts in More; its pinned state is remembered too. More holds Remember
  search, Windows fade in and All SCC sounds; pinned entries that do not fit
  above the window's bottom edge move into More and carry the original accent
  overflow mark and unpin hint.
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
  y = 16, 14x15 in the default layout; it moves with the column count). Its
  window lists every mod with the number of stored entries from that mod, an
  "All mods" row and a "Reset filters" button; the selected mod stays listed
  with 0 when its items are gone. Only the mod filter exists in the port; the
  original craftable/stored chips come with autocrafting and the
  fluids/chemicals chips are left out for now.
- **Search sync with NEI** exists only when Not Enough Items is installed and
  is off by default, as in the original. The optional adapter class is only
  loaded after NEI is detected and only through reflection; it updates NEI's
  search field from the terminal search, debounced 250 ms as in the original.
  Without NEI the button is not drawn and the adapter class is never loaded.
- **More** contains only the settings that make sense in the port: Remember
  search, Windows fade in, All SCC sounds. The original craftable, available
  and jobs buttons are not shown because they would do nothing without
  autocrafting.
- Every button uses the original tooltip lines in English and Portuguese
  (`scc.gui.terminal.bar.*`, `scc.sort.*`, `scc.gui.terminal.category.tip`,
  `scc.gui.terminal.filter.*`, `scc.gui.terminal.remember.tip`,
  `scc.jeisync.tip`, pin hints and `scc.settings.on/off`), including the
  right-click pin hint of the original rail.
- The rail receives its own opening fade/sweep band (`TerminalBar.fadeBounds()`
  through `SccContainerScreen.railFadeBounds()`), as requested for the rail of
  buttons.

## Opening fade and frame light (`WindowFade`, `StarFx`)

Both are now in `client/WindowFade.java` and `client/StarFx.java`, with the exact
1.7.3 numbers:

- **Fade**: 160 ms, 8 horizontal bands from the top, squared curve, band
  threshold `band / 16`, maximum alpha 235 over the window's `BG` RGB
  (`0x0E1219`), drawn only when elapsed >= 0.
- **Sweep**: starts 80 ms after opening and lasts 420 ms; width
  `max(12, width / 4)`; travels from `x - width` to `x + width`; colour is the
  accent `0x5FC9F8`; alpha peak 230, fading left to right and over time; two
  rows high with the second row at one third alpha.
- **Frame light under the title** (`StarFx.frame`): speed 1.2 pixels per 50 ms
  time unit (24 px/s), 20 pixel wide triangular glow, white `0.55` peak glow,
  accent line `0.45` at y + 15, 5 px corners `0.6` accent. `SccGui.frame` now
  delegates to `StarFx.frame`.
- **Empty state (`StarFx.emptyState`)**: empty-storage state with glow radius +6 at 0.35,
  six orbiting stars (even arms at full radius, odd
  arms at 0.62 radius, vertical squash 0.72, angular speed 0.01 per time unit),
  faint connecting pixels at 0.28 alpha, twinkling white stars, a central
  3 px star, and the wrapped text in `SccGui.MUTED`. Used behind the full grid
  plate when storage is empty and the grid is at least 90 px high; filter,
  category and search empty messages keep the original plate-wrapped text.
- **Setting**: client property `windowFade` in
  `config/scc_unofficial-client.properties` (default true) and the More rail
  switch "Windows fade in" / "Janelas com fade-in". `sounds` (default true) and
  its More switch control all interface sounds.
- The fade is drawn on the window and on the rail after tooltips/popups, in
  the original order.

## Search field

- Opens **without focus**, with the dark `lightInset` border and the grey
  `HINT_TEXT` hint when empty; the accent outline and blinking caret appear
  only after a click or when typing starts. The hint disappears when focused
  even if the text is empty, as in 1.7.3 `SearchBox.renderInto`.
- Selection uses the original `SEARCH_SEL` (`#3C6BD0`) background and
  `SEARCH_SEL_TEXT` (white) selection text. The text itself is `LIGHT_TEXT`.
- Keys follow 1.7.3:
  - E closes the window while the field has no focus; with focus E types `e`.
  - Escape closes popups first, then unfocuses a focused field, then closes the
    window when unfocused.
  - Typing any printable key while unfocused focuses the field and starts the
    search; Backspace/Delete/Ctrl+V/Ctrl+A/Ctrl+Backspace also focus it.
  - Ctrl+V (sanitised single-line paste), Ctrl+A (select all; typing, pasting,
    Backspace and Ctrl+Backspace replace the selection) and Ctrl+Backspace
    (delete the previous word). Right-click clears the field and focuses it.
  - Enter unfocuses a focused field.
- The old 4987970 behaviour of always drawing the accent border and caret and of
  E typing into an unfocused search was replaced. Clicking inside the text moves
  the cursor to the end (there is no character-precise click cursor yet).
- Search history follows 1.7.3 `SearchBox`: up/down (`KEY_UP`/`KEY_DOWN` in
  1.7.10) walk up to 20 stored searches while focused, remembering the current
  text first; down returns to the typed text; the same value is skipped when
  browsing starts. Typing waits 1500 ms before remembering; blur (Return,
  Escape, clicking outside) remembers at once; closing remembers too. Entries
  are trimmed, newest first, without doubles, and persisted in the client
  config. The search tooltip includes `search.tip8`.

## Pinned items row

- Shift + right-click a grid item (empty cursor) pins it to the top row; doing
  it again unpins it. Right-click a pinned slot with an empty cursor unpins it
  (with or without Shift). Pinned items are stored client-side like original
  `PinStore` (persisted in `config/scc_unofficial-client.properties`), max 18,
  new pins appended at the end and the oldest dropped when full.
- The row shows the last `cols` pins in stored order (as `PinRow.rebuildView`
  does); the storage grid then starts one row lower (`listRows = max(1, rows-1)`),
  and the row stays visible even when an item's stock is 0 (dimmed icon, count
  `0` shown; a single stack hides `1` as in the original grid).
- Clicks on a pinned slot work like the list: left click takes a stack, right
  click takes half, Shift+left moves to the inventory; with a cursor stack left
  inserts all and right inserts one; the click goes through the same server
  validated `TerminalClickMessage`. The tooltip is the original manual-pin tip:
  item name, `In storage: N`, take hint and `Right click unpins it`; grid item
  tooltips carry `Shift + right click pins it to the top row` / `... unpins it`.

## Window dragging, pin and saved position

- The header can be dragged in 7 px steps/snap to the centre, left/right edge
  and clamped to the screen (including the 13 px rail gutter). The top-right
  13x13 `pin_big` glyph toggles pinned state (Accent when pinned, text on hover,
  muted only while hovering the header), with hover wash and the original
  `scc.gui.window.pin/unpin` tooltip. Right-click the header resets the saved
  position and pin. The chrome uses the original `ROW_HOVER` drag wash and
  `ROW_ALT` header hover wash.
- The offset from the centred position is saved per window key in the client
  config on drag release / pin / reset and restored on open. `applySavedWindowPosition`
  uses the original centre + offset then clamps to the current screen, so the
  window stays on screen after a resize or GUI scale change. Slots, the rail,
  filter button, grid hit tests and tooltips all read `guiLeft/guiTop` and move
  with it. The shared base now draws the generic GUI-scale grip and the
  `scc.gui.window.size` tooltip for every later window; the terminal overrides it
  with its own rows/columns grip and uses Ctrl + grip for the scale.

## Title

- `SccContainerScreen.drawTitle` now shrinks the title font down to 0.7 when it
  is wider than `imageWidth - titleLabelX*2` (reserving the frame badge width),
  and only falls back to `...` when still too wide at 0.7, as 1.7.3 does.

## Resize grip and window size

- The lower-right grip is the original 3-dot triangle of 2x2 px dots (`GRIP = 6`,
  dots at offsets `(4,4)`, `(4,1)`, `(1,4)`), drawn in `BORDER` and turned into
  `ACCENT` on hover or while dragging. Hovering shows
  `scc.gui.terminal.resize.tip`.
- Drag changes the terminal window's columns and rows in 18 px steps instead of
  moving the player inventory:
  - columns 9 to 18, rows 3 to 18 (clamped further by the current GUI screen
    size with `TerminalLayout.maxColumnsForScreen/maxRowsForScreen`);
  - preview outline and `cols x rows` label while dragging;
  - left-click on the grip begins resize; release applies it with the click
    sound.
- Formulas are the 1.7.3 `TerminalScreen`/`TerminalMenu` formulas:
  `width = 8 + cols*18 + 24`, `height = 228 + (rows-6)*18`,
  `inventoryX = 8 + (cols-9)*18/2`,
  `playerMainY = 146 + (rows-6)*18`, `playerHotbarY = playerMainY + 58`,
  grid at `(8,32)`, scroll bar at `8 + cols*18 + 2`, search field
  `cols*18 - 14`, filter at `cols*18 - 5`. Player inventory stays centred
  under the grid and all 36 player slots are re-laid out, not recreated.
- The layout is stored server-side in the player's persisted NBT
  (`scc_unofficial_terminal_cols`, `scc_unofficial_terminal_rows`), validated on
  the server, sent to the client with `TerminalLayoutSyncMessage` on opening and
  echoed after `TerminalLayoutMessage` resizes. The default remains the original
  9 columns x 6 rows, 194x228 window. A server layout sync updates the client
  container slots and recentres the window without resetting the opening fade.

## Feedback added or restored

- **Hover effects**: grid hover uses the original `GRID_HOVER` rectangle over
  the slot face; rail tabs lighten on hover, selected tabs get the original wash;
  More/Category/Filter rows get `ROW_HOVER`; raised buttons (including the
  funnel) use `BTN_HOVER_TOP/BOT`, selected variants and `ACCENT` edge; the
  resize grip uses accent dots; categories, filters and menus highlight their
  rows. The shared `SccButton` in the base class also implements the original
  pulsing `alert` colour.
- **Amount-change flashes**: a client `TerminalFlashes` records every count
  change from a synced full list or delta. For 700 ms it fades linearly from
  1 to 0 (strength 0.85, the original storage monitor's `countFlash.note(...,
  700L)` constants): the slot gets a white `0.35 * 0.85 * fade` overlay and a
  count (>1) is blended from `COUNT_TEXT` toward `FLASH_TO` (white). The first
  full list after opening does not flash anything.
- **Tooltips (`SccTooltipColors`)**: `SccGui.tooltip` now draws the tooltip
  background and border with the exact 1.7.3 event colours:
  background `#F4141A24` -> `#F40B0F16`, border `#C05FC9F8` -> `#8033405A`
  (`SccTooltipColors.BG_TOP/BG_BOTTOM/BORDER_TOP/BORDER_BOTTOM`). Lines wrap to
  the original 200 px limit, stay inside the screen and draw with shadow; the
  base class overrides `drawHoveringText` so vanilla slot tooltips in SCC
  windows use the same colours. Depth testing is disabled while tooltips draw.
- **Sounds**: copied `ui_click.ogg`, `terminal_open.ogg`, `terminal_close.ogg`,
  `item_stored.ogg` and `item_taken.ogg` from 1.7.3 with the original
  subtitles. Rail and shared `SccButton` clicks play `ui_click` (volume 0.7,
  pitch 1.0); opening the terminal plays `terminal_open` once (0.55, 1.0);
  closing plays `terminal_close` (0.5, 1.0). The server sends
  `scc_unofficial:item_taken` / `item_stored` (0.5, 1.0) to the player when a
  click takes from or stores into the network, throttled to at most once per
  5 ticks per player (shared between both sounds). The `sounds` client property
  switches all SCC sounds off, including server-sent ones via `SccSoundGate`.

## Draw call comparison

Rows are in the order the original `SccContainerScreen` and
`NetworkTerminalScreen` render a terminal: chrome, rail, search, listing,
empty state and store/take tooltips. "Same" means the same drawing primitive
with the same colours/design; "Different" has a reason; "Missing" names the
system that does not exist in the port yet.

| # | Original 1.7.3 call | Port call | Status | Why |
|---|---|---|---|---|
| 1 | `SccContainerScreen.drawTitle`: title in `ACCENT`, shrinks font down to 0.7 when too wide, reserves frame badge width | `SccContainerScreen.drawTitle` -> `TerminalLayout.titleScale/titleTrimWidth` | Same | Shrinks to 0.7 with the original translate/scale baseline, reserves badge width and only appends `...` when still too wide at 0.7. |
| 2 | `SccContainerScreen.renderBackground`: `StarFx.frame(left, top, width, height, frameRgb)` | `SccContainerScreen.drawWindowChrome` -> `StarFx.frame` | Same | Exact 24 px/s light, 20 px glow, 0.45 line, 0.6 corners; `SccGui.frame` delegates to `StarFx.frame`. |
| 3 | `SccContainerScreen.renderBackground`: `StarFx.badge(frameBadge())` | `SccContainerScreen.drawWindowChrome` -> `StarFx.badge` | Missing (hook present) | Terminal has no tier/badge; `frameBadge()` returns null for the terminal and the base hook is ready for future windows. |
| 4 | `SccContainerScreen.renderBackground`: `SccGui.rail` 22 px panel + `SccButton.renderAll(rail)` when `hasRail()` | `SccContainerScreen.drawWindowChrome`: `SccGui.panel` + `SccButton.renderAll(railButtons)` | Same (base) | Port base offers the generic rail panel/buttons for Storage Connector and controller; the terminal uses its own `TerminalBar` exactly like the original terminal, which did not enable the base rail. |
| 5 | `WindowFade.render(window)` 160 ms 8 bands + 420 ms sweep after 80 ms | `SccContainerScreen.drawOpeningFade` -> `WindowFade.render` | Same | Exact constants, curve, accents and order after tooltips; controlled by `windowFade`. |
| 6 | `WindowFade.render(rail)` for base rail | `SccContainerScreen.drawOpeningFade` -> `WindowFade.render` using `TerminalBar.fadeBounds()` | Different (added by task) | Original terminal bar sat outside `railHeight()`, so it did not fade; task asks for the rail of buttons too, so the terminal rail gets its own fade band. |
| 7 | `SccGui.rail` / `TerminalBar` rail tabs: 14x14 chassis at x -13, step 15, `tab(selected, hover)`, `GLYPH`/`GLYPH_ON`/`GLYPH_OFF`, glyph/name | `TerminalBar.render` -> `SccGui.tab` + `SccGui.glyph` | Same | Same geometry, six original tabs, same free craftable/available/jobs slots and glyph colours. Alert pulse exists in `SccButton` but no terminal entry uses it. |
| 8 | `SccContainerScreen.renderChrome`: header hover/drag wash, pin glyph/hover/tooltip | `SccContainerScreen.drawWindowChromeOverlay/drawWindowChromeTooltip/handleWindowChromeClick/dragWindow` | Same | Header wash (`ROW_HOVER`/`ROW_ALT`), 13x13 `pin_big`, hover box, accent/text/muted colours, pin/unpin tooltip, 7 px snap, right-click reset, saved offset clamped after resize/scale; base also supports `leftGutter`. |
| 9 | `SccContainerScreen.renderSizeGrip` generic GUI-scale grip (other windows) | `SccContainerScreen.drawSizeGrip/drawSizeTooltip` (base) and `GuiTerminal` Ctrl + grip scale sizing | Same (base) | Base container windows get the grip and `scc.gui.window.size` tooltip; the terminal uses its own rows/columns grip and reaches the scale sizing with Ctrl. |
| 10 | `TerminalScreen.renderBg`: `SccGui.panel(BG)` full window | `GuiTerminal.drawWindowBackground` -> `SccGui.panel` | Same | Same `BG`, border, inner highlights. |
| 11 | `TerminalScreen.renderBg`: `SccGui.header` 14 px + edge + 48 px accent line | `GuiTerminal.drawWindowBackground` -> `SccGui.header` | Same | Dynamic width; accent line stays 48 px. |
| 12 | `TerminalScreen.renderBg`: storage `well` + `slotGridLight` (`cols` x `rows`) | `GuiTerminal.drawWindowBackground` -> `SccGui.well` + `slotGridLight` | Same | Dynamic columns/rows, same 18 px cell. |
| 13 | `TerminalScreen.renderBg`: player `well` + `slotsAround` 9x3 and 9x1 at `invX(cols)` and `145+shift` | `GuiTerminal.drawWindowBackground` -> `SccGui.well` + `slotsAround` | Same | Uses the original centring and vertical shift formulas; slots re-laid out on resize. |
| 14 | `StarFx.section` line above the player inventory | `GuiTerminal.drawWindowBackground` -> `SccGui.section` | Same | Same accent 0.35/0.7 line at inventoryTop - 9. |
| 15 | `NetworkTerminalScreen.renderGrip`: 3 dots (2x2 px) at lower-right, `BORDER`/`ACCENT`, size preview + `cols x rows` label | `GuiTerminal.drawGrip` -> `SccContainerScreen.renderGripDots/renderSizePreview` | Same | Exact dot geometry, hover/active colouring, preview outline and label; dynamic rows/columns. |
| 16 | `NetworkTerminalScreen.renderCommon`: `search.renderInto`: `lightInset`, accent outline only focused, hint only empty+unfocused, caret only focused+blink, `SEARCH_SEL`/`SEARCH_SEL_TEXT`/`LIGHT_TEXT` | `GuiTerminal.drawGuiContainerForegroundLayer` + `TerminalSearchField` | Same (cursor click left out) | Behaviour restored: unfocused open, dark border, grey hint, focus on click/typing, E closes while unfocused; selection colours match. Click-to-cursor still missing. |
| 17 | `SearchBox.remember`/history up-down and 1500 ms settle | `TerminalSearchField` history (`KEY_UP`/`KEY_DOWN`, 20 entries, 1500 ms, client config) | Same | Up/down walk newest-first, remembers typed text first, skips same entry, trims/no doubles/max 20, remembers on blur/close, persisted immediately. |
| 18 | `renderWorldSearch`: 14x15 beams button, selected/disabled state, tooltip, locate payload | none | Missing | World locate search belongs to the locate/JEI feature outside this port's scope. |
| 19 | `renderFilterButton`: raised 14x15 `SccButton`, funnel glyph, hover/selected edge, tooltip title/summary/tip, gold summary when active | `SccButton` filter in `SccContainerScreen.buttons` + `GuiTerminal.updateFilterButton` | Same | Original `raised` colours, hover/selected variants, accent edge, funnel glyph and the same three tooltip lines; moves with the dynamic column count. |
| 20 | `renderNoNetwork`: centred `MUTED` text after a 500 ms delay, no plate | `GuiTerminal.drawPlateText` centered `MUTED` text on `PLATE_BG`/`BORDER` | Different | Port only draws after the first sync, so it does not need the 500 ms hide delay; keeps the dark plate from the earlier port as documented below. |
| 21 | `SccGui.renderItemGrid`: grid hover `fill(x+1,y+1,x+17,y+17, GRID_HOVER)` | `GuiTerminal.drawWindowBackground` hover rect | Same | Same `GRID_HOVER` rectangle per hovered slot; suppressed while a popup is open. |
| 22 | `SccGui.renderItemGrid` / `ItemBatch.render`: item icons, lighting, GUI depth handling | `GuiTerminal.drawGuiContainerForegroundLayer` item loop with `itemRender.renderItemAndEffectIntoGUI` | Same | Same 16x16 icons at slot + 1, standard GUI lighting and z = 200; port explicitly manages depth around counts/tooltips. |
| 23 | `SccGui.renderItemGrid`: count text `shortNumber`, scale 0.75 capped at 16 px, `COUNT_BG`, `COUNT_TEXT`, only count > 1 | `SccGui.count(font, x, y, shortNumber, true, color)` | Same (+ flash colour) | Exact scale/position/background; color is blended to `FLASH_TO` for 700 ms when the amount changes (added feedback). |
| 24 | `SccGui.renderItemGrid`: `+` craft badge, lock/reserved badge, family strip | none | Missing | Autocrafting, orders, reserved stock and family rows do not exist yet. |
| 25 | `SccGui.renderItemGrid`: source/soul/chemical/fluid icons, badges and amounts | none | Missing | Fluids, chemicals, Ars source and Industrial Foregoing souls are out of scope. |
| 26 | `renderGrid`: empty storage plate + outline + `StarFx.emptyState(..., 6277624)` when grid >= 90 px | `GuiTerminal` full-grid `PLATE_BG` + `BORDER` + `StarFx.emptyState(..., ACCENT & 0xFFFFFF)` | Same | Moving glow, six orbiting stars, links, centre star and wrapped `MUTED` message; 6277624 is the same `0x5FC9F8` accent RGB. |
| 27 | `renderGrid`: search/filter/category empty message wrapped in a plate (`font.split`) | `GuiTerminal.drawPlateText` multi-line plate/text | Same | Wraps with `listFormattedStringToWidth`, centers each line, sizes plate; `MUTED` text, `PLATE_BG`/`BORDER`. |
| 28 | `renderGrid`: search progress pill (`Reading tags...`, `Searching tooltips...`) | none | Missing | Port filtering is synchronous and cached; there is no tag/tooltip scanner. |
| 29 | `renderGrid`: recent orders row (slots, amounts, hover, underline, click) | none | Missing | Recent-orders system is not ported. |
| 30 | `renderGrid`: pinned items row | `TerminalPinRow` + `TerminalPins` in `GuiTerminal` | Same (+ count 0) | Manual pins only (no job/order pins): shift+right in grid, right-click unpin, last `cols` in stored order, max 18, dark slot row, dimmed zero icon with count `0` shown, accent line, original manual-pin tooltip, list-like clicks through the server click path. |
| 31 | `SccGui.verticalScrollbar(x, listY, listRows*18, count, cols, rows, scroll)` | `SccGui.verticalScrollbar(scrollX(), listY(), listRows()*18, ...)` | Same | Same track/thumb/accent widths, min thumb 12 px and scroll fraction; list geometry shrinks by the pin row. |
| 32 | `SccGui.renderItemGrid` returns hovered stack for tooltips | `GuiTerminal.getHoveredEntry` | Same | Cached view index; no per-frame linear lookup (port performance improvement already present). |
| 33 | `renderCommonTooltips`: hole, jobs, order, pin, recent, job-strip, storage-warning, source tooltips | none | Missing | Those systems are outside the port; base tooltip helper is shared. |
| 34 | `renderCommonTooltips`: `overGrip` -> `scc.gui.terminal.resize.tip` | `GuiTerminal.drawOverlay` overGrip -> `drawTooltip` | Same | Same text key, now drawn with the original tooltip colours; suppressed while resizing (preview shown instead). |
| 35 | `TerminalBar.tooltip` + `TerminalBar.renderMenu`: row hover (`ROW_HOVER`), selected wash/bar (`ROW_SELECTED`/`ACCENT`), overflow accent mark, glyph/title/state, footer pin hint, menu tooltip, panel | `TerminalBar.renderMenu` + `GuiTerminal.drawOverlay` `bar.renderMenu`/`bar.menuTooltipLines` | Same (+ overflow restored) | Same colours, row height 14, footer; overflow entries get the accent mark and unpin hint. |
| 36 | `CategoryMenu.render`: 134 px panel/list, row hover/selected, icons, labels, checkmark | `CategoryMenu` via `GuiTerminal.drawOverlay` | Same | Earlier port already followed 1.7.3; tooltips now use `SccTooltipColors`. |
| 37 | `TerminalFilters.render`: 156 px filter window, rows, scroll, selected/hover, reset button | `FilterWindow` via `GuiTerminal.drawOverlay` | Same | Earlier port already followed 1.7.3; original chips for craftable/fluids/chemicals left out. |
| 38 | `SccButton.renderTooltips(worldSearch, filterButton)` | `SccContainerScreen.drawButtonTooltip` | Same for funnel; world missing | Shared `SccButton` tooltip handling; world-search button absent. |
| 39 | Search-area tooltip: `search.tip` + `search.tip1..tip8` (aqua title, gray lines) | `GuiTerminal.searchTooltipLines` + `drawTooltip` | Different | Port lists only the syntax it understands (`tip1`, `tip2`, `tip7`) plus the history line (`tip8`); no tag/id/tooltip/exclude/or lines because those features are absent. Colours same (aqua title, gray lines). |
| 40 | Hovered item tooltip: `itemTooltip` + stored line (gray) + reserved/free/locked lines + pin/blocked/locate/order/why lines + StockChart | `GuiTerminal.itemTooltip` + `drawTooltip` | Different | Port keeps the vanilla item tooltip at line 0, adds `Stored: N (stacks...)`, the two take/move hints and the pin/unpin hint (`scc.gui.pin.tip[.off]`); missing lines belong to absent systems. |
| 41 | Hovered player inventory stack tooltip: `itemTooltip` + reserved/pin/blocked/order lines | `SccContainerScreen.drawHoveringText` via vanilla `GuiContainer` slot tooltip, custom colours | Different | Base override gives the original tooltip colours; extra system lines are absent with the systems. |
| 42 | Tooltip colours via `SccTooltipColors` `RenderTooltipEvent.Color` (`BG_TOP -200009180`, `BG_BOTTOM -200601834`, `BORDER_TOP -1067464200`, `BORDER_BOTTOM -2144124838`) | `SccTooltipColors` constants + `SccGui.tooltip` gradient renderer + base `drawHoveringText` override | Same | Exact ARGB values (`#F4141A24`, `#F40B0F16`, `#C05FC9F8`, `#8033405A`), 200 px wrap, screen clamping, shadow text, depth test off. |
| 43 | Tooltip image (`TooltipComponent`) and broken-tooltip fallback name + dark gray message | Item tooltip plain lines; `try/catch RuntimeException` around `stack.getTooltip` | Different | 1.7.10 has no tooltip image/component pipeline; port catches crashing tooltips and falls back to display name. |
| 44 | `SccButton.clickSound` / `TerminalBar` clicks -> `SccSounds.UI_CLICK` 0.7/1.0, gated by config `sounds` | `SccButton.clickSound` / `SccGui.clickSound` -> `SccSounds.uiClick()` (same resource, extra safety catch) | Same | Copied `ui_click.ogg`, `sounds.json`, subtitles and `sounds` config/More switch; no sound if MC/sound handler absent. |
| 45 | `NetworkTerminalScreen.init` -> `TERMINAL_OPEN` 0.55/1.0 once; `onClose` -> `TERMINAL_CLOSE` 0.5/1.0 | `GuiTerminal.initGui` once + `onGuiClosed` once -> `SccSounds.terminalOpen/terminalClose` | Same | Copied both `.ogg` files and subtitles; guarded so `initGui` layout changes do not replay the open sound. |
| 46 | Server `TerminalMenu`/`TerminalItemPayload`: `ITEM_TAKEN` / `ITEM_STORED` throttled 5 ticks to player | `TerminalClicks.applyWithSound` -> `TerminalSounds.itemTaken/itemStored` + `TerminalSoundThrottle` | Same | Server sends `S29PacketSoundEffect` only to the clicking player at 0.5/1.0, max once per 5 ticks per player shared by both sounds; outcome reported only when items really moved. |
| 47 | `TerminalScreen.renderGrid` count changes: original terminal does not flash counts (only monitor renderers use `FLASH_TO` + `countFlash.note(700)`); `StorageMonitorRenderer` mixes slot/count with `FLASH_TO` at 0.85 strength over 700 ms | `TerminalFlashes` + slot overlay + `count(... blended color)` | Different (added by task) | Added per task: 700 ms decay, 0.85 strength from the original monitor, first list excluded; overlay uses white 0.35 * strength and count blends to white. |
| 48 | Popup/modal veil and drag/drop targets (`MODAL_VEIL`, `SccGui.dropTargets`) | none | Missing | Port uses vanilla `drawDefaultBackground` behind the window and has no drag-and-drop target overlay system. |
| 49 | Category/filter/menu rendering uses `glPushAttrib`/depth off and tooltip z-order | `GuiTerminal.beginOverlay` + `SccGui.tooltip` depth off | Same | Popups and tooltips draw without depth test and restore GL attributes. |

## Choices kept on the client

Sort mode, category, mod filter, NEI sync, Remember search, the remembered
search text, the pinned rail entries, the search history, the pinned storage
items, window positions/pin state, Windows fade in (`windowFade`) and All SCC
sounds (`sounds`) are stored for the player in the client config folder at
`config/scc_unofficial-client.properties`. Changing the search text only marks
the remembered text dirty; history and pins are saved when remembered/toggled,
window position on drag release/pin/reset, and the remembered text on a
button/filter choice or close, never at each key press. A broken or unknown
value falls back to the default instead of failing.

## Search field and redraw cost

- Filtering and sorting run only when the list or a criterion changes. The
  view model caches the result, so drawing frames and hovering items do not
  filter or sort again; the old per-frame linear hover lookup is gone too.
  A test covers 20,000 entries and the cached view.
- Search focus/key state, history timing/recall and the pin list are in
  `TerminalSearchField`/`TerminalPins`, and the resize/slot/window formulas are
  in `TerminalLayout`, so they are unit tested without OpenGL.

## Drawing and OpenGL

Counts drawn over item icons, popup windows (category, filters, More, menus and
their item icons), tooltips and the empty state all run with
`GL11.GL_DEPTH_TEST` disabled where needed. The overlays save and restore the
OpenGL attribute state with `glPushAttrib` / `glPopAttrib`, and the count pass
restores the depth state it found. `SccGui.tooltip` saves/restores enable,
colour and current attributes around its gradient quads.
`TerminalBlockRenderer.renderWorldBlock` never calls
`Tessellator.startDrawing`; only `renderInventoryBlock` starts a tessellator of
its own. The tooltip gradient renderer also uses a dedicated Tessellator and
restores the previous GL state; it is not used by the block renderer.

## Shared window base class

`client/SccContainerScreen` is the base of the terminal and is intended for the
Storage Connector and the controller windows: it owns `StarFx.frame`/badge and
frame RGB, `WindowFade` on window and rail, the 22 px generic rail with
`SccButton` entries and gap support, generic free `SccButton`s, hover/click/
tooltip delegation, `SccGui.tooltip` with `SccTooltipColors`,
`drawHoveringText` override, resize grip dot/preview helpers, title shrink,
header drag/pin/saved position helpers and pin glyph.
`GuiTerminal` implements only the terminal background and uses that base plus
the terminal-specific `TerminalBar` for its own rail.

## Deliberate differences

- **Window state**: the terminal is resizable from 9 to 18 columns and 3 to 18
  rows, includes the original grip, and remembers columns/rows in the player's
  `PlayerPersisted` NBT (default 194 x 228, 9 x 6); its dragged/pinned offset and
  GUI scale are client-side like the original `SccWindows`, saved per window key
  and clamped to the screen after screen or GUI scale changes. The general
  scale grip updates Minecraft's GUI scale while a window is open and restores
  the user's value on close, leaving a world or an error; options.txt is never
  written. Other SCC windows get the shared base header drag/pin/scale helpers
  but are not wired yet.
- **Title**: the window title is the original `Network Terminal`
  (`Terminal de Rede` in pt_BR) even though the block item is still called
  Storage Terminal; it shrinks to 0.7 then ellipses like 1.7.3.
- **Pinned row count**: the manual pinned row shows `0` for an empty item as the
  task asks (the original hides counts `<= 1`); all other pinned row rules follow
  1.7.3 and job/order pins are absent.
- **Empty texts**: original texts are used (`No network found.`,
  `Nothing matches this search.`, `Nothing stored yet.`,
  `Nothing matches the filters (%s).`, `Nothing under %s. Pick another category
  on the left.`). The full storage empty state uses `StarFx.emptyState` moving
  stars; the port adds the dark plate and border behind the no-network text
  because it only draws after the first sync; 1.7.3 used the plate only for
  empty storage/search/filter/category states.
- **Player inventory heading**: 1.7.3 does not draw an "Inventory" heading over
  the player slots (its overridden label renderer only draws the title); the
  port also does not draw one.
- **Networking**: 1.7.3 syncs a full NBT compound and a delta with display
  stacks. The port encodes item keys itself, sends a compressed full list on
  open, deltas (added, changed, removed) afterwards, and a full compressed list
  again when the client notices a base-version gap or requests a resync. Layout
  changes use two small validated messages (`TerminalLayoutMessage` client to
  server, `TerminalLayoutSyncMessage` server to client).
- **Unencodable entries**: an item whose data cannot be encoded (for example a
  string over 64 KB) is left out of both full lists and deltas, and logged once
  per item key instead of failing the whole list every tick.
- **Search field**: opens unfocused with the original hint/border/caret rules
  and E/Escape behaviour; right-click clears and focuses; search history uses
  the original rules; click-to-cursor is still missing.
- **Number display**: the original `shortNumber` (truncating K/M/B, no
  decimals), grouped comma counts in the tooltip and stack breakdown are used
  in the screen. The older `ItemCountText` formatter and its tests from commit
  4987970 were kept untouched.
- **Tooltip**: the item's normal 1.7.10 tooltip is shown, followed by the
  original `Stored: N  (stacks x size + rest)` line, two compact take/move
  hints and the pin/unpin hint. 1.7.3's blocked, locate, order, reserved/free
  and stock-chart lines are absent with those systems; the colours and 200 px
  wrap are the original `SccTooltipColors` ones.
- **Cache of unencodable keys**: the server remembers keys that failed once, so
  they are skipped without retrying; the client simply never receives them.
- **Amount flashes** are a task addition on top of 1.7.3's terminal (the
  constants come from its storage monitor); **rail fade** is a task addition
  (the original faded only the generic base rail).
- **Sound assets**: `ui_click.ogg`, `terminal_open.ogg`, `terminal_close.ogg`,
  `item_stored.ogg` and `item_taken.ogg` are copied; the other 1.7.3 sound
  files are not used because those systems are not wired in the port.
