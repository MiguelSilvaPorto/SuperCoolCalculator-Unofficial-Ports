# Stellar Pocket, Portable Scanner, Design Brush and Energizing Socket (SCC 1.7.3 study and 1.7.10 port)

This document records the study of the four features from Super Cool Calculator 1.7.3
(MIT, XxRonaldxX) and how they are reproduced in the 1.7.10/GTNH 2.9.3 port. No code, asset,
text or sound from a version newer than 1.7.3 was used. The original files read for this study are:

- `gear/StellarPocket.java`, `gear/StellarPocketItem.java`, `gear/PocketMenu.java`
- `client/gear/PocketScreen.java`, `client/gear/PocketWheelScreen.java`
- `network/PortableScannerItem.java`, `network/ScannerContents.java`,
  `network/ScannerRefreshPayload.java`, `network/ScannerViewPayload.java`
- `network/DesignBrushItem.java`, `network/DesignBrushPayload.java`,
  `client/DesignBrushScreen.java`, `client/SccDesigns.java`
- `compat/powah/EnergizingSocketBlock.java`, `compat/powah/EnergizingSocketBlockEntity.java`,
  `compat/powah/EnergizingSocketMenu.java`, `compat/powah/PowahRods.java`,
  `compat/powah/PowahSocket.java`
- `client/powah/EnergizingSocketScreen.java`, `client/powah/EnergizingSocketRenderer.java`
- `compat/SccInfoPages.java`, `x/assets/scc/lang/en_us.json`, `pt_br.json`
- `x/data/scc/recipe/{stellar_pocket,stellar_pocket_upgrade_18,stellar_pocket_upgrade_27,portable_scanner,design_brush,energizing_socket}.json`
- `x/data/scc/tags/item/stellar_pocket_{allowed,denied}.json`
- `x/assets/scc/models/item/{design_brush,portable_scanner}.json` and the matching item/block textures.

The port lives in the `scc_tools` `@Mod` package
(`io.github.miguelsilvaporto.sccport.tools`), so the shared `SccPort` registration and its window
ids stay untouched. It depends on `after:scc_unofficial;after:scc_parts;after:scc_terminals;after:scc_forge`,
reuses the port's existing storage, codecs, design, GUI and energy APIs and keeps all optional mod
access behind guarded helpers.

## 1. Stellar Pocket

### Original behaviour and numbers

- Item: `stellar_pocket`, stack size 1, fire resistant, rarity uncommon. Default NBT/data
  component `pocket_slots` = 9, valid range 1..27, `ROW = 9`, `MAX_SLOTS = 27`.
- Contents are item stacks stored in the pocket item itself (1.21 `ItemContainerContents`), never in
  a block entity or a detached inventory. `contents()` returns a 9/18/27 list; `used()` counts
  non-empty stacks.
- `fits(stack)`: false for empty, another Stellar Pocket, items in
  `scc:stellar_pocket_denied`, or items with non-empty container/bundle contents. Items in
  `scc:stellar_pocket_allowed` are accepted; all other stacks (tools, weapons, gadgets, Stellar Gear,
  blocks, armour, food) are accepted by the original's actual code. The guide/tooltip text says
  "tools, weapons, gadgets and Stellar Gear only", which contradicts the code; the port follows the
  code and documents this discrepancy.
- Tags in 1.7.3: `scc:stellar_pocket_allowed` contains `functionalstorage:linking_tool`,
  `functionalstorage:configuration_tool`, `scc_mobs:stellar_bestiary` (all optional);
  `scc:stellar_pocket_denied` is empty.
- Keybind `key.scc.pocket` defaults to **G**; category `key.categories.scc`.
- `find(player)`: searches Curios belt/charm first, then offhand, then main inventory slots other
  than the selected one, then the main hand. `stillHas(player, pocket)` checks stack identity in
  inventory/Curios, so removing or replacing the stack closes the paper-doll menu.
- Wheel/actions:
  - `PocketWheelScreen`: `INNER = 30`, `OUTER = 72`, `DEAD_ZONE = 24` (`24^2 = 576`), outer hit
    radius `102^2 = 10404`, item circle radius **51**, 9 wedges/page, `TAP_MS = 250`, open button
    at `centerY + 72 + 14`, hint at `centerY - 72 - 20`. Wedge angles
    `i * 360 / count ± half`. Empty wedges draw the slot number `1..9`. Page text `page + 1 / pages`
    at `buttonY - 12`. Hovered item name or yellow `putaway` text when centre fits the hand; grey
    `empty` text when `used == 0`; otherwise `hint.click` when sticky or `hint.hold`.
  - Opening a wheel with no pocket shows grey `scc.pocket.none`; key release logic: release before
    250 ms with hovered tool takes it; if aiming at a block and pocket has tools, picks best tool;
    otherwise if main hand fits, puts it away; if released after 250 ms and no click, the wheel
    becomes sticky; pressing the key again closes, putting away a fitting hand. Clicking centre puts
    away a fitting hand; clicking open button opens the paper-doll menu; scrolling cycles pages;
    keys `1..9` take the corresponding visible tool.
  - Actions: `TAKE = 0`, `PUT_AWAY = 1`, `OPEN = 2`, `BEST_TOOL = 3`.
- `take(player, pocket, slot)`:
  1. invalid/empty slot → nothing.
  2. Empty main hand → contents[slot] = empty.
  3. Main hand is not the pocket and fits → contents[slot] = hand (swap).
  4. Otherwise: find a free main-inventory slot excluding the selected slot; if none, message
     `scc.pocket.invfull` (red) and abort. Move the hand there, clear contents[slot].
  5. Write contents, put the taken stack in the selected hand slot; play
     `SoundEvents.ARMOR_EQUIP_LEATHER` at player, volume **0.6**, pitch **1.3**.
- `putAway(player, pocket)`:
  - only when main hand is non-empty and is not the pocket itself;
  - rejects with `scc.pocket.nofit` (name) when `!fits(hand)`;
  - picks first empty pocket slot; full → `scc.pocket.full` (red);
  - writes contents, clears selected hand slot; leather sound volume **0.6**, pitch **0.9**.
