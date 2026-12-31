# Wormhole Gate and Wormhole Remote

Study of Super Cool Calculator 1.7.3 (`network/*Wormhole*`, `client/Wormhole*`,
`client/screen/WormholeGateScreen.java`, `network/SccRegistry.java`, `network/SccPower.java`,
`network/WormholeGates.java`, `assets/scc/*wormhole*`) and the plan for the 1.7.10 GTNH port.

All numbers, text keys, formulas, positions and colours below were taken from the 1.7.3
decompiled source and assets. The port keeps the original names, values and visuals wherever
1.7.10 has an equivalent; the last section lists every replacement.

## 1. Content and registration

| Content | Registry name (1.7.3 namespace `scc`) | Port namespace | Note |
|---|---|---|---|
| Block | `wormhole_gate` | `scc_wormhole:wormhole_gate` | `deviceProps()`, hardness 2.0, resistance 6.0, metal sound, light 7 when active |
| Block entity | `wormhole_gate` | `TileEntityWormholeGate` | saved data + description sync |
| Item | `wormhole_remote` | `scc_wormhole:wormhole_remote` | stack size 1, rarity EPIC (in 1.7.10: epic tooltip/rarity not on Item; a custom `EnumRarity.EPIC` via `getRarity` or item colour is not available in 1.7.10; the port keeps stack size 1 and the name/tooltips) |
| Entity | `wormhole_portal` | `WormholePortalEntity` | pocket rift, not saved, tracking range 64, update frequency 1, no velocity sync |
| Sound event | `wormhole_jump` | `scc_unofficial:wormhole_jump` | reuses `scc_unofficial:forge_collapse` with pitch 1.7 and volume 0.8 |
| Menu / window | `wormhole_gate` | `ContainerWormholeGate` + `GuiWormholeGate` | 280 x 220 at a gate, 280 x 196 for the remote |
| Saved data | `scc_wormhole_gates` | `WormholeGates` | overworld `perWorldStorage`, key `scc_wormhole_gates` |

Creative tab order: the original `SccRegistry.tabOrder()` calls
`moveAfter(wireless_receiver, wormhole_gate, wormhole_remote)`. `SccTab.ORDER` therefore inserts
`wormhole_gate`, `wormhole_remote` immediately after `wireless_receiver` (230 -> 232 entries).

## 2. Block: Wormhole Gate

* Full metal block (`deviceProps`): hardness 2.0, explosion resistance 6.0 (1.7.10
  `setResistance(10.0F)` because 1.7.10 scales explosion resistance by 0.6), step sound metal,
  `isOpaqueCube`, normal cube render type.
* Metadata bit 1 = active (network online). Inactive light level 0, active 7.
  `getLightValue(IBlockAccess, x, y, z)` reads the metadata bit.
* Active block texture: side and top have separate active sprites, animated with
  `.mcmeta` (`frametime: 3`, `interpolate: true`), 16x256 = 16 frames. Bottom uses the plain
  bottom sprite. The top/bottom/side sprites are 16x16 frames.
* Redstone: `canProvidePower = true`, weak and strong power 15 while the tile is pulsing.
  A pulse lasts 20 ticks; it triggers on a successful jump away and on every arrival (gate jump
  and pocket rift). `pulse()` notifies neighbouring blocks on start and expiry. `TileEntity` tick
  checks `pulseUntil` and refreshes the network every 40 ticks (`(gameTime + posLong) % 40 == 0`).
* Right-click with empty hand (or non-block item that does not consume) opens the gate window.
  The tunnel above the base is also clickable from the client (see section 7).
* Drops itself with its custom name preserved in the item's display name (`SccLabels` in 1.7.3;
  in 1.7.10 `ItemStack.setStackDisplayName` in `getDrops` and `getPickBlock`). The portal colour
  is not kept on the dropped item in the original; only the name is.
* Breaking the gate removes its `WormholeGates` entry and its client preview cache (the 1.7.10
  port has no snapshot cache; breaking removes the registry entry).
* The base takes a Facade of any full block like a cable; sneak-right-click with the Wrench takes
  the facade off while the gate stays. (Original `FacadeShell` on `WormholeGateBlock`.)
* Gate tile fields:
  * `portalColor` 0..9, saved only when non-zero under `SccPortalColor`.
  * `label` up to 48 characters (network label stored in `WormholeGates`, original
    `NetworkBlockEntity.setLabel`); displayed in the window and in other gates' lists.
  * `lastTarget`: dimension + block position (`SccLastDim` string and `SccLastPos` long). Used for
    the preview target; not sent in the update tag (only saved in the tile NBT).
  * `pulseUntil` (transient), active/working flag (metadata), preview flag.
* `refresh()`: computes the network view, sets active = view online, stores/updates the
  `WormholeGates` entry. If the new network key is empty it keeps the old key unless the old
  controller is provably gone (controller chunk loaded and controller's network no longer has a
  site at this gate, or controller block missing).
* Display name: label if non-empty, otherwise "Wormhole Gate" (`tile.wormhole_gate.name`).

## 3. Item: Wormhole Remote

* Stack size 1, texture `wormhole_remote.png` animated (`16x128`, 8 frames, `.mcmeta`
  `frametime: 2`, `interpolate: true`).
* Tooltips:
  * unlinked: `scc.tip.wormhole_remote.unlinked` (gray)
  * linked: `scc.tip.wireless.linked` with x y z (gray) and the dimension name (dark gray).
* `onItemUseFirst` (not in `onItemUse`, and must answer false on the client in 1.7.10):
  * target tile is Network Antenna or Wormhole Gate:
    * client: return false, no mutation (server receives the use packet).
    * server: write `WirelessLink.write(stack, x, y, z, dim)` using the same `scc_antenna` /
      `scc_dim` tags as the wireless terminal, play `scc_unofficial:wireless_link` at
      0.7 / 0.8, chat `scc.msg.wormhole_remote.linked` with x y z, notify held item, return true.
  * anything else: return false (normal use).
* `onItemRightClick`: server calls `WormholeRemote.openList(player, stack)`; both sides return
  the stack unchanged (the server opens the GUI, the client does nothing).
