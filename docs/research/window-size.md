# Window size in Super Cool Calculator 1.7.3 and the 1.7.10 port

This is the study of every way a Super Cool Calculator 1.7.3 window changes its size or scale.
It was read from the decompiled source in `fonte-1.7.3/de/scc/calculator/`; nothing was run in
the game for the study. File names below are relative to that folder unless they start with
`versions/1.7.10/`, which is the port. Guesses are marked **GUESS**; everything else is a
statement about the files or methods named next to it.

## 0. Short overview

- There are **two different kinds of "resize"** in 1.7.3:
  1. **Layout size** (pixels of a window): the window sets `imageWidth`/`imageHeight` (container
     screens) or `panelW`/`panelH` (panel screens), or a terminal changes its **columns and rows**
     with the lower-right grip (`NetworkTerminalScreen`, `TerminalScreen`,
     `CraftingTerminalScreen`, `network/TerminalMenu`). The order dialog has its own pixel size
     (`client/screen/OrderDialog`).
  2. **GUI scale**: every window has a lower-right 6x6 grip that changes Minecraft's own GUI scale
     while the window is open (`SccContainerScreen.beginSizing/sizeTo/endSizing` and
     `SccPanelScreen.sccMouseClicked/sccMouseDragged/sccMouseReleased`). It does not change the
     window's own pixel size; it makes everything (slots, text, mouse) bigger or smaller. On the
     terminals this scale grip is reached by holding Ctrl while dragging the grip; the plain grip
     changes rows and columns.
- The scale is remembered **per window key** in `SccConfig.windowGui` (`client/screen/SccWindows`),
  where the key is `getClass().getSimpleName()` by default (`SccContainerScreen.windowKey`,
  `SccPanelScreen.windowKey`). The terminal's columns/rows are remembered **per player** in
  player persistent NBT (`network/TerminalMenu` and `network/CraftingTerminalMenu`).
- The scale is applied from `SccClientEvents.tickWindowScale` on every client tick: if the current
  screen asks for a scale (`wantedGuiScale()`), `SccGuiScale.apply` changes `options.guiScale` and
  resizes; when no SCC screen is open `SccGuiScale.restore` puts the player's own value back.