- `bestTool(player, pocket)`: server ray trace range **5** blocks (`blockInteractionRange`), result
  `MISS`/air or hardness `< 0` falls back; otherwise scores every pocket stack and the main hand
  (the pocket itself scores as empty). Picks strictly better than hand with tolerance **1e-6**;
  if a pocket stack wins, takes it and shows gold `scc.pocket.best` (block name, tool name);
  otherwise `tapFallback`: if hand non-empty, not pocket, and fits, puts the hand away; if a block
  was aimed at and no better tool was found, shows gray `scc.pocket.nobetter` (block name).
  - `toolScore`: harvest bonus **+1,000,000** when the block does not require correct tool or the
    stack can harvest it; for ore blocks (`c:ores` in 1.21): `+10,000 * Fortune` and
    `-100,000` when Silk Touch is present; speed = `getDestroySpeed` (1.0 for empty hand), and if
    speed > 1 and Efficiency level > 0, add `level * level + 1`; score = bonus + speed.
- Paper-doll menu (`PocketMenu` / `PocketScreen`):
  - Window width **178**; top padding **18**, gap **14**, pocket rows of 9; player inventory starts
    at `invY(n) = 18 + ((n + 8) / 9) * 18 + 14`; height `invY(n) + 58 + 18 + 8` (player 3 rows +
    hotbar + bottom padding).
  - Pocket slots `x = 8 + (i % 9) * 18`, `y = 18 + (i / 9) * 18`; player slots `x = 8 + col * 18`,
    rows at `invY + 18 * row`; hotbar at `invY + 58`.
  - The inventory slot holding the pocket is locked (cannot be picked up or inserted into).
  - Closing or removing the pocket closes the menu. Empty pocket slot tooltip:
    `scc.pocket.slot` ("Tools, weapons, gadgets and Stellar Gear only").
- Item tooltip: `scc.pocket.tip.slots` (used / size), up to 6 names prefixed ` - `, then
  `scc.pocket.tip.more` (remaining count), keybind hint `scc.pocket.tip.key`, and if size < 27 the
  upgrade hint `scc.pocket.tip.upgrade`.
- Recipes:
  - `stellar_pocket`: shaped `LSL / LHL / LLL`; `L` = leather (7), `S` = `scc:stellar_steel_ingot`,
    `H` = `scc:star_shard`; output 1.
  - Upgrades are `minecraft:smithing_transform`:
    - 9 → 18: template `scc:star_shard`, base pocket with slots 9, addition
      `scc:stellar_steel_ingot`, result pocket slots 18.
    - 18 → 27: same with base slots 18 → result slots 27.
  - Smithing templates are not consumed; the base pocket is transformed (NBT/contents preserved)
    and one Stellar Steel Ingot is consumed.
- Original texts (`en_us.json`): `item.scc.stellar_pocket`, `key.scc.pocket`,
  `scc.pocket.best/empty/full/hint.click/hint.hold/invfull/nobetter/nofit/none/open/putaway/slot`,
  `scc.pocket.tip.key/more/slots/upgrade`, `scc.jei.stellar_pocket`. Portuguese texts are in
  `pt_br.json`.

### 1.7.10 / GTNH adaptation

- NBT: slot count at `PocketSlots` (byte/int, clamped 1..27), contents in `PocketItems`
  (list of `Slot` + standard item NBT). Reads/writes always go straight to the pocket ItemStack;
  there is no detached inventory cache, so two simultaneous windows, logout and death cannot
  duplicate or lose stacks.
- No Curios in GTNH 2.9.3 and no native offhand API: the port uses optional **Backhand 1.8.18**
  (`xonin.backhand.api.core.BackhandUtils`) only when present for offhand search/stillHas/painting;
  all access is reflective/guarded so the mod works without Backhand. Otherwise the pocket is found
  in main inventory in the original order (other slots before selected slot).
- No item tags in 1.7.10: allowed/denied lists are empty-equivalent; `fits` rejects pockets and
  stacks whose NBT contains a non-empty inventory/container list (`Items`/`Inventory`), plus empty
  and denied policy set. Normal blocks/armour/food fit exactly like the 1.7.3 code.
- No Smithing Table in 1.7.10: the existing **Star Anvil** is the smithing substitute. Slot 0 takes
  the pocket, slot 1 takes **Star Shard** or **Stellar Steel Ingot**. The other material must be in
  the player's main inventory (creative skips its requirement) — one Stellar Steel Ingot is consumed
  and the Star Shard is retained as the reusable template; the pocket keeps its contents and gets
  18 then 27 slots. Star Anvil NEI pages show all three ingredients.
- Sounds: `ARMOR_EQUIP_LEATHER` does not exist in 1.7.10; the port plays the vanilla horse leather
  sound at the player, same volume and pitches (0.6 / 1.3 take, 0.6 / 0.9 put away).
- Best tool: ray trace range **5**; uses `World.rayTraceBlocks` from eye height for both client
  wheel target and server action. Harvest bonus uses `ForgeHooks.canToolHarvestBlock` /
  `Block.getHarvestTool` / `ItemStack.canHarvestBlock`; Fortune and Silk Touch are read from vanilla
  enchantment IDs 33..35; ore check uses `BlockOre` plus the port's existing ore helper; efficiency
  `level*level+1`; tie tolerance `1e-6`; speed `ItemStack.getItem().getDigSpeed` with block/meta.
  `toolScore` is pure and tested.
- Messages: 1.7.10 has no action-bar API (`S02PacketChat` boolean is ignored by vanilla 1.7.10
  clients), so feedback uses the translated chat message keys. The keys and wording are preserved
  and the substitution is documented in the reviewer checklist.
- Creative order: `stellar_pocket` is placed after `star_shield` and before the modules, matching
  the original registration order (item after Star Shard/pocket gear).
- Texts adapted: `scc.pocket.none` no longer mentions Curios; `scc.pocket.tip.key` uses the
  keybind's display name; `scc.pocket.tip.upgrade` points to the Star Anvil.
- Reused port parts: `GearDesign`, `GearInventory.giveToMain` patterns, `SccContainerScreen`,
  `SccGui`, `SccButton`, `ForgeContainerTransfer`, `ForgeMaterials`, `ServerSounds`, `NetworkBlocks`,
  `NeiRecipePages`/`NeiRecipeAdapter`, `SccTab`.
- Deliberate differences: no Curios; no offhand in base 1.7.10; paper-doll menu closes on death as
  well as pocket removal; no fire-resistant flag (1.7.10 has no such item flag); Star Anvil instead
  of Smithing Table; chat instead of action bar.

## 2. Portable Scanner

### Original behaviour and numbers