* Link resolution (`WormholeRemote.link`):
  * read item link; if missing -> chat `scc.msg.wormhole_remote.unlinked`.
  * target world/dimension must be registered (`DimensionManager.getWorld`); never load a chunk
    just to resolve/validate a link. If the chunk is not loaded, `nolink` (or offline/gone at
    use). If the chunk is loaded:
    * Network Antenna tile: must be in range (`WirelessRange.reaches` with the player's dimension
      and position, target = antenna); out of range -> `scc.msg.wireless.outofrange` with range.
      The view is the antenna's network.
    * Wormhole Gate tile: view is the gate's network; range is any antenna in the network that
      reaches the player; without one, same dimension and distance <= 32 blocks. Out of range ->
      `scc.msg.wormhole_remote.range` with 32.
    * anything else -> `scc.msg.wormhole_remote.nolink`.
* Remote list:
  * requires online network (`scc.msg.wormhole.offline`), and BUILD right when security is on
    (checked with `SccSecurity.check(player, view, BUILD)` before opening).
  * destinations measured from the player's block position and dimension, costs multiplied by
    `wormholeRemoteCost` % (integer floor, min 0).
  * opens the same window with `remote = true`: 280 x 196, no name field, no colour swatches,
    title `scc.gui.wormhole_remote.title`, hint `scc.gui.wormhole_remote.hint`.
* Opening a rift (`WormholeRemote.openPortal`):
  * requires held remote, valid link, online network, security BUILD, remote cooldown 0
    (`scc.msg.wormhole_remote.cooldown` with seconds, rounded up).
  * target must still be in the destination list (`scc.msg.wormhole.gone`).
  * arrival is resolved first (loads target chunk momentarily): target gate must exist, have a
    safe landing spot (`scc.msg.wormhole.blocked` with gate name), target/departure dimensions
    not forbidden.
  * portal spot: in front of the player in the look direction (ignoring pitch), distances
    `{2.5, 2.0, 3.0, 1.6}` blocks; ground search from `y+0.01` offsets `{1, 0, -1, -2, -3}` with
    solid ground (`isFaceSturdy` up equivalent) and a clear 0.6 x 1.9 x 0.6 room (no collision,
    no lava in feet/head); line of sight from eye to ground +1 must not hit a block. If none:
    `scc.msg.wormhole_remote.noroom`.
  * protection: spawn protection, claims/Forge protection (`PartProtection.canPlace`),
    `SccSecurity.checkNear` BUILD; refused -> `scc.msg.wormhole_remote.protected`.
  * cost is paid from the link network via `SkyPower.draw` (storages first, then controller
    spare above 10 % reserve); if not enough -> `scc.msg.wormhole.nopower` with cost and
    spendable; if the actual draw is short, refund what was drawn first.
  * closes other pocket rifts of the same owner within 64 blocks (without refund).
  * spawns `WormholePortalEntity` at the spot, yaw = player yaw + 180, colour = target gate
    colour, label = target gate label, custom name = target gate display name, life =
    `max(40, wormholeRemoteOpen * 20)` ticks, cost = paid amount, `used = false`.
  * sets remote cooldown in player persistent data (`scc_wormhole_remote_ready`) to overworld
    game time + `wormholeRemoteCooldown * 20`; says
    `scc.msg.wormhole_remote.opened` with target name, formatted cost, open seconds.
  * target chunk loaded during validation is released after opening (unless it was already
    loaded); it is loaded again only while a player actually enters the rift.

## 4. Pocket rift entity (`WormholePortalEntity`)

* Entity with no gravity/no physics, 1.2 wide x 2.2 tall, fire immune, no saving, not pickable,
  not pushable, cannot be hurt/attacked, cannot change dimensions, no fire animation, render
  distance 96 blocks (9216 squared), culling box inflated by 2.
* Synced data: `CLOSING` boolean (1.7.10 DataWatcher id 20 byte), `COLOR` int (id 21).
* Fields: owner UUID, target dimension + position, label, link dimension + position, cost,
  life ticks (`>= 40`), close timer `-1`, used flag, per-player retry tick map.
* Server tick:
  * close timer >= 0: decrement, discard at 0.
  * missing owner/target: discard.
  * ticksExisted >= life: close with no message, no refund.
  * every 20 ticks `stillUseful()`:
    * target dimension unavailable, or loaded target chunk has no gate tile, or unloaded chunk
      has no `WormholeGates` entry -> close with `scc.msg.wormhole_remote.target_gone`, refund.
    * link network loaded and offline -> close with `scc.msg.wormhole_remote.offline`, refund.
  * every 40 ticks play vanilla `portal.ambient` at 0.35 / 1.4 (y + 1). 1.7.10 has no
    `portal.ambient`; the port uses the vanilla `portal.portal` ambient sound with the same volume
    and pitch.
  * after 12 ticks, every `EntityPlayerMP` in its bounding box alive and not spectator enters:
    * not owner and `!wormholeRemoteShared` -> retry in 60 ticks, `scc.msg.wormhole_remote.private`.
    * gate cooldown > 0 -> retry in 20 ticks.
    * resolve arrival again; failure -> retry 40; non-owner without BUILD on target network ->
      retry 60; travel failure -> retry 40.
    * success: `used = true`; `scc.msg.wormhole_remote.arrived` with target gate name.
* Close (`close(messageKey, refund)`):
  * only once: close timer = 12, `CLOSING` = true, play
    `scc_fx:beacon_deactivate` at 0.8 / 1.3 (y + 1).
  * refund if requested, not used, cost > 0: give cost back to the link network (loads link
    chunk only for refund); `SkyPower.give` returns accepted. Owner online receives `messageKey`
    with label (or translated "Wormhole Gate"), plus `scc.msg.wormhole_remote.refund` with the
    actually refunded amount.
* Client tick (first tick = 1):
  * 40 `REVERSE_PORTAL` particles around (x, y+1.1, z) with radial velocity 0.25 and random y
    ±0.1; coloured with `WormholeColors.shift(15093247, 270)`, per-particle brightness
    0.55..1.0; uncoloured (classic) uses vanilla reverse portal.
  * local sounds `wormhole_jump` 0.9 / 0.7 and `beacon_activate` 0.6 / 1.6.
  * while not closing: 4 `PORTAL` particles per tick within ±1.3 x ±1.1 x ±1.3, coloured
    `shift(15093247, 270)`; 1 in 3 chance of an `ELECTRIC_SPARK` near the centre with small
    velocity.
