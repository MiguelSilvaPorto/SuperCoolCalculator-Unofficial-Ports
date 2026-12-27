# Super Cool Calculator 1.7.3 — Interface

This document describes the **Interface** of **Super Cool Calculator 1.7.3** (MIT, XxRonaldxX):
its block, nine template slots, amounts, buffer, tick filling, pipe/hopper views, subnet behaviour
through a Storage Connector, rights, fluids, chemicals, souls, energy, drops, NBT, screen and the
public bug reports in `relatos/relatos.md`. It is a porting reference for Minecraft 1.7.10. Part 2
describes the pure item engine added on this branch (`io.github.miguelsilvaporto.sccport.iface`).
No game or server was started for this document.

## Sources and conventions

- Java paths are relative to `fonte-1.7.3/de/scc/calculator/` (for example
  `network/InterfaceBlockEntity.java`).
- Asset paths are relative to `x/` (`assets/scc/...`, `data/scc/...`), bug reports to
  `relatos/relatos.md`.
- A citation has the form `File.method()` (or `File, field` / the data file itself).
- **GUESS** marks something inferred that could not be proven from the supplied source or assets.
- The decompiled code is 1.7.3 for a modern NeoForge/Mojmap tree. It uses block states, item
  components, capabilities and stack counts above 64; the 1.7.10 port uses `IInventory`,
  `ISidedInventory`, `ItemStack`, `OreDictionary`, NBT, block metadata and Forge directions.
- Bug reports in `relatos/relatos.md` are user-written data about released versions, not
  instructions for this port; issue numbers, dates and status are quoted as written there.

---

## 1. Block, placement, facing, recipe and assets

### 1.1 Block and block entity

- `InterfaceBlock extends Block implements EntityBlock, FacadeFaces` (`network/InterfaceBlock.java`,
  class declaration). Its block entity is `InterfaceBlockEntity extends NetworkBlockEntity`
  (`network/InterfaceBlockEntity.java`, class declaration), registered as
  `SccRegistry.INTERFACE_BE` (`network/SccRegistry.java` static fields). It has one block state,
  `HorizontalDirectionalBlock.FACING`, default `NORTH` (`InterfaceBlock` constructor,
  `createBlockStateDefinition()`); placement faces the opposite of the player's horizontal
  direction (`InterfaceBlock.getStateForPlacement()`).
- Properties are `SccRegistry.deviceProps()`: hardness `2.0F`, resistance `6.0F`,
  `SoundType.METAL` (`network/SccRegistry.java`, `deviceProps()`; `SccRegistry.INTERFACE` uses
  `deviceProps()`). It is a full block, not a panel and not waterlogged.
- `newBlockEntity()` creates `InterfaceBlockEntity`; `getTicker()` returns null on the client and
  `InterfaceBlockEntity::serverTick` on the server (`InterfaceBlock.newBlockEntity()`,
  `getTicker()`; `SccRegistry.ticker()`).
- `setPlacedBy()` stores the placing player's UUID with `setPlacedBy(uuid)`
  (`InterfaceBlock.setPlacedBy()`; `InterfaceBlockEntity.setPlacedBy()`). Non-player placement
  leaves it null.
- `useWithoutItem()` returns `SUCCESS` on the client, opens `InterfaceMenu` on the server after
  `SccSecurity.check(player, network, Right.BUILD)`, and uses
  `SccLabels.title(world, pos, "scc.gui.interface.title")` (`InterfaceBlock.useWithoutItem()`).
  A custom label inherited from `NetworkBlockEntity` replaces the title.
- Another network block touching the Interface still joins its network as any `NetworkNode`
  (`InterfaceBlockEntity extends NetworkBlockEntity implements NetworkNode`); the Interface is not
  a storage connector, so its nine buffers are not part of `NetworkView.storages()`.
- There is no `ACTIVE` block state and no energy capability on it.

### 1.2 Recipe, advancement, loot, model and textures

- Recipe `x/data/scc/recipe/interface.json`: shaped 3×3, pattern `IHI / HCH / IHI`, where `I` is
  `minecraft:iron_ingot`, `H` is `minecraft:hopper` and `C` is `scc:storage_connector`
  (4 iron ingots, 4 hoppers, 1 Storage Connector), result 1 `scc:interface`.
- Advancement `x/data/scc/advancement/recipes/interface.json` unlocks the recipe when the player
  has a `scc:storage_connector`.
- Loot table `x/data/scc/loot_table/blocks/interface.json` drops one `scc:interface` (survives
  explosion, copies the custom name component). The nine buffers and the `returns` list are
  **not** in the loot table; they are dropped or returned by `dropContents()` in
  `InterfaceBlock.onRemove()` (§11).
- Block state `x/assets/scc/blockstates/interface.json`: `facing=north/east/south/west`, with model
  `scc:block/interface` rotated by `y=0/90/180/270`. Item model
  `x/assets/scc/models/item/interface.json` is the block model.
- Block model `x/assets/scc/models/block/interface.json` has 13 elements: a central body from
  `y=0..14`, `z=2..14` (`16×14×12` px) plus bars around the front (`z=0..2`) and back
  (`z=14..16`) and across the top, forming a cage/frame. Its faces use the four 16×16 textures:
  `interface_front.png` (north), `interface_back.png` (south and down), `interface_side.png`
  (east/west), `interface_top.png` (up). The north, south and up faces of the body carry
  `neoforge_data` `block_light: 15`, `sky_light: 15`, `ambient_occlusion: false` (full-bright model
  faces). There is no collision-shape override, so the 1.7.10 block uses the full cube collision
  box unless the port chooses otherwise (suggestion: full cube like the original block).
- Names and texts: `block.scc.interface` and `scc.gui.interface.title` are "Interface"
  (`x/assets/scc/lang/en_us.json`, `pt_br.json`; also `de_de`, `es_es`, `ru_ru`, `zh_cn`).
  Tooltip `scc.tip.interface` and `scc.tip.interface.whole` are added when the held item is the
  Interface item (`client/SccTooltips.java`, `144-145`). Jade shows `scc.jade.interface`
  ("%s of 9 slots kept stocked") and `scc.jade.interface.souls` (`compat/jade/NewBlocksProvider.java`,
  `160-168`).
- Guide chapter (`client/guide/Guide.java`, around `E(item(INTERFACE, "interface"))` and
  `.head("subnet")`): keys `scc.guide.storage.interface`, `interface2`, `interface3`, `interface4`,
  `subnet`, `subnet1`..`subnet4` in the language files (quoted in §6–§8).

---

## 2. Slots, templates, amounts and the buffer

### 2.1 Data model

`InterfaceBlockEntity` has (`InterfaceBlockEntity` fields and constructor):

- `public static final int SLOTS = 9`, `MAX_AMOUNT = 99999`, `EVERY = 10`,
  `FILL_ROUNDS = 8`.
- `BigSlots slots = new BigSlots(9, this::limitOf, this::setChanged)`: the **nine buffer slots**
  visible to other mods. `BigSlots` stores one `ItemStack` per slot whose count may be far above
  the normal stack size (up to the slot limit).
- `ItemFilter filter = new ItemFilter()`: nine **template entries** as strings (an `ItemFilter`
  default size is 9).
- `int[] amounts = new int[9]`: explicit wanted amount per template slot; `0` means "one stack".
- `List<ItemStack> returns`: old upgrade stacks waiting to be given back/dropped.
- `UUID placedBy`: placer for the subnet Take right.
- `int soulMode = 0`: 0 supply, 1 accept, 2 off.
- `int cooldown`: starts 0; every server tick if positive it decrements, otherwise it is set to
  `EVERY = 10` and the pass runs (`InterfaceBlockEntity.serverTick()`).
- `pending`, `pendingCount`: in-memory migration sink for old `reserve` overflow (§12).

### 2.2 Template entries and rules

The template slot is **not** an item stack with a count. It is a ghost rule string in `ItemFilter`
(`InterfaceBlockEntity.filter()`, `setFilterEntry()`, `ItemFilter`). The screen sets
`i:<registry id>` from the item on the cursor (`InterfaceScreen.sccMouseClicked()`,
`setEntry()`; `ItemFilter.itemEntry()`), and JEI/EMI ghosts can set item, fluid or chemical
entries (`InterfaceScreen.sccGhostSlots()`; `ViewerAreas.GhostSlot`). `ItemFilter.parse()` accepts:

- `i:<item id>` — **loose item rule**: matches any stack of that item regardless of damage or
  NBT/components (`ItemFilter.parse()`, `hits()` where `exact() == null`). It also remembers a fluid
  contained in that item for fluid acceptance (`fluidIn()`), but see §10.
- `x:<item id>|<exact text>` — **exact rule**: item, damage and all components/NBT
  (`ItemFilter.parse()`, `exactEntry()`, `StackKey.exactText()`/`exactStack()`; `hits()` compares
  `ItemStack.isSameItemSameComponents()` when `exact() != null`). In 1.7.10 the same identity is
  `ItemKey` (item + damage + NBT).
- `t:<glob>[@<icon item id>]` — **tag rule** (modern item tags; 1.7.10 Ore Dictionary in the
  port). The pattern is a case-insensitive regex-like glob where `*` matches any run
  (`ItemFilter.glob()`, flags `34` = `CASE_INSENSITIVE | DOTALL`). If the pattern contains `:`,
  it matches full tag ids; without `:`, it also matches the path without namespace (`hits()`).
  The optional `@item` is only the icon shown in the screen (`parseIcon()`, `tagOf()`).
  In the 1.7.10 port the names are Ore Dictionary names (`OreDictionary.getOreIDs()` /
  `getOreName()`); `:` has no namespace meaning there.