- Item: `portable_scanner`, stack size 1. Tooltip `scc.tip.portable_scanner`.
- Right-click a block: reads the block/block entity at the clicked position and side:
  - if it is an SCC storage connector/network block, collects the network view's items and all
    connector fluids; found = true;
  - else reads block item capability (side first, then unsided); found = true if handler present;
  - else reads block fluid capability (side first, then unsided); found = true if handler present;
  - item counts summed per stack key; fluids summed per fluid key; items sorted by count descending;
    capped at **2000** item entries (keys longer than 3900 chars skipped); block title = block name;
    found false when neither a storage network nor an item/fluid handler exists.
- The item use sends a view payload directly (`open = true`); if not found, action-bar message
  `scc.msg.scanner.nothing` ("This block has no inventory or tank to scan").
- Network payloads:
  - client → server refresh: `(pos, side, face)`, sent every **20 ticks**; server validates the
    player/world/block and sends a new view if still found;
  - server → client view: position, side, face, `open`, title, item keys/counts, fluid ids/amounts.
  - Client opens `ScannerScreen` when `open` is true; while a scanner for the same position/side is
    open it updates in place.
- `ScannerScreen` layout (original `sccInit`):
  - panel **184 × 168**, centred;
  - title left `left + 8`, `top + 6`, accent, clipped to leave room for coordinates; coordinates
    `"x y z"` right aligned at `left + 184 - 8`, `top + 6`, muted;
  - search box at `left + 8`, `top + 17`, **162 × 15**, hint `scc.gui.terminal.search` (the
    original uses the Terminal `SearchBox`; placeholder `scc.gui.scanner.search` is also present in
    the port langs); right click clears; field starts unfocused; Escape clears focus first, then
    closes; inventory key closes; `isPauseScreen` false;
  - summary at `gridX = left + 8`, `top + 36`: `scc.gui.scanner.summary` with
    `kinds`, `totalItems` (grouped number formatting);
  - grid **9 columns × 6 rows**, cell **18** (162×108) at `left + 8`, `top + 48`; scrollbar at
    `gridX + 162 + 1`, `top + 48`, height 108;
  - left tabs **14 × 14**, gap **2**, x = `left - 13`, starting at `top + 48`: sort button (glyph
    `sort`, cycles sort mode, skips RECENT, persisted) and remember-search button (glyph `pin`,
    selected state, persisted); tooltips from `scc.sort.tip` + sort mode label and
    `scc.gui.terminal.remember.tip`;
  - empty grid message `scc.gui.scanner.empty` ("Empty") centred at `gridY + 50` (`gridY + 54 - 4`);
  - item cells render item + count; fluid cells render the fluid icon + mB amount; tooltips:
    item name + count (with `SccGui.stacks` stack breakdown), fluid name + `N mB  (N x bucket)`;
  - search matches item display name and mod id (case/accent-insensitive, `@mod`, multiple words,
    tag/id/tooltip extensions as in port terminal search); fluids match name and registry id;
  - sorted by selected `SortMode` (COUNT default, NAME, MOD, ID), scroll clamped, scrollbar shown
    only when more than 6 rows; mouse wheel scrolls.
- Original texts: `item.scc.portable_scanner`, `scc.tip.portable_scanner`,
  `scc.msg.scanner.nothing`, `scc.gui.scanner.{empty,search,summary}`; JEI info page omitted as
  there is no recipe category (crafting recipe is covered by NEI/tab test).
- Recipe: shaped ` G / ICI / IRI`; `G` = glass pane, `I` = iron ingot (4), `C` = comparator,
  `R` = redstone; output 1.

### 1.7.10 / GTNH adaptation