* Shape: vertical ellipse-ish rift, half width 0.66, half height 1.15, centre y + 1.15; 8 frames
  of crack texture (`wormhole_crack*.png`, 192x96 = 8 columns of 24x96, v 0..0.5). Opening over
  12 ticks scales `sin(progress * PI * 0.62) * 1.1` then 1.0; closing over 12 ticks scales
  `1 - p^2`.
* Colours: violet base `10112255`, pale `14725375`, both shifted at ref 270.

## 5. Gate travel (`WormholeTravel`)

### Destinations and prices

* Sites: every loaded gate tile in the network view plus every `WormholeGates` entry with the
  same network key (unloaded gates stay listed). Self is removed for gate menus; remote lists
  include all gates (including the gate the remote is linked to). If the same position appears
  in both, the loaded tile label wins.
* Destination: dimension id, x y z, label (empty = default gate name), cost, distance.
* Distance: rounded Euclidean distance in blocks within one dimension; `-1` for another
  dimension.
* Cost function (all integer, hundredths of FE):
  * `power` off -> 0.
  * same dimension: `wormholeBase + wormholePerBlock * distance` = default
    `1000 + 10 * distance`.
  * another dimension: flat `wormholeDimension` = default `50000` (replaces base + distance).
  * multiply by `powerFactor` and integer-divide by 100, clamp >= 0.
  * remote list: multiply the gate cost by `wormholeRemoteCost` and integer-divide by 100,
    clamp >= 0 (default 150 % -> 1500 + 15/block, 75000 cross-dimension before powerFactor).
* `spendable(view)` = total energy `SkyPower.draw(view, Long.MAX_VALUE/4, simulate = true)`
  can take: network batteries first, then controller spare above its 10 % reserve.
* Forbidden dimensions: the port adds `wormholeBlockedDimensions` (default
  `-28,-29,-30,-31,-32`, the Galacticraft/GalaxySpace rocket dimensions). A gate in a blocked
  dimension cannot be listed as a destination and a jump/rift is refused with
  `scc.msg.wormhole.forbidden` if departure or destination is in the list. Dimension names in
  messages use provider dimension name.

### Cooldowns

* Gate jump: `scc_wormhole_ready` in the player's persistent NBT (1.7.10
  `EntityPlayer.getEntityData()` persisted compound, or `PERSISTED_NBT_TAG`); ready time =
  overworld total world time + `wormholeCooldown * 20`. Remaining clamped to configured maximum;
  displayed seconds = ceil(remaining / 20). Default 5 s.
* Remote opening: `scc_wormhole_remote_ready`, `wormholeRemoteCooldown * 20`, default 30 s.
* Arrival by rift still respects the gate jump cooldown.

### Gate jump (`WormholeTravel.jump`)

1. Player within 8 blocks of gate and tile at position is gate (original `inReach`,
   `SccSecurity.inReach` = 8 block coordinate distance squared).
2. Network online (if `requireController` and no controller -> offline; if `!power` -> online;
   else at least one controller `isOnline()`). Offline -> `scc.msg.wormhole.offline`.
3. `SccSecurity.check(player, view, BUILD)`.
4. Gate cooldown > 0 -> `scc.msg.wormhole.cooldown` with seconds.
5. Target still in destination list -> else `scc.msg.wormhole.gone`.
6. Arrival (below) must succeed before any power is drawn.
7. If cost > 0: simulate `SkyPower.draw(view, cost, true)`; if drawn < cost ->
   `scc.msg.wormhole.nopower` with cost and spendable; refund nothing (nothing drawn). Then draw
   actual; if short, give drawn back and same message.
8. Close player container.
9. Travel (section below). If travel fails, refund cost and say `scc.msg.wormhole.refused`
   (original `travel` sends it when after teleport the player is not in the target level).
10. Remember target in gate tile, pulse departure gate, say `scc.msg.wormhole.jumped` with target
    display name and formatted cost.
11. Arrival gate pulse is done by `travel`.

### Arrival and safe landing

* Resolve target world; missing -> `scc.msg.wormhole.gone`. Load ONLY the target chunk (temporary
  lease for the check; released if opening fails, kept if travel succeeds).
* Target tile at position must still be a gate; otherwise remove registry entry and say
  `scc.msg.wormhole.gone`.
* Safe spot search around target gate position:
  * radius 0..2, y offsets `{1, 2, 0}`, dx/dz in `[-r..r]` where max(|dx|,|dz|) == r.
  * y > 0 and y + 2 <= 256.
  * block below is a solid top face (1.7.10: `isSideSolid(..., UP)`; the gate itself returns
    true from `isSideSolid` because 1.7.10's `isNormalCube` excludes power sources, so the guide's
    "arrive standing on top of it" still works; fire/lava not allowed).
  * feet/head/below blocks contain no lava (1.7.10: Material.lava), no fire/campfire (port:
    `Material.fire`, `BlockFire`, GT campfire blocks that report fire material).
  * entity bounding box (`width 0.6`, `height 1.8` for player; entity's own width/height for
    companions) at x+0.5, y, z+0.5 has no collision with block collision boxes.
  * first attempt refuses any liquid in the box; second attempt allows water only (same as
    original `safeSpot(..., false)` then `safeSpot(..., true)`), rejecting lava and any other
    non-water liquid.
  * no WorldBorder in 1.7.10 (not present; spawn chunks are the only boundary).
* If none: `scc.msg.wormhole.blocked` with gate display name; no power spent.
* Arrival result holds target world, target gate tile, spot (x, y, z) and the chunk lease.
* For companions, safe spots must be free of the reserved boxes of the player and already placed
  companions; companions may share a parent's spot when riding/leashed and remount.

### Moving the player and companions

* Companions collected before moving:
  * root vehicle of the player plus recursively every passenger (riding tree, all depths) if
    any (dismounted before moving and remounted parent-first afterwards).
  * if `wormholeLeashed`: living entities within 10 blocks whose leash holder is the player
    (not themselves a passenger/vehicle), original excludes vehicles/passengers from this list;
    they are carried and re-leashed after travel.
  * loose `EntityItem` entities whose bounding box intersects the gate tunnel volume
    (port addition per task; original only moved leashed animals; items must not be left behind
    or duplicated). Port also includes any non-player entity standing inside the tunnel volume
    below y+4 (animals/items) to make riding/passenger/items requirements robust? See decisions.
