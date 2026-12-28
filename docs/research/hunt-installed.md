# Installed-version defect hunt

Static review of `versions/1.7.10` in this worktree. No build or game was run. All findings are
proven by reading. The two known faults named in the task (channel-name length and
`PartProtection.canBreak`) are not counted; `PartProtection.canPlace` has the same pattern but its
only caller passes a null player.

## 1. High: number-key click destroys a stack in Destructor and Breaking Calculator tool slots

`parts/DestructorMenu.java:50,131-138` and `breaking/BreakingCalculatorMenu.java:133-143` add a
slot with `getSlotStackLimit() == 1`, while `TileEntityDestructor.java:100-106,402-406,420-422` and
`TileEntityBreakingCalculator.java:260-270,295-302` accept any stack and clamp the stored copy to
1. 1.7.10 `Container.slotClick` mode 2 writes the whole hotbar stack into an empty slot, ignoring
the slot limit (the bug already guarded in `tools/ContainerEnergizingSocket.java:112-126`).
Sequence: put 64 cobblestone in a hotbar slot, open either machine, hover its empty tool slot and
press that number key. The hotbar slot is cleared, the setter keeps one item and the other 63
vanish; `BreakingCalculatorMenu.java:76-84` clamps identically on the client. Repair: add the
`ContainerEnergizingSocket.slotClick` guard (split one item or reject the click) to both menus.
Test: build each menu with a 64-stack in the hotbar, call `slotClick(0, hotbarButton, 2, player)`,
and assert hotbar plus tool slot still total 64; today 63 are lost.

## 2. High: Requester window never receives stock/status updates

`parts/TileEntityRequester.updateEntity` (`TileEntityRequester.java:300-367`) changes `row.have`,
`row.state` and failure fields with only `markDirty()` (lines 306, 320, 325, 336, 345).
`markSync()` (`:231-235`) is what sends the `S35PacketUpdateTileEntity` description packet that
builds the client tile read by `parts/client/GuiRequester.java:256-296,428-437`. Sequence: set a
Requester row to iron ingots; the action syncs `low/0`. Put iron ingots into the network. The
20-tick server pass sets `have = 64, state = ok` with only `markDirty()`, so the open window keeps
showing `0` and `low` (and stale failure text) until a setting changes and calls `markSync()`.
Repair: call `markSync()` for these changes (or once after the loop when anything changed). Test:
fake world capturing `markBlockForUpdate`; set a row item and stock, run `updateEntity()`, assert
new `have/state` reaches the description packet.

## 3. Medium: Manual and Stellar Pocket share the default G key

`guide/client/GuideKeys.java:20` and `tools/ToolsClientKeys.java:19` both bind `Keyboard.KEY_G`.
Both tick handlers poll the raw key (`guide/client/GuideClientEvents.java:51-67`,
`tools/client/ToolsClientEvents.java:21-40`): Guide opens the manual when no screen is open;
Pocket calls `GuiPocketWheel.open()` (`GuiPocketWheel.java:63-79`). Sequence: press G in the
world. Whichever `ClientTickEvent` listener runs first opens its screen immediately; the other
sees `currentScreen != null` and does nothing (without a pocket, Pocket only sends "no pocket"
chat and Guide opens). With the manual listener first the pocket key never opens the pocket; in
the opposite order the manual key never opens the manual. Repair: give `POCKET` another default
key (for example KEY_P) or one dispatcher. Test: assert the two default key codes differ; today
the assertion fails.

## 4. Medium: large-NBT client-to-server messages exceed the 1.7.10 32767-byte wire limit

`terminal/network/TerminalClickMessage.java:80-96` writes the target item's full NBT with no size
check (its `fromBytes` at 48-74 has no cap), as do `order/OrderRequestMessage.java:76-88`,
`order/OrderPlanRequestMessage.java:86-101`, `terminal/network/CraftingTransferMessage.java:52-58`
and `transfer/TransferActionMessage.java:94-102`. The caps that exist are wrong:
`order/OrderLimits.java:9` and `terminal/fluid/TerminalFluidClickMessage.java:15` use 32768.
In 1.7.10 `C17PacketCustomPayload` rejects a client-to-server payload >= 32767 bytes, and FML
adds a one-byte discriminator, so the message may be at most 32765 bytes. Sequence: the terminal
lists an item with a large compressed NBT (for example a full storage block or backpack); click
or order it. The message includes the full tag; the Netty write calls `toC17Packet()`, which
throws `IllegalArgumentException("Payload may not be larger than 32k")`; the click is not applied
and the connection can close. Repair: measure encoded size before sending, skip with a chat
message when over 32765, and lower both constants to 32765. Test: encode a target stack with NBT
beyond 32765 bytes; assert the sender refuses it or emits at most 32765 bytes.

## 5. Medium: Calculator Monitor report handler trusts client coordinates

`terminal/network/MonitorReportRequestHandler.java:24-35` passes packet x/y/z/side straight to
`MonitorActions.reportCalculator` (`terminal/MonitorActions.java:214-253`) without an open
monitor window or reach check; the message validates only `side`
(`MonitorReportRequestMessage.java:44-54`). Sequence: send coordinates of any loaded Calculator
Monitor in the dimension; the server walks its wall cache, builds the network view, parses the
saved report and sends it in chat. Repeated packets repeat main-thread network scans and chat at
no distance cost. Repair: require `player.openContainer instanceof ContainerCalculatorMonitor`
matching the coordinates (or an 8-block reach check) plus a small per-player rate limit. Test:
a distant fake player requests a loaded monitor and expects no chat/network scan; today it gets
the report.

## Areas checked, no new defect proven

- Terminal/storage/fluid clicks, crafting grid and recipe transfer, vault drain, item/fluid
  conservation paths: bounds, open-container checks and leftover handling read sound.
- Orders, planner, processing and transfer calculators: codecs validate lengths/trailing bytes;
  processing windows poll sync; no item/energy loss beyond the packet-size issue above.
- Gear, modules, pocket, brush, scanner, socket and projectiles: state/velocity/ability sync and
  item consumption read sound; PlasmaSickle/StarArrow motion is sent by the entity tracker.
- Sky harvester/quarry, distributor, controller and forge windows: server changes mark block
  updates or use progress-bar/custom sync; unused `ControllerConfig` settings were already reported.
- Remaining packet classes: client-to-server simpleimpl handlers run on the queued main thread,
  read/write order matches, and malformed packets only disconnect their sender.