- `ScannerContents.read(World, x, y, z, side)`:
  - checks `world.blockExists` first (never loads a chunk);
  - SCC network: a `TileEntityStorageConnector` or a `TileEntityCable` carrying a connector part on
    the clicked side → `NetworkCache.view(world, x, y, z)`; items via `view.list()`; fluids via
    `new NetworkFluids(view).list()`; found = true;
  - otherwise items via `StorageAccess.at(new WorldStorageWorld(world), x, y, z, side)` (handles
    double chests/sided inventories and the port's adapters); if null and the tile is
    `IInventory`, falls back to `StorageLogic.list(Collections.singletonList(tile))`;
  - fluids via `IFluidHandler` (`ForgeFluidSide(handler, side).tanks()`); if no side tanks, retry
    `ForgeDirection.UNKNOWN`; sums per `TerminalFluidKey`;
  - title = block `getLocalizedName()` (or `?`), found false when neither network, items nor fluids
    found; items sorted count descending and capped at 2000; result carries the maps and found flag.
- 1.7.10 custom payloads cap at 32 KiB; item codec uses the existing compressed
  `TerminalItemCodec` (`MAX_CHUNK_BYTES = 28000`) and `TerminalFluidCodec`; the scanner trims the
  lowest-count entries (items first, then fluids) until the combined payload fits 28000 bytes and
  documents that the grid may show fewer than 2000 kinds on very large networks. Summary counts
  reflect shown entries. This is a 1.7.10 packet limit difference.
- `ScannerRefreshMessage` validation (server): player exists, not remote, block loaded, distance
  ≤ 16 blocks (`distanceSq <= 256`), `world.canMineBlock(player, x, y, z)` permission, side/face
  -1..5; then `ScannerContents.read`; if found sends `ScannerViewMessage`.
- `PortableScannerItem.onItemRightClick` on server: use the block ray trace (`world.rayTraceBlocks`
  from eye position, reach 5) or clicked block? 1.7.10 `onItemRightClick` has no clicked block/side;
  use `world.rayTraceBlocks` with the item's reach; if hit block, use hit block coords and
  `sideHit`; validate `player.canPlayerEdit`; scan; if not found message `scc.msg.scanner.nothing`;
  else send view `open=true`. Client side just returns stack. Sneaking? Not in original.
- No capabilities API in 1.7.10, so handlers are `IInventory`/`ISidedInventory` (via existing
  `StorageAccess`) and `IFluidHandler`.
- `GuiScanner` extends `SccContainerScreen<ToolsMenu>` with an empty dummy container (no slots;
  `doesGuiPauseGame` false) to reuse original window chrome, scaling and tooltip colours; panel is
  fixed 184×168 and centred, matching the original rather than resizing.
- Reuses `TerminalItemCodec`, `TerminalFluidCodec`, `TerminalSearch`, `TerminalSearchField`,
  `TerminalSearchInput`, `TerminalPreferences` (`TerminalClientConfig`), `TerminalFluidNames`,
  `TerminalFluidDrawer`, `SccGui`, `SccButton`, `NetworkFluids`, `StorageAccess`, `StorageLogic`,
  `NetworkCache`, `NetworkView`, `WorldStorageWorld`.
- Refresh interval 20 ticks; server sends updates while open; client closes when `open` is false
  only if initial; matching pos/side updates in place.
- Deliberate differences: 1.7.10 ray trace right-click instead of `useOn` hit data; 28000-byte
  combined payload trim; no recipe viewer shortcut keys (R/U) because 1.7.10 NEI integration is
  optional and not wired for scanner; item tooltip is plain chat/line.

## 3. Design Brush

### Original behaviour and numbers

- Item: `design_brush`, stack size 1. NBT/data component `BrushDesign` string, validation
  `validId`: empty or regex `[a-z_]{1,32}`; design names are the 27 IDs from `SccDesigns`
  (`dark`, `light`, `classic`, `porcelain`, `ivory`, `champagne`, `pearl`, `ice`, `mint`, `rose`,
  `sandstone`, `royal_blue`, `burgundy`, `emerald`, `copper`, `terracotta`, `lapis`, `amethyst`,
  `petrol`, `jade`, `black_white`, `graphite`, `titanium`, `sky`, `peach`, `lavender`,
  `signal_red`) plus empty Standard.
- Swatches (`DesignBrushScreen.swatch`):
  - Standard (`null`/empty): base **12107464**, edge **3818064**
  - `dark`: **2239032**, **790293**
  - `light`: **12898011**, **5200491**
  - all others: `SccDesigns.ALL` base/edge table (classic 2436665/461582, porcelain 15330543/1844016,
    ivory 15129798/4864034, champagne 14469798/4863256, pearl 14999786/3814482, ice 13427950/1523538,
    mint 13888480/2050620, rose 15521490/5910316, sandstone 14204818/5914656, royal_blue 5996495/1320274,
    burgundy 10504015/3804950, emerald 4168308/996134, copper 13206610/4858896,
    terracotta 13203546/5055510, lapis 4087464/990533, amethyst 9399488/2890314,
    petrol 4098707/930102, jade 9423272/1919541, black_white 15921904/855312,
    graphite 12896978/4475991, titanium 13419704/6445646, sky 11128302/1785187,
    peach 15780264/6173720, lavender 13155814/3813212, signal_red 16052719/8000532).
  - Fallback unknown: **8421504**, **2105376**.
- Brush item colour: `swatch(design)[0]` with `0xFF000000` (Standard uses 12107464).
- Use:
  - right-click air without sneaking with paintable gear in the off hand (or the other hand) → apply
    selected design to that gear via `GearDesign.apply`; if changed, action-bar
    `scc.brush.painted_gear` (gear hover name, design name) and sound `SoundEvents.BRUSH_GENERIC`
    (players, **0.8**, **1.4**); else action-bar `scc.brush.gear_same` (design name). Returns
    success.
  - otherwise, client opens `DesignBrushScreen`; player must pick a design (sends
    `DesignBrushPayload(design)` setting the brush); the screen does not consume the brush.
  - crouch/right-click on a block (original block-design system) painted a block, copied design
    with shift, etc. Block designs do not exist in 1.7.10 (no blockstate/model overlay system of
    that kind); only gear painting is ported.
- Tooltip: `scc.brush.tip.design` (`%s` gold design name), `scc.brush.tip.choose`
  ("Right-click the air to choose a design"), `scc.brush.tip.gear` ("Stellar Gear in the off hand:
  right-click the air to paint it (sneak: choose)."); the port adds a gear-picker hint in the screen.
- Screen (`DesignBrushScreen`):
  - panel width = `min(width - 20, 300)`, height = `min(height - 20, 210)`, centred;
  - header **14** px high at `left + 1`, `top + 1`; title at `left + 6`, `top + 4`, accent;
  - list at `left + 6`, `top + 20`, width **120**, row **13**, visible rows
    `(panelH - 20 - 24) / 13`, entries `""` + all 27 IDs;
  - selected row background `SccGui.HEADER`; hovered row `SccGui.ROW_HOVER`; swatch outer 10×10 at
    `x + 2, y + 1` edge colour, inner 6×6 at `x + 4, y + 3` base colour; label at `x + 16, y + 2`
    clipped to 96; scrollbar at `listX + 120 - 5`, width 4; wheel scroll step **2** rows;
  - preview column x = `listX + 126`, width = `panelW - 6 - previewX`: design name at
    `previewX, listTop` accent; preview box y `listTop + 12`, height **80**; description at
    `listTop + 98`, wrapped 3 lines, muted; hint at next y + 4, wrapped 4 lines, muted;
    original texts `scc.brush.gui.standard` / `scc.brush.gui.design` / `scc.brush.gui.hint` /
    `scc.brush.notLoaded` (`notLoaded` only for missing block designs; port replaces with gear
    preview and gear picker);
  - close button `scc.gui.report.close` at `left + panelW - 66`, `top + panelH - 20`, **60 × 15**,
    icon `close`; `isPauseScreen` false.
- Recipe: shaped `  W /  N / S  `; `W` = any wool (tag), `N` = iron nugget, `S` = stick.
  1.7.10 lacks iron nuggets in vanilla; `ShapedOreRecipe` with `nuggetIron` falls back to iron ingot
  when the ore dictionary has no nugget (GTNH has nuggets through GT).
- Texts: `item.scc.design_brush`, all `scc.design.*` (27 + labels), `scc.brush.standard`,
  `scc.brush.tip.design/gear/choose`, `scc.brush.painted_gear`, `scc.brush.gear_same`,
  `scc.brush.gui.standard/design/hint`, `scc.jei.design_brush` (block-only paint/pick texts
  omitted because blocks cannot be painted in 1.7.10).

### 1.7.10 / GTNH adaptation

- Storage: NBT `BrushDesign` string on the item stack; `validId` regex `[a-z_]{1,32}`; empty/absent
  = Standard; unknown IDs read as Standard for painting (but rejected by setter and `GearDesign.apply`).
- Painting gear:
  - optional Backhand offhand: right-click air without sneak while offhand stack is
    `GearDesign.paintable` applies the selected design and shows messages/sound directly (works in
    GTNH 2.9.3 which has Backhand 1.8.18; guarded reflection so no Backhand = no API load).
  - always: right-click air (or sneak + right-click) opens `GuiDesignBrush`. It has the original
    list/swatch/preview layout and a gear picker: all paintable carried stacks from main inventory
    and armour slots are shown as 18×18 cells under the preview; clicking one sends
    `BrushPaintMessage(slot)` and paints that gear, with the same messages and cloth sound.
    Clicking a design sends `BrushDesignMessage(id)` to update the brush NBT.
  - `BrushDesignMessage` validates the player holds a Design Brush in main hand or optional offhand
    and `validId`.
  - `BrushPaintMessage` validates a brush in hand/offhand, slot range (0..3 armour, 0..35 main),
    `GearDesign.paintable`, calls `GearDesign.apply`, sends chat message (`painted_gear` /
    `gear_same`), plays `"dig.cloth"` volume **0.8**, pitch **1.4**; server marks inventory changed.
- 1.7.10 has no `SoundEvents.BRUSH_GENERIC`; `"dig.cloth"` is the closest vanilla 1.7.10 sound
  (same volume/pitch) and is documented.
- There is no offhand API in base 1.7.10; the gear picker gives full functionality without Backhand.
- Block design system not ported: no blockstate/overlay models, no `DesignBrushPayload` block
  paint/copy/pick, no `DesignPreview` block scene, no resource reload. The brush preview shows the
  selected swatch and a tinted Stellar Gear icon/sample.
- Item model: original `models/item/design_brush.json` and 16×16 `design_brush.png` copied into
  `scc_unofficial` model/icon namespaces; the bristle faces (`tintindex: 0`) are tinted with the
  brush's selected base colour (`ItemModelRenderer` supports tint 0 for the brush in addition to
  gear tint 1). If the model fails to load, the vanilla item icon uses the copied texture.
- Reuses `GearDesign` (all 27 IDs/colours, `apply`, NBT preservation), `StellarGear`, `SccGui`,
  `SccButton`, `ItemModelCatalog`/`ItemModelRenderer`, `ItemModelClient.register`.
- Recipe uses `ForgeCrafting`/`ShapedOreRecipe` (or `SccRecipes` style) in `ToolsRecipes` with
  config toggle `recipes.design_brush` in `scc_unofficial.cfg`, wildcard wool via
  `new ItemStack(Blocks.wool, 1, Short.MAX_VALUE)`, `nuggetIron` with iron ingot fallback, stick.
- Texts adapted: block-only keys omitted; `scc.brush.gui.standard`/`design`/`hint` reworded to
  Stellar Gear; tooltip `tip.gear` updated to "Stellar Gear in the off hand (Backhand): right-click
  the air to paint it, or right-click the air to open the design window and paint carried gear."
  PT translations are complete and never equal to EN.
- Deliberate differences: no block painting, no block copy/pick, no offhand without Backhand;
  brush window includes gear picker; sound `"dig.cloth"`; no `notLoaded` key needed.

## 4. Energizing Socket (Powah compatibility in the original)

### Original behaviour and numbers

- Original block `energizing_socket`:
  - properties: strength **2.0** / blast resistance **6.0**, sound **metal**, no occlusion,
    light level **4**; full-block collision shape; not a full opaque cube (custom renderer);
  - crafted only when Powah is loaded: shaped `SCS / IKI / III`;
    `S` = `powah:steel_energized` ×2, `C` = `powah:capacitor_basic`,
    `K` = `powah:dielectric_casing`, `I` = `minecraft:iron_ingot` ×5;
  - right-click with a Powah Energizing Rod inserts one rod into the first empty of 8 slots
    (creative does not shrink); when all 8 slots are full, action-bar `scc.socket.full` (gray);
    sound `AMETHYST_BLOCK_PLACE` volume **0.7**, pitch **1.4**; holding any BlockItem passes the
    click through (so the block in hand can be placed), otherwise empty/other hand opens the UI;
  - breaking drops all rods and returns the socket buffer to the SCC power grid;
  - the block belongs to the SCC network (consumer); it syncs description data.
- Tile entity:
  - 8 rod slots, slot limit **1**, only rods valid; automation capability is insert-only;
  - rod stats from Powah config: transfer rate and capacity per tier; socket `rate` = sum of
    transfers, `capacity` = sum of capacities (saturated), rod count; buffer clamps on rod removal;
  - constants: `SLOTS = 8`, `WARMUP = 20`, states
    `0 = no rods`, `1 = no orb`, `2 = orb present but no recipe / not ready`,
    `3 = no power`, `4 = warming up`, `5 = charging`; beam hold **10** ticks;
    buffer/rate sync at most once per second unless state/beaming changes;
  - each server tick: draw from network up to `min(capacity - energy, rate)` if room; check block
    above for Powah Energizing Orb; `hasRecipe(orb)` true and energy > 0 increments warmup up to
    20, otherwise decrements; at warmup 20 transfer `min(energy, rate)` into orb (actual accepted
    amount deducted); state logic exactly as above;
  - external energy input (`IEnergyStorage`): receive up to
    `min(amount, rate, capacity - energy)`, no extract; `canReceive` = rate > 0;
  - NBT keys: `Rods` (`Size`=8 item handler), `SocketFE` (long), `SocketWarm` (int 0..20),
    `SocketState` (int), `SocketBeam` (bool), `SocketRate` (long), `SocketCap` (long),
    `SocketRods` (int); missing rod list resets empty; warm clamped 0..20;
  - renderer: 8 floating rod blocks on a ring, `ROD_SCALE = 0.85`, `FLOOR = 0.25`,
    `RING = 0.29`, angle `(PI/4)*i + PI/8`, centre `(0.5, 0.25, 0.5)`; ORB at `(0.5, 1.4, 0.5)`,
    FOCUS at `(0.5, 0.64, 0.5)`; beams/glow when `beaming && starAnimations`, colours mixed 50%
    with `10481919`; render distance 48, bounds expanded 1 block up; particle/beam hold.
- Menu (`EnergizingSocketMenu`): panel **176 × 190**; title at `(8, 4)`; rod slots:
  `rodX(i) = (i < 4 ? 14 : 128) + (i % 2) * 18`, `rodY(i) = 22 + ((i % 4) / 2) * 18`; stage at
  `(7, 18, 162, 44)`; player inventory rows start at `(8, 108)`, hotbar at `(8, 166)`; shift-click
  moves rods between slots and player inventory, other items only into rod slots if rods;
  `stillValid` checks the tile entity exists and distance ≤ **8** (`distanceSq <= 64`);
  `pos` encoded on open.
- GUI (`EnergizingSocketScreen`):
  - panel background/header and stage; frame RGB **16763210**;
  - stage: `StarFx.stage(..., 16763210, seed)`; state 5 bright, 4 medium (0.55), otherwise 0.2;
    ring **16770984**; orbit ring 60 samples ellipses radius 14×4; central disc/glow layers;
    bolt lines to loaded rods during states 4/5 (random pattern `(tick/3 + i*5) % 4 == 0` in
    state 4; each bolt 3 segments);
  - labels starting at `left + 8`, `top + 66`: `scc.gui.socket.rods` (`rodCount / 8`), rate
    right-aligned accent `scc.gui.socket.rate` (grouped number + ` FE/t to the orb`); glass bar at
    `left + 8`, `top + 77`, width **144**, height **5**; state text at `top + 85` wrapped to max 2
    lines, width 160; colours: state 2/4 muted, state 5 good, others warn;
  - tooltips: glass bar → `scc.gui.socket.buffer` (`Buffer: %s / %s FE`); rate label when ≥ 1000
    → `scc.gui.socket.rate`; item tooltips from slots;
  - state texts `scc.gui.socket.state.0..5`; `scc.gui.socket.title`;
  - `enabled`/pause screen false; title drawn.
- Texts: `block.scc.energizing_socket`, `scc.tip.energizing_socket`,
  `scc.jei.energizing_socket`, `scc.socket.full`, `scc.gui.socket.*`.
- Sound: `AMETHYST_BLOCK_PLACE` for rod insert.

### 1.7.10 / GTNH adaptation (no Powah in GTNH 2.9.3)

- **GTNH 2.9.3 has no Powah** (confirmed in the GTNH 2.9.3 server mod list and recipe audit), so
  the original's Powah-only recipe cannot be used and the Energizing Orb/rods do not exist.
  The socket is kept as a functional SCC energy machine using **CoFH RF** (`cofh.api.energy`)
  interfaces, which GTNH ships (CoFHCore 3.1.4) and the port already uses for its RF bridge:
  - **Rod substitute**: any item implementing CoFH `IEnergyContainerItem` with
    `getMaxEnergyStored(stack) > 0`; slot limit 1, 8 slots, insert-only automation. The socket's
    capacity = saturated sum of `getMaxEnergyStored(stack)`; rate = saturated sum of
    `max(1, capacity / 1000)` per rod (documented GTNH substitute for Powah tier config; no
    numbers are copied from Powah 5/6); colour = non-common `EnumRarity.rarityColor`, else
    fallback **9427199**. External RF input is capped by `min(rate, capacity - energy)`.
  - **Orb/receiver substitute**: the block above must implement CoFH `IEnergyReceiver` and accept
    energy from its downward side (`ForgeDirection.DOWN`). State 1 if not; state 2 if it cannot
    currently take charge (full/disconnected/no recipe analogue; simulation of 1 energy is used to
    test acceptance); state 4 warming 20 ticks while it can accept and socket has energy;
    state 5 charging; transfer `min(energy, rate)` after warmup with simulate-then-real acceptance
    (actual accepted clamped to simulated and to requested; never creates or loses energy if a
    foreign receiver lies; remainder stays in the socket). Beam hold 10 ticks.
  - SCC network integration: socket joins `NetworkBlocks.isNetworkBlock`, draws from
    `GearNetworkEnergy.draw(world, NetworkCache.view(...), amount, false)` (controller spare +
    batteries) up to `min(room, rate)`, and on break returns its buffer with
    `GearNetworkEnergy.giveBack`; any part the network cannot accept is lost (documented
    remainder, same as original dropping with no grid).
  - Block: Material.iron, hardness 2.0, resistance 6.0 (1.7.10 `setResistance(6.0F)` gives 3.6
    blast resistance because 1.7.10 stores `resistance*3/5`; documented), metal step sound,
    light opacity 0, light level 4/15, non-opaque, custom renderer; full-block collision;
    right-click rod inserts one (sound block place `block.stepSound.func_150496_b()` volume 0.7,
    pitch 1.4), full shows `scc.socket.full`, ItemBlock/network part in hand passes through,
    otherwise opens GUI ID 1 in the `scc_tools` namespace; breaking drops rods once and returns
    buffer; `onBlockAdded`/`onNeighborBlockChange` invalidate `NetworkCache`.
  - Tile entity implements `IInventory`/`ISidedInventory`: 8 rods, stack limit 1, only rod
    items valid, `canExtractItem` false (automation insert-only, GUI extraction still works),
    `setInventorySlotContents` rejects invalid stacks/amounts >1; `isUseableByPlayer` safe.
    Tile does not implement `IEnergyReceiver` directly with client/common class loading issues:
    CoFH interface implementation is added via `@Optional.Interface(iface = "cofh.api.energy.IEnergyReceiver", modid = "CoFHAPI|energy", striprefs = true)`
    on the tile entity? No — the block entity class keeps only plain `receiveEnergy/getEnergyStored/getMaxEnergyStored/canConnectEnergy` methods plus `@Optional.Interface` on a nested tile? To keep dedicated servers without CoFH safe, all direct CoFH imports live in `SocketCoFh`/`SocketRodAccess` helper classes loaded only after `Class.forName("cofh.api.energy.IEnergyReceiver")` succeeds; common tile/block/Rods wrapper reference no CoFH types. The tile entity implements CoFH's interface through a small `SocketCoFhTile` bridge only when CoFH is present. External RF input is implemented by the bridge; tests with CoFH on classpath exercise it with a fake implementation.
  - Pure `SocketState` (no Minecraft types): fields energy/warm/state/beaming/beamHold/rate/capacity/rodCount; `recompute(ItemStack[] rods)`; `tick(SocketEnergyTarget, SocketGrid)`; `receiveExternal(int, boolean)`; `dropEnergy` helpers. `SocketEnergyTarget` and `SocketGrid` interfaces testable without a world. Unit tests cover states 0..5, warmup 20, beam hold 10, rate/capacity clamp, partial acceptance, no loss.
  - NBT/description sync: keys `Rods` (NBTTagList of slot+stack), `SocketFE`, `SocketWarm`, `SocketState`, `SocketBeam`, `SocketRate`, `SocketCap`, `SocketRods`; description packet also carries rods/state fields so renderer works with GUI closed; sync only on state/beam change or once per second for energy. Loading/validation/unload never query the world; `updateEntity` checks `worldObj.blockExists(x,y+1,z)` before `getTileEntity` (no chunk load), client returns immediately; no work when idle except rod recompute once per second/server tick state checks (target/receivers only when rods exist/rate>0; still cheap, documented). NBT read resets missing rod list, clamps warm 0..20, energy/cap/rate >= 0, state 0..5, rod count 0..8.
  - Renderer:
    - `SocketBlockRenderer implements ISimpleBlockRenderingHandler`: exact boxes: base `(0,0,0)-(16,4,16)`,
      four pillars `3×8×3` at `(0,4,0)`, `(13,4,0)`, `(0,4,13)`, `(13,4,13)`, rim at
      `y=12..16` around open top: `(0,12,0)-(16,16,4)`, `(0,12,12)-(16,16,16)`,
      `(0,12,4)-(4,16,12)`, `(12,12,4)-(16,16,12)`; textures copied from 1.7.3:
      `energizing_socket_side/top/bottom/pillar/floor.png`; bottom uses bottom/floor icons, top
      uses top, sides use side; inventory render same boxes; `PanelItemRenderer` case added so
      the block item renders rotating in slots.
    - `SocketTileRenderer extends TileEntitySpecialRenderer`: saves/restores GL attributes;
      renders 8 floating rod item sprites at angle `i*PI/4 + PI/8`, radius **0.29**,
      y **0.25**, scale **0.85**, spinning; when `beaming` and animations enabled, additive beams
      and glows from each rod to FOCUS `(0.5, 0.64, 0.5)` and FOCUS to ORB `(0.5, 1.4, 0.5)`,
      colours rod colour mixed 50% with `10481919`, using `StarFx` world render helpers /
      `StarRender.drawItem`; GL state restored.
  - GUI (`ContainerEnergizingSocket`/`GuiEnergizingSocket`): exact 176×190 layout and slot
    coordinates, stage at (7,18,162,44), labels/bar/state/tooltips as original; state texts adapted
    from orb to "receiver above"; `StarFx` terminal stage/glow/disc/blend/argb/px/glassBar/time
    reused; rod slots `Slot` limit 1, rod-only `isItemValid`, shift-click uses
    `ForgeContainerTransfer` respecting limits; `stillValid` checks tile identity and distance
    ≤ 8; quick-move rods ↔ player inventory; no quick-move for other items; GUI paused false.
  - Recipe (GTNH substitute, original required Powah):
    shaped `SCS / IKI / III`; `S` = `scc:stellar_steel_ingot` ×2 (substitute for
    `powah:steel_energized`), `C` = `minecraft:redstone_block` (substitute for
    `powah:capacitor_basic`), `K` = SCC `cable` item (substitute for
    `powah:dielectric_casing`), `I` = iron ingot ×5; configable as `recipes.energizing_socket`.
    Documented as a GTNH-only substitute because Powah is absent.
  - Sounds: `AMETHYST_BLOCK_PLACE` does not exist in 1.7.10; rod insert plays the block's metal
    step/place sound at volume 0.7, pitch 1.4.
  - Creative order: `energizing_socket` after `starlight_path_singularity` (before machines),
    matching the original registration group (block registered with other blocks in `SccRegistry`).
  - Texts: `scc.tip.energizing_socket`, `scc.jei.energizing_socket` and all `scc.gui.socket.*`
    adapted to CoFH RF rods/receiver above rather than Powah Orb/Rods; PT complete.
  - Deliberate differences: no Powah, no Powah Energizing Orb/Rods, no Powah config tier table;
    rate = rod capacity/1000 per rod; target = any CoFH `IEnergyReceiver` above; energy network
    return remainder may be lost when no grid storage can accept it; 1.7.10 `setResistance` blast
    scaling; no amethyst place sound; client description sync carries rods.

## 5. Shared port parts reused

| Area | Existing port class/API | Use |
|---|---|---|
| Storage | `StorageAccess`, `WorldStorageWorld`, `StorageLogic`, `ItemKey`, `NetworkCache`, `NetworkView`, `NetworkFluids` | scanner read, socket network draw/give-back |
| Codecs | `TerminalItemCodec`, `TerminalFluidCodec`, `TerminalFluidAmount`, `TerminalFluidKey`, `TerminalFluidNames` | scanner payloads/names/tooltips |
| Search/UI | `TerminalSearch`, `TerminalSearchField`, `TerminalSearchInput`, `TerminalPreferences`, `TerminalClientConfig`, `TerminalFluidDrawer`, `SccGui`, `SccButton`, `SccContainerScreen`, `StarFx` (terminal + world) | scanner/brush/socket windows and tooltips |
| Gear | `GearDesign`, `StellarGear`, `GearEffect`, `GearInventory`, `GearNetworkEnergy`, `NetworkBlocks` | brush painting, pocket tooltip/score, socket power |
| Forge/Anvil | `AnvilLogic`, `ContainerStarAnvil`, `TileEntityStarAnvil`, `BlockStarAnvil`, `ForgeMaterials`, `ForgeContainerTransfer`, `NeiRecipePages`/`NeiPage`/`NeiRecipeAdapter` | pocket upgrades and NEI pages |
| Client models | `ItemModelCatalog`, `ItemModelClient.register`, `ItemModelRenderer`, `ResourceModelResolver`, `ModelLibrary`, `PanelItemRenderer` | brush/scanner models, socket item renderer |
| Sounds | `ServerSounds`, `SoundCues` | leather/cloth/block place substitutes |
| Network | `SimpleNetworkWrapper` pattern (own channel `scc_tools`), `ToolsGuiHandler` own namespace | messages and GUIs without touching `SccPort` ids |
| Tab/NEI | `SccTab.ORDER` (new names inserted in original order), `ToolsRecipes.recipeIds()` | creative order and NEI/tab coverage test |
| Lang | `ToolsLang` loading `assets/scc_tools/lang/{en_US,pt_BR}.lang` | item/block/window texts |

## 6. Tests and random conservation tests

New tests live under `versions/1.7.10/src/test/java/io/github/miguelsilvaporto/sccport/tools/`:

- `PocketTest`: size clamp/default/upgrade via Star Anvil, NBT roundtrip, fits/nesting/container
  rejection, take/putAway swap/full/invfull/no-fit, locked slot, stillHas identity, two-window
  direct NBT sharing, logout/death no duplication, tool scores/harvest/fortune/silk/efficiency/ties,
  messages/keys, recipes.
- `PocketRandomTest`: random sequence of put/take/upgrade/container transfers conserving every
  stack (no loss, no duplication).
- `ScannerTest`: single inventory, double chest, SCC connector/cable network items+fluids, cap
  2000, sorted counts, side fluids, empty/not-found, refresh validation (distance/loaded/permission),
  codec trimming/payload roundtrip, item tooltip/recipe.
- `BrushTest`: validId, get/set, swatch table, all 27 designs on all gear/armour preserving other
  NBT, unknown/standard/same handling, gear picker slot mapping, brush payload validation, Backhand
  guarded loading absent, recipe/model/texture presence.
- `SocketTest`: rod stats/rate/capacity saturation, slot limits/rod-only/automation insert-only,
  pure state machine 0..5/warmup 20/beam hold 10, partial acceptance and no loss/dup, external input
  caps, NBT roundtrip incl. rods/state, block break drops once/returns grid, no direct CoFH imports
  in common block/tile, recipe, layout constants.
- `SocketRandomTest`: random rod/energy/target sequences conserving energy (network + external +
  target + socket) and rods.
- `ToolsContentTest`: recipes shapes/ingredients/counts/toggles, creative order coverage,
  language keys, model/texture existence, license list entries, no client imports on server.

Each rule test is verified to be able to fail by deliberately breaking the rule, observing the
targeted test fail, then restoring.

## 7. Reviewer step-by-step real-game checklist

Run in a GTNH 2.9.3 instance with the built 1.7.10 jar (dedicated server + client), and also test
a server without Backhand/CoFH if possible:

1. **Creative tab**: open SCC tab; verify stellar_pocket (after star_shield), energizing_socket
   (after starlight_path_singularity), portable_scanner and design_brush (after network_tool) appear
   in the original order; NEI recipe/usage for each result and the Star Anvil pocket upgrades.
2. **Pocket item**: craft with 7 leather + Stellar Steel Ingot + Star Shard; tooltip shows
   `0 / 9 tools`, key G, upgrade hint. Right-click opens 9-slot 178-wide window; try putting a
   block, a tool, another pocket (nested must be refused), and an item with non-empty NBT contents
   (refused). Move pocket between slots/offhand; window closes when pocket removed. Log out while
   open, rejoin: contents remain, count unchanged. Die with items: no duplicates.
3. **Pocket wheel**: with a pickaxe in hand press G; release quickly over a tool → swaps; hold G
   until sticky then click tool/1-9; put away a fitting hand; point at stone and tap G → best
   pickaxe chosen; point at air with hand fitting and tap → put away; no pocket → message; empty
   pocket → empty message. Scroll pages when >9 tools. Verify page indicator and open button opens
   the window. Test with 20+ tools and with full inventory. If Backhand installed, test offhand.
4. **Pocket upgrade**: in the Star Anvil place pocket in tool slot and Star Shard in addon slot,
   hold Stellar Steel Ingot in inventory → Upgrade button active; upgrade 9→18→27; contents
   preserved; Star Shard remains, one ingot consumed; test reversed slot assignment (ingot in slot,
   shard in inventory); max pocket refuses further upgrade; creative behavior; reload world.
5. **Portable Scanner**: craft; right-click a chest, double chest, furnace, GT tank/hatch with
   fluid, SCC cable with storage connector, and a block with no storage → message. Verify panel
   184×168, search/hint, summary counts, 9×6 grid, sort/pin tabs, scroll, item counts and stack
   breakdown tooltips, fluid `mB (buckets)` tooltips, empty message. Break/change block while open
   and wait 1 s → refresh; walk away >16 blocks → no refresh; search Escape behavior and inventory
   key closes; no pause screen. Verify no chunk load while scanner open.
6. **Design Brush**: craft; right-click air opens 300×210 panel; scroll list, click each of 27
   designs and Standard; verify swatch colours, preview, labels, close button. Paint Stellar Gear:
   with Backhand installed, put gear offhand and right-click air → gear painted, message and sound;
   without Backhand, click a carried gear in the brush window → painted; same design again shows
   "already painted"; verify tools + all four exo armour pieces + drill/blade/bow/shield, NBT
   energy/modules/name preserved; model bristle tint changes. Check brush item model/held render and
   no crash without Backhand.
7. **Energizing Socket**: craft `SCS/IKI/III`; place; right-click with RF-capable rod item (e.g.
   GT/CoFH battery with energy capacity) inserts up to 8; 9th shows full message; empty hand opens
   176×190 GUI with 8 slots in two columns and stage. Shift-click rods both ways; hopper inserts
   only (no extraction); GUI extracts. Place a CoFH RF receiver above: state 1 no receiver → 2 no
   room/full → 3 no power → 4 warmup (1 s) → 5 charging with beams/glow; verify 176×190 labels,
   rate/buffer tooltips, state colours, no animation setting. Feed from SCC controller/cable and
   from external RF cable; capacity/rate from rods; state sync and renderer rods with GUI closed;
   break block: rods dropped once, buffer returned to controller/battery, no duplicate; reload
   world/chunk and check persisted rods/energy. Check dedicated server starts with no Powah/Backhand/
   Curios/CoFH (CoFH optional guard) and no client classes loaded.
8. **Regression**: run `/scc status`, check recipes config toggles (`recipes.stellar_pocket`, etc.)
   turn recipes off; run full Gradle build/test and note counts/failures.

## 8. Not tested by the agent

- No Minecraft client or dedicated server was started by the agent (per workflow/reviewer split);
  visual rendering, keybind conflicts, NEI rendering, model transforms, sounds and real network
  sync were verified only statically/unit tests.
- Powah/Curios/Smithing Table are absent in GTNH 2.9.3; their substitutes are documented above.
- 1.7.10 action bar, offhand without Backhand, and block design painting do not exist; messages
  use chat and gear painting uses Backhand or the brush window gear picker.
- Large scanner networks above 28000 encoded bytes are trimmed and not shown in full (documented).
- No real CoFH cable/receiver was launched; external RF is tested with the CoFH test dependency and
  fake receiver, and the no-CoFH guard is tested structurally/with isolation checks.