* Dismount all relationships first (`mountEntity(null)`), record child -> parent.
* Effects and sounds at departure and arrival:
  * 60 portal particles (`PORTAL` at departure, `REVERSE_PORTAL` at arrival) at x, y+1, z,
    spread 0.35/0.8/0.35, speed 0.9 (departure) / 0.08 (arrival).
  * 14 dragon breath particles at x, y+1, z, spread 0.25/0.5/0.25, speed 0.01 (1.7.10 has no
    dragon breath; replaced by purple dust/reverse portal burst, see replacements).
  * sound `wormhole_jump` at 0.8 / 1.0 (departure) or 0.8 / 1.25 (arrival).
  * sound `mob.endermen.portal` (vanilla enderman teleport) at 0.5 / 0.6.
* Same dimension: `setPositionAndAngles` / `setPositionAndUpdate` to the spot, zero motion and
  fall distance, keep yaw/pitch for player, keep companions' yaw/pitch.
* Cross dimension:
  * players: ServerConfigurationManager transfer with a custom `Teleporter` that places the
    player exactly at the spot (no portal creation), preserving yaw/pitch. Verify after transfer
    that the player is in the target world; refund + `refused` if not.
  * non-players: `oldWorld.removePlayerEntityDangerously(entity)`, set dimension, call
    `transferEntityToWorld(entity, oldDim, oldWorld, newWorld, customTeleporter)`, and if the
    entity is not in the new world's loaded list (vanilla skips spawn when oldDim == 1) spawn it
    in the new world; keep alive; set location, motion 0, fallDistance 0. Keep the exact entity
    instance (never `travelToDimension`, which creates a copy).
* Remount in parent-first order; re-leash leashed companions to the player with
  `setLeashedToEntity(player, true)`.
* After success: arrival gate pulse, reset player fall distance, set gate jump cooldown,
  effects at arrival, `scc.msg.wormhole.jumped` (or `arrived` for rift entry).
* Failure: no companion or player may be left duplicated, removed or in the old world; if the
  player transfer fails, restore the player to the old spot, restore relationships, refund power
  and report `refused`. The port checks each moved entity is alive in the target world and rolls
  back the player (companions are moved after a successful player transfer; any companion move
  failure is handled by moving it back or spawning it safely at its original spot, never
  deleting it).
* Temporary chunk lease: `WormholeChunkLease` records whether the target chunk was loaded before
  the arrival check. If not loaded it calls `getChunkFromChunkCoords`; on unsuccessful/aborted
  checks it queues the chunk for unload (`unloadChunksIfNotNearSpawn` +
  `unloadQueuedChunks`). It never unloads after a successful player transfer, and never loads
  chunks for listings, links, range checks, network key scans or previews.

## 6. Window and colours

### Colours (`WormholeColors`)

* Names: classic, violet, blue, cyan, green, gold, orange, red, pink, white.
* Hues: `{0, 275, 222, 186, 130, 44, 24, 356, 318, -1}` (white = -1 special: hue 230 + delta/2
  with saturation * 0.12).
* `shift(rgb, refHue, color)`: clamp color 0..9; classic returns rgb unchanged; convert to HSV,
  hue delta relative to `refHue` scaled by 0.5; white branch uses hue 230 + delta*0.5 and
  saturation*0.12; otherwise `HUES[color] + delta*0.5`; keep value; if saturation < 0.04 return
  rgb.
* References: tunnel 228, crack 270.
* `swatch(0)` = `5209087` (0x4f7bff); otherwise `shift(4156415, 228, color)` (blue base
  `0x3f6bff`).
* Gate GUI default portal rgb = `9062143` (0x8a46ff), classic stage accent = `5234943`
  (0x4fe0ff), else `blend(0xFF000000|rgb, -1, 0.45) & 0xFFFFFF`.
* Rift renderer: blue `4156415`, cyan `5234943`, pale `13825791`, white-blue `12101887`, all
  shifted at 228. Portal entity renderer: violet `10112255`, pale `14725375`, shifted at 270.
* Portal particles base `15093247` (0xe64dff), shifted at 270; brightness 0.55..1.0.
* Screen palette (1.7.3): `BG 0xFF0E1219`, `TEXT 0xFFE8EDF5`, `MUTED 0xFF8D97AB`, `ACCENT
  0xFF5FC9F8`, `GOOD 0xFF7BD88F`, `WARN 0xFFF2C14E`, `BAD 0xFFF07178`, `ROW_ALT 0x14FFFFFF`,
  `ROW_HOVER 0x30FFFFFF`, `SCROLL_TRACK 0xFF171D26`, `SCROLL_THUMB 0xFF4A5568`.
  Row good/bad marker colours: `-5213953` (0xFFB070FF) / `-10859920` (0xFF5A4A70), inner
  `-15989228` (0xFF0C0614). Swatch borders selected `-1`, hover `-5197632`, normal `-14013900`;
  classic swatch halves `-7715073` and `-11542273`.

### Layout (`WormholeGateScreen`)

* Window: width 280; height 220 for gate, 196 for remote.
* Common content X = 76, content W = 196. Name field Y = 20, info line Y = 40, list Y = 54,
  row height 24, 5 visible rows (row Y = 54 + 2 + row*24, height 22, X = 76, width 190).
* Stage: X = window + 7, Y = window + 18, width 64, height = imageHeight - 25 (gate 195, remote
  171).
* Colour section (gate only): label Y = 180; swatches Y = 191 at X = 77 + 14*i, 11x11,
  step 14.
* Inset list background: X = 75, Y = 54, width 198, height 123.
* Scrollbar (when > 5 targets): X = left + imageWidth - 13, Y = top + 54 + 2; width 4,
  height 118. Thumb height = max(10, 118*5/count), Y = top + (118 - thumb) * scroll /
  max(1, count - 5). Track `SCROLL_TRACK`, thumb `SCROLL_THUMB`.
* Name field (gate only): width 196, height 14, hint key `scc.gui.wormhole.name.hint`.
  Clicking the field starts typing; Enter commits, Escape cancels, backspace deletes, max 48
  chars, strips `\p{Cntrl}` and `§`; commit sends rename action if trimmed text differs; closing
  the window commits too.
* Remote hint: `scc.gui.wormhole_remote.hint` at X = 76, Y = 20 + 3, clipped to 196, accent.
* Info line Y = 40:
  * left: `scc.gui.wormhole.power` with formatted stored FE, clipped to `188 - cooldownWidth`,
    muted.
  * right: `scc.gui.wormhole.ready` (good) or `scc.gui.wormhole.cooldown` with seconds (warn),
    right aligned at left + width - 8.
