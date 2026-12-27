# Monitors (Super Cool Calculator 1.7.3)

Read-only study for the 1.7.10 port. Original sources are in the supplied 1.7.3 tree
(`src/de/scc/calculator/`); the 1.7.3 mod is a 1.21.1/NeoForge mod, so the port maps block
states, components, capabilities and `ItemStack` counts to 1.7.10 blocks, metadata, tile
entities, `IInventory`/`ItemStack` and Forge fluids. Nothing from 2.0.0 or newer is used.

## Storage Monitor

- `StorageMonitorBlockEntity.java`: one watched item (`watch`, encoded `StackKey`), one watched
  fluid (`watchFluid`) or an energy/source/soul display mode (`watchFe`, `watchSource`,
  `watchSoul`). Count/reserved/rate are saved in `watchCount`, `watchRes`, `watchRate`,
  `watchRateOk`; display depth in `display3d`. Fluid mode is simply a non-empty fluid string
  (items and fluids are mutually exclusive; setting one clears the other).
- Sampling (`serverTick`): every 20 ticks (energy every 10) while watched; count from the live
  network. A 60-sample ring of deltas gives `rate` per minute; `rateReady` becomes true after
  the ring wraps once. A change is synced only when `count`, `reserved` or `rate` changed.
  `countFlash` (700 ms, 0.85 strength) and `Glide` (2.5 per second ease toward a target) are
  the changing-number animations.
- Interactions (`StorageMonitorBlock.java`, `StorageMonitorBlockEntity.java`,
  `SccEvents.onLeftClickMonitor`):
  - right-click with item: store the held stack; sneak stores every matching stack in the
    inventory; an empty panel adopts the first stored item; a different item replaces the watch
    unless sneaking (sneak + different item does nothing);
  - right-click with fluid container: pour it into the network and watch that fluid; with an
    empty container in fluid mode fill it from the network;
  - right-click empty hand: hand out 1 item (or fill a bucket from storage in fluid mode);
  - sneak + right-click empty hand: clear the watch;
  - left-click (not sneaking, not creative): hand out a full stack (or fill a bucket) and cancel
    the block hit; sneak + left-click breaks the panel normally.
  - Energy/source/soul right-click modes need the original energy/capability and mod hooks.
- `StorageMonitorRenderer.java`: screen plane `FACE = 0.503`, logical unit `0.015625` (64
  pixels per block), background rect inset 7 px, item scale `0.46` (lift `0.002` flat, depth
  `0.001` flat), count at y=44 scale 0.7, rate at y=53 scale 0.4, text fit scale shrinks to 0.7x
  over 48 logical pixels, idle art 8x8 (`MonitorScreen.IDLE_ART[0]`), fluid icon 0.38 square
  with the fluid tint, fluid amount `fluidAmount()` (mB / B / K B / M B).
- Gestures in 1.7.3 are single right-click, sneak + right-click and left-click. There is no
  double-click gesture on monitors; the terminal's "shift + double-click" inventory shortcut is
  a window gesture and is not part of the monitor.

## Walls

- `MonitorWalls.java`: monitors of the same kind, same facing, same plane and adjacent along the
  screen's right/up axes join into one screen. Flood fill is capped at 320 cells; the connected
  set is greedily packed into rectangles up to 8x8. `right(facing)` is west for up/down/north,
  south for west, east for south, north for east; `up(facing)` is south for up, north for down,
  otherwise up. Link bits are up=1, right=2, down=4, left=8. The top-left cell of a rectangle is
  its master; non-masters skip drawing and clicks act on the master.
- Wall settings (`wallSettings`/`applyWallSettings`) carry only the watch/fluid/display3d (or
  slot/display3d for calculator monitors). `reconcile` runs every 10 ticks on the master:
  newest change wins when wall keys match, otherwise the most common settings win. The wall
  key/stamp are saved in NBT (`wallStamp`, `wallKey`).

## Calculator Monitor

- `CalculatorMonitorBlock.java`/`BlockEntity.java`: `calculator_monitor`; right-click opens the
  window, sneak + right-click cycles a pinned job slot 1..9 (0 = auto) through
  `MonitorSlotGesture`. Every 20 ticks it samples all calculators on the network (processing,
  calculation crafter, transfer, breaking, gooey and transformation calculators in the original)
  and records busy/seen and `idleSince` over a 60-sample window; the report text line format is
  `block|tier|status|load|busySlots|capacity|machine|x,y,z`, with `!void` notices. Report updates
  are throttled to every 5 samples (or first/empty). `Job` info on the face comes from running
  craft jobs; `slot > 0` pins job N, `0` shares jobs in reading order.
- `CalculatorMonitorRenderer.java`: same face/scale/lift/text constants as the storage monitor,
  item scale `0.42`; idle art `IDLE_ART[1]`; `#slot` at (10, 9); progress bar 44x2 at (10, 53)
  with sheen (2700 ms) and stuck pulse (1500 ms); text `done / total` at y=43, status line y=49.
- `CalculatorMonitorScreen.java`: window 230x250, header 14, list area starts y=30 with 18-row
  rows, 9 visible rows, scroll, summary line at y=18, empty state `"No calculator on the network."`,
  network report button top right, and notices at the bottom. Row icon 16x16, name, status dot,
  load glass bar 36x9 and percent; tooltip shows status, load, slots, tier and location.

## Port mapping and differences (1.7.10)

- Monitors stay in the `terminal` package. A `MonitorKind` distinguishes storage, crafting and
  calculator; standalone panels are `BlockMonitor` + `TileEntityMonitor`; panels on a cable stay
  in `TileEntityCable`'s six-side `TerminalPanelState` array. New calculator-monitor parts use
  the same plate/neck boxes and textures as the original.
- Screens are drawn as TESRs on top of the block ISBRH model: the same face offset, logical
  pixel scale, background, item, fluid, flash and idle art; GL matrix/attrib state (lighting,
  depth, blend, texture binding) is saved and restored around every draw. Shared drawing helpers
  live in `terminal/client/MonitorDraw.java` so the Crafting Monitor work can reuse them.
- Server sync uses a small custom packet (`MonitorSyncMessage`) sent only to players within 32
  blocks in the same loaded world; a display snapshot is compared by value and sent at most once
  every 5 ticks (4/s), only after a visible change. A dirty state with nobody in range is kept
  and sent when someone arrives. No chunk is loaded to look for viewers.
- 1.7.10 has no network-wide energy/source/soul API in this port. The Storage Monitor therefore
  implements item + fluid modes and the drawer/container gestures; the energy/source/soul
  display modes are omitted rather than shown without data. Reserved counts are kept in the
  state/format but are zero until the order engine reserves stock.
- 1.7.10 orders execute without persistent server `CraftJob` objects, so the Calculator Monitor
  lists the network's Transfer Calculators with a 60-sample busy/load history and idle face;
  the report, slot pinning gesture, window, tooltips, empty state and wall support are
  implemented. Notices for voiding/chemicals are not produced because this port has neither
  source.