- `SccWindows.reset` (called by right-clicking a container window's title bar) forgets position,
  pin and saved scale of that one window. The terminal's "Window scale" rail button cycles
  `As set`, `x1` ... `xmax`, `As set`. The order dialog resets its size and place by
  double-clicking its title bar.

## 1. Every window and how it is resized

### 1.1 Container windows — `SccContainerScreen`

Source: `client/screen/SccContainerScreen.java`.

- **Own size.** A subclass sets `imageWidth`/`imageHeight` in its constructor
  (`SccContainerScreen(T, Inventory, Component, int, int)` or field writes). `SccContainerScreen`
  never changes `imageWidth`/`imageHeight` except through the scale preview; the layout size is
  the subclass's. Examples: `StorageConnectorScreen` 176x270, `TransferCalculatorScreen` 176x230,
  `NetworkAntennaScreen` 176x188.
- **What is saved/reset** (`client/screen/SccWindows.java`): `windowPos` map of
  `"x,y"` offsets from the centred position, `windowPinned` list of window keys, `windowGui` map
  of window key -> scale (stored as `Double`). `SccWindows.commit()` calls `SccConfig.save()`
  (`SccConfig.file()` = `config/scc-client.json`). `SccWindows.reset(key)` removes the position,
  removes the scale and unpins the window.
- **Opening/position** (`SccContainerScreen.init`): the window starts centred; if pinned in
  `SccWindows.pinned` its saved offset is added; `clampX`/`clampY` keep it inside the screen
  (the left gutter is `leftGutter()` = 24 when `hasRail()`, else 0, capped by the screen width).
- **Dragging the title bar** (`overHeader`, `sccMouseClicked`, `sccMouseDragged`, `moveTo`): left
  drag moves the window; `snap` snaps it to the centre, left or right edge within 7 px; the offset
  is stored in `SccWindows.windowPos` and the window is pinned. Right-click on the header calls
  `SccWindows.reset(key)` + `SccWindows.commit()` + `rebuildWidgets()`.
- **Pin** (`pinX/pinY/overPin/togglePin`): the 13x13 pin glyph at the top right; left click
  toggles `SccWindows.windowPinned`; tooltip `scc.gui.window.pin`/`scc.gui.window.unpin`.
- **General scale grip** (`SccContainerScreen`, unless `ownGrip()` is true):
  - Geometry: 6x6 px at `guiLeft + imageWidth - 6`, `guiTop + imageHeight - 6`
    (`gripX/gripY/overGrip`); three 2x2 dots (`renderGripDots`).
  - Hover/active: dots are `SccGui.BORDER`, turned to `SccGui.ACCENT` while sizing or while
    hovering the grip when `hoveredSlot == null`; hovering shows the tooltip
    `scc.gui.window.size` = `"Drag to resize  (GUI scale %s of %s)"` with
    `SccGuiScale.current()` and `SccGuiScale.max()` (`renderSizeGrip`).
  - Press: left click on the grip with `hoveredSlot == null` calls `beginSizing(mouseX, mouseY)`;
    it records `sizeFromX/Y`, `sizeFrom = SccGuiScale.current()`, `sizeWant = sizeFrom`.
  - Drag: `sizeTo` computes `sizeWant = clamp(sizeFrom + round(((dx + dy) / 2) / 50))`
    (`sccMouseDragged`). So it is the average of horizontal and vertical movement, **one scale
    step per 50 px**, diagonal up/left shrinks, down/right grows, clamped to 1 .. `SccGuiScale.max()`.
  - While sizing: `renderSizeGrip` draws a one-pixel accent outline the size of the window scaled
    by `sizeWant / current()` and a plate with `"x" + sizeWant` in the lower-right corner
    (`renderSizePreview`); the dots stay accent.
  - Release (`endSizing`): if `sizeWant != SccGuiScale.current()`, plays the click sound and
    calls `SccWindows.guiScale(windowKey(), sizeWant)` + `SccWindows.commit()` (stored as the
    absolute chosen scale; 0 means "As set"). The tick handler applies it next tick.
  - Limits: only the maximum display scale (`SccGuiScale.max()`) and the current screen's
    dimensions; there is no pixel-size change on the window itself.
- **Automatic fit** (`wantedGuiScale` = `SccGuiScale.wanted(SccWindows.guiScale(windowKey()),
  imageWidth, imageHeight)`): see §2. The window's own `imageWidth/imageHeight` decide whether
  the player's scale fits.
- **No general grip on the terminal**: `NetworkTerminalScreen.ownGrip()` returns `true`; the base
  `renderChrome` skips `renderSizeGrip` and `sccMouseClicked` skips the base grip branch. The
  terminal's own grip handles rows/columns and reaches `beginSizing` only when Ctrl is held
  (§1.3).

### 1.2 Panel windows — `SccPanelScreen`

Source: `client/screen/SccPanelScreen.java`; examples `ScannerScreen`, `AnalysisScreen`,
`CalculatorScreen`, `SecurityScreen`, `StarChartScreen`, `LogicEditorScreen` and many others.

- **Own size.** Each subclass sets `panelW`/`panelH` and `left`/`top` in `sccInit()` (or `init()`).
  Some clamp to the screen themselves, e.g. `ScannerScreen.sccInit` fixes 184x168 centred;
  `CalculatorScreen.sccInit` uses `panelW = min(width - 16, 480)`, `panelH = min(height - 16, 320)`;
  `HiddenItemsScreen` uses `min(width - 16, 320)` x `min(height - 16, 260)`;
  `AnalysisScreen` `min(width - 20, 360)` x `min(height - 20, 240)`.
- **General scale grip:** every panel screen has the same 6x6 lower-right grip
  (`gripX/gripY/overGrip`), drawn by `renderSizeGrip` whenever `panelW > 0 && panelH > 0`,
  with the same dots, accent hover, 50 px average-diagonal step, `xN` preview
  (`preview`) and `scc.gui.window.size` tooltip as containers. `sccMouseClicked` starts sizing
  on left click over the grip; `sccMouseDragged` updates; `sccMouseReleased` stores
  `SccWindows.guiScale(windowKey(), sizeWant)` and commits. Panel screens have **no** title-bar
  drag/pin/reset code, so no header reset is available on them.
- **Design size for fit:** `designW()`/`designH()` (default 0): `wantedGuiScale` calls
  `SccGuiScale.wanted(SccWindows.guiScale(windowKey()), designW(), designH())`. Most panels
  leave 0, so only a saved scale or `largeText` changes their scale; `CalculatorScreen` (496x336),
  `SecurityScreen`, `StarChartScreen`, `LogicEditorScreen` override them so the auto-fit can
  lower the scale for a tall panel.
- **Not present / different to container:** panels have no position/pin / right-click reset and no
  `sccExtraAreas` override (the base container has one; panel screens shape their own bounds).

### 1.3 Terminals — `NetworkTerminalScreen`, `TerminalScreen`, `CraftingTerminalScreen`

Sources: `client/screen/NetworkTerminalScreen.java`, `client/screen/TerminalScreen.java`,
`client/screen/CraftingTerminalScreen.java`, `network/TerminalMenu.java`,
`network/CraftingTerminalMenu.java`, `network/TerminalLayoutPayload.java`.

- **Layout size.** `widthOf(cols) = 8 + cols*18 + 24`; window height is `228 + (rows - 6)*18`
  (`TerminalMenu.shift() = (rows - 6)*18`; `TerminalScreen.imageHeight = 228 + shift`);
  player slots: `invX(cols) = 8 + (cols - 9)*18/2`,
  main inventory `y = 146 + shift + ...`, hotbar `146 + shift + 58...`
  (`TerminalMenu` constructor). All formulas use 18 px cells.
- **Own grip (`NetworkTerminalScreen`):**
  - `ownGrip()` returns true, so the base scale grip is replaced by `renderGrip`/`resizable()`.
  - Grip is drawn only when `resizable()`: `maxRows() > minRows()` or `maxCols() > minCols()`.
    Three 2x2 dots at the same lower-right corner (`renderGripDots`), `BORDER` when idle,
    `ACCENT` while resizing or hovering.
  - **Plain drag** (`handleCommonClick`): with no menu open, `hoveredSlot == null`, left click on
    the grip (Ctrl not held) begins rows/columns resizing; `resizing = true`, `resizeFrom`,
    `resizeWant`, `resizeFromCols`, `resizeWantCols`, `resizeX/Y` are recorded.
  - **Hold Ctrl + drag** (`handleCommonClick`): calls `beginSizing` from `SccContainerScreen` and
    changes the GUI scale exactly like §1.1 (step, limits, saved in `windowGui` per window key). In
    the 1.7.3 code the terminal's `renderGrip` only draws rows/columns preview when `resizing` is
    true; while `sizing` is true `ownGrip()` prevents `renderSizeGrip`, so **no scale preview** and
    the common tooltip still shows `scc.gui.terminal.resize.tip` rather than the scale tooltip.
    This is an original omission, noted here as a difference to the port.
  - **Drag step:** `sccMouseDragged`: `deltaRows = round((mouseY - resizeY) / 18.0)`,
    `deltaCols = round((mouseX - resizeX) / 18.0)`;
    `resizeWant = max(minRows, min(fitRows(), resizeFrom + deltaRows))`;
    `resizeWantCols = max(minCols, min(fitCols(), resizeFromCols + deltaCols))`.
  - **Preview:** `renderGrip` draws an outline of
    `imageWidth + (resizeWantCols - cols)*18` x
    `imageHeight + (resizeWant - gridRows)*18` and the label `"cols x rows"`
    (`renderSizePreview`).
  - **Release:** `sccMouseReleased` on left button: `resizing = false`; if changed, click sound,
    `keepForReopen()` and `sendLayout(resizeWant, resizeWantCols)`.
  - **Tooltip:** over the terminal grip, `renderCommonTooltips` shows
    `scc.gui.terminal.resize.tip` (`"Drag to resize: wider for more columns, taller for more rows."`).
  - **Fit limits:** `fitRows = max(minRows, min(maxRows, gridRows + (roomH(guiScale, imageWidth) - imageHeight)/18))`;
    `fitCols = max(minCols, min(maxCols, cols + (roomW(guiScale, imageHeight) - imageWidth - 58 - 14)/18))`.
    `roomH/roomW` divide the display by the smaller of the effective scale and the scale that fits
    the other dimension (`SccGuiScale.roomW/roomH`); the 58 and 14 are the job strip and the left
    rail (`leftGutter() = 72`).
- **Which limits:**
  - `TerminalScreen` (plain terminal): `minCols = 9`, `maxCols = 18`, `minRows = 3`,
    `maxRows = 18`; `gridRows = rows`; `sendLayout` sends `TerminalLayoutPayload(1, rows, cols)`.
  - `CraftingTerminalScreen`: `minCols = 9`, `maxCols = 18`, `rows` from
    `CraftingTerminalMenu` (default 3), allowed layouts
    `LAYOUTS = {2, 3, 4, 5, 6, 8, 10, 12, 14, 16}`, `minRows = 2`, `maxRows = 16`.
  - Base `NetworkTerminalScreen` returns `minRows() = maxRows() = gridRows()` and
    `minCols() = cols()`, so subclasses that do not override are not resizable.
  - Text `scc.guide.terminals.window2` says the plain terminal is "3 to 12 tall", but
    `TerminalScreen.maxRows()` is 18; the code is the authority here, the guide text is stale
    (fact about the two files).
- **Crafting terminal layout button** (`CraftingTerminalScreen.buildExtraEntries`): a
  `TerminalBar` entry id `layout`, glyph `layout`, title `scc.gui.terminal.bar.layout`; action
  walks `LAYOUTS` to the next value and skips to the first value (`2`) if it exceeds `fitRows()`;
  it stores `SccConfig.craftingRows = next` (`SccConfig.save()`) and sends
  `TerminalLayoutPayload(0, next, cols)`; state is the row count and tooltip is
  `scc.gui.crafting_terminal.layout.tip`. `CraftingTerminalScreen.init` also clamps a saved layout
  that does not fit `fitRows()` to the largest `LAYOUTS` value that fits (or 2), and clamps columns
  to `fitCols()`, then sends the layout and keeps search with `keepForReopen()`.
- **Terminal "Window scale" rail button** (`NetworkTerminalScreen.buildTabs`): entry id `scale`,
  glyph `scale`, title `scc.gui.terminal.bar.scale`; action:
  `int cur = SccWindows.guiScale(windowKey()); int next = cur >= SccGuiScale.max() ? 0 : cur + 1;
  SccWindows.guiScale(windowKey(), next); SccWindows.commit(); buildTabs();`; state is
  `scc.gui.terminal.bar.scale.auto` when <= 0 else `"x" + cur`; selected when cur > 0; help
  `scc.gui.terminal.bar.scale.tip`; `keepOpen()`. This cycles stored scale 0 (As set), 1, 2, ...
  up to `max()`, then back to 0.
- **Storage of columns/rows (per player, not per window):**
  - `network/TerminalMenu`: `MIN_ROWS=3`, `MAX_ROWS=18`, `DEFAULT_ROWS=6`, `DEFAULT_COLS=9`,
    `MIN_COLS=9`, `MAX_COLS=18`; keys `scc_terminal_rows`, `scc_terminal_cols`.
  - `TerminalMenu.box(player)` returns the `PlayerPersisted` sub-compound of
    `player.getPersistentData()`; `read` first looks in `PlayerPersisted` and then top-level;
    `write` writes into `PlayerPersisted` and removes the top-level key. `rowsOf`/`colsOf` return
    the stored or 6/9, clamped; `setRows`/`setCols` clamp and write. `CraftingTerminalMenu` uses
    `scc_crafting_rows`/`scc_crafting_cols` with row clamp 2..16 and col clamp 9..18.
  - `TerminalLayoutPayload.handle`: on the server, kind 0 stores `CraftingTerminalMenu.setRows/Cols`
    and reopens the crafting container, kind 1 stores `TerminalMenu.setRows/Cols` and reopens the
    plain container; `reopen` closes the old container and opens the same position/kind again with
    the stored rows and cols (wireless: finds the held terminal; block: refreshes the block entity).
    So the terminal literally closes and reopens at the new size, which is why the guide says
    "let go and the terminal reopens at that size".
  - `CraftingTerminalScreen.sendLayout` additionally stores `SccConfig.craftingRows` in the
    client config before sending; `CraftingTerminalMenu.rowsOf` reads the player's persistent
    value (default 3), not `craftingRows` (which is used by the client layout button).
  - Reset: there is no reset for rows/columns; dragging back to the wanted size is the only way,
    and `SccWindows.reset` only removes `windowPos`, `windowPinned` and `windowGui` (a right click
    on the terminal title bar therefore resets position, pin and GUI scale, **not** rows/columns).
    Text says "As set" for scale and the guide says drag to resize; no row/column default key or
    command exists in the source.
- **Header drag/pin/reset** are inherited from `SccContainerScreen` unchanged; `NetworkTerminalScreen`
  overrides `leftGutter()` to 72 (rail plus job strip) and `sccExtraAreas()` to add order dialog,
  jobs panel and bar menu rectangles for recipe viewers.

### 1.4 Order dialog — `client/screen/OrderDialog.java`

- Not a `Screen`; it is an overlay drawn inside `NetworkTerminalScreen` (so it inherits the
  terminal window's GUI scale, but has its own pixel size and place).
- **Place and size keys:** `SccWindows.offset("order_dialog")` for the place offset from the
  terminal's open centre (`openCenterX/OpenCenterY`), and `"order_dialog.size"` for an extra width
  and a user height: `extraWidth() = max(0, offset("order_dialog.size")[0])`,
  `userHeight() = offset("order_dialog.size")[1] <= 0 ? 0 : min(offset, screenHeight()-8)`.
- `updateWidth()`: `width = max(230, min(230 + extraWidth(), screenWidth() - 8))`;
  `placeOnScreen()`: `x = clamp(openCenterX - 115 + offsetX, 4, screenWidth - 4 - width)`,
  `y = clamp(openCenterY - 78 + offsetY, 4, screenHeight - 4 - height)`.
- **Grip:** 9x9 hit area at `x + width - 9 .. x + width`, `y + height - 9 .. y + height`
  (`overGrip`), three 2x2 dots drawn with `renderGrip`; `renderSizeLabel` shows
  `"cols × rows"` (cost columns / cost row cap) while sizing. Hover tooltip is
  `scc.gui.order.resize.tip` + gray `scc.gui.order.move.tip`.
- **Drag:** left click on the grip sets `sizing`, `sizeFromX/Y`, `sizeFromW/H`; dragging clamps
  width `max(230, screenWidth - 4 - x)` and height `max(1, screenHeight - 4 - y)` and stores
  `order_dialog.size = (width - 230, height <= naturalHeight(3) ? 0 : height)`; dragging the
  header moves the dialog and stores `order_dialog` offset relative to centre.
- **Reset:** double click on the header within 300 ms (`lastHeaderClick`) sets both
  `"order_dialog"` and `"order_dialog.size"` to 0, commits and calls `relayout()`; logs
  "order dialog reset to default place and size". No GUI scale is saved for the dialog itself.
- **Scale:** because the screen is still `NetworkTerminalScreen`, `SccClientEvents.tickWindowScale`
  uses the terminal screen's `wantedGuiScale()`; dragging the dialog grip does **not** change
  GUI scale.

### 1.5 Settings screen and font picker

- `client/SccSettingsScreen.java` extends `Screen` (not `SccPanelScreen`): no resize/move grip.
  `init()` computes `W = min(300, width - 8)` and
  `panelH = min(height - 16, 22 + rows.size()*20 + 40 + 8)`, centres it, clamps scroll
  (`ROW=20`, `HEAD=22`, `FOOT=40`).
- `largeText` row ("Large text (largest window size that fits)") is a boolean toggle in
  `SccConfig.largeText`; when true `SccGuiScale.wanted` returns `fit` when `fit > base()`,
  allowing windows/panels to pick a larger GUI scale than the player's own to fill the screen.
  `windowFade` and `font` are separate rows; `saves` are written by `SccConfig.save()` on close
  (see `SccSettingsScreen.onClose`).
- `client/SccFonts.java`: the chosen font is mapped to one of six font resources indexed by
  `scaleIndex() = clamp(round(window.getGuiScale()), 1, 6) - 1` (`LOCATIONS[fontId][scale-1]`), so
  changing the GUI scale also changes the font texture size and the measured text widths.
  `FontPicker` is a 150 px wide dropdown with 14 px rows; its preview box moves to the left of the
  dropdown or to the right depending on remaining screen width (`pvX`), so long text can wrap
  differently per language.
- `client/screen/SccSettingsScreen` is therefore fixed-width UI; its own scale is the player's
  GUI scale (tickWindowScale only looks at `SccContainerScreen` and `SccPanelScreen`), unless
  `wanted` is inherited by another screen.

### 1.6 Other windows

- `ScannerScreen` is a `SccPanelScreen`: fixed 184x168 panel, centred in `sccInit`, `designW/H`
  default 0; it still gets the panel scale grip from §1.2 (so it can be scaled 1..max even when
  its auto-fit does not lower the scale).
- `CalculatorScreen`/`LogicEditorScreen` etc. are panels with `designW/H` set, so they auto-fit;
  their own `sccInit` also clamps their dimensions to `width/height - margin` as listed above.
- `OrderListScreen`, `RecentOrdersScreen`, `NetworkReportScreen`, `NetCheckScreen`,
  `NetworkToolScreen`, `AnalyzerScreen` and the rest of the panel subclasses follow the same
  `SccPanelScreen` rules (fixed or clamped `panelW/panelH`, panel scale grip, `designW/H` for
  auto-fit where overridden).
- The 1.7.3 `NetworkTerminalScreen` is the only container screen with `ownGrip() = true`; all
  other container screens use the base general grip.

## 2. GUI scale rules — `client/screen/SccGuiScale.java` and `SccClientEvents`

Source: `client/screen/SccGuiScale.java`, `client/SccClientEvents.java` (`tickWindowScale`),
`client/screen/SccContainerScreen.java`, `client/screen/SccPanelScreen.java`.

- **`max()`**: `window.calculateScale(0, isEnforceUnicode())`, at least 1; on 854x480 this is 2,
  on 1920x1080 it is 4 in the 1.7.10 auto-scale sense (the 1.7.3 value comes from
  `Window.calculateScale`).
- **`current()`**: `round(window.getGuiScale())`, at least 1.
- **`clamp(scale)`**: `max(1, min(max(), scale))`.
- **`base()`**: the player's own effective scale; if no temporary scale is active
  (`saved < 0`) it is `current()`; if the saved raw value is 0 (auto) it is `max()`, else
  `clamp(saved)`.
- **`fitting(width, height)`**: if the window has initialised dimensions and positive width/height,
  walk `max()` down to 2 and return the first scale where
  `displayWidth / scale >= width && displayHeight / scale >= height`; else 1. If the window or
  its dimensions are unavailable it returns `max()`.
- **`roomW(configuredScale, height)`**: `displayWidth / min(configured > 0 ? clamp(configured) : base(),
  fitting(1, height))`; `roomH(configuredScale, width)` uses `displayHeight` and `fitting(width, 1)`.
  These are the terminal fit helpers (§1.3).
- **`wanted(configured, width, height)`**:
  - `fit = fitting(width, height)`;
  - if `configured > 0` return `min(configured, fit)`;
  - else if `largeText && fit > base()` return `fit`;
  - else return `fit < base() ? fit : 0`.
  A result of 0 means "leave the player's own scale alone". So a tall window automatically
  lowers the scale when the player's scale is too large, a saved window scale is capped by the
  fit, and `largeText` can raise it to fill the screen.
- **`apply(scale)`**: clamps the requested scale; if it equals `current()` returns false without
  touching anything; on the first change stores the player's raw `options.guiScale` in static
  `saved`; writes the target into `options.guiScale`; `resizeDisplay()`; returns true. `restore()`
  sets `options.guiScale` back to the saved raw value (and does **not** call `resizeDisplay()`),
  clears `saved`, returns whether the value changed. In 1.7.10 the equivalent fields are
  `mc.gameSettings.guiScale` and `mc.resize(mc.displayWidth, mc.displayHeight)`; options are only
  persisted if the game saves options, so a crash/exit with a temporary scale in memory leaves
  options.txt at the player's value (the port deliberately never calls `saveOptions`).
- **When it runs** (`SccClientEvents.tickWindowScale`, called from `clientTick()` in
  `onClientTick(Post)`): on every client tick, if the screen is `SccContainerScreen` or
  `SccPanelScreen` ask `wantedGuiScale()`. If > 0 call `SccGuiScale.apply(wanted)`; otherwise, if
  `SccGuiScale.touched()`, call `restore()`. There is no explicit restore in `onLoggingOut`
  (`SccClientEvents` `LoggingOut` handler clears caches only); the next tick with a non-SCC screen
  or null screen restores. On close `onGuiClosed` is not overridden in 1.7.3 container screens;
  `displayGuiScreen` replaces the screen and the next tick/`wanted` path restores.
- **What happens at small sizes / every scale:**
  - `maxFor/calculateScale` stops increasing when `width/(scale+1) < 320 || height/(scale+1) < 240`;
    at 854x480 max is 2; at 1920x1080 max is 4 (1.7.10 auto may be 4 even though the video
    options only offer raw 0..3; the port treats 0 as auto and allows a stored 4 when the display
    supports it).
  - A window whose size does not fit at `base` gets `wanted = fit` (>= 1). If even scale 1 does
    not fit (e.g. a 444 px-tall terminal on a 360 px-tall display), `fitting` returns 1, `apply`
    clamps at 1 and the window is clipped by the screen; there is no pixel-shrink of the window
    itself in 1.7.3. Clamping position keeps the window inside as far as possible
    (`clampX/Y`), and terminal drag limits use the current screen height/width.
  - `largeText` panels (Calculator 496x336, etc.) can choose a larger scale than the player's own
    when it still fits; `SccPanelScreen` with `designW/H = 0` gives `fitting(0,0)=max()`;
    `wanted` then only returns a value when `largeText` is on and `max() > base()`, or when a
    saved `windowGui` is > 0 (then `min(configured, max())`).
  - Every GUI scale changes `guiLeft/guiTop`, `width/height`, mouse scaling and the slot hover
    rectangles because the screen is re-initialised by the game resize; see §3.

## 3. What moves along and what is remembered

- **Container slots:** all slot positions in `Container` are window-relative
  (`slot.xDisplayPosition/yDisplayPosition`); `GuiContainer` draws them at
  `guiLeft + x`/`guiTop + y` and `isMouseOverSlot` compares against the same. When the GUI scale
  changes, `resizeDisplay()` re-initialises the screen (`GuiContainer.init` recomputes
  `guiLeft/guiTop` from the new scaled width/height); terminal rows/columns rebuild the menu slots
  on the server in `TerminalLayoutPayload.reopen` and update them in the screen's row/column
  formulas.
- **Side rail and widgets:** `SccContainerScreen` rail buttons are positioned from `guiLeft/guiTop`
  every `init()`/`rebuildWidgets`; the terminal rail is rebuilt in `buildTabs()` from `guiLeft`,
  `guiTop`, `stripY()` and the window bottom. Search field, filter button, scrollbar and grid
  all use `cols()/rows()`/`imageWidth/imageHeight` and `guiLeft/guiTop`, not cached pixel
  coordinates. The player inventory is re-centred under the grid by `invX(cols)` and shifted by
  `shift = (rows-6)*18`.
- **Text and buttons:** labels use font width (`font.width`, `SccGui.clipped`, `SccGui.fitted`,
  tooltip wrapping to 200 px or half the screen), so both languages and every scale/language
  combination fit automatically; no translated label has a hard-coded pixel width in these
  screens. `SccFonts` selects a font texture per GUI scale (§1.5), so the same language measures
  differently at scale 1..6. In the port the vanilla `FontRenderer` is used and the same
  `fontRendererObj.getStringWidth`/`listFormattedStringToWidth` paths apply.
- **Recipe viewers (1.7.3 JEI/EMI):** `SccContainerScreen implements ViewerAreas.Extra`;
  `sccExtraAreas()` returns the rail rectangle (`railLeft, topPos, 22, railHeight`), tier/popup
  areas, and `NetworkTerminalScreen.sccExtraAreas()` adds the order dialog (and tree 320x218),
  the full screen while the jobs panel is open and `TerminalBar.menuArea()`. `ViewerRects.toScreen`
  maps them through `sccScale/screenX/screenY`. JEI's `SccGuiAreas.getGuiExtraAreas` returns these
  areas and `SccScreenBounds`/EMI (`EmiIntegration.insideWindow`, `SccEmiPlugin`) use
  `ViewerRects.terminalBounds` so the recipe list does not cover the custom window and EMI does
  not take item hovers from it. There is no JEI/EMI dependency in the 1.7.10 port; its optional
  NEI bridge uses `INEIGuiHandler.hideItemPanelSlot` (and `GridOverlapScanner` rescans every NEI
  tick), hiding every NEI panel slot rectangle that intersects the SCC window or its rail, and
  returns `showNEI = false` from `modifyVisiblity` when `TerminalLayout.overlapsNeiRightPanel/
  overlapsNeiLeftPanel` says the window or rail covers NEI's right item panel or left bookmark
  panel (the panel widths and positions are computed with the same formulas NEI 2.x uses from the
  screen and `gui.xSize`).
- **Search text / scroll / held item across `init`:** in 1.7.3 `NetworkTerminalScreen.init()` creates
  a new `SearchBox` from `this.query`? It does `this.search = new SearchBox(...); setValue(this.query)`
  and resets focus; scroll is a field, and the item on the cursor is in the player's inventory
  (`inventory.getItemStack`). `CraftingTerminalScreen` keeps query/scroll across its layout
  reopen with `keepForReopen()`. So text and scroll survive, while focus/selection are recreated
  on scale changes; the port keeps the `TerminalSearchField` instance and updates in place so
  focus also survives native `initGui` re-entry.
- **Window position/scale persistence per window and per player:** see §1.1–1.4: position, pin
  and GUI scale are per **window key** in the client config; terminal columns/rows are per
  **player** in player NBT; order dialog place/size are keys in `windowPos`; settings/font are
  global client config; nothing is tied to the world (except that player NBT lives in the
  world's player data). `windowPinned`/`windowPos`/`windowGui` are included in
  `AnalysisManager` config key lists so `SccConfig` loads/saves them.
- **Commands/config:** no `/scc` command changes a window size or resets windows. `/scc
  reloadconfig` reloads `config/scc-server.json` (server settings), not the client JSON.
  Window changes call `SccConfig.save()` directly (`SccWindows.commit()`, `SccConfig.save()` in
  layout/buttons). The client config file is `config/scc-client.json` (`SccConfig.file()`).

## 4. Comparison: 1.7.3 original, 1.7.10 port, missing/different

The "port" column is the state after this task. Earlier port text in
`docs/research/terminal-differences.md` said the generic grip was missing; this task adds it.

| Area | 1.7.3 original | 1.7.10 port | Missing / different |
|---|---|---|---|
| General scale grip in container windows | `SccContainerScreen` 6x6 lower-right grip, average diagonal / 50 px, clamp 1..`max`, accent on hover/sizing, `xN` outline preview, `scc.gui.window.size` tooltip | Same in `SccContainerScreen` (`beginSizing/sizeTo/endSizing/drawSizeGrip/drawSizeTooltip`) for any subclass with `ownGrip() == false`; `GuiTerminal` overrides `ownGrip()` and draws its own rows/columns grip | Implemented; panel screens not ported (only one container screen exists yet) |
| Scale saved per window | `SccConfig.windowGui` (`SccWindows.guiScale`), keyed `windowKey()`, removed by `reset` | `TerminalPreferences` `windowGui` map in `config/scc_unofficial-client.properties`, keyed `windowKey()`; `resetWindow` removes it | Same semantics, different storage format and not shared with other windows yet (map is ready) |
| Automatic fit | `wanted` lowers to `fitting` if window does not fit; `largeText` may raise to fit; `tickWindowScale` every tick | `SccGuiScale` pure rules plus `SccWindowEvents` client tick; restores after close, disconnect, world unload, screen change and tick without SCC window; never calls `saveOptions` | `largeText` toggle/settings screen is not in the 1.7.10 port; auto-fit and unicode parity are implemented |
| GUI scale apply/restore | `SccGuiScale.apply` writes `options.guiScale` + `resizeDisplay`; `restore` writes back without resize; tick restores when no SCC screen | `SccGuiScale.apply` writes `gameSettings.guiScale` + `mc.resize`; `restore` writes raw value without resize; `SccWindowEvents` restores on `onGuiClosed`, `GuiOpenEvent`, disconnect, world unload and tick; catches resize failure and restores before rethrow | Port is stricter about leaving a world and crashes; options.txt is never written by the port |
| Terminal rows/columns | `NetworkTerminalScreen` own grip, 18 px steps, 9..18 columns, 3..18 rows (plain), 2..16 in `LAYOUTS` (crafting), fit limits from `roomH/roomW`, outline + `cols x rows`, `scc.gui.terminal.resize.tip` | Same in `GuiTerminal`/`TerminalLayout`/`ContainerTerminal`; `TerminalLayout.resizedRows/resizedColumns` use current screen; fit limits use `maxRowsForScreen/maxColumnsForScreen`; player slots re-laid out; server clamps and persists | Port reserves only its 13 px rail (no 58 px job strip), so width fit is slightly more generous; original guide says 3..12 rows but code allows 18; original Ctrl+grip has no scale preview/tooltip, port adds both |
| Terminal columns/rows storage | Per player in `PlayerPersisted` compound, keys `scc_terminal_rows/cols` (crafting has its own keys); fallback top-level read; writes remove top-level; reopen via `TerminalLayoutPayload` | `TerminalPlayerData` writes nested `PlayerPersisted` keys `scc_unofficial_terminal_cols/rows`, migrates old top-level keys, clamps; `ContainerTerminal` reads it and resends layout on open and every 100 ticks; client `ClientProxy` runs list/delta/layout callbacks on the main thread | Port keeps old port keys; adds periodic layout resend and main-thread scheduling to fix lost/racey sync; no `/scc` reset command in either |
| Terminal "Window scale" button | `NetworkTerminalScreen.buildTabs` entry `scale`, cycles 0..max, state As set/`xN`, tip | `GuiTerminal.buildTabs` entry `scale` with original glyph `scale` and texts; cycles `SccGuiScale.nextStoredScale`; `SccGui` has the original `scale` glyph | Implemented; `tools`/user config pinning uses existing `TerminalBar` |
| Terminal Ctrl + grip scale | `handleCommonClick` starts `beginSizing`; original doesn't draw scale preview on terminal and tooltip stays resize tip | `GuiTerminal.mouseClicked` Ctrl branch starts `beginSizing`; `drawGrip` shows the general `xN` preview, and Ctrl hover shows `scc.gui.window.size` | Port improves original omission |
| Reset to default | Right-click container header resets position + pin + GUI scale (`SccWindows.reset`); order dialog double-click header resets position/size; bar scale cycles to As set; no reset for rows/cols or panel screens | Right-click header in `SccContainerScreen.resetWindow` clears position, pin and `windowGui`; tick restores scale; bar `scale` entry cycles to As set; terminal rows/cols still no reset (drag back or right-click header does not clear them) | Same as original except no panel/order-dialog screens yet; port has no dedicated terminal rows/cols reset (same as original) |
| Position drag/pin/snap | header drag, pin glyph, 7 px snap, saved per window key, right-click header reset | already in earlier port commit (`SccContainerScreen`/`TerminalClientConfig`), unchanged; reset now also clears `windowGui` | Same |
| Order dialog | own pixel size and place in `windowPos` keys `order_dialog`/`order_dialog.size`; own grip, `cols × rows` label, tooltip, double-click header reset | not present in 1.7.10 port (only terminal exists) | Missing with the order feature |
| Panel windows | `SccPanelScreen` fixed/clamped size, panel grip scale, `designW/H` auto fit, no header reset; many screens | not present in 1.7.10 port (only terminal GUI exists) | Missing with their features |
| Settings screen, `largeText`, font picker | 300 px wide settings screen, `largeText` toggle affects auto-fit, six font sizes per GUI scale in `SccFonts`, `FontPicker` | no settings screen / `largeText` / custom fonts in 1.7.10 port | Missing; `SccGuiScale` has hooks for `largeText` semantics in pure form (`wantedFor` 6-arg, no config flag) and uses vanilla font |
| Text width / languages | all labels measured with `font.width`; pt_BR strings longer; SccGui tooltip wraps to 200 px; scale/terminal texts in `en_us.json`/`pt_br.json` | same font-width paths in `SccTooltipColors/SccGui`, `TerminalBar`, `GuiTerminal`; new keys `scc.gui.window.size`, `scc.gui.terminal.bar.scale`, `.auto`, `.tip` in both en_US and pt_BR (`assets/scc_window/lang/` due to reserved main lang folder); `WindowSizeLangTest` checks keys/placeholders | Font textures per scale and the `largeText` translation are not in the port; main lang folder untouched because another task reserved it |
| NEI / recipe viewer space | 1.7.3 integrates JEI/EMI through `ViewerAreas`/`ViewerRects`/`sccExtraAreas`/`SccScreenBounds`; recipe panels avoid the window and its rail/order/popups | optional NEI bridge `NeiWindowGap/NeiWindowGapAdapter`: registers `INEIGuiHandler`; `hideItemPanelSlot` returns true for rectangles intersecting window/rail; `modifyVisiblity` hides NEI when the window covers either panel from NEI's own layout formulas; outside clicks pass to NEI, `GuiTerminal` consumes its own clicks before super, so NEI cannot take the grip; no NEI dependency when absent | JEI/EMI integration absent in 1.7.10 port; NEI visual hiding tested only by geometry tests and not yet in game |
| Small game window / all scales | auto-fit lowers to fitting scale; if even scale 1 doesn't fit, clipped; `clampX/Y` keeps position inside; terminal drag fit uses current screen; guides say 3..12 rows but code 18 | `SccGuiScale` pure rules cover 854x480 and 1920x1080 at raw 1..4/auto + unicode parity; `TerminalLayout.resizedRows/Columns` clamp to screen; `SccWindowEvents` applies every tick; no runtime shrink below window dimensions | Same clipping at scale 1 for oversized windows; not run in real game in this task |
| `initGui` re-entry | `init()` reruns on resize; search text restored from field, scroll field, carried item in inventory; focus reset | port `SccContainerScreen.initGui` keeps `openedAt`; `GuiTerminal.initGui` blurs only on first open; search field, scrollRow, pins and carried item stay; scale apply via resize re-enters initGui without losing them | Port preserves focus too; no runtime test in game yet |
| Item light / hover alignment | original draws chrome after items and tooltips with light off; hover uses slot positions | `SccContainerScreen.drawScreen` disables item light after `super.drawScreen`; grip preview/tooltip in overlay; `slotUnderMouse` scans `inventorySlots` positions instead of a vanilla dev-name field; `GuiTerminal` grid hit tests use `guiLeft/guiTop` and container slots | Port computes hover slot from actual slot positions; no reflection on vanilla field names |

## 5. 1.7.10-specific notes (port)

- 1.7.10 `Minecraft.resize` calls `currentScreen.setWorldAndResolution` -> `initGui`; the port
  keeps the scale state outside screens (`SccGuiScale.saved`) and `SccWindowEvents` drives
  `SccGuiScale.apply`/`restore` on `TickEvent.ClientTickEvent` END, `GuiOpenEvent`,
  `ClientDisconnectionFromServerEvent` and `WorldEvent.Unload`, plus `onGuiClosed` in
  `SccContainerScreen`. This is the 1.7.10 replacement for 1.7.3 `SccClientEvents.tickWindowScale`
  and `GuiScreen.close`/world-change handling.
- Vanilla fields are accessed by compiled direct references, not by reflection with development
  names; `SccGuiScale` reads `mc.gameSettings.guiScale`, `mc.displayWidth/Height`, `mc.resize`,
  `mc.func_152349_b()` (unicode font parity), and `slotUnderMouse` walks the real slot list
  instead of using a private `GuiContainer` field. The only reflection is for optional NEI API
  classes (`NeiWindowGapAdapter`), after checking `Loader.isModLoaded("NotEnoughItems")`.
- `SccGuiScale.effectiveFor` mirrors 1.7.10 `ScaledResolution` including its odd-scale parity
  rule for unicode fonts; `maxFor/fittingFor/wantedFor` pure functions mirror tests and the
  cables branch's simplified API and add the configured-scale and room helpers so this one class
  can replace the `SccGuiScale` on `1.7.10/cables` (same static method names `maxFor`,
  `fittingFor`, `wantedFor`, `max`, `current`, `clamp`, `base`, `fitting`, `wanted`, `apply`,
  `restore`, `touched`, `roomW`, `roomH`, plus the port's extras). That branch was not changed.
- 1.7.10 language files in `assets/scc_unofficial/lang` were reserved by another task during
  this work; the new keys are in `assets/scc_window/lang/{en_US,pt_BR}.lang`. 1.7.10
  `Locale.loadLocaleDataFiles` loads `lang/<locale>.lang` from every resource domain, so both
  files are active without touching the reserved folder.