* Empty list: `scc.gui.wormhole.empty` wrapped at X = 76 + 6, Y = 54 + 10, width 184, 6 lines,
  muted.
* Rows:
  * hover -> `ROW_HOVER`, odd row -> `ROW_ALT`.
  * 5x5 marker at row x+4, y+7; outer good/bad colour, inner `-15989228`.
  * name at x+14, y+2 clipped to `rowW - 22 - costWidth`; accent when hovered else text.
  * cost right aligned at x + rowW - 4, y+2; `scc.gui.wormhole.free` if 0 else
    `scc.gui.wormhole.cost` with formatted number; good when cost <= stored, else bad.
  * second line at x+14, y+12 clipped to rowW-18, muted: `scc.gui.wormhole.distance` with
    dimension name and formatted distance, or `scc.gui.wormhole.other_dim` with dimension name.
* Dim names: keys `scc.gui.wormhole.dim.overworld`, `.the_nether`, `.the_end` for
  `minecraft:overworld`, `minecraft:the_nether`, `minecraft:the_end`; other names use the
  dimension's namespace path with underscores to spaces and each word capitalised.
* Ordering: static `byName` boolean (persists across windows in the session). By name sorts by
  display name lowercase (default name for empty label); by distance sorts cross-dimension last:
  `distance < 0 ? Long.MAX_VALUE/2 + cost : distance` (original
  `4611686018427387903L + cost`). Scroll resets to 0 on toggle; clamping scroll to
  `max(0, min(scroll, order.size() - 5))`.
* Rail buttons (left gutter 22 px, 16x16 buttons, step 18):
  * rename (gate only): icon `rename`, title `scc.gui.wormhole.rename`, help
    `scc.gui.wormhole.rename.tip`.
  * sort: icon `sort_name` when by name else `sort_near`; title `scc.gui.wormhole.sort`,
    state `scc.gui.wormhole.sort.name` or `.sort.near`, help `scc.gui.wormhole.sort.tip`.
* Row click sends enchant packet (`windowId`, target list index) and server schedules jump/open.
* Hover tooltips:
  * rail tooltips from `SccButton`.
  * swatch: colour name (gold if selected else white) + `scc.gui.wormhole.color.tip` (gray).
  * row: name (white), `x, y, z  Dimension` (gray), then either
    `scc.gui.wormhole.short` with missing FE (red) or `scc.gui.wormhole.jump` /
    `scc.gui.wormhole_remote.open` (aqua).
  * Tooltips wrap at 200 px through `SccGui.tooltip`.
* Stage drawing:
  * `StarFx.stage(x, y, w, h, rgb, posLong)` (inset, gradient tinted by rgb, starfield seeded by
    gate pos).
  * centre `(stageX + w/2, stageY + h/2 - 4)`, radiusX = w/2 - 8 = 24, radiusY =
    min(52, h/2 - 18).
  * ready = cooldown seconds <= 0.
  * ellipse fills: outer glow rx+6/ry+6 `argb(rgb, ready?0.22:0.08)` -> `argb(rgb,0.02)`;
    dark rings rx+3/ry+3 `-15068124` -> `-13884872`; body rx/ry blend `-16448758` with rgb at
    0.12/0.05 -> 0.5/0.25.
  * 3 spiral arms, 46 points each: angle = t*(ready?0.11:0.025) + arm*2π/3 + s*5.5; pos
    centre + cos/sin * s * (rx-1)/(ry-1); alpha `(ready?1:0.45)*(0.35+0.65s)`; colour white for
    s<0.2 else blend(armRgb, white, 0.25); px, plus +1 x 0.8 alpha and +1 y 0.6 alpha when
    s>0.3; arm colour alternates rgb and stage accent rgb.
  * ready only: 5 shooting stars, period 40 ticks, phase `(t + i*40/5)/40`, seeded
    `floor*13 + i*101`; angle rand*2π + p*2.5, distance 1-p, size 2 if p<0.6 else 1, white
    alpha `0.9*(1-p)+0.1`.
  * glow radius 7 white (ready 0.9 / 0.3), ellipse outline blend(rgb, white, 0.5) alpha
    0.95/0.5, outer ellipse rx+3/ry+3 `-12766896`.
  * glass bar at x+6, y+h-12, w-12, 6, fill ready?1 : `1 - max(0, cooldown - openedTicks) /
    max(1, cooldown)`, colour rgb when ready else `15909198` (idle yellow).
* Window chrome: standard `SccContainerScreen` panel/header/stage/rail; frame colour =
  `portalRgb()` (custom colour); title `scc.gui.wormhole.title` / `_remote.title`; window does
  not pause the game (GuiContainer default); no player inventory slots; `transferStackInSlot`
  returns null; no item loss/doubling on close.
* Cooldown display counts down locally with `openedTicks` incremented every client tick:
  `remaining = max(0, cooldown - openedTicks)`, seconds = `(remaining + 19) / 20`.

## 7. Client interaction and rendering

* `WormholeClickClient`: on right-click use-item (main hand) while not sneaking and not
  spectating, and not holding a Wormhole Remote, raycast to active gates within ±1 chunk (only
  loaded chunks) around the player:
  * tunnel centre = gate pos + (0.5, 3.25, 0.5), max distance = player block reach + 1.5.
  * vector dot > 0 and <= max distance; perpendicular distance squared <= 0.95^2.
  * current block hit (`objectMouseOver`) if not MISS: if its distance is more than
    `t - 0.5`, the tunnel is behind a block (not aimed); skip.
  * nearest t wins. If found, send `WormholeOpenMessage` for that gate position and swing hand;
    no block placement/item use runs in the original. The port cannot cancel the vanilla 1.7.10
    right-click event, so it sends the open packet and lets vanilla process the click as well;
    an empty hand or non-block item only uses the air, while a held block can still reach a far
    block behind the tunnel (documented replacement).
* Server `WormholeOpenMessage`: player in reach of gate, loaded active gate tile, eye distance
  to tunnel centre <= (block reach 4.5/5.0 + 2.5 = 7.0/7.5), spawn protection
  (`MinecraftServer.isBlockProtected`, 1.7.10 replacement for `mayInteract`) and BUILD right on
  network; opens gate window. Base right-click opens without the tunnel-centre check (the
  original base `useWithoutItem` has no protection check either).