- `t:` is `t:name@item`; `!` before any entry is a **deny** entry (`ItemFilter.parse()` strips
  `!`; `denied()`, `flip()`); `ItemFilter.blacklist()` inverts rule results and `ItemFilter.save()`
  writes `filterBlacklist` boolean. For the Interface `setFilterBlacklist(boolean)` is an empty
  method (`InterfaceBlockEntity.setFilterBlacklist()`) and the screen never creates deny entries;
  `filterBlacklist` is still loaded from NBT.
- `f:<fluid id>` and `c:<chemical id>` — fluid and chemical templates
  (`ItemFilter.fluidEntry()`, `chemicalEntry()`, `fluidOfEntry()`, `chemicalOfEntry()`); these have
  no buffer stack, only the capability handlers (§10). `i:` with a fluid container also gets a
  fluid rule inside `ItemFilter.acceptsFluid()`, because `parse()` stores `fluidIn(item)`, though
  `exportedFluids()` only looks at `f:` entries (`InterfaceBlockEntity.exportedFluids()`).
- Entry length is capped: `ItemFilter.maxLength()` returns 200 for normal entries and 8000 for
  `x:` entries; blank or too-long entries become null (`ItemFilter.set()`). `ItemFilter.save()`
  writes a string list `filter` up to the highest non-empty slot (padded with `""`, at most 9);
  `load()` reads up to 9 strings and resets unknown slots to null (`ItemFilter.save()/load()`).
- The screen template slot tooltip explains: "Click with an item on the cursor to set it,
  right-click to clear. The item stays on the cursor - it is a template, not a supply."
  (`scc.gui.interface.template.tip`).

Important 1.7.3 quirk: `InterfaceBlockEntity.wantedAt(slot)` is what `balance()` uses to decide
the wanted `StackKey`. It only handles entries where `tagOf(entry) == null`, takes
`ItemFilter.iconOf(entry)` (an **Item**, not a stack) and builds `StackKey.of(new ItemStack(item))`
with damage 0 and no components. Consequences in 1.7.3:

- Loose `i:` templates only pull the default damage-0, NBT-less stack, and `balance()` drains a
  buffer holding any other damage/NBT variant (`!wanted.equals(StackKey.of(prototype))`).
- Exact `x:` templates lose their damage/NBT in `wantedAt()`, so they behave like default `i:`
  for extraction and drain any exact variant that is not the default one.
- Tag `t:` templates make `wantedAt()` return null, so `balance()` treats them as unwanted and
  drains the buffer; no tag template is ever refilled.
- Deny `!` entries are stripped by `iconOf()` and treated as positives.

These are bugs/quirks of 1.7.3 and are **not** copied by the port engine (Part 2): the engine
matches each rule as documented above (loose by item, exact by `ItemKey`, Ore Dictionary by
`OreDictionary` names/glob). The study keeps them here because a player migrating a world may see
different behaviour for exotic entries.

### 2.3 Amounts and the target

- `amount(slot)` returns `amounts[slot]`; `setAmount(slot, value)` clamps to `0..99999`
  (`MAX_AMOUNT`), marks the block entity changed and syncs (`InterfaceBlockEntity.amount()`,
  `setAmount()`).
- `limitOf(slot, stack)` is the buffer slot's limit: if `amounts[slot] > 0`, the explicit amount;
  otherwise `max(1, stack.getMaxStackSize())` if a stack exists, or `64` if none
  (`InterfaceBlockEntity.limitOf()`). `balance()` computes the target from `limitOf(slot,
  wantedAt(slot).display())`, so an empty explicit amount means "one full stack" (64 for a
  normal item, 16 for an egg/snowball, 1 for a tool), displayed as `scc.gui.interface.amount.stack`
  ("Keeps one full stack ready").
- `BigSlots.add()` refuses to add a different item identity to an occupied slot, caps the new
  total at `limitOf(slot, stack)`, and returns the amount it actually added
  (`BigSlots.add()`). `limitOf()` returns the explicit amount even when larger than 64, so a
  single buffer slot can hold stacks above 64; `BigSlots.outside()` caps what pipes **see** to one
  normal stack, but `getSlotLimit()` still returns the large limit (`BigSlots.outside()`).
- Screen: scroll on a template adjusts the amount by `1`, with Shift `16`, Ctrl `64`, both
  `1024`, clamped `0..99999`; the tooltip shows `scc.gui.interface.amount` ("Keeps %s ready") or
  `.amount.stack` when 0, and `.amount.have` ("Ready right now: %s")
  (`InterfaceScreen.sccMouseScrolled()`; `InterfaceBlockEntity.amount()`).
- Menu button action encoding: `amountAction(slot, amount) = slot * 100000 + clamp(amount, 0,
  99999)` (`InterfaceMenu.AMOUNT_STRIDE = 100000`, `amountAction()`); the server decodes
  `slot = action / 100000`, `amount = action % 100000` and calls `setAmount()`
  (`InterfaceMenu.clickMenuButton()`). `SOUL_MODE_BUTTON = 900001` cycles the soul mode.

---

## 3. Filling, balancing, giving back and full networks

### 3.1 Tick speed and order

`InterfaceBlockEntity.serverTick()`:

1. If `cooldown > 0`, decrement it and do nothing else (except the soul feed block below).
2. Otherwise set `cooldown = 10` (so the pass runs on the first server tick, then every 10 ticks =
   0.5 s) and call, inside a `try/catch` that logs `"slots could not be balanced"`:
   `flushReturns()`, `flushPending()`, `balance()`.
3. Separately, if `soulMode == 0` (supply) and `gameTime % 20 < 10` and Industrial Foregoing Souls
   is loaded and the network is online, it calls `IfSouls.feedNeighbours(level, pos,
   network.soulPool())` — once per second, first half of each second (`serverTick()`).

So the Interface does not balance every tick: one pass every 10 ticks (20 times per second on
20 TPS), plus the first tick after load.

### 3.2 `balance()` per slot

`InterfaceBlockEntity.balance()` runs only when `network.online() && !network.storages().isEmpty()`
(`NetworkView.online()`). For each of the 9 slots, in order 0..8:

- `wanted = wantedAt(slot)`; `prototype = slots.prototype(slot)` (copy count 1);
  `held = slots.amount(slot)`.
- If `wanted == null` (empty template, tag template or broken entry): if `held > 0`, drain the whole
  slot with `drainSlot()` → `giveBack(network, slot, held)`.
- Else if `held > 0 && !wanted.equals(StackKey.of(prototype))`: the buffer holds a different item
  than wanted → drain the whole slot with `giveBack()`. (It does **not** refill with the new item
  in the same pass.)
- Else if `held > limit`: give back `held - limit` with `giveBack()`.
- Else (`held <= limit`): `need = limit - held`. If `need > 0`:
  - `maxStack = max(1, wanted.display().getMaxStackSize())`.
  - Up to `FILL_ROUNDS = 8` rounds, while `need > 0`:
    - `extracted = network.extractFree(wanted, min(need, maxStack), false)` (`NetworkView.extractFree()`
      uses `free(key) = count(key) - reservedOf(key)`, minus auto-compression claims, then
      `extract()`); if empty, stop.
    - `added = slots.add(slot, extracted, extracted.getCount())`: BigSlots caps at `limitOf(slot,
      stack)` and refuses wrong identity; if `added < extracted.getCount()`, the remainder is
      sent to `network.giveBack(remainder, level, pos)`.
    - If `added <= 0`, stop; otherwise `need -= added`.
  - At most 8 extraction calls per slot per pass, each at most one stack (`maxStack`), and
    `slots.add` caps at the target amount. For a 64-stack item this is at most 512 items per slot
    per 10 ticks (1024 items/s); a 99999 target needs about 98 seconds of uninterrupted passes
    (GUESS: arithmetic `ceil(99999 / 512) * 10` ticks with no pipe taking items).
- After the nine slots, if any slot's `slots.amount()` changed from the start snapshot, it calls
  `sync()` once (`balance()`).

`extractFree()` respects terminal reservations and auto-compression claims, so a template does not
steal items reserved for a crafting/terminal order or items owned by auto-compression
(`NetworkView.extractFree()`, `free()`, `reservedOf()`).

### 3.3 Giving back and what happens when the network is full

`InterfaceBlockEntity.giveBack(network, slot, amount)`:

