# Wireless restock, antenna/transmitter windows and quarry survey UI

Port of rows 9 and 10 of [missing-parts.md](missing-parts.md) against SCC 1.7.3 only. Everything below is
server-authoritative, validated on the server and bounded on the wire; no client-only class is touched by
common code.

## Wireless terminal restock

* Sneak-right-clicking a `WirelessTerminalItem` opens `RestockScreen` (GUI id 17 in `TerminalGuiHandler`);
  a normal right-click still opens the terminal window. Opening requires a linked terminal within 64 blocks
  that the player may build at.
* The window edits the terminal's own `scc_restock` NBT: item entries (up to 9, amount 1..9999), fluid and
  energy refill switches, magnet and feeding switches with blacklist/whitelist filters and a feeding mode.
  The full config is sent back as one bounded `RestockMessage`; malformed or oversized payloads are rejected
  and never partially applied. Item identity is the registry name, damage and (if present) compressed NBT;
  compressed NBT is capped at 1200 bytes / 2048 characters.
* `RestockTicker` runs on `TickEvent.PlayerTickEvent` only on the logical server, only at phase `END`, every
  fifth game tick and, per player, on `(ticksExisted + entityId) % 40 == 0`. It first checks for a linked
  active terminal with a matching config before touching the inventory or network.
  * Items pull from linked networks through `ItemStore` up to the requested amount.
  * Fluids pull through `NetworkFluids` + `FluidContainers`, 1000 mB per container, and only fill empty tanks
    when the network holds exactly one fluid kind, so no fluid is created, voided or mixed.
  * Energy charges `StellarGear`/`PoweredGadget` items and (by reflection, never a hard dependency) CoFH
    `IEnergyContainerItem` items, returning unused energy to the network.
  * Feeding consumes one food item with nutrition (skipping harmful potions), respects the list filter and
    mode (no waste / when hurt / waste 1, 2, 4), and drops leftovers on the ground rather than losing them.