* Gate renderer (`WormholeRiftRenderer` TESR):
  * only when block active; time = world total time + partialTicks (0 when animations disabled
    in original `SccConfig.starAnimations`; the port has no global animation toggle, always uses
    time) + `posLong & 255`.
  * tunnel centre (0.5, 3.25, 0.5); radius 1.0.
  * vertical beam ribbon from (0.5, 1.0, 0.5) to (0.5, 3.1, 0.5), width 0.75/0.25, blue
    `shift(4156415,228,c)` and pale `shift(13825791,228,c)` at alpha
    `0.18 + 0.06*sin(t*0.31)` and *1.6, using additive glow beam texture.
  * 7 tunnel layers (6..0): radius = `(pow(0.8, layer))`, z offset = `-1.5*layer/6`, rotation
    `wrap(t)*0.025*(1+layer*0.45) + layer*0.55`; layer 0 uses frame 0, others frames 1..3;
    texture `wormhole_tunnel_<color>.png` (5 frames, 32x32 each; u range frame/5..(frame+1)/5);
    colour mix from white to white-blue `shift(12101887,228,c)` by `layer/6*0.6`; dark blend
    render type in original (port uses normal alpha blend, tunnel is dark translucent).
  * layers below the preview (when preview present) start at layer 1 instead of 0; preview quad
    in the centre at 0.97 radius.
  * additive glow quad at z=0 radius 1.9*1.0 with pulse `0.94+0.06*sin(t*0.08)`, blue
    `shift(4156415,228,c)` alpha 0.35; another at z=-1.5 radius 0.75*pulse, cyan
    `shift(5234943,228,c)` alpha 0.7; another at z=-1.5+0.01 radius 0.42*pulse with tunnel
    texture near end, white alpha 0.95.
  * 14 voxel motes: `u = t*0.012 + i/14 + (i*0.37 % 0.1)`, fraction; radius
    `0.88 * pow(0.8, frac*6)`, angle `i*2.4 + frac*5.5 + wrap(t)*0.03`, z = -1.5*frac + 0.02,
    half size `0.045*(1 - frac*0.6)`, colour pale/cyan (i%3==0 pale else cyan) alpha
    `0.9*(1-frac)`.
  * preview surface replacement: see section 8.
  * render bounding box: tile position inflated 2 x/z and expanded 5 up.
  * GL state: push/pop attributes; restore matrices, lightmap, blend, depth, texture, alpha,
    shade, cull, fog, colour.
* Portal entity renderer:
  * animated quadratic rift (crack texture) + additive glow + white edge glow + voxel sparks +
    electric arcs; 9 ambient voxel sparks, arcs emitted every 3 ticks when scale > 0.4; flat
    ground glow at y+0.03.
  * opening scale over 12 ticks `sin(p*π*0.62)*1.1`, then 1.0; closing `1-p^2`.
  * quad orientation faces camera around Y; width half 0.66, height half 1.15, centre y+1.15.
  * glow quad behind (z=-0.02) size 1.0*scale^2+0.35 x 1.5*scale, violet alpha
    `0.42*flicker`; crack frame advances every 2.5 ticks (8 frames), u frame/8..(frame+1)/8,
    v 0..0.5; slight x shift `±2 * 0.008`; flicker 0.55 when frame hash %7==0 else
    `0.85+0.15*sin(t*0.9)`; edge glow 1.05/1.02 scale white alpha 0.8*flicker.
  * textured at full light (lightmap 0xF000F0; renderer `getBlockLightLevel` returns 15).
  * custom name: `func_147906_a` label above entity if custom name visible.

## 8. Recipes, sounds, language, config

### Recipes

Shaped 3x3, `wormhole_gate` (1):
```
E M E     E = ender eye (2)
C A C     M = dark matter (1)
C D C     C = obsidian (4)
          A = network antenna (1)
          D = ender pearl (1)
```
Shaped 3x3, `wormhole_remote` (1):
```
M D M     M = dark matter (2)
E T E     D = dimensional upgrade (1)
C G C     E = ender eye (2)
          T = wireless terminal (1)
          C = crying obsidian (2)  -> 1.7.10: et futurum:crying_obsidian or obsidian fallback
          G = wormhole gate (1)
```
Both use standard Forge shaped recipes (`ShapedOreRecipe`/`ForgeCrafting.Definition`) so NEI's
standard crafting handler displays them; no custom `IRecipe`. `NeiRecipePagesTest` counts 232 tab
entries and collects `WormholeRecipes` ids as covered.

### Sounds

`scc_unofficial:sounds.json` entry:
```json
"wormhole_jump": {
  "subtitle": "subtitles.scc.wormhole_jump",
  "sounds": [{"name": "scc_unofficial:forge_collapse", "stream": false, "pitch": 1.7, "volume": 0.8}]
}
```
`SccSoundEvents.WORMHOLE_JUMP = event("wormhole_jump")` and added to `ALL_PLAYED_EVENTS`.
1.7.10 multiplies entry volume/pitch with the call volume/pitch and clamps pitch to 0.5..2.0
(original effective pitch 2.125 -> 2.0 clamp). 1.7.10 has no `portal.ambient`; portal ambience
uses vanilla `portal.portal` at the same volume/pitch; close uses `scc_fx:beacon_deactivate`
0.8/1.3; open local uses `scc_fx:beacon_activate` 0.6/1.6
and `wormhole_jump` 0.9/0.7; jump uses `wormhole_jump` 0.8/1.0 or 1.25 and
`mob.endermen.portal` 0.5/0.6.

### Settings (server, `/scc <name> [value]`, saved in `config/scc_unofficial_controller.cfg`)

| Name | Default | Range | Meaning |
|---|---|---|---|
| `wormholeBase` | 1000 | 0..100000000 | FE every jump costs |
| `wormholePerBlock` | 10 | 0..1000000 | FE per block same dimension |
| `wormholeDimension` | 50000 | 0..1000000000 | FE flat cross-dimension |
| `wormholeCooldown` | 5 | 0..3600 | seconds between gate jumps |
| `wormholeLeashed` | true | bool | leashed animals travel along |
| `wormholeRemoteCost` | 150 | 0..10000 | % of gate price |
| `wormholeRemoteCooldown` | 30 | 0..3600 | seconds before next rift |
| `wormholeRemoteOpen` | 10 | 2..120 | seconds a rift stays open |
| `wormholeRemoteShared` | true | bool | others may use a rift |
| `wormholePreview` | true | bool | destination picture inside tunnel/rift |
| `wormholeBlockedDimensions` | `-28,-29,-30,-31,-32` | comma separated ints, empty/none = none | forbidden departure/destination dimensions |