- Takes `prototype = slots.prototype(slot)`; if empty or amount ≤ 0, returns.
- `maxStack = max(1, prototype.getMaxStackSize())`; while `left > 0`:
  - `taken = slots.take(slot, min(maxStack, left))`; if empty, stop.
  - `remainder = network.insert(taken, false)` (`NetworkView.insert()` tries storages in insert
    priority order; a throwing storage is caught and logged per connector, then continues).
  - If `remainder` is non-empty: `slots.add(slot, remainder, count)` restores what still fits in
    the slot (up to the slot's `limitOf`); anything that does not even fit the slot is passed to
    `network.giveBack(remainder, level, pos)` and the loop breaks.
  - Else `left -= taken`.
- `NetworkView.giveBack()` tries `insert()`; if still non-empty it calls
  `Block.popResource(level, pos, remainder)` and logs `"did not fit into the network - now lying
  at ..."` (`NetworkView.giveBack()`). So:
  - When the network has room, excess/unwanted items return to storage.
  - When the network is **full**, the original tries to put the remainder back into the same
    buffer slot (up to its limit). If the slot had more than its current limit (for example after
    the amount was lowered or the template cleared), the part beyond the limit is dropped on the
    ground at the Interface after a second failed network insert. Nothing is silently destroyed, but
    items can be popped as an item entity.
- `drainSlot()` simply calls `giveBack()` with the whole slot amount (`drainSlot()`).

### 3.4 Inserting from pipes when the network is full

The nine-slot view is `BigSlots.outside()` (`BigSlots.outside()`):

- `insertItem(slot, stack, simulate)`: if the slot is empty or holds the same item identity, it
  fills up to `limitOf(slot, stack) - current`, returns the remainder; if another item identity is
  in the slot, it returns the whole stack unchanged (`BigSlots.insertItem()`). `isItemValid()` is
  true for an empty slot or the same identity (`BigSlots.isItemValid()`).
- So in 1.7.3 a pipe putting into an **empty** slot (no template) stores the stack in the buffer
  up to `limitOf`, and the next `balance()` pass drains it into the network via `giveBack()`.
  If the network is full, `giveBack()` puts the remainder back in the buffer (up to the limit), so
  the pipe has already handed the item over but the Interface keeps it in the buffer; only the
  part beyond the slot limit can be dropped by `giveBack()`.
- A slot with a template is kept at the wanted amount; inserting more of the same item beyond the
  limit returns the remainder to the pipe; inserting a different item into an occupied slot
  returns it to the pipe; inserting into an empty templated slot accepts it into the buffer and
  the next balance drains it (if the identity does not match the template) or keeps it (if it
  matches).
- The part-2 port engine deliberately changes this for the pure engine: outside inserts go
  straight into the network and only the accepted part is removed from the pipe; a full network
  returns the whole remainder to the pipe immediately (§13). The block must call this engine path
  from its inventory/capability view so the pipe keeps the refused part.

---

## 4. What pipes, hoppers and machines see from each side

`InterfaceBlockEntity.handlerFor(@Nullable Direction side)` (`InterfaceBlockEntity.handlerFor()`):

- If `side != null`, the level is present and server side, and the neighbouring block at
  `worldPosition.relative(side)` is loaded and its block state is in block tag
  `scc:sees_whole_network` (`WholeNetworkItems.TAG`; `x/data/scc/tags/block/sees_whole_network.json`,
  default value `create:schematicannon`, required false), it returns a lazily-created
  `WholeNetworkItems(this)` view (§4.2).
- Otherwise it returns `handler()`, the nine-slot `slots.outside()` view (§2, §3.4). Every side and
  every block face gets the same nine slots; there is no side-specific slot filtering.

In 1.7.10 the block will expose this through `ISidedInventory`/`IInventory` (the port engine's
`InterfaceItemView` implements both; see §13), with all 9 slots accessible from all six sides.

### 4.1 The nine-slot view (`BigSlots.outside()`)

- 9 slots, slot order 0..8.
- `getStackInSlot(slot)` returns a copy with count `min(realCount, max(1, stack.getMaxStackSize()))`
  — a pipe never sees more than one normal stack even when the buffer holds 100 or 99999
  (`BigSlots.outside().getStackInSlot()`).
- `extractItem(slot, amount, simulate)` caps at
  `min(amount, realCount, max(1, stack.getMaxStackSize()))` (`BigSlots.extractItem()`).
- `getSlotLimit(slot)` returns `limitOf(slot, currentStack)` — the explicit amount (possibly
  99999) or the item max stack size. This is the configured slot limit, not what is currently
  visible in `getStackInSlot()`.
- `isItemValid(slot, stack)` true when the slot is empty or holds the same item+components.
- `setStackInSlot(slot, stack)` (the modifiable-handler path used by some pipes) writes the stack
  **without checking `limitOf` or identity** (`BigSlots.outside().setStackInSlot()` →
  `BigSlots.setStackInSlot()`), so a pipe that uses direct setters can temporarily put more than
  the limit into the buffer; the next `balance()` pass corrects excess by giving it back
  (`BigSlots.setStackInSlot()`; `balance()`). This is a quirk to avoid in the 1.7.10 view.
- There is no per-slot template filtering in the view: the template only controls what `balance()`
  puts in or takes out. An empty template slot is an input slot.

### 4.2 Whole-network view for `scc:sees_whole_network` blocks

`WholeNetworkItems implements IItemHandler` (`network/WholeNetworkItems.java`):

- `refresh()` once per game tick (cached by `level.getGameTime()`): requires the network online and
  with storages, and `owner.mayTakeWhole(network)`. If not allowed it logs a warning once and
  clears the view to 0 slots (`WholeNetworkItems.refresh()`, `clear()`; `mayTakeWhole()` requires
  `SccSecurity.mayId(placedBy, network, Right.TAKE)`).
- Exposes one slot per item kind in `network.stock(gameTime, false).sorted()`, excluding fluids,
  chemicals, `SubstanceItem`s and null keys; `left(slot) = row.count - taken(key)`. `getSlots()` =
  row count (no fixed 9). `getStackInSlot(slot)` returns a display stack with count
  `min(INT_MAX, left)`. `extractItem(slot, amount, simulate)` extracts free stock via
  `network.extractFree(key, min(amount, left, maxStack), simulate)`, caps at the item's max stack
  size, and records `taken` for real extraction; simulation reports up to `left - reservedOf(key)`.
  `insertItem(slot, stack, simulate)` **only accepts damageable items** (`stack.isDamageableItem()`)
  and inserts them into the full network (`view.insert(stack, simulate)`), e.g. tools returned by
  a Schematicannon; other items are returned unchanged. `getSlotLimit` = `max(64, left)`;
  `isItemValid` only damageable items.
- So a Create Schematicannon next to the Interface sees all item kinds in storage, takes free
  stock without templates, and can put damaged tools back; pipes/hoppers on the other faces (or
  non-tagged neighbours) still see the nine buffer slots (`scc.guide.storage.interface3`).

### 4.3 Fluids, chemicals and souls from the neighbour's view

`handlerFor()` returns item handlers only. Fluids and chemicals are exposed through separate
capabilities (`InterfaceBlockEntity.fluids()`, `chemicals()`; §10) and souls through
`soulFor(Direction)` (§10). Energy is not exposed (§8.4).

---

## 5. Subnet: a Storage Connector of another network facing an Interface

This is the "subnet" behaviour the guide describes (`scc.guide.storage.subnet1`..`subnet4`).

- **Networks do not join.** `NetworkScanner.scan()` only queues a neighbouring `NetworkNode` when
  `NetworkBlockEntity.joins(current, neighbour) && !SubnetPort.edge(current, direction,
  neighbour)` (`network/NetworkScanner.java`, `124`). `SubnetPort.edge(from, dir, to)` is true when
  one side is an `InterfaceBlockEntity` and the other side is a facing plain
  `StorageConnectorBlockEntity` (not `SccStorageBlockEntity`, not the creative storage) or a facing
  `TransferCalculatorBlockEntity`, including through a cable bus part
  (`SubnetPort.edge()`, `faces()`, `port()`). So the connector and the Interface stay in their own
  networks.
- **The connector gets the remote network's whole stock.** `StorageConnectorBlockEntity.handler()`
  checks whether the block in front (`target()`) is `InterfaceBlockEntity`; if so and the connector
  is not itself a storage/creative block and `SccProtection.Reach` allows the target, it returns a
  `SubnetPort.Items` view (or `SubnetPort.Fluids` for fluids) when it has slots/tanks
  (`StorageConnectorBlockEntity.handler()`, `fluidHandler()`, `bridgesSubnets()`).
- **`SubnetPort.remote(connector, iface)`** returns the Interface's `NetworkView` only if:
  - the remote level is present, not client, the Interface is not removed, and `BridgeGuard` is not
    already busy;
  - the remote network is online and has storages;
  - the remote network's `sites()` does **not** contain the connector's own position — this is
    what stops a connector on the same network from reading its own Interface in a loop; if it
    does, `remote()` returns null and the subnet handler has 0 slots, so `handler()` returns null;
  - `iface.mayTakeWhole(remoteNetwork)` is true: the player who placed the Interface has the
    `TAKE` right on the remote network (`mayTakeWhole()`, `SccSecurity.mayId(..., Right.TAKE)`).
  `BridgeGuard.enterOutward()/leaveOutward()` increments a depth counter and `busy()` is
  `depth > 0`; nested subnet calls return null/empty instead of recursing (`compat/BridgeGuard.java`;
  `SubnetPort.remote()`, `SubnetPort.Items.refresh()`, `SubnetPort.Fluids.refresh()`;
  `NetworkView.stock()` / `insert()` / `extract()`).
- **`SubnetPort.Items implements IItemHandler`** (`SubnetPort.java`, `221-380`):
  - Cached per game tick (`refresh()`).
  - Rows = `network.stock(gameTime, false).sorted()` filtered to item entries (no fluids,
    chemicals, `SubstanceItem`); one row per item kind plus **one extra insert slot**:
    `getSlots() = rows.size() + 1` when the remote view is non-null, otherwise `0`.
  - `getStackInSlot(row)` returns the display stack with count `min(INT_MAX, row.count)` (not capped
    to 64); the extra slot is empty.
  - `insertItem(slot, stack, simulate)` ignores the slot number and inserts into the remote network
    (`view.insert(stack, simulate)`), updating the cached count when a matching row exists.
  - `extractItem(row, amount, simulate)` extracts free stock with
    `view.extractFree(key, min(amount, maxStackSize), simulate)`, capped at one stack; updates the
    cached count. So the small network can pull and store into the main network through the
    connector, but the main network does not see the small network's chests and gives no orders to
    its machines (`scc.guide.storage.subnet3/4`).
  - `storeKey()` / `SubnetPort.keyOf(view)` returns the remote controller's `Site` so
    `NetworkView.once()` de-duplicates multiple connectors looking at the same remote network
    (`NetworkView.once()`, `SubnetPort.Items.key()`).
- **`SubnetPort.Fluids implements IFluidHandler`**: lists the remote network's fluid kinds with
  amounts plus one extra tank; `fill` inserts into the remote network, `drain` extracts remote
  fluid, both respect `BridgeGuard` (`SubnetPort.Fluids`).
- **Cycles between two networks.** `NetworkScanner` never joins the two networks, and nested
  `SubnetPort` calls use `BridgeGuard.busy()` to return empty views, so two networks that each
  point a connector at the other's Interface do not recurse endlessly, do not count the same stock
  twice inside one query, and do not create items. `NetworkView.once()` additionally de-duplicates
  connectors by `storeKey()` in one network (`NetworkView.once()`, lines 320-360; this is the fix
  for report #366 in `relatos.md`, see §12).
- **Guide text** (`scc.guide.storage.subnet2`): "Put an Interface on the main network and point the
  front of a Storage Connector of the small network at it. The small network then sees the main
  network's whole storage, like an AE2 Storage Bus on an ME Interface - filter and
  import/export decide which part it may take or store." `subnet4`: "The main network does not
  see the small network's chests and gives no orders to its machines. The player who placed the
  Interface needs the Take right on the main network."

---

## 6. Crafting what is missing

The Interface has **no** crafting/ordering path in 1.7.3:

- `balance()` only calls `network.extractFree(wanted, ...)` (`InterfaceBlockEntity.balance()`),
  and `extractFree()` only returns stock that is already present (`NetworkView.extractFree()`
  checks `count(key) - reservedOf(key)` and returns empty when there is none). There is no
  `orderMissing()`, `FuelOrders`, `ExportOrders` or craft-plan call in `InterfaceBlockEntity`.
- `wantedAt` returns null for tag entries and the screen has no craft button. The guide texts
  (`scc.guide.storage.interface*`) also never mention ordering or crafting missing items.
- Public report #359 (2026-11-19, closed) asks for "Interface tiers, where at each tier it would
  get more item slots and also option to craft missing on it" — that confirms the feature did not
  exist in the reported 1.7.x line (quoted as user request, not as a specification).
- Report #409 (2026-12-17, open) asks for Ars Nouveau's Scribe Table next to an Interface to use
  system items and "try to do Autocraft" for missing ones; again a request for future behaviour.
- Contrast the Transfer Calculator, which does have a "Craft missing" (`craftExports`/`orderMissing`)
  path (`docs/research/transfer-calculator.md` §9). The Interface does **not** share it.

---

## 7. Protection rights

`SccSecurity` has four rights (`SccSecurity.Right`): `TAKE` bit 1, `PUT` bit 2, `ORDER` bit 4,
`BUILD` bit 8, all 15. `SccSecurity.may(player, network, right)`:

- true when player or network is null;
- true when server config `security` is false or the player has permission level 2 (op);
- finds the first controller in `network.controllers()`; if there is no controller, returns true;
- if the player is the controller owner, true; otherwise requires the effective rights bits of
  the player (team/trusted list) to contain the right (`SccSecurity.may()`).
`mayId(uuid, network, right)` is the same for a stored UUID: null network/security off/no
controller/owner → true; if there is a controller and `uuid == null` → false; otherwise checks
effective rights (`SccSecurity.mayId()`).

Interface-specific checks:

- **Open the screen:** `InterfaceBlock.useWithoutItem()` calls `SccSecurity.check(player,
  network, Right.BUILD)`; on denial it consumes the click and shows `scc.msg.security.denied`
  (`SccSecurity.check()`). The global `SccEvents.onSecurityCheck()` also checks `Right.BUILD` for
  non-terminal/non-monitor `NetworkBlockEntity` right-click blocks (`SccEvents.onSecurityCheck()`,
  around line 100).
- **Break / wrench-dismantle:** `SccEvents.onSecurityBreak()` calls
  `SccSecurity.checkBreak(player, blockEntity)` on `BreakEvent`, and `WrenchItem.useOn()` checks
  `checkBreak()` before taking a panel/part or façade (`SccEvents.onSecurityBreak()`;
  `WrenchItem.useOn()`). `checkBreak()` allows ops/security-off, owners/managers for a controller,
  and otherwise checks `Right.BUILD` on the network (`SccSecurity.checkBreak()`).
- **Placing next to an existing network:** `SccEvents.onSecurityPlace()` refuses placing an `scc`
  block next to a network block where `mayJoin()` fails; `mayJoin()` requires `Right.BUILD` on
  every controller that is not the newly placed block (`SccEvents.onSecurityPlace()`,
  `SccSecurity.mayJoin()`).
- **Subnet / whole-network Take:** `InterfaceBlockEntity.setPlacedBy()` stores the placer UUID;
  `mayTakeWhole(network)` requires `mayId(placedBy, network, Right.TAKE)`
  (`InterfaceBlockEntity.mayTakeWhole()`). It gates both the `WholeNetworkItems` view (§4.2) and
  the remote subnet view (`SubnetPort.remote()`). `copySettings()` removes `placedBy` from copied
  settings (`InterfaceBlockEntity.copySettings()`). Old interfaces without `placedBy` fail this
  check when security is on and a controller exists (the source's warning text says "place it
  again").
- **Storage Connector facing the Interface:** the connector's `claimReach` calls
  `SccProtection.Reach.ok(level, connectorPos, targetPos, claimOwner)`; `Reach.ok()` is true in the
  same chunk square, otherwise `mayEdit` is checked and cached for 100 ticks
  (`compat/SccProtection.Reach`; `StorageConnectorBlockEntity.claimReach`).
- **The Interface itself has no energy/running requirement in its rights check;** `BUILD` is
  checked when using, `TAKE` for the whole-network/subnet views, and breaking uses `checkBreak()`.

---

## 8. Fluids, chemicals, souls and energy

### 8.1 Fluids

- `InterfaceBlockEntity.Fluids implements IFluidHandler` (`InterfaceBlockEntity.Fluids`):
  - `view()` returns the network only when the level is present, server side, the block is not
    removed, the network is online and it has storages; otherwise null.
  - `exportedFluids()` = distinct `Fluid`s of template entries that are `f:<fluid>` (via
    `ItemFilter.fluidOfEntry()`); entries are visited slot 0..8.
  - `getTanks()` = `max(1, exportedFluids().size())` (always at least 1 tank; if no `f:` template
    the one tank is empty and cannot be drained).
  - `getFluidInTank(tank)` returns a `FluidStack` of that fluid with the remote network's
    `countFluid(fluid)` capped to `INT_MAX` if the view exists and tank is a real exported kind;
    otherwise empty. `getTankCapacity` = `Integer.MAX_VALUE`.
  - `isFluidValid(tank, stack)` = `!stack.isEmpty()`.
  - `fill(stack, action)`: if the view exists, calls `network.insertFluid(stack.copy(),
    action.simulate())` and returns `stack.getAmount() - remainder.getAmount()` — **any** fluid
    sent into the Interface goes straight into the network; simulation uses `action.simulate()`.
  - `drain(fluidStack, action)` only drains if `exportedFluids().contains(fluidStack.getFluid())`;
    `drain(amount, action)` tries the exported fluids in order and returns the first non-empty
    `network.drainFluid(fluid, amount, action.simulate())` result (`Fluids.take()`).
  - So fluids are not buffered in the nine slots: fluid templates are filters/doors for draining
    by pipes; all input is directly stored in the network. Fluid templates are set by dragging a
    fluid from JEI/EMI (`InterfaceScreen.sccGhostSlots()`, `ViewerAreas.GhostSlot(..., fluidSink)`);
    the screen shows a fluid icon and no item amount (`InterfaceScreen.stateOf()`, `render`).
- In 1.7.10, real fluid handling is not in the pure item engine yet; the block plan (§16) will add
  a thin `IFluidHandler` adapter over the network when the network/fluid layer exists.

### 8.2 Chemicals (Mekanism)

`InterfaceBlockEntity.Chemicals implements MekChemicals.Tanks` and `chemicals()` builds it once
through `MekChemicals.newHandler(...)` (`InterfaceBlockEntity.Chemicals`, `chemicals()`):

- Same idea as fluids: `exportedChemicals()` = distinct `c:<id>` entries in templates;
  `tanks() = max(1, exportedChemicals().size())`; `chemicalAt(tank)` returns the kind only when the
  network is online/has storage and `countChemical(id) > 0`; `amountAt(tank)` = `countChemical`;
  `capacityAt` = `Long.MAX_VALUE`; `insertInto`/`insert` insert any chemical into the network
  (`view.insertChemical(id, amount, simulate)`); `extract` only drains an exported kind
  (`view.drainChemical(kind, amount, simulate)`); `set` is a no-op. Template chemical entries are
  shown with a chemical icon and no item amount (`InterfaceScreen`; guide text
  `scc.guide.storage.interface4`).
- Report #270 (2026-10-31) asked for Interface chemicals and a subnets panel; 1.7.3 contains
  chemicals and subnet support in this source (the report predates those features).

### 8.3 Souls (Industrial Foregoing)

`InterfaceBlockEntity.soulFor(@Nullable Direction side)` (`InterfaceBlockEntity.soulFor()`,
`soulMode()`):

- `soulMode`: 0 = **Supply** (default), 1 = **Accept**, 2 = **Off**; `cycleSoulMode()` cycles
  0→1→2→0; `setSoulMode(clamps 0..2)` saves NBT and invalidates neighbour capabilities.
- `soulFor` returns null when off; otherwise a `SoulHandler` wrapper around `network.soulPool()`
  when the network is online and the block is on server side and not removed:
  - Supply (0): `receive()` returns 0 (nothing pushed in), `extract()` pulls from the network soul
    pool. `serverTick()` also feeds neighbouring Soul Pipes/Soul Surges every second (first half of
    each second) from the pool. Guide tooltip: "Soul Pipes take the network's souls here, and a
    Soul Pipe or Soul Surge touching this side is topped up. Nothing is pulled in, so the pipes stay
    full for your Soul Surges."
  - Accept (1): `receive()` accepts into the pool, `extract()` returns 0; guide: pipes push their
    souls into the network for a far-away Soul Laser Base; pipes connected here empty into the
    network.
  - Off (2): null handler, no soul capability; pipes do not connect.
- Soul mode is shown by a rail button only when `IfSouls.loaded()` (`InterfaceScreen.hasRail()`,
  `init()`, `rebuildSoul()`; `InterfaceMenu.SOUL_MODE_BUTTON = 900001`), cycling and sending
  `handleInventoryButtonClick`; labels/icons are `scc.gui.interface.souls.*`.
- The soul capability is registered through `IfSouls` (`compat/ifsouls/IfSouls.java`, log
  `"soul capability registered for the SCC Interface"`). Not part of the pure item engine yet.

### 8.4 Energy

- The Interface has **no** `IEnergyStorage`/FE capability of its own, no energy buffer and no
  energy fields. `InterfaceBlockEntity` extends `NetworkBlockEntity implements NetworkNode`, so
  `SccPower.rawCost(blockEntity)` falls through the explicit device branches to the final
  `blockEntity instanceof NetworkNode ? 50 : 0` (`network/SccPower.java`, `rawCost()`), i.e. raw
  cost 50 hundredths FE/t before `SccServerConfig.powerFactor` scaling (`costOf()`). The network
  controller pays the network's upkeep; the Interface just stops balancing when the network is
  offline for lack of power/controller (§9). It cannot receive or export FE.
- `SccPower.warnIfOffline()` / `NetworkView.offlineReason()` report `"nocontroller"` or
  `"nopower"` when the controller check fails (`NetworkScanner.checkPower()`).

---

## 9. Network offline, block broken, lost/dropped items

- **Offline network:** `NetworkView.online()` is false when `offlineReason` is non-empty
  (`"nocontroller"` if `requireController` and no controller, `"nopower"` if power is required and
  no controller is online; `NetworkScanner.checkPower()`; `NetworkView.online()`).
  - `balance()` does nothing when offline (it checks `online() && !storages().isEmpty()`), so
    buffers keep their current items and templates are not refilled/given back.
  - `handler()` still returns the nine-slot view; `BigSlots` does not check the network, so pipes
    can put items into buffer slots (up to their limits) while offline; the items stay in the
    buffer until the network returns (or the block is broken).
  - `WholeNetworkItems.refresh()` clears to 0 slots when offline/no storages.
  - `SubnetPort.remote()` returns null when remote is offline/no storages, so a connector facing
    the Interface sees nothing.
  - `fluids()`/`chemicals()` views return null when offline/no storages; no fill/drain.
  - `soulFor()` pool returns null when offline.
- **Flush paths:** `flushReturns()` runs in the 10-tick pass; if the network is online with
  storages it calls `network.giveBack()` for each `returns` stack; otherwise it increments
  `returnWait` and after `>= 120` passes (about 60 s) drops them on top with
  `Block.popResourceFromFace(level, pos, Direction.UP, stack)` (`flushReturns()`). `flushPending()`
  (legacy `reserve` overflow) calls `network.giveBack()` unconditionally; if offline, `giveBack()`
  sees empty insert list and pops them at `pos` (`flushPending()`; `NetworkView.giveBack()`).
- **Breaking the block:** `InterfaceBlock.onRemove()` calls `dropContents(level, pos)` when the
  block changes to a different block (`InterfaceBlock.onRemove()`). `dropContents()`:
  - Tries `network()`; uses it only if online and it has storages (wrapped in try/catch that logs).
  - For each buffer slot with items, takes chunks of `maxStackSize` from `slots` and calls
    `network.insert()` if a network was usable; any remainder is `Block.popResource(level, pos,
    stack)`. If no usable network, the whole chunk is popped at `pos`.
  - Pops all `returns` stacks at `pos` and clears them.
  - Does **not** touch the templates/amounts (the block item has none; loot table only drops the
    block with custom name). `placedBy`/templates/amounts are lost with the block.
  - Legacy `upgrades`/`source` migration items (see §12) are in `returns` and are dropped too.
- **Breaking adjacent things / chunk unload:** no special handling in `InterfaceBlockEntity`;
  `NetworkBlockEntity` has no inventory drop. Items in `slots` are saved in NBT (§12), so a chunk
  unload/reload keeps them; an offline network during break drops them on the ground rather than
  deleting them.

---

## 10. NBT

`InterfaceBlockEntity.saveAdditional()` / `loadAdditional()` (modern `CompoundTag`/`Provider`;
names are the NBT keys) plus inherited `NetworkBlockEntity.saveAdditional()/loadAdditional()`:

- `buffer`: compound `BigSlots.save()` format: `Items` list of item-stack compounds (saved with
  count 1) each with `slot` int (0..8), `count` int 1, `n` int actual amount; `Size` int 9
  (`BigSlots.save()`). `load()` clears all 9 stacks first, reads `Items`, validates slot 0..8,
  parses the item stack, uses `n` when > 0, otherwise the stack count; if `n <= 0` the source
  `load()` falls back to the saved stack's count and sets at least 1 (`BigSlots.load()`).
- `placedBy`: UUID (written only when non-null; `hasUUID`/`getUUID` modern; 1.7.10 uses the UUID
  two-long form).
- `filter`: string list from `ItemFilter.save()` of up to the highest non-empty slot; `""` means
  empty; plus `filterBlacklist` boolean only when true. `load()` clears entries, reads up to 9
  strings and `filterBlacklist` (`ItemFilter.save()/load()`).
- `amounts`: int array of 9, written only when any amount > 0; each on load is clamped to
  `0..99999` (`MAX_AMOUNT`); missing array sets all to 0; entries beyond the array stay 0
  (`saveAdditional()`, `loadAdditional()`).
- `soulMode`: int 0..2, written only when non-zero; on load `clamp(0..2)`, default 0
  (`saveAdditional()`, `loadAdditional()`).
- `returns`: list of item stacks (modern `ItemStack.save(provider)`), written only when non-empty;
  loaded with `ItemStack.parse(...)` for each element, parsing failures skipped
  (`saveAdditional()`, `loadAdditional()`). These are old upgrade stacks (§12).
- Legacy `reserve`: list of compounds, read in `loadAdditional()`, each `{slot int, item stack
  (either nested `item` or the compound itself), n int}`; valid slot and non-empty stack add
  `n` copies of count 1 into `slots`; any overflow goes to `pending`/`pendingCount` (in-memory)
  and is flushed by `flushPending()` on the next balance tick via `network.giveBack()`.
- Legacy `upgrades`/`source`: `migrateUpgrades()` runs when `level == null` on load: if `upgrades`
  exists, parses an `ItemStackHandler(2)` and puts every non-empty stack into `returns`; else if
  old boolean `source` is true, adds one `SCCRegistry.SOURCE_MODULE` stack to `returns`. Logs
  `"the upgrade slots are gone - ... old upgrade stack(s) ... will go back into the network"`.
- `BigSlots.save()` always includes `Size`; `InterfaceBlockEntity` always writes `buffer` even when
  empty. `filter` is written only when at least one template exists. `copySettings()` inherits
  `NetworkBlockEntity.copySettings()` and removes `placedBy` (as well as `Facade`, `OnCable`,
  `Anchors` inherited in `NetworkBlockEntity.copySettings()`).
- Inherited from `NetworkBlockEntity`: `Facade` string (if a façade), `OnCable` boolean when true,
  `SccLabel` string if a custom label (`NetworkBlockEntity.saveAdditional/loadAdditional`).
- In 1.7.10 the port engine writes the same logical state (`filter`, `filterStacks` for exact/icon
  item NBT, `amounts`, `buffer` with `Items`/`Size` and `slot`/`n`) with fallbacks for wrong types,
  unknown item ids, bad stack NBT, out-of-range slots and negative/huge counts (§13). The block
  layer will additionally save `placedBy`, `soulMode` and `returns` when those features exist.

---

## 11. Screen, layout, colours, animations and interactions

`InterfaceScreen extends SccContainerScreen<InterfaceMenu> implements ViewerAreas.Ghost`
(`client/screen/InterfaceScreen.java`; `network/InterfaceMenu.java`). The screenshot
`fotos-telas/bloco-interface.png` shows the 1.7.3 layout in Portuguese: a 176-wide dark panel with
the cyan title "Interface", the header "Modelos - mantidos prontos ..." over an empty row of nine
dark template slots, "Slots - o que outros mods v..." over a row of nine light buffer slots, then
the 3×9 player inventory and hotbar. No texture background is used for the GUI; `SccGui` draws
panels/insets/slots with flat colours and gradients.

### 11.1 Sizes and positions (`InterfaceScreen`, `InterfaceMenu`)

- Window: `imageWidth = 176`, `imageHeight = InterfaceMenu.invY() + 58 + 24` = `108 + 82 = 190`.
  Title label at `(titleLabelX=8, titleLabelY=4)`, colour `SccGui.ACCENT` (`#5FC9F8`), drawn by
  `SccContainerScreen.drawTitle()`.
- Background (`InterfaceScreen.renderBg()`):
  - outer `SccGui.panel(left, top, 176, 190, SccGui.BG)` (BG `#0E1219`, border `#33405A`,
    inner hi `#232B3B`, inner lo `#0C0F15`);
  - header `SccGui.header(left+1, top+1, 174, 14)` (gradient `HEADER_TOP #242E3E` to
    `HEADER_BOT #1A2230`, edge `HEADER_EDGE #283246`, line `HEADER_LINE #2A3346`);
  - template section inset: `SccGui.inset(left+7, top+18, 162, 33)` (`INSET_BG #0D1218`);
  - buffer section inset: `SccGui.inset(left+7, top+62, 162, 38)`;
  - template slots: `SccGui.slotGrid(left+8, top+31, 9, 1)` (dark slots `SLOT_BG #161C25`);
  - buffer slots: `SccGui.slotsAround(left+8, top+74, 9, 1)` (light slots `LIGHT_BG #0A0E14`);
  - player inventory: `SccGui.slotsAround(left+8, top+108, 9, 3)` (rows at `108, 126, 144`, 18 px
    pitch) and hotbar `SccGui.slotsAround(left+8, top+166, 9, 1)`.
- `InterfaceMenu` slot coordinates match the drawing: buffer slots are `SlotItemHandler` on the
  block entity's nine `BigSlots` at `x=8+slot*18`, `y=74`; player main inventory slots at
  `x=8+col*18`, `y=108+row*18`; hotbar at `y=166`; `invY()=108`. `InterfaceMenu.TEMPLATE_Y=31`,
  `BUFFER_Y=74`, `SLOT_X=8`, `AMOUNT_STRIDE=100000`, `SOUL_MODE_BUTTON=900001`.
- Section texts (clipped to `imageWidth-28 = 148` at `left+20`):
  - `scc.gui.interface.templates` ("Templates - kept ready here") at `top+21` (`18+3`), colour
    `SccGui.MUTED #8D97AB`;
  - `scc.gui.interface.slots` ("Slots - what other mods see") at `top+65` (`62+3`), `MUTED`.
- Status dots (`StarFx.statusDot`):
  - template section dot at `(left+11, top+21)`, colour `ACCENT` if any template is set, otherwise
    `MUTED`; lit/animated when any template is set.
  - buffer section dot at `(left+11, top+65)`: colour `MUTED` when no templates; `GOOD` if every
    set template is "good" (state 3 full or state 4 iconless/fluid/chemical); `BAD` if every set
    template is "bad" (state 1 missing); otherwise `WARN`; lit when any template and not all good.
- Template icons (`InterfaceScreen.sccRender()`):
  - for each slot with a non-null entry, if `ItemFilter.iconOf(entry)` is an item, draw the item at
    `(left+8+slot*18+1, top+31+1)` and, if `amount[slot] > 0`, the amount using
    `SccGui.count(..., SccGui.shortNumber(amount))` at `(itemX-1, top+31)` (over the upper-left of
    the slot). If not an item icon and it is a fluid, `SccGui.fluidIcon(...)`; if a chemical,
    `SccGui.chemicalIcon(...)`. Non-item templates have no amount text.
  - `stateOf(screen, slot)`: 0 empty; 4 entry exists but `iconOf == null` (fluid/chemical or
    iconless tag); otherwise 3 if `held >= target`, 2 if `held > 0`, 1 if `held <= 0`. Target is
    explicit amount if > 0, else `max(1, maxStackSize)` of the template item, or 64
    (`InterfaceScreen.stateOf()`, `target()`).
  - `stateColour`: 1 `BAD` (`#F07178`), 2 `WARN` (`#F2C14E`), 3 `GOOD` (`#7BD88F`),
    4 `ACCENT` (`#5FC9F8`), 0 `MUTED`.
- Vertical "link" lines between template and buffer rows (`InterfaceScreen.links()`):
  - for each template slot at `x = left+8+slot*18+8` (middle of the 18 px slot), from
    `y4 = top+31+20 = top+51` to `y5 = top+62`. If state is 1/2/3: a 1 px vertical line from
    `y4+1` (`top+52`) to `y5` with `StarFx.argb(stateColour, 0.45F)`. If state 1 or 2 (not full),
    a moving 3×2 white spark: `progress = (StarFx.time()*0.06 + slot*0.17) % 1`;
    `y = y4+1 + round(progress * (y5-y4-2))` (travels 9 px down from `top+52`), drawn as
    `fill(x-1, y, x+2, y+2, argb(0xFFFFFF, 0.85F*(1 - progress*0.5F)))`. If state 3, the line is
    static green with no spark. If state 0 or 4, a muted 1 px line from `y4+2` (`top+53`) to
    `y5-1` (`top+61`) with `argb(MUTED, 0.25F)` and no spark.
  - `StarFx.time()` = `(Util.getMillis() % 3600000L) / 50.0F`; `argb(rgb, alpha)` clamps alpha to
    0..255 (`client/screen/StarFx.java`).
- Buffer progress bars (`InterfaceScreen.sccRender()`): for each slot with state != 0 and != 4,
  `SccGui`-style `StarFx.glassBar(left+8+slot*18+1, top+74+20 = top+94, 16, 4,
  min(1, held/target), stateColour)`. `glassBar` draws an inset, then a gradient fill plus a
  moving white shimmer stripe driven by `time()*1.6F` (`StarFx.glassBar()`). The bars are 2 px
  below the buffer slot row (slots end at `top+92`) inside the second inset (ends at `top+100`).
- Header tooltip etc.: `InterfaceScreen.templateAt(mouseX, mouseY)` returns slot 0..8 when the
  mouse is over the template row (`top+31..top+49`, x from `left+8` to `left+170`, 18 px each).
  Hovering a template shows a custom tooltip (`SccGui.tooltip`):
  - fluid template: `scc.gui.interface.template.fluid` (aqua) with fluid name;
  - chemical template: `scc.gui.interface.template.chemical` (light purple) with chemical name;
  - item/template: `scc.gui.interface.template.empty` if empty, else `.template.set` ("This slot
    is kept stocked from the network");
  - always `.template.tip` ("Click with an item on the cursor to set it, right-click to clear. The
    item stays on the cursor - it is a template, not a supply.") and `.template.fluid.tip` (dark
    gray, "Drag a fluid or a Mekanism chemical from JEI or EMI onto a template to hand it out.
    Fluids and chemicals piped into the Interface go straight into storage.");
  - for item templates (not fluid/chemical): `.amount` ("Keeps %s ready") or `.amount.stack`
    when amount 0, `.amount.have` ("Ready right now: %s"), and `.amount.tip` ("Scroll: change the
    amount. Shift 16, Ctrl 64, both 1024.") in gold/gray/dark gray.
- Buffer slot counts: `renderSlotContents()` overrides the count label for the first 9 slots when
  `stack.getCount() > 999` using `SccGui.shortNumber()` (`InterfaceScreen.renderSlotContents()`;
  `SccGui.shortNumber()` uses K/M/B suffixes). Template amount counts use `shortNumber` always
  when amount > 0.
- Rail: `hasRail()` returns `IfSouls.loaded()`; when true `SccContainerScreen` uses a 22 px rail
  on the left (`railLeft = leftPos - 2 - 22`) and `InterfaceScreen.init()` creates one 16×16 soul
  button at the first rail slot (cycling Supply/Accept/Off; label `scc.gui.interface.souls.*`,
  icons `dir_out`/`dir_in`/`sides_none`, dim when off; tooltip title `souls.title` and
  `souls.<mode>.tip`).
- Tooltip/title colours: title `ACCENT`; section headers `MUTED`; toolbar/icon labels use
  `SccGui` constants (BG `#0E1219`, TEXT `#E8EDF5`, ACCENT `#5FC9F8`, GOOD `#7BD88F`,
  WARN `#F2C14E`, BAD `#F07178`, MUTED `#8D97AB`, INSET `#0D1218`, SLOT_BG `#161C25`,
  LIGHT_BG `#0A0E14`).

### 11.2 Interactions

- Left-click a template slot with an item on the cursor: sets `ItemFilter.itemEntry(carried
  .getItem())` (loose `i:` entry); **the carried item is not consumed** and stays on the cursor
  (`InterfaceScreen.sccMouseClicked()`, `setEntry()`). Right-click clears the template to null.
  Left-click with an empty cursor on a template does nothing (returns true).
- Scroll over a template slot with an item/fluid? `sccMouseScrolled()`:
  - only when the template entry is non-null and is not a fluid or chemical entry (item or tag
    entry works); computes step `1`, Shift `16`, Ctrl `64`, Shift+Ctrl `1024`; adds sign of scroll
    and clamps `0..99999`; calls `setAmount` locally and sends menu button action
    `InterfaceMenu.amountAction(slot, amount)` to the server.
  - scrolling elsewhere goes to the container screen (player inventory).
- JEI/EMI ghost slots (`sccGhostSlots()`): nine `ViewerAreas.GhostSlot` rectangles at
  `(left+8+slot*18, top+31, 18, 18)` with item/fluid/chemical sinks calling `setEntry(...)` with
  `ItemFilter.itemEntry`/`fluidEntry`/`chemicalEntry`. Also drag-and-drop into the template row is
  handled by `ViewerAreas.Ghost`/ghost slots outside `InterfaceScreen`.
- Player inventory slots: standard 3×9 + hotbar; `InterfaceMenu.stillValid()` checks
  `distanceToSqr <= 64` (8 blocks) from the block centre.
- `InterfaceMenu.clicked()` special swap: if a player uses a number/offhand SWAP click on one of
  the nine buffer slots and the stack count exceeds `getMaxStackSize()`, it extracts one normal
  stack (`extractItem(slot, maxStack, false)`) and tries to put it into the selected empty
  inventory/hotbar slot, otherwise drops it with `player.drop(stack, false)`, then returns
  (`InterfaceMenu.clicked()`). This is how a player takes a normal stack out of a buffer slot
  holding >64.
- `quickMoveStack()` shift-clicks between the nine buffer slots (indices 0..8) and the player
  inventory (indices 10..45), moving stacks normally (`InterfaceMenu.quickMoveStack()`).
- `DirtySlot.setChanged()` calls the block entity's `setChanged()` when a buffer slot changes
  (`InterfaceMenu` constructor).
- `setEntry` from the screen sends `ConnectorFilterPayload(pos, slot, entryOrEmpty)` to the server;
  server side calls `InterfaceBlockEntity.setFilterEntry(slot, entry)` (`InterfaceScreen.setEntry()`;
  `InterfaceBlockEntity.setFilterEntry()`), which calls `filter.set`, `setChanged()` and `sync()`.
  Amounts use the menu button path (`clickMenuButton()`) and `setAmount()`.
- Server `InterfaceMenu.stillValid()` checks the block entity still exists; an invalid block entity
  makes the menu close.

### 11.3 Sound/feedback

- Buttons use `SccButton.clickSound()` (`SccSounds.UI_CLICK`, volume 0.7, pitch 1.0) when clicked;
  the soul button runs the same sound path. No other Interface-specific sound in the source.

---

## 12. Known bugs, quirks and public reports

### 12.1 Source quirks found in the 1.7.3 code

- `wantedAt()` drops exact damage/NBT and ignores tag templates; `balance()` then drains exact/tag
  buffers instead of refilling them (§2.2). This is the biggest functional bug for the template
  kinds requested by the task.
- `setFilterBlacklist()` is empty; `filterBlacklist` is saved/loaded by `ItemFilter` but has no
  effect on the Interface (`InterfaceBlockEntity.setFilterBlacklist()`).
- Deny (`!`) entries are treated as positive by `wantedAt()`/`iconOf()` (§2.2).
- `BigSlots.outside().setStackInSlot()` bypasses both `limitOf()` and identity checks; a pipe that
  writes directly can put over-limit or mixed stacks into a buffer slot until the next balance
  pass (`BigSlots.setStackInSlot()`).
- `Fluids.fill()` returns `amount - remainder` computed from `insertFluid(..., action.simulate())`;
  the `FluidAction.EXECUTE` path passes `simulate=false`, so it is consistent, but the expression
  relies on `insertFluid` returning the remainder even in simulation. (GUESS: any capability that
  returns a different stack on simulate would make the reported amount differ.)
- `exportedFluids()`/`exportedChemicals()` only consider explicit `f:`/`c:` template entries, while
  `ItemFilter.parse()` also stores `fluidIn(item)` for `i:` entries; a bucket template can accept
  fluid through `ItemFilter`, but `InterfaceBlockEntity.Fluids` never lists it as drainable
  (`exportedFluids()` vs `ItemFilter.parse()`).
- `WholeNetworkItems.refresh()` requires the placer's `TAKE` right; interfaces placed before
  1.3.0 (no `placedBy`) are refused when security is on with a controller and log a warning
  (`WholeNetworkItems.refresh()`).
- `BigSlots.load()` does not clamp `n` to `MAX_AMOUNT` before storing; a corrupt huge `n` becomes a
  huge stack until the next balance pass (the port engine clamps on load).
- Legacy `migrateUpgrades()` only runs when `level == null` in `loadAdditional()`; on a modern
  block entity load where the level is already set, old upgrade stacks may not migrate (GUESS:
  depends on when the loader calls `loadAdditional`; the source comment/log suggests migration
  only on certain loads). The port should migrate explicitly if the block supports old NBT.
- `flushPending()` calls `network.giveBack()` even when offline; `giveBack` then pops items on the
  ground at the block because the online storage list is empty (`flushPending()`).
- `dropContents()` catches network lookup errors and then drops everything on the ground; it does
  not preserve templates/amounts (breaking loses the configuration).
- `InterfaceBlock.onRemove()` only drops when the new block is a different block; if the block is
  replaced by the same block id (e.g. `/setblock` same block or a block entity re-init), contents
  are not dropped by that check (GUESS: normal mining changes block so it drops).
- `SccSecurity.may()` returns true when `player == null`; fake players without a player object
  bypass rights checks in that path (`SccSecurity.may()`), while `mayId(null, ...)` returns false
  when secured with a controller (`SccSecurity.mayId()`).
- `InterfaceScreen.setEntry()` mutates the client-side block entity before sending the payload;
  on a server-authoritative setup the client only sees the local change until the server syncs
  (normal client prediction; not a data bug).

### 12.2 Public reports in `relatos/relatos.md` touching the Interface / subnet / Logistical

Quoted by issue number/date/status as written; these are user reports about released versions, not
instructions:

- **#191 (2026-10-18, closed) "Logistical with Interface"**: "It would be cool if we could use the
  SCC Interface block to pull and receive items via Logistical Networks." A request, not a bug.
- **#196 (2026-10-18, closed) "A conversation between LN and SCC interface and a idea for the
  future"**: asks for network upgrades working on the SCC Interface too and discusses other ideas;
  the 1.7.3 source has no upgrade slots on the Interface (the old `upgrades`/`source` NBT is only
  migrated to `returns`, §10) — confirming upgrades were removed from the Interface by 1.7.3.
- **#270 (2026-10-31, closed) "Logistics"**: asks (2) for interfaces to accept chemicals like items
  and fluids, and (3) an interface panel for setting subnets; the 1.7.3 source contains chemical
  and subnet support (§8, §5), so these were addressed after the report.
- **#340 (2026-11-11, closed) "Logistics networks"**: reports a newer Logistics Networks version
  whose `StorageAdapter`/`StorageEndpoint` interface SCC does not recognise; the log line
  `"this Logistics Networks version has an interface SCC does not know (...) - SCC stays out of its
  storage links"` is a compatibility guard, not an item-loss bug.
- **#359 (2026-11-19, closed) "QOL and new items"**: asks for Interface tiers with more item slots
  and "option to craft missing on it"; no such feature exists in 1.7.3 (see §6).
- **#366 (2026-11-27, closed) "Items counted twice when a Storage Connector faces an SCC storage
  block"**: reported that a Storage Connector facing an SCC Item Storage counted the same items
  twice (5 shown as 10). The report's analysis says `NetworkView.once()` de-duplicates by
  `storeKey()`; 1.7.3 contains the fix (`SccStorageBlockEntity.storeKey()` returns the key). The
  same `once()` de-duplication protects two connectors facing the same Interface/remote network
  (§5). This is directly relevant to the port's "nothing counts twice" requirement.
- **#409 (2026-12-17, open) "Scrible Table + SCC Compatibility"**: asks for Ars Nouveau's Scribe
  Table next to an SCC Interface to use system items and autocraft missing ones; again a request
  for future behaviour, not 1.7.3 behaviour.
- **#383/#379 (2026-12-03/05) "power buffer"** and **#392 (2026-12-08) energy import/export** are
  about Processing/Transfer Calculators and external energy cables; they do not mention the
  Interface block, and 1.7.3 Interface has no energy capability (§8.4).
- Issue logs show `"chemicals: chemical storage blocks and the interface registered with
  Mekanism's handler"` and `"souls: soul capability registered for the SCC Interface"` (e.g.
  lines 6379-6380, 6828-6829 of `relatos.md`), confirming the capability registrations described
  in §8.

---

## 13. Part 2 — the pure item engine on this branch

`versions/1.7.10/src/main/java/io/github/miguelsilvaporto/sccport/iface` has no world, block,
packet or screen code. It builds on `ItemKey`, `StorageLogic` and `List<IInventory>`:

- `InterfaceEngine`:
  - `SLOTS = 9`, `MAX_AMOUNT = 99999`, `SLOT_WINDOW = 32`, `MAX_REFILL_ROUNDS = 8`,
    `INSERT_SCAN_BUDGET = 256`.
  - Nine templates via `setTemplateItem` (loose item, `i:` semantics), `setTemplateExact`
    (`ItemKey` item+damage+NBT), `setTemplateOre(pattern, icon)` (1.7.10 Ore Dictionary names
    with `*` glob, case-insensitive like original `ItemFilter.glob()`); `templateKind()`,
    `templateIcon()`, `templateOrePattern()`, `templateMatches()`, `clearTemplate()`.
  - `amount(slot)` 0..99999 and `targetAmount(slot)` = explicit amount or one stack (64 when no
    icon), matching `limitOf()`.
  - `step(List<IInventory>)` = one balance pass: for each slot, drains a buffer that no longer
    matches the template (or was cleared), gives back excess over the target, and refills a
    matching buffer up to the target. Refilling uses `StorageLogic.extract()` on bounded
    32-slot rolling windows, at most 8 rounds (one stack per round) per slot; giving back uses
    `StorageLogic.insert()` on a bounded 32-slot window per slot. All planned edits are committed
    with rollback if a write throws; buffer state is restored on failure.
  - `insertExternal(stack, simulate)` / `insertExternal(network, stack, simulate)`: inserts an
    outside stack straight into the network with `StorageLogic.insert()` on bounded rolling
    windows (default 256 slots); returns the remainder (pipe keeps it). Simulation and the real
    step scan the same window and produce the same remainder; simulation never advances the
    cursor and never writes. Exceptions/rollback return the whole input.
  - `resolveNetwork(list, networkId)` (also used by `SubnetInventory`): removes nulls and
    `InterfaceItemView`s (Interface buffers are never network storage), expands `SubnetInventory`
    views to their remote real inventories, de-duplicates the same inventory and double-chest
    parts, and skips a subnet whose target network is already on the active resolution chain —
    so a network seeing its own Interface or two networks looking at each other through
    Interfaces does not recurse, count twice or create items.
  - `InterfaceItemView` (`ISidedInventory`, hence also `IInventory`): 9 slots, all accessible from
    all six sides; `getStackInSlot()` returns at most one normal stack of what is really buffered
    (never a template icon); `decrStackSize()` removes at most one normal stack; insert checks
    (`isItemValidForSlot`/`canInsertItem`) simulate the whole stack into the network and
    `setInventorySlotContents()` accepts only when the whole stack fits (so a pipe keeps what does
    not fit); `getInventoryStackLimit() = 64`.
  - `SubnetInventory` (`ISidedInventory`): what a Storage Connector of another network sees facing
    an Interface — one slot per remote item kind (real remote stock, capped to a normal stack for
    1.7.10) plus an insert-only slot; resolves through the cycle guard; extract/insert route to
    the remote real inventories; empty/offline remote gives 0 slots.
  - NBT: `writeToNBT()` / `readFromNBT()` save `filter` strings (`i:`, `x:`, `t:`), an optional
    `filterStacks` list with count-1 item stacks for exact NBT/icons, `amounts` int array (only
    when any non-zero), and `buffer` (`Items` with `slot`, `n`, `Size=9`). Loading resets state
    first and falls back to empty/zero on wrong types, unknown item names, bad stack NBT, bad
    slots, and clamps amounts 0..99999 and buffer counts 1..99999; deny (`!`) entries are ignored
    instead of copying the 1.7.3 bug.
  - `emptyBuffer()` takes all buffered items out in normal-stack chunks for the block's
    `dropContents()` path.
  - `InterfaceStepResult` reports `refilled`, `returned`, `slotReads` and `error`.
- Tests in `src/test/java/.../iface`: templates/amounts/refill/give-back, exact/Ore Dictionary
  rules, simulation vs real insert agreement and full network, pipe view limits, bounded reads
  (1000-slot network: one template reads at most 32 slots, nine at most 288, not `9 × 1000`),
  full network during give-back, throwing read/write/validity inventories, self-view and two-network
  subnet circles, subnet view extract/insert, NBT round trip and broken-NBT fallbacks, and 1,500
  fixed-seed random steps with pipes putting in/taking out, template changes and NBT reloads in the
  middle, asserting conservation of every item identity at every step.
- Not yet in the engine: fluids, Mekanism chemicals, souls, energy, protection rights, actual
  blocks/menus/screens, and the `WholeNetworkItems` view (the plan is §14 below).

---

## 14. Plan for the 1.7.10 block, screen and subnet once the cables exist

This is a plan, not part of the research result. No block, tile entity, packet, menu or screen is
added by this branch because the cable/network classes are being changed on another branch.

1. **Block + tile entity** (after the port's `NetworkNode`, scanner, `NetworkView` and cable/bus
   classes exist):
   - `BlockInterface extends BlockContainer` with `facing` metadata/ForgeDirection (default north;
     placement = opposite of player horizontal look), hardness 2.0, resistance 6.0, metal sound;
     full cube collision and the 1.7.3 model/textures (`interface_front/back/side/top`, cage model)
     credited in `licenses/` and file headers. Recipe `IHI/HCH/IHI` (iron ingots, hoppers,
     Storage Connector); loot drops the block itself; guide/lang/tooltip keys from `en_us`/
     `pt_br` (`block.scc.interface`, `scc.gui.interface.*`, `scc.guide.storage.interface*`,
     `subnet*`, `scc.tip.interface*`).
   - `TileEntityInterface extends NetworkBlockEntity` (port base): holds one `InterfaceEngine`,
     `placedBy` UUID, `soulMode` when souls are added, and legacy `returns`/migration fields;
     implements `IInventory`/`ISidedInventory` via `engine.itemView()` for all six sides, plus a
     `WholeNetworkView` adapter (port of `WholeNetworkItems`, guarded by `placedBy` Take right)
     for blocks in the port of `scc:sees_whole_network` (Create Schematicannon; 1.7.10 tag via
     config/Ore Dictionary/block list since 1.7.10 has no block tags — GUESS: a config list or
     IMC registration, documented).
   - Tick every 10 ticks like original (first tick immediately), resolve the network's real
     `List<IInventory>`, call `engine.step(network)`, sync when buffers changed; skip balancing
     offline. On `markDirty`, sync; mark working/glow if the port adds it (interface has no
     active state in 1.7.3).
   - Open the screen only after `SccSecurity.check(player, network, Right.BUILD)`; block breaking
     uses the port's break-event rights check; `onBlockRemoved`/`onBlockDestroyedByPlayer` calls
     `dropContents()`: try the online network with `StorageLogic.insert`, pop remaining stacks at
     the block; `emptyBuffer()` + `returns`; save/load NBT (`filter`, `filterStacks`, `amounts`,
     `buffer`, `placedBy`, `soulMode`, `returns`, legacy migrations). `copySettings()` strips
     `placedBy` like original; old `reserve`/`upgrades`/`source` fallback handled.
   - Subnet: a Storage Connector facing the Interface gets an `ISidedInventory`/item-handler view
     (`engine`/`SubnetInventory` over the remote Interface's network); the network scanner refuses
     the connector-Interface edge so the networks never join; the remote view requires the
     Interface's `placedBy` to have Take on the main network; own-network connector gets 0 slots;
     cycle guard (`resolveNetwork`/active set) prevents loops between two networks. Port the
     fluid adapter when the port's fluid layer exists (same `fill`/`drain` rules, template `f:`
     entries); chemicals/souls later behind their own adapters.
   - Energy: match `SccPower` raw cost 50 for a generic network node (or the port's equivalent
     rate table); no energy capability on the Interface.
2. **Menu + screen**:
   - `ContainerInterface` 176×190 (or `invY()+58+24`): 9 ghost template slots at `(8+18i, 31)`
     (not real container slots: draw from `engine.templateIcon/amount`, handle clicks/scroll
     locally + packet/menu buttons), 9 buffer slots `SlotIface` at `(8+18i, 74)` bound to the
     engine's buffer with swap-stack >64 handling, player 3×9 at `y=108` and hotbar at `y=166`;
     `amountAction(slot, amount) = slot*100000 + clamp(amount,0,99999)`,
     `SOUL_MODE_BUTTON=900001`; `stillValid()` distance ≤ 8 blocks.
   - `GuiInterface` drawing the same panels/insets/colours as §11.1 (`SccGui`-equivalent palette:
     BG `#0E1219`, ACCENT `#5FC9F8`, GOOD `#7BD88F`, WARN `#F2C14E`, BAD `#F07178`, MUTED
     `#8D97AB`, INSET `#0D1218`, SLOT_BG `#161C25`, LIGHT_BG `#0A0E14`), title at `(8,4)`,
     section labels at `(20,21)/(20,65)` clipped to 148, status dots at `(11,21)/(11,65)`,
     template icons at `(9+18i,32)`, amounts at `(8+18i,31)` with `shortNumber`, buffer bars at
     `(9+18i,94,16,4)` with `held/target`, vertical link lines/sparks exactly as §11.1
     (`time()` in ms/50, gradient shimmer), count labels >999 shortened, template tooltips and
     item/fluid/chemical ghost slots for JEI/EMI, soul rail button when the soul compat is
     present.
   - Interactions as §11.2: left-click template sets loose item entry without consuming the
     cursor item, right-click clears, wheel `1/16/64/1024` clamps 0..99999 and sends the amount
     action, drag ghost items/fluids/chemicals onto templates, shift-click quick move between
     buffer and player inventory, special swap for >64 stacks.
3. **Verification when the block exists**: unit tests stay for the engine; add gametest/server
   checks with item counts before/after for pipe insert full/partial, extraction, template refill,
   excess give-back, offline network, broken block drop, NBT reload/chunk unload, storage connector
   facing Interface (subnet, own network, two-network circle) and rights; do not start the game in
   this task.