* `MagnetPickup` listens to `EntityItemPickupEvent`: with a linked terminal whose config enables the magnet,
  within antenna range and with the insertion right, matching drops are inserted as a copy into the network
  view. A full take zeroes the stack and marks it dead (1.7.10's event is not cancellable), a partial take
  reduces the stack to the remainder, and items thrown by the same player are ignored. A 10-tick per-UUID
  cache avoids repeated network work.
* `key.scc.toggle_magnet` (category `key.categories.scc`) is intentionally **unbound** by default
  (`Keyboard.KEY_NONE`), matching the original and avoiding every GTNH default binding collision. Players
  can bind it in Options > Controls; the client sends `WirelessToolMessage` action 1, and the restock
  window's feed control uses action 4.

### Not possible in 1.7.10 (documented, not faked)

* **FTB Quests reporting**: FTB Quests does not exist for 1.7.10. The quests toggle is kept as a decoded
  config flag for NBT round-tripping but is not shown and nothing is reported.
* **Mending / liquid-XP repair**: 1.7.10 has neither Mending nor liquid XP. The repair flag is preserved in
  NBT only; the repair control is omitted.
* **Curios slots**: only the player's main inventory (36 slots) is scanned.
* **Mekanism chemicals**: only `IFluidContainerItem` fluid containers are filled; Mekanism gas/chemical
  containers are untouched.
* **Filled buckets**: plain buckets are not filled; only `IFluidContainerItem` containers are supported.

## Network antenna and wireless transmitter windows

* Empty-hand right-click on `BlockNetworkAntenna` (server side, within reach) opens `NetworkAntennaScreen`
  (GUI id 18); the antenna's range, amplifier count and network power are synced through its description
  packet. The link slot accepts a wireless terminal or supported gadget via `LinkTargets`; linking and
  unlinking are validated server-side (`AntennaActionMessage`, actions 0/1) for distance, security rights
  and a present slot item. Unlinking and closing return the item to the player or drop it, never deleting
  the item. Upgrade displays are virtual (not container slots) and their tooltips explain the amplifier
  requirement.
* Sneak-right-click on `BlockWirelessTransmitter` with a receiver toggles that player's default transmitter;
  empty-hand normal use sends a `TransmitterViewMessage` (bounded to 512 rows) for the clicked transmitter.
  The screen lists receiver positions sorted, with live/idle/asleep/out-of-range counts, the player's
  default marker, the transmitter security state and result/confirmation dialogs.
* `WirelessReceivers` (`WorldSavedData` `scc_wireless_receivers`, capped at 20000 entries) stores default
  transmitters, known receiver owner/link pairs and pending relinks in the overworld's map storage. Receiver
  block placement derives the owner from the held link's controller or the item owner, and a receiver whose
  transmitter is missing waits in the pending set until the named receiver is loaded in its dimension.
* `TransmitterActionMessage` (0 refresh, 1 toggle default, 2 relink) re-checks distance, existence, security
  and build rights on the server before changing anything. Relinking itself is server-side and verified;
  the screen confirms first and reports per-row results (moved / will follow on load / skipped /
  out-of-range / no-security / unknown owner etc.).
* `WirelessText.formatPower` keeps the original two-decimal power formatting; `dimensionLabel` resolves
  dimension names safely, and all coordinates/counters use the client-side `SccGui.num` formatter, never
  server-side locale formatting.

## Quarry survey tool

* `QuarrySurveyItem` right-click opens `QuarrySurveyScreen` (client-side via `SccPort.proxy.openSurvey`,
  closed cleanly), on a server-side payload check; shift-right-click links a quarry or marks corners A/B,
  and shift-right-click in the air clears the points.
* The survey window shows the six quarry fields (width, length, depth, ahead, side, height) with sliders and
  typed numbers, live clamps to the tier's limits and the quarry's own maximum size, reset/close buttons,
  and a map sketch. `QuarrySurveyOverlay` renders the reach/area boxes, corner markers, hovered block and
  size labels in the world. `QuarrySurveyMessage` sends exactly six bounded integer fields; the handler
  checks that the sender still holds a survey tool before applying/clamping them, then marks the item
  changed. Input changes are coalesced and flushed every 3 ticks and on close.
* `Survey` preserves the old constructor and legacy NBT keys (`x,y,z,facing,dimension,tier,fields,a,b`)
  while adding `size,minY,maxY,a,b,custom`; malformed buckets are rejected. `QuarrySurveyItem` still uses the
  existing `QuarryEngine` orientation rules (`front = facing`, `back = facing + 2`, `right = facing + 1`).
* Corner B must fit the block-reach box and the tier limits; clicks outside the reach give the original
  reach message and leave the marked points unchanged. Corrupted/oversized tags are ignored safely.

## Packet and security summary

| Message | Channel | Bounds |
| --- | --- | --- |
| `RestockMessage` | `scc_wireless` 0 | max 16384 encoded chars / 32760 bytes, 9 entries/filters, want 1..9999 |
| `WirelessToolMessage` | `scc_wireless` 1 | actions 0/1/4, no payload |
| `AntennaActionMessage` | `scc_wireless` 2 | actions 0/1, antenna position, distance <= 64, security/rights on server |
| `TransmitterActionMessage` | `scc_wireless` 3 | actions 0/1/2, position, distance <= 64, security/rights on server |
| `TransmitterViewMessage` | `scc_wireless` 4 | max 512 rows, states 0..15, bounded strings, minimum length 41 bytes |
| `QuarrySurveyMessage` | `scc_sky` 1 | exactly 6 ints, held survey tool required, values clamped server-side |

All message handlers reject malformed lengths/states instead of throwing; every GUI action re-resolves the
world, block/tile entity, player distance and security on the server. GUI ids 17/18 were added to
`TerminalGuiHandler` to avoid touching shared id files.

## Tests

Focused tests cover config parsing/encoding and malformed payloads, message round-trips and truncation,
restock ticking (including a random item conservation loop and an inventory-read counting idle check),
receiver storage/state classification, survey orientation/clamping/NBT and corner callbacks, and the fixed text widths of all four windows in `en_US` and `pt_BR`. Run them with the
focused `--tests` filters described in `docs/WORKFLOW.md`.

## Feeding that knows the player (own addition, not in the original)

- Spice of Life and AppleCore are read by reflection in `wireless/FoodMemory`; without them every food counts as usual.
- Order: food never eaten (it can give extra hearts), then food still worth its full value, then food the player is
  tired of. Within one group the highest saturation wins, with the values AppleCore gives for this player.
- "Cook new food" (off by default) lets the network make one piece of a food the player has never eaten. Nothing is
  made while such a food lies in storage or is on its way. It needs a controller and a crafter.
- The Cooking Oven of Cooking for Blockheads is a machine of its own, as it takes food only. Fridge, counters and
  cabinets are plain inventories for a connector; the two halves of a large fridge are counted once.
- Spice of Life writes "not yet eaten" and "eaten so often" into every item tooltip, so the terminal shows it already.