`ControllerConfig` keeps the same apply/show/save/load/copy rules; booleans accept
on/off/true/false/1/0, numbers reject out-of-range values, blocked list rejects non-integers and
more than 64 entries, deduplicates. `ControllerCommandLogic.NAMES/range/isBool` include them;
`scc.help.setting.<name>` texts live in `scc_unofficial/lang` (the help test only loads that
domain); new blocked-dimensions setting adds `scc.help.setting.wormholeBlockedDimensions` in both
languages.

### Language keys used by the port

Block/item/GUI/messages/tooltips/sound subtitles live in `assets/scc_wormhole/lang/{en_US,pt_BR}.lang`
with 1.7.10 conventions (`tile.wormhole_gate.name`, `item.wormhole_remote.name`); `/scc` help
keys stay in `scc_unofficial/lang`. Present keys (all from the original 1.7.3 texts, adapted to
1.7.10 key names where required):
`tile.wormhole_gate.name`, `item.wormhole_remote.name`, `entity.scc_wormhole.wormhole_portal.name`,
`scc.tip.wormhole_gate`,
`scc.tip.wormhole_remote`, `scc.tip.wormhole_remote.unlinked`,
all `scc.gui.wormhole.*` and `scc.gui.wormhole_remote.*` keys in the original,
all `scc.msg.wormhole.*` and `scc.msg.wormhole_remote.*` keys, `scc.gui.wormhole.color.*` (10
names + tip), `scc.gui.wormhole.dim.*` (3), `subtitles.scc.wormhole_jump`, plus the port
addition `scc.msg.wormhole.forbidden` and
`scc.help.setting.wormhole*` (11 settings). Unused original keys for features not present in
this port (advancements, Jade, starlog, JEI info pages, guide chapter, client F7 preview setting)
are not added without code.

## 9. 1.7.10 / GTNH replacements and decisions

* **Live destination preview**: 1.7.3 captures 32x24x32 chunk snapshots and renders them through
  a custom shader/FBO into the tunnel. 1.7.10 has no shader/FBO snapshot pipeline. Replacement:
  the gate renders an animated inner "window" using the original crack texture inside the tunnel
  when `wormholePreview` is true, tinted with the gate colour (preview colour synced with the
  tile); the rift renders its crack texture as before. When preview is off, the inner window
  layer is omitted. Rendered only on the client; no chunks are loaded or sent for preview.
* **F7 client toggle `scc.settings.wormholePreview`**: not added; the server setting
  `wormholePreview` (original server setting, default true) controls the gate preview layer,
  synced in the gate tile description. The portable pocket rift keeps its crack animation
  without a live window layer.
* **Window packet cap**: 1.7.10 custom payloads are limited to 32765 bytes; the window snapshot
  carries at most 128 destinations with labels trimmed to 192 UTF-8 bytes (worst case under
  29 KiB). The server still remembers up to 4096 destinations in `WormholeRules`.
* **Dragon breath particles**: 1.7.10 vanilla has no dragon breath; travel effects use 14
  purple dust particles with the same spread and velocity. The coloured 40-particle portal
  burst uses vanilla `PORTAL` particles tinted by the colour shift because 1.7.10
  `REVERSE_PORTAL` has fixed colours; the uncoloured burst uses `REVERSE_PORTAL` directly.
* **Sound pitch clamp**: 1.7.10 clamps event pitch*volume to 0.5..2.0; original effective
  `wormhole_jump` pitch 1.7 * 1.25 = 2.125 becomes 2.0.
* **Facade/Wrench**: 1.7.3 `FacadeShell` lets the gate base take a facade and Wrench remove it.
  Implemented through `FacadeItem`, `FacadeBlocks`, `BlockWormholeGate` icon/sync/drop handling
  and `PartWrenchLogic`/`ControllerHooks` hooks; the portal above the base stays when the
  facade is removed. Right-clicking the base with a block or network part places it instead of
  opening the window, matching the original empty-hand/non-block rule.
* **JEI/Jade/advancements/statistics/guide**: not part of this port's existing NEI/Jade/stat
  systems (the port has no info-page kind, no Jade, no stats/advancements in 1.7.10). Crafting
  recipes appear in standard NEI via the normal crafting handler; guides are unchanged unless
  added in a separate step.
* **Security and protection**: `SccSecurity` (BUILD right, network/inReach) and
  `PartProtection.canPlace`/`canBreak`, spawn protection and fake-player fallback follow the
  existing port's `GravityProtection` pattern; call-throughs are narrow and mirror original
  checks.
* **Energy**: `SkyPower.draw(World, NetworkView, long, boolean)` and `SkyPower.give` match the
  1.7.3 `NetworkView.drawPower/giveEnergy`: network batteries first, controller spare above
  10 % reserve. Gate raw power cost is 300 hundredths (3.0 FE/t) through
  `ControllerHooks.rawCost(Block)`, and `NetworkBlocks.isNetworkBlock` includes the gate so the
  controller, scanner and power ledger count it.
* **Temporary chunk loading**: `ChunkProviderServer.chunkExists`/`provideChunk` and
  `unloadChunksIfNotNearSpawn`/`unloadQueuedChunks`; no direct `World.mapStorage` field access
  (use `perWorldStorage` on the overworld). Never load chunks in tile NBT/validate, listings,
  link resolution, range checks, network key scanning or preview.
* **Cross-dimension**: 1.7.10 has no `Entity.changeDimension` returning an entity and
  `transferPlayerToDimension` has special `oldDim == 1` handling; the port uses
  `ServerConfigurationManager.transferPlayerToDimension` with a custom `Teleporter` for players
  and, for companions, removes the exact entity from the old world, sets its dimension/world,
  and spawns the same instance in the target world (avoiding `transferEntityToWorld`'s End
  special case and any duplicate old-chunk entry), restoring vehicles/leashes in parent-first
  order.
* **Gate NBT and entity key**: `SccLastDim` is stored as an int because 1.7.10 dimensions have
  numeric IDs (the original stores a ResourceLocation string); `SccLastPos` uses the port's
  packed x/y/z layout. The entity name key is `entity.scc_wormhole.wormhole_portal.name`.
* **Line of sight**: the original `clip(..., Fluid.NONE, ...)` ignores fluids; the port's
  `lineClear` likewise checks only block collision boxes (water/lava do not stop the ray), while
  the room check still rejects lava/fire at the rift spot.
* **Drops and preview cache**: the port has no client snapshot cache, so breaking a gate removes
  only its registry entry; the preview renderer draws an animated crack window instead of a
  chunk snapshot.
* **Network key**: 1.7.3 uses controller network view and cross-dimension views from the
  controller's own network; 1.7.10's `NetworkScanner` is same-dimension, so `WormholeNetworks`
  computes the canonical controller key (`<dim>@<x>,<y>,<z>`, minimum string) across loaded
  worlds and cross-dimension wireless bridges (transmitter/receiver with dimensional upgrades),
  checking `blockExists` before every read and never loading a chunk. If no controller is
  visible the previous key is kept unless the old controller is provably gone.
* **Voxel/StarFx**: the port's `client/star/StarFx` and `client/StarFx` primitives replace
  GuiGraphics/VertexConsumer/NeoForge star draw helpers; the gate GUI uses the existing
  `StarFx` stage/ellipse/glassBar primitives and `SccContainerScreen` chrome/rail. World TESR
  draws with `Tessellator` + `GL11` (no MultiBufferSource), restores full GL state.
* **NEI info pages**: not present in the port's NEI implementation (no info-page kind); both
  recipes are standard Forge shaped recipes shown by NEI's crafting handler. `NeiRecipePagesTest`
  is updated to 232 tab entries and covers the `WormholeRecipes` ids.
* **GTNH forbidden dimensions**: default list blocks Galacticraft/GalaxySpace rocket dimensions
  `-28..-32`; configurable to include any GTNH progression dimension IDs. Both entering and
  leaving a blocked dimension are refused before spending power.

## 10. Reviewer checklist in the real game

This checklist is for a manual reviewer; the automated tests never start a client or server.

1. **Dedicated server without optional mods**: start the 1.7.10 GTNH instance (or a minimal
   1.7.10 Forge server) with only the port's required modules; confirm `scc_wormhole` loads after
   `scc_unofficial` and `scc_terminals`, no client class is requested on the server, and a
   reconnect/restart keeps placed gates and their names/colours in `scc_wormhole_gates`.
2. **Creative tab, names and recipes**: in the SCC tab, Wormhole Gate and Wormhole Remote appear
   immediately after the Wireless Receiver; check both EN and PT_BR names, tooltips, animated item
   texture, and both shapes in NEI (`EME/CAC/CDC` with 2 eyes/1 dark matter/4 obsidian/antenna/
   ender pearl; `MDM/ETE/CGC` with 2 dark matter/dimensional upgrade/2 eyes/wireless terminal/
   2 crying-obsidian-or-obsidian/gate). Check `/scc help settings` and `/scc list` list all 11
   wormhole settings and `/scc wormholeBlockedDimensions` edits/validates them.
3. **Gate block and window**: place a gate and connect a controller (and cables/antenna) so the
   gate is active: observe light 7, animated side/top sprites, tunnel beam/layers/motes and two
   portal particles per tick. Without a live network it is dark/inactive and the tunnel is gone.
   Right-click the base or the tunnel centre: window must be 280x220, not pause the game, have no
   player inventory slots and not lose/double items. Check rename (field/Enter/Escape, 48-char
   limit, custom anvil name), ten colour swatches, sort Order/Nearest, scrolling with >5 gates,
   empty text, power/cooldown/info line, row costs/markers, tooltips wrapping at 200 px, and the
   stage ellipse/spiral/shooting-star/glass-bar drawing and state restore.
4. **Gate travel**: place a second gate on the same network; verify list distance/dimension/cost
   (1,000 + 10/block; 50,000 cross-dimension; remote 150%; power factor applies) and the
   top-of-gate/within-two-blocks safe landing (no lava/fire/suffocation/overlap; blocked landing
   message). Jump with empty hand and with a vehicle/passenger, a leashed animal, and loose items
   in the tunnel: all arrive at the target, mounts/leashes restore, no one is lost/doubled/stuck
   in a wall. Verify power is drawn only from network batteries/controller spare above the 10 %
   reserve, insufficient power/offline/departure-or-target-blocked/cooldown refuse without charge,
   the target chunk loads briefly and releases on failure, and both gates emit redstone 15 for one
   second on jump/arrival. Test a gate in an unloaded chunk listed from `WormholeGates`, a broken
   gate removed from the list, a facade applied/removed with Wrench, and a third gate in the
   Nether/End behind a wireless transmitter/receiver with a Dimensional Upgrade (set
   `wormholeBlockedDimensions` empty if testing a normally blocked dimension).
5. **Wormhole Remote and pocket rift**: link the remote to an antenna and to a gate, test range
   (network antenna range/dimensional upgrade; gate fallback 32 blocks; out-of-range warnings)
   and tooltip. Open the 280x196 window, verify remote prices, cooldown; pick a gate and check a
   rift opens 2.5 blocks ahead on solid open ground, with crack/flame animation, particles,
   local join sounds and 10-second life. Walk in as owner and as another player with shared
   on/off: arrive at target gate top, use/used flag prevents refund, cooldown blocks a second
   opening; unused rift closes target-gone/offline with refund; timeout closes without refund;
   protection/spawn protection/no-room/forbidden target refuse without charge; non-owner private
   warning repeats; a new rift closes the owner's old one without refund; check the teleport
   feedback and remote cooldown after opening/entering.
6. **Settings and edge cases**: toggle `/scc wormholePreview off` and confirm the gate inner
   window disappears; toggle `wormholeLeashed`, `wormholeRemoteShared`, `wormholeCooldown`,
   `wormholeRemoteOpen`, `wormholeRemoteCost`, `wormholeBlockedDimensions` and verify live
   behaviour/messages; check `/scc` suggestions/status for non-operators; test gate/remote window
   messages after rename/colour, chunk unload/reload, world restart, and a corrupted/oversized
   network window payload is rejected safely. Observe client FPS/log for shader/GL state errors
   from the tunnel and rift renderers; this headless session cannot verify any rendering, sound,
   particle or dedicated-server runtime behaviour.
