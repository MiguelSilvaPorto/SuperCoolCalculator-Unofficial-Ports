# The Calculator Controller (SCC 1.7.3 study and 1.7.10 port plan)

This note describes the **Calculator Controller** of Super Cool Calculator 1.7.3 (MIT,
XxRonaldxX) and plans the independent controller engine of the 1.7.10 port. It is a study: no
game or server was started for it.

Sources and conventions:

- **Original**: decompiled SCC 1.7.3 under `fonte-1.7.3/de/scc/calculator/`. Paths in this note
  are relative to that folder unless a file is named.
- **Assets**: `x/assets/scc/...` and `x/data/scc/...` of the same 1.7.3 build.
- **Reports**: `relatos/relatos.md`, report numbers written as `#N`; the user's own reports are
  #136, #180, #182, #193, #214 and #221 (only #193 and the controller reports below are relevant
  here).
- A citation is `File.method()` or `File` for a field/list of records; `GUESS` marks an inference
  that is not proven by a direct source line or a run.
- "1.7.10" in the plan sections is Minecraft 1.7.10; "1.7.3" is the SCC mod version.

---

## 1. Block, tile entity and owner

- `CalculatorControllerBlock` is a full block (`deviceProps()` in `SccRegistry`: hardness 2.0,
  resistance 6.0, metal sound, full face shape) implementing `EntityBlock` and `FacadeFaces`. It
  has one property, `NetworkBlockEntity.ACTIVE` (default `false`)
  (`CalculatorControllerBlock` constructor, `createBlockStateDefinition`). `newBlockEntity`
  returns `CalculatorControllerBlockEntity`; `getTicker` returns a server-only ticker calling
  `CalculatorControllerBlockEntity.serverTick` (`CalculatorControllerBlock.getTicker`).
- Registration: block item `scc:calculator_controller` (`SccRegistry` static block list),
  block entity type `CalculatorControllerBlockEntity` and menu type `CalculatorControllerMenu`
  (`SccRegistry.CALCULATOR_CONTROLLER`, `CALCULATOR_CONTROLLER_BE`, `CALCULATOR_CONTROLLER_MENU`).
- **Placement**: `CalculatorControllerBlock.setPlacedBy()` stores the placing player's UUID and
  game-profile name as the owner (`setOwner`). The owner is used by the security rights
  (`CalculatorControllerBlockEntity.owner()`, `ownerName()`).
- **Opening**: `useWithoutItem()` opens `CalculatorControllerMenu` with the block title
  `scc.gui.controller.title`. It is not a panel: it cannot sit on a cable; it is a normal cube
  with the top/bottom textures from
  `assets/scc/models/block/calculator_controller(.active).json`. The `active` state swaps the
  side texture to `calculator_controller_active` and the top to
  `calculator_controller_top_active` (animated, `.mcmeta` frametime 3/2); block item model uses
  the active model. Models in `assets/scc/blockstates/calculator_controller.json`.
- `CalculatorControllerBlockEntity extends NetworkBlockEntity`, so it joins a network through the
  normal node flood fill (`NetworkScanner` adds every `NetworkNode`; a controller rejoins a cable
  or a storage connector side). It is a network node and takes part in the block count.
- Ownership/hardness: the block is `deviceProps()` (2.0 / 6.0). Breaking it is governed by the
  normal network security checks (`CalculatorControllerBlockEntity.rightsOf`,
  `effectiveRights`, `trusts`, `trusted`, `SccSecurity`), not by the block itself. The network
  can work without the block only when `requireController` is off
  (`NetworkScanner.checkPower`; see 2.4).

---

## 2. Energy

### 2.1 Buffer and external input

- Each controller has its own `Buffer extends EnergyStorage` (`CalculatorControllerBlockEntity`,
  nested `Buffer`): capacity `SccServerConfig.controllerCapacity` (default **4,000,000 FE**),
  transfer `controllerTransfer` (default **100,000 FE/tick**), max extract 0. The buffer accepts
  FE from any side through the capability (`Buffer.receiveEnergy`); while receiving it records
  the amount in the lead controller's `PowerLedger.fed("controller", n)` (`Buffer.receiveEnergy`).
  `receiveInternal` is the same operation without the ledger entry, used by the network supply
  (`NetworkView.giveEnergy` and `acceptFromNetwork`).
- `Buffer` is rebuilt when `controllerCapacity` changes between bills
  (`CalculatorControllerBlockEntity.bill` `if (energy.getMaxEnergyStored() != controllerCapacity)`),
  keeping the stored amount.
- **What draws**: the network does not store a second battery for the controller. The energy
  storage containers connected behind Storage Connectors (`StorageConnectorBlockEntity.energyHandler`,
  `energyStored`, `drawEnergy`, `giveEnergy`) form the network supply; Energy Storage blocks
  expose a large FE store and are the normal place to keep power. A controller buffer is also
  counted in `NetworkView.powerStored/powerCapacity` (`energyStored + controllers.stored`).
  Power enters a controller directly through a cable/Flux Point on it or from a Storage
  Connector facing an Energy Storage; `scc.gui.controller.energy.feed` says exactly that.
- `NetworkView.drawPowerRaw()` first drains Storage Connectors (`drawEnergy`) and then asks every
  controller for `spareEnergy()`. `spareEnergy()` keeps a reserve of
  `max(capacity / 10, ratePerTick * 20 / 100)` FE (10 % of the buffer or 12 ticks of draw) and
  hands out the excess (`CalculatorControllerBlockEntity.spareEnergy`).
- **Refill**: every bill second `refillFromStorages` fills the controller's own buffer up to
  `controllerTransfer * 20` FE from the network supply (`NetworkView.drawSupply`), never beyond
  its room (`CalculatorControllerBlockEntity.refillFromStorages`).

### 2.2 Cost per block and the bill

- `SccPower.rawCost(BlockEntity)` lists the base cost of every block type, in **hundredths of
  FE per tick** (so `SccPower.format` divides by 100 and appends `FE/t`):
  - cable / cable bus **10** (0.10 FE/t), storage connector **50** (0.50), monitor **50**,
    redstone emitter **50**, item collector **100**, requester **100**, logic calculator **100**,
    terminal **100**, crafting terminal **150**, just-gooey/just-transformation **150**,
    wireless transmitter **200 + reach cost**, wireless receiver **200**, network antenna
    **200 + reach cost**, cobblestone/breaking calculator **200** scaled by tier, great crafter
    **200 scaled by tier × multiblock units** (when complete), calculation crafter
    **200 scaled**, transfer calculator **100 scaled**, processing calculator **100 scaled**
    (**150 scaled** when it takes modules and has modules installed), chisel calculator **150**,
    job accelerator **500**, wormhole gate **300**, sky harvester **0 in photon mode, otherwise
    200**, star forge **0**, Stellar Distributor its own `powerCost()`, other `NetworkNode`
    **50**. Controller itself costs **0** (`SccPower.rawCost`).
  - Tier scaling (`SccPower.scale`): Basic ×1, Red Dwarf ×3/2, Yellow Star ×2, Blue Giant ×3,
    Neutron Star ×4, Singularity ×6.
  - Range upgrades on wireless transmitter/antenna: `reachCost(rangeUpgrades, infinite,
    dimensional)` = 0 extra for no upgrade, 400 per range upgrade (4 FE/t each), 4000 for
    infinite range (40 FE/t), 9600 for dimensional (96 FE/t); a dimensional upgrade overrides the
    other terms (`SccPower.reachCost`).
- Configuration factor: `SccPower.costOf` = `rawCost * SccServerConfig.powerFactor / 100`
  (integer division, clamped to int). Default `powerFactor = 100`; 0 makes every cost free.
-   Every 20 ticks every controller runs `bill` (`CalculatorControllerBlockEntity.bill`,
  `serverTick` calls it when `gameTime % 20 == 0`; the bill also runs that controller's upgrade
  step, rules, stock watch and history):
  1. Recounts every site of the network (`recount`): for every site's block entity, and for
     every part of a cable bus, `SccPower.costOf(part)` is added; costs are collected per power
     group (`SccPowerGrid.groupOf(part)`) and per block type into `breakdown` (`name,count,cost`
     lines); `fullRate` and `ratePerTick` are the totals. The `upgradeSurvey` text (blocks and
     stones to reach each target tier) is built here too.
  2. The **lead** is `network().controllers().get(0)` after
     `NetworkView.sortControllers()` (sorted by dimension string then block pos long); see 2.4.
  3. `ratePerTick` is reset to 0 and `carry = 0` on non-lead controllers; they mirror the lead's
     `online` flag and publish `leadAt` ("Resting — the controller at X/Y/Z runs this network").
  4. Lead: `ratePerTick = sum of groupCost for groups not shed` (load shedding, 2.5). If
     `SccServerConfig.power` is off, the lead is forced online, misses cleared, `carry = 0`.
  5. Otherwise `carry += ratePerTick * 20`; `charge = min(INT_MAX, carry / 100)` FE for this
     second. If `charge <= 0`, the lead is online, refills its buffer from storage, closes the
     ledger second and stops.
  6. `energy.consume(charge)` takes from the lead buffer; the shortfall is drawn from storage
     supply (`NetworkView.drawSupply`); then from **other controllers' buffers** in network
     order (`energy.consume` on each non-removed controller). To succeed, the whole `charge` must
     be covered. On success `carry -= paid * 100` and misses = 0, online = true. Otherwise
     `carry = min(carry - paid * 100, ratePerTick * 20 * 3)` (debt capped at 3 seconds) and
     `misses++`; **3 consecutive missed bills** set `online = false`. Thus a buffer that runs
     dry for three seconds stops the network; a single missed second is carried as debt and
     recovered when power returns. After the bill the lead refills from storage (up to room and
     transfer limit) and closes the ledger second (`closeSecond`).
- **Online / offline**: a controller's `online()` is `!power || online` (always true when
  `SccServerConfig.power` is false). `NetworkScanner.checkPower` sets the whole `NetworkView`
  offline:
  - `requireController && controllers.isEmpty()` → `"nocontroller"`;
  - `!power` → online (empty offline reason);
  - otherwise online if **any** controller is online, else `"nopower"` (or
    `"nocontroller"` if there are no controllers).
  Machines, terminals, jobs and generators check `online()`; e.g. craft jobs wait, terminals
  warn `scc.msg.network.nopower` / `scc.msg.network.nocontroller` via
  `SccPower.warnIfOffline`.
- **What stops without power**: the whole network is offline, so machines/crafters/jobs wait or
  reject work, item listing/stock access that checks `online()` reports offline, and the
  controller shows "Network stopped — out of power". The controller's own upgrade does not run
  while the network view is offline? Actually `bill()` is still called every 20 ticks, and
  `stepUpgrade` is called before power accounting without an `online()` guard in
  `CalculatorControllerBlockEntity.bill`; it can therefore keep upgrading using stored stones
  even while the network is offline (GUESS from the call order; no test in game).

### 2.3 Two controllers (election)

- There is **no** hard restriction: a second controller can be in one network (e.g. two networks
  joined by a Wireless Receiver, report #130). `NetworkView.sortControllers` sorts the controller
  list by `dimension location string`, then `BlockPos.asLong()`; only `controllers.get(0)` is
  the **lead**. Every other controller rests: its `bill` short-circuits, it pays no cost and its
  buffer does not pay the bill (but `NetworkView.drawPowerRaw` / `drawSupply` may still use any
  controller's `spareEnergy`, and `NetworkView.giveEnergy` may still insert into any controller's
  `acceptFromNetwork`). The resting controller still runs its own rules? `orders.tick` is only
  called in the lead branch (`if (lead) { ... orders.tick ... }`), so standing orders only run
  on the lead; the resting one keeps its saved settings, `leadAt`, and its window says which
  controller runs the network (`scc.gui.controller.idle`). `NetCheck.controllers` reports extras
  (`scc.netcheck.controllers.*`). `MachineTier`/automation is not tied to the resting one.
- The `Window`/`Screen` of a resting controller: title still opens, energy row shows the lead's
  `online` state; its own buffer is shown only as part of `totalStored = stored + netStored`
  (`totalStored` sums only this controller's buffer + network storage, not other controllers).

### 2.4 Configuration and commands

- `SccServerConfig` (server JSON `config/scc-server.json`) relevant defaults:
  - `power = true` ("Does the network need power (FE)?")
  - `requireController = true` ("Does every network need a Calculator Controller?")
  - `controllerCapacity = 4000000` (min 1000, max 100000000)
  - `controllerTransfer = 100000` (min 1, max 10000000)
  - `powerFactor = 100` ("All power costs in percent (100 = normal, 0 = free)"; range 0..10000)
  - `orderTimeout = 0`, `orderTimeoutMax = 0` (patience; see 5)
  Settings are exposed through `SccServerConfig.settings()` and can be shown/set with
  `/scc <setting> [value|on|off]` for operators (`ADMIN = hasPermission(2)`,
  `SccCommands`); `/scc power [on|off]` is the explicit shortcut. `SccServerConfig.migrate`
  upgrades an old default `controllerCapacity` 200000 → 4000000 and `controllerTransfer` 5000 →
  100000; loads reload tiers (`SccBalance.reapplyTiers`). A client side `SccConfig` also has
  `upgradeParticles` (off/reduced/full) for the upgrade effect.
- There is **no EU/GregTech converter** in the controller: the original 1.7.3 is RF/FE only
  (NeoForge energy). On 1.7.10 this becomes RF 1:1 FE through
  `cofh.api.energy.IEnergyReceiver` (see port plan).

### 2.5 Load shedding and the Power tab

- `PowerLedger` keeps per-second samples (`HISTORY = 96`, `SAMPLE_TICKS = 250` ticks: 96 × 250
  ticks = 24000 ticks = 20 minutes of data; the chart prints `-24h`, `-12h`, `now` as fixed
  labels) of generation, consumption and fill percentage.
- Generation sources (`fedRate`) are reported by themselves: `"controller"` from the Buffer,
  transfer calculators by their machine name (`transfer@...`/`transfer#...`), and `"other"` as
  the unexplained gain computed from storage delta (`PowerLedger.second`). `SccPowerGrid.source*`
  colours them.
- Consumption groups (`SccPowerGrid` static initialiser): non-sheddable core groups `cables`,
  `storage`, `terminals`, `wireless`, `logistics`, `other`, `defense` (rank 0, never switched
  off) and sheddable groups in default shortage order:
  `harvesters (10)`, `distributor (20)`, `charging (30)`, `export (35)`, `forge (40)`,
  `accelerators (50)`, `machines (60)`, `crafters (70)`.
- `PowerLedger.setEnabled(on)` is the "Load shedding" switch (`scc.gui.power.shed` on the Power
  tab rail; defaults on). When on, `decide()` sheds groups on shortage: if stored FE is below
  1000 and `lasts(stored, consumption, generation) < 1200` ticks (about a minute; or the flag
  "shortage" passed in when `closeSecond` reports `charge` not fully paid), it switches off the
  first group in the order that has generation/use; it remembers which group was switched off
  (`shed`), how much it drew (`shedDraw`), and a `bounce` penalty (keep-off 30 s, doubling up to
  600 s) if power runs out right after a restore. On recovery (`charge` paid, or fill ≥ 90 % and
  `lasts >= 6000` ticks), groups are restored in reverse order, one at a time, with waits
  (`RESTORE_WAIT = 10` seconds, `SHED_WAIT = 5`). The order can be changed with up/down arrows
  (`PowerLedger.move`) and reset (`resetOrder`) from the Power tab; `setEnabled(false)` clears the
  shed set. If load shedding is off, a shortage makes the whole network offline instead
  (`scc.gui.power.sheddingoff`).
- The **Power tab** (`ControllerPowerPanel`) shows:
  - generation/use header and a horizontal stacked bar of generation by source; tooltip lists
    exact values, explains `transfer` naming and `"straight into storage"` (`other`);
  - a consumption-by-group stacked bar; tooltip lists groups (shed groups show 0) and colours;
  - balance line: power off mode, balanced, surplus, or deficit with "empty in about X" (time
    estimated from `totalStored / deficit`);
  - load-shedding status line and switch / reset controls on the rail;
  - stored-fill chart (2-minute samples; `scc.gui.power.chart.fill`, `scc.gui.power.chart.ago`);
  - list of consumer groups with base cost, number of blocks, drawn-while-working and shed
    state (`ControllerPowerPanel.renderGroups`, called after the chart). Tooltips show base cost
    `scc.gui.power.row.base` etc.; arrows reorder groups (`up`/`down` commands in
    `ControllerConfigPayload` → `applyPower`).
- `ControllerConfigPayload` sends `"power:on|off"`, `"power:reset"`, `"power:up:<group>"`,
  `"power:down:<group>"`, `"compress:<0..3>"`, `"timeout:<n>"`, `"rule:..."` from the screen to
  the controller, with security checks (`SccSecurity.Right.BUILD` for power/compress/timeout,
  `ORDER` for rules).

---

## 3. Window and tabs

- Menu: `CalculatorControllerMenu` is a one-block menu (`pos`), no slots for items (the player's
  inventory is rendered below? `imageWidth = 230`, `imageHeight = 268`, title at 8/5 in
  `CalculatorControllerScreen`). It has `remote` and `crafting` flags; `stillValid` is distance
  64 blocks for a local controller. `broadcastChanges` while remote sends a fresh
  `ControllerRemotePayload` every 20 ticks and keeps the chunk loaded with a ticket
  (`TicketType KEEP`, radius 2, 200 ticks). `quickMoveStack` is a no-op.
- The screen has five tabs (button strip at y = 76, text keys `scc.gui.controller.tab.*`):
  1. **Blocks** (`TAB_BLOCKS = 0`): split view. Left: status dot and line (running / stopped /
     power off / resting), `Draw: <rate>`, `<n> blocks connected`, energy bar with total
     stored/capacity and tooltip showing controller buffer and storage totals
     (`scc.gui.controller.energy.*`), plus text `stored / capacity FE` (or "no power needed").
     Right: scrollable list from `breakdown()` with count × block name and cost per line
     (`Row(name,count,cost)`, `SccPower.format`), empty text `scc.gui.controller.empty`.
  2. **Map** (`TAB_MAP = 1`): `ConstellationView` network map (nodes, colours, tooltips; same
     map view as the observatory with `true` for controller mode) and a rail button "full map"
     opening `ConstellationScreen`.
  3. **Power** (`TAB_POWER = 2`): `ControllerPowerPanel` (2.5). Rail buttons: "Load shedding"
     toggle (`scc.gui.power.shed`, sends `power:on|off`) and "Default order" reset
     (`scc.gui.power.reset`, sends `power:reset`); rails are locked in remote view.
  4. **Rules** (`TAB_RULES = 3`): `ControllerRulesPanel` — standing orders (auto-craft / keep
     stock / overflow) list with enabled toggle, delete, add/edit form, pattern search box;
     rail: add rule, auto-compress mode toggle (`compress:0..3`), order patience
     (`timeout:<OrderTimeouts.next(...)>`, right-click reverses). The rules are stored in the
     controller (`StandingOrders`) and run only on the lead controller (2.3).
  5. **Recipes** (`TAB_RECIPES = 4`): `ControllerRecipeRulesPanel` — two sub-tabs Recipes and
     Materials (`ControllerMaterialPanel`): per-item preferred recipe/forbidden recipe list,
     machine picks/limits, material preference order and material tag rules; add/delete/edit;
     same security gate as rules.
- Tabs 0 and 1 show the **upgrade footer** (`showFoot()`): at the bottom (imageHeight - 30) a
  line with either the running upgrade progress or the available targets survey and the five
  target tier buttons (Red Dwarf, Yellow Star, Blue Giant, Neutron Star, Singularity — `TARGETS`,
  `SccTier` order without Basic). `scc.gui.controller.timeout` button is placed on the rail
  for every tab (`scc.gui.controller.timeout`), with right-click going backwards in the
  patience choices.
- Frame colour and badge follow the controller's own tier (`frameRgb/tierRgb(tier)`,
  `frameBadge`); the controller is a Basic device with no tier upgrade family (no
  `scc:calculator_controller_*` blocks in the original), so the frame is the basic colour.
- Screen `openOnRecipeRules()` sets the static tab to Recipes (used by the `dev` test hooks;
  GUI debug hooks `devRecipes`/`dev` exist and log `[ui]`.

---

## 4. Remote view

- The controller can be opened remotely through a **Network Terminal**'s "Controller" button
  (`NetworkTerminalScreen`; `scc.gui.terminal.controller`), using `WirelessOpenPayload` and a
  `CalculatorControllerMenu.remote(...)` with `remote = true`, `crafting` flag and the antenna /
  terminal location. `CalculatorControllerMenu.remoteOpen(player, pos)` only succeeds while the
  player's current menu is that remote controller menu, the requested pos equals the menu pos,
  and the server has the recorded controller dimension; it returns that `ServerLevel` for the
  payload handlers (so remote packets only work from the remote screen, otherwise the player
  must be within reach and `SccSecurity.inReach`).
- In remote view `stillValid` delegates to `WirelessAccess.stillValid` (the wireless link's
  range/security); `remoteOpen` is guarded by `stillValid`? `NetworkTerminalScreen` checks the
  terminal/wireless access before opening. The screen is **view only**: `confirm`, rails and
  controls are locked (`lock(button)` disables and adds `scc.gui.controller.remote.locked`,
  "Only at the controller"); the Stop button is disabled in remote view and shows the same
  tooltip; tier buttons are disabled and the upgrade preview is not requested (`send` only via
  payloads guarded server-side). Closing the remote screen sends `WirelessOpenPayload` back
  (`onClose`) to restore the terminal link. The remote controller state is a client-side
  `CalculatorControllerBlockEntity` filled from `ControllerRemotePayload` (`getUpdateTag`
  without owner/trusted fields; `ledger.writeView` carried in NBT), refreshed every second by
  `broadcastChanges` (keep ticket on the controller chunk). The remote view shows `Remote view`
  title text (`scc.gui.controller.remote.view`). `ControllerConfigPayload`/`ControllerUpgradePayload`
  handlers check `CalculatorControllerMenu.remoteOpen(player, pos) == null` first and then
  `SccSecurity.inReach(player, pos)`; so even a crafted remote packet must satisfy reach unless
  the player is actually in the remote menu. A remote click on a locked rail button cannot send
  (button disabled; `sccMouseClicked` ignores rails if remote). There is a `Warp`/`Constellation`
  path that also uses remote controller location (`Constellation.java`).

---

## 5. Order patience

- `OrderTimeouts` holds the server setting `orderTimeout` (seconds, 0 = default) and a per-player
  choice map (`OrderTimeouts.PLAYERS`, default 0) sent by the player's client settings
  (`OrderTimeouts.Payload`), plus a server cap `orderTimeoutMax`. `CHOICES = {0, 30, 60, 120,
  300, 600, 1800, -1}` seconds; names `default, 30s, 1m, 2m, 5m, 10m, 30m, never`; `-1` means
  `NEVER = 536870911` ticks. `next(value, backwards)` cycles the choices; `clamp` bounds to
  `[-1, 604800]`.
- Resolution (`OrderTimeouts.ticks(calculatorChoice, controllerChoice, playerChoice? ...)`
  overloads): the calculator's own `orderTimeout` wins if non-zero; else the controller's
  `orderTimeout`; else the player's choice; else `SccServerConfig.orderTimeout`; 0 means "no
  timeout" at the end of that chain. `seconds * 20` ticks, then capped by `orderTimeoutMax * 20`
  when set; `never` becomes 536870911 ticks which callers treat as never. The controller's value
  is stored in its NBT (`ordertimeout`, clamped with `OrderTimeouts.clamp`) and changed through
  `ControllerConfigPayload` `"timeout:<n>"` (or the rail button; right-click decrements); the
  Processing Calculator has its own `orderTimeout` as described in
  `docs/research/machine-crafting.md`.
- Patience is used by craft jobs (`CraftJob.waitForOutput` etc.): an order that is waiting for
  a machine/output with no progress gives up when the limit is reached. "Never" still pauses on
  a real error (impossible recipe) with its reason; it only suppresses the wait timeout. The
  controller's own upgrade is **not** governed by `orderTimeout`: it has its own wait counters
  (`ASK_WAIT = 60` bill calls, `MAX_ATTEMPTS = 2`, `ACCEPT_GRACE = 5`; see 6.5).

---

## 6. Network upgrades (`NetworkUpgrade`, `UpgradeRun` of the controller)

### 6.1 What is a candidate: block families, groups, tiers

- Tiers: `SccTier` enum order **basic, red_dwarf, yellow_star, blue_giant, neutron_star,
  singularity** (`SccTier`; ids and colours). Every block family has one block per tier; the
  Basic block is the plain name, higher tiers append `_<tier.id()>` (`SccRegistry` static block
  registration, `for (SccTier ... block("processing_calculator" + suffix, ...))`). A family is
  matched by `SccRegistry.sameFamily(block, tier)`; blocks with an integer `tier` block-state
  property are "addon" families (`NetworkUpgrade.addonTier(state)` checks namespace starts
  `scc_`, property `tier` exists with 0..5 possible values). `SccRegistry.sharedTierOf(block)`
  returns the tier of a block (table `TIERS` + storage tier + breaking grade).
- `NetworkUpgrade.candidates(view, target, level, controllerPos)` walks every `NetworkView.Site`
  (all network blocks and each `CableBusBlockEntity` part) and includes a part if
  `tierIfUpgradeable(state, target)` is non-null: its current tier `t` exists and
  `t.ordinal() < target.ordinal()`. Each candidate records:
  - `key` = `level.dimension().location() + "@" + pos.asLong() + "@" + (hostSide ordinal or -1)`
    (`NetworkUpgrade.key`) — one per block part;
  - `group` = `NetworkUpgrade.Group.of(block)` (see below);
  - `from` = current tier; `to` = target tier? (Candidate stores `from` and `block`; target is
    passed separately to `next`/`survey`);
  - `block` = current block;
  - `distance` = squared distance from the controller position when in the same dimension as the
    controller, otherwise `4.4942328371557893E307` (the max double; far away) (`candidates`).
- Groups (`NetworkUpgrade.Group` enum in priority order):
  `processing` (Processing Calculators + wall variants + legacy calculators),
  `advanced` (not used by `of()` in this source — no block maps to it; kept as a group id),
  `custom` (custom processing calculators? `of()` sends PROCESSING for `PROCESSING_CALCULATORS`
  and wall processing, CRAFTER for `CALCULATION_CRAFTERS`, TRANSFER for transfer calculators
  and wall transfer; `ADVANCED`/`CUSTOM` are never returned by this `of()` in the supplied
  source — GUESS they are legacy or unused), `crafter` (Calculation Crafters),
  `transfer` (Transfer Calculators + wall), `breaking` (blocks with a `BreakingGrade`),
  `distributor` (Stellar Distributors), `item_storage` (Item Storages), `fluid_storage`
  (Fluid Storages), `other_storage` (any other storage tier: energy/chemical/source/soul),
  `other` (everything else that is upgradeable, e.g. Star Quarries, Great Crafters? `of()`
  checks storage and listed maps; a block with a tier but not in a map falls to `other`).
- A **site** to upgrade (`NetworkUpgrade.Site`): level, pos, from, to, into block, stone item,
  nullable host side (when the part is on a cable bus). `next(view, target, filter)` returns the
  first site in network site order whose current tier is upgradeable to `target` (one step up:
  `from = tierIfUpgradeable(state, target)`, `to = TierUpgrades.next(from)` — **one step at a
  time**, e.g. Basic→Red Dwarf, then Red Dwarf→Yellow Star; even when the target is Singularity,
  each swap raises one tier and the candidate is recomputed on the next tick), not filtered out.
  `sameFamily` gives the block of the next tier for full blocks/addon families; on a cable bus
  `hostSide` is used to swap only that part (`TierUpgrades.swapPart` vs `swap`).
- `NetworkUpgrade.survey(view, target)` counts, over all candidates at `target`:
  `steps` per tier: for each candidate, for each tier `t` from `from` up to `target`-1, +1 to
  `steps[t]` (how many stones of that step are needed); and `blocks` = number of candidates.
  `Plan.stones()` sum of steps values. This survey is what the bottom of the controller screen
  shows for each target (`recount` builds `upgradeSurvey` lines `tier id \t blocks \t stones`
  and `upgradeSurvey` is sent to the screen).

### 6.2 Selection and priority (`parseOrder`, `allot`, `choose`, `max`)

- `NetworkUpgrade.parseOrder(priorityString, offSet)` parses a comma-separated list of group ids
  (`processing,advanced,...`); a leading `-` puts the group into `offSet` (left out); duplicate
  ids ignored; missing groups are appended in `Group.defaults()` order (all values in enum
  order); the returned list is the full order. `writeOrder(order, off)` writes the list back
  with `-` before off groups. Default when priority string empty: enum order, nothing off.
- `counts(candidates)` returns `Map<Group, int[6]>` counting candidates by group×from tier.
- `allot(counts, order, target, budget[6])` allocates `budget[step]` (number of stones of each
  step available) to groups in `order`:
  for each group, for `from = target.ordinal()-1` down to 0, if `count[from] > 0`, take =
  `min(count[from], budget[from], budget[from+1], ..., budget[target-1])`; if take > 0,
  subtract take from every budget step in `from..target-1` and record `allotted[group][from] =
  take`. (Allocation is conservative: a block needs one stone of every step from its tier up to
  target; it is only taken if every one of those step budgets has room. Higher tiers reserve
  their multi-step stones first because the loop goes from target-1 down.)
- `max(counts, target, budget)`: sums all group counts into a single `other` pseudo-group and
  calls `allot`; total = number of blocks that can be fully upgraded with that budget.
- `choose(candidates, allotted)`: sorts candidates by distance ascending; for each candidate if
  `allotted[group][from] > 0`, decrements it and adds `key` to the chosen set. Therefore within
  a group the **nearest** candidates win, and **fewer-step**? No — `allot` allocates counts by
  `from` tier starting from `target-1` down; candidates of a higher `from` (closer to target,
  fewer steps) are allotted first, so a Basic block at distance 1 may lose to a Yellow Star
  block at distance 1000 if budget is short. `scc.gui.upgrade.priority.row.tip` states this:
  "Inside a group, blocks with the fewest steps come first, then those nearest the controller."
  Actually `allot` iterates from target-1 down and reserves, so yes fewer steps first; among the
  same `from`, distance decides in `choose`.
- **Partial coverage**: if budget covers fewer blocks than `blocks`, the controller starts with
  exactly the `chosen` set for the target and stops when those finish; the rest keep their tier
  (`scc.gui.upgrade.confirm.limited`, `scc.gui.controller.upgrade.part.tip`, `UpgradeResult`
  `done` vs `done.rest` message). The chosen set is fixed at start (`upgradeChosen` set of
  keys, saved in NBT), so a block that becomes upgradeable later is not added to the running
  upgrade.
- `groupRows(candidates)` produces preview text rows `groupid \t blockid \t tier=count;...` for
  the confirmation panel icons; `UpgradePreviewPayload.rows(view, plan)` produces stone rows
  `itemid \t needed \t count(stock) \t free` for each step tier with `needed > 0`.

### 6.3 Preview and confirmation (nothing starts before confirm)

- Clicking a tier button on the controller screen sends `ControllerUpgradePayload(pos, "?" +
  target.id)`. The server (reach + network BUILD right + local controller) creates a
  `NetworkUpgrade.survey(view, target)` and `groupRows(candidates)` and sends
  `UpgradePreviewPayload` back with the stone rows, groups, and `FuelOrders.PlanContext`
  (stock string, machines, fluids, trades, custom recipes, AE2 craftables, terminal flag) —
  `ControllerUpgradePayload.handle`.
- `CalculatorControllerScreen.receivePreview` opens `UpgradeConfirmPanel` (closes any previous).
  The panel computes in slices (`SimTask`, max 8 ms per frame in the client, `SLICE_NANOS =
  8000000`) the plan for each stone row against a shared mutable stock map:
  - `take = min(need, min(free, stock))` = stored/free stones taken (the original uses `free`,
    i.e. stock not reserved by other orders/jobs, not total `count`); it removes them from the
    simulated stock.
  - For the remainder, if the network has a terminal/planner: first tries AE2 book, then
    `CraftSim.review(item, remaining, stock)` / `apply(steps, stock)`, then trade book; if a
    plan succeeds it counts the full remainder as **craftable**. Otherwise it asks
    `CraftSim.maxCraftable(item, remaining)` (capped by what can be crafted) to count partial
    craft; the remaining leftover is **missing** (with sorted missing-material list and machine
    reasons for tooltips).
  - `avail(step) = stored + craftable`; `budget[step] += avail`. `max = NetworkUpgrade.max(
    counts, target, budget)` = how many of `blocks()` can be upgraded completely.
  - `UpgradeConfirmPanel.rows` and footers show: "Can upgrade N of M blocks", each stone line
    "need / stored / craftable / missing", missing details, "Everything is available — missing
    stones are crafted automatically", "Not a single block can be upgraded completely ...",
    "No terminal in this network: missing stones can't be crafted", "No group is ticked ...".
  - The **Start** button is disabled until `ready && chosen > 0`; label changes to "Upgrade N"
    when partial (`updateStartLabel`). "Nothing starts before you confirm": the preview only
    reads stock/crafting state; `start()` sends the `!target;budget;order` payload only after
    click (or Enter). The **Priority** button appears when `ready`, >1 group and `max > 0`; if
    `max < blocks` and >1 group the priority panel opens automatically (`priorityAutoOpened`).
- `UpgradeConfirmPanel.startCode()` builds `!<target>;<step>=<budget>,...;<writeOrder>` for all
  step tiers below target. On Start, `CalculatorControllerScreen.send(code)` sends
  `ControllerUpgradePayload(pos, code)`; the server parses `!tier;step=budget,...;priority`
  (`ControllerUpgradePayload.handle`: `tier` starts `!`; `budget = parseBudget(part[1])` clamped
  0..1,000,000 per step; `priority = part[2]`) and calls
  `CalculatorControllerBlockEntity.startUpgrade(target, budget, priority, player)`. If no
  blocks can be chosen (`upgradeBlocks == 0`), the target is cleared and the controller says
  `scc.msg.upgrade.net.nostones`; otherwise it announces `scc.msg.upgrade.net.started` (all) or
  `started.part` (partial) with counts.
- Stopping: the Stop button sends `ControllerUpgradePayload(pos, "")`; server branch
  `startUpgrade(null, null, null, player)` clears the target and says
  `scc.msg.upgrade.net.stopped` (or `nothing` if nothing can go to that tier when a target was
  given without blocks). A new start while running simply replaces the previous run's fields
  (`startUpgrade` resets counters, chosen, tries, etc.).

### 6.4 Starting and running (`startUpgrade`, `stepUpgrade`, `swapSite`)

- `startUpgrade(target, budget, priority, player)` (`CalculatorControllerBlockEntity`):
  - stores target (nullable to stop), resets `upgradeDone/Total`, `upgradeWait="", skipped=0,
    chosen=null`, `upgradeBlocks=0, upgradeOf=0, reached=0, asked=0, attempts=0, deferred="",
    tries/noCraft/grace maps/sets cleared`, `upgradeBy = player UUID` (null if stop), keeps
    `upgradePriority` if `priority != null`.
  - if target != null: computes `candidates = NetworkUpgrade.candidates(view, target, level,
    pos)`, `upgradeOf = candidates.size()`, parses `priority` into order + off set, computes
    `budget` (default all step budgets = `Long.MAX_VALUE/4` = 2305843009213693951 when budget is
    null, i.e. "everything"), `allot(counts, order, target, budget)`, `upgradeChosen =
    choose(candidates, allotted)`, `upgradeTotal = sum over chosen of (target.ordinal -
    from.ordinal)` (number of single-step swaps remaining), `upgradeBlocks = chosen.size()`. If
    chosen is empty, target = null, chosen = null, total = 0 (no start), else `upgradeResult=""`.
  - clears `upgradeResultAt`? It is not reset in `startUpgrade`; only `upgradeResult` is cleared
    when blocks > 0. `setChanged(); sync()`.
- `bill` calls `stepUpgrade(view)` on every controller before the lead/rest branch, so a
  controller that was started before it became a resting one still advances its own upgrade
  (at most one batch of swaps per second); the lead check only decides billing and rules. In
  `stepUpgrade`:
  - while target != null, try up to **4 swaps per `stepUpgrade` call** (`SWAPS_PER_TICK = 4`;
    one call per bill=second): find the first
    ready site with `NetworkUpgrade.next(view, target, skip-or-notChosen-or-notFree)` where
    `readySite` predicate:
    - `upgradeSkip` contains site key → skip;
    - not in `upgradeChosen` → skip;
    - `free(stoneStackKey) > 0` (stone free in network storage) **and not `buildingAny(view,
      stone)`** (no terminal is already crafting/ordering this stone — avoid ordering/building
      simultaneously); the `computeIfAbsent` caches free check per stone key inside one call.
    - For each ready site `swapSite`: extract one stone from free stock (`extractFree(stone, 1,
      false)`); determine if it's an addon (`addonTier(state) != null && side == null`), then
      `NetworkUpgrade.raiseAddon(level, pos, to)` (sets the block state `tier` property and
      calls reflective `tierChanged()` on the block entity if present) or `TierUpgrades.swapPart`
      (cable bus part) or `TierUpgrades.swap` (full block). If replacing fails: `giveBack`
      the stone, add site key to `upgradeSkip`, `upgradeSkipped++`, log "could not upgrade ...
      skipped", sync; returns true (so next site is tried). If succeeds: `UpgradeEffect.play`,
      `upgradeDone++`, if `to == target` `upgradeReached++` (only blocks that reached the final
      target count as "now <target>"), remove the stone key from `upgradeTries` (resets attempt
      counter for that stone), `setChanged(); sync()`. Returns true. Note: `swap`/`swapPart`
      copies settings/contents by saving block entity NBT, placing new block state (carrying
      shared properties via `TierUpgradeItem.carryOver`), loading NBT into the new BE if the
      class matches, and reverting if the content didn't survive (`TierUpgrades.swap`,
      `contentSurvived`); it keeps filters, sides, settings, facades (`copySettings`/
      `pasteSettings` on `NetworkBlockEntity`).
  - after up to 4 swaps, if target remains: `next = NetworkUpgrade.next(view, target, skip or
    notChosen)` (any pending site regardless of stone). If none → `finishUpgrade("done", "",
    "")`; the done message counts `upgradeReached` of `upgradeOf` if `upgradeOf > 0` (or
    `upgradeBlocks` if 0) — so skipping blocks due to failure still ends as "done" with skipped
    count logged (`upgradeSkipped`). If pending exists:
    - `orderAhead(view)`: see 6.5; returns true while orders/wait/grace are in progress.
    - if `swapsDoneThisCall == 0` and `readySite(view) == null` (nothing can swap now):
      - `firstComing(view)` = first needed stone with a terminal already ordering/building it
        (`comingOf = max(0, onOrder) + (building ? 1 : 0)` summed over terminals, max of them?
        code: `var2 += max(onOrder, building ? 1 : 0)` over terminals; > 0 means coming). If
        found → wait text `"ordered|" + stoneItemId` (shows "Crafting X ...").
      - else if `orderAhead(view)` returned true → wait `"ordered|" + upgradeOrdered`.
      - else → log waiting with count/free, then if `upgradeDeferred` has a previous body →
        `finishUpgrade("nocraft", deferredLine, missingText)`, else `finishUpgrade("failed",
        stoneItemId, "")` ("crafting X did not deliver the stones"). Note if a `deferred` exists
        it is used even if the immediate failure was a different stone; deferred is set on a
        previous failed craft attempt.
    - else `setWait("")`.
- **Order escape hatch (when a recipe isn't found)**: `stonePlanned(accepted, message)` is
  called by the counting system? Actually called by `TerminalBlockEntity`/craft planning when a
  button order for `FuelOrders.UPGRADE_ROW` (`-4`) is accepted or has no recipe
  (`stonePlanned` logs and sets `upgradeGrace.put(orderedStone, 5)` + `upgradeAsked = 0` and
  wait `"ordered|stone"` on accepted; on failure adds stone id to `upgradeNoCraft` and sets
  `upgradeDeferred = stone + "\n" + missing`) (`CalculatorControllerBlockEntity.stonePlanned`;
  caller in `OrderClient`/`OrderBook`? The request row `-4` identifies upgrade rows in
  `FuelOrders`). The exact caller is in client/craft planning; in the engine it is represented
  as the `Autocrafting.plan()` result.

### 6.5 Ordering missing stones and waiting (`orderAhead`, `stonesNeeded`, `firstComing`)

- `stonesNeeded(view)` counts for every chosen, not-skipped candidate, every tier from `from`
  to `target`-1 → `stepStone(tier)` item count (item ids merged). Steps may be the shortcut
  items? No: **always the single-step stones** (`TierUpgrades.stepStone(tier)`:
  `upgrade_basic_to_red_dwarf`, `upgrade_red_dwarf_to_yellow_star`,
  `upgrade_yellow_star_to_blue_giant`, `upgrade_blue_giant_to_neutron_star`,
  `upgrade_neutron_star_to_singularity`), because the direct `basic -> X` upgrade items would
  never be reached from mixed tiers (guide `scc.guide.power.upgradeall`).
- `orderAhead(view)`:
  - if `upgradeAsked > 0`, decrement and return true while > 0: `ASK_WAIT = 60` bill calls, and
    `stepUpgrade` runs once per second from `bill`, so 60 s pass after an order was accepted
    before the next check.
  - decrement `upgradeGrace` entries, drop ≤ 0 (`ACCEPT_GRACE = 5` bill calls = 5 s of grace
    after `stonePlanned` accepted before the stone is seen as "coming").
  - for each needed stone in order:
    - item id; skip if in `upgradeNoCraft` or still in `upgradeGrace`.
    - compute `free` and `coming = comingOf(view, stone)`. If no terminal is building it and
      `need = needCount - free - coming > 0`:
      - `tries = upgradeTries.getOrDefault(stone, 0)`; if `tries < 2` (`MAX_ATTEMPTS`):
        increment tries, `upgradeOrdered = stoneId`; call `FuelOrders.request(controller.level,
        controller.pos, view, stone, min(9999, need), UPGRADE_ROW = -4)` — this makes the
        terminal pick a player (any online player if none given), build a plan request with the
        current stock/machines/etc., open a row keyed to the controller and await
        `stonePlanned`. If `request` returns false (no terminal/player/planner): revert tries,
        and if there is no ready site and no first coming → `finishUpgrade("noplanner",
        stoneId, "")`; return false.
      - on true request: log "ordering Nx stone ahead (total needed, free)", `upgradeAsked =
        60`, return true. Wait text becomes `ordered|stone` next time once `stonePlanned`
        accepted.
  - returns `!upgradeGrace.isEmpty()` (still waiting for acceptance grace).
- `stonesNeeded` is also used by `firstComing`, and `orderAhead` orders only the shortfall for
  all chosen blocks at once (capped 9999 per request), not recipe-by-recipe; the terminal's
  planner handles the actual crafting, and the controller waits for stones to **appear free in
  network storage** (`free > 0`, not reserved by jobs? `free` excludes terminal commitments).
- Wait messages (`upgradeWait`) consumed by the screen: `"ordered|<stoneItemId>"` ("Crafting X
  ..."), `""` nothing; the screen also understands `"nocraft"`/`"noplanner"`? The `UpgradeResult`
  carries the finish reason: `done`, `nocraft`, `noplanner`, `failed`. Result text
  `UpgradeResult.encode(kind, tier, reached, total, stoneId, missingText)` = separated by `|`;
  `UpgradeResult.message` builds the chat message (green for done, red warnings otherwise) and
  `UpgradeResult.brief` the footer line. The screen footer shows the running upgrade line
  (`Upgrading to <tier short> - done/total` + wait text and tooltip with missing machine lines)
  plus progress bar and Stop button; after finish it shows the brief last result for 12000
  ticks (`RESULT_TICKS`), otherwise the last asleep line or the "Upgrade the whole network to:"
  prompt and tier buttons (disabled when a target has 0 blocks or nothing at this tier).

### 6.6 Speed, stop, restart, removed/unloaded blocks, two players

- **Speed**: at most `SWAPS_PER_TICK = 4` swaps per `stepUpgrade` call, and `stepUpgrade` runs
  from `bill()` every 20 ticks (once per second), so the code allows **up to 4 one-tier swaps
  per second** (240 per minute) when the stones are ready: 4 different blocks or several steps
  of the same block (after a successful swap the next `next()` call starts from the beginning
  of the network sites and can pick the same block again for its next tier). The guide text
  says "one block per second" for a one-step upgrade — a discrepancy between guide and code;
  this is what the source does. `upgradeAsked = 60` bill calls = 60 s; grace 5 bill calls =
  5 s; tries max 2 per stone; `stepUpgrade` runs in every controller's `bill`, before the
  lead/rest branch.
- **Stop**: payload `""` → `startUpgrade(null, null, null, player)` clears everything
  immediately, `upgradeTarget = null`, chosen null, counters reset; already swapped blocks
  stay upgraded, extracted-but-not-yet-swapped stone? `swapSite` extracts and swaps in the same
  call; there is no held stone across ticks, so stopping cannot lose a stone (a failed swap
  gives it back immediately). In-flight crafting orders are not cancelled by stop (terminal jobs
  continue; stones arrive into storage) — `startUpgrade(null)` only clears the controller run
  (source shows no job cancel). Wait: `upgradeOrdered` etc. cleared; the terminal job keeps its
  own order row; it finishes and puts stones in storage (GUESS from terminal job ownership).
- **Restart of the server mid-upgrade**: the running state is saved in the controller NBT:
  target, `updown/uptotal/upblocks/upof/upreached`, wait, skipped, priority, result/resultAt,
  `upchosen` set, `upby` UUID, `up` maps? `upgradeTries`, `upgradeNoCraft`, `upgradeGrace`,
  `upgradeDeferred`, `upgradeOrdered`, `upgradeAsked`, `upgradeAttempts` are **not** saved
  (transient fields; class fields have no NBT keys) — on load they reset to defaults (tries 0,
  noCraft empty, grace empty, deferred "", asked 0). `upgradeChosen` and skipped? `upgradeSkip`
  is **not** saved either (only `upskipped` count is). After a restart the run continues with
  target/chosen/totals and re-checks blocks from the world; blocks already upgraded are no
  longer in `candidates`? `readySite` queries `NetworkUpgrade.next` which only sees blocks still
  below target, so already-upgraded ones are naturally skipped; chosen keys no longer present in
  candidates are ignored. `upgradeTotal` stays as originally computed, so `done/total` may be
  inconsistent if some blocks were skipped before the restart; `upgradeResult` is kept.
- **Block removed or unloaded meanwhile**:
  - Removed/replaced before its swap: `NetworkUpgrade.next` after removal no longer returns it
    (no candidate) → it simply disappears from the pending set; `done` finishes when no
    candidates remain, with `upgradeReached` smaller than `upgradeTotal`; the `chosen` key still
    set but harmless. If another mod replaces it with the target tier, it is no longer a
    candidate either. If the block becomes a non-network block, the site itself may disappear
    from the NetworkView (recomputed every bill via `network()`), so same.
  - Chunk unloaded: `NetworkView` only contains loaded sites; a block in an unloaded chunk is
    absent from `candidates`, so the controller does not see it and cannot upgrade it; it
    disappears from `upgradeSurvey` too. Unlike cables, the scanner does not record controller
    sites in the asleep list? `NetworkView.asleep` records cable links into unloaded chunks and
    wireless endpoints; the screen shows `scc.gui.controller.asleep` with count and tooltip
    from `AsleepAreas` (6.8). When the chunk loads again, a new scan sees it, but if it was in
    `upgradeChosen`, does the running upgrade pick it up? `chosen` key must match; `readySite`
    uses `next(view, target, predicate chosen && free)` — if the block was in chosen and comes
    back below target, it is eligible again; if `upgradeChosen` was pruned? It is never pruned
    during run, so yes it could be upgraded later while the run is still active (GUESS; depends
    on `upgradeChosen` containing its key and no timeout ending the run).
  - Swap fails inside `swapSite` (e.g. block entity contents couldn't survive, block changed
    class): gives stone back, adds key to `upgradeSkip`, increments skipped, and the loop tries
    the next candidate.
- **Two players**: the panel/actions are guarded by server security: `ControllerUpgradePayload`
  requires `SccSecurity.check(player, network, Right.BUILD)` (and reach via
  `SccSecurity.inReach`); `startUpgrade` records the last starting player UUID (`upgradeBy`) and
  only that player receives finish notices (`finishUpgrade` finds that `ServerPlayer`; if they
  logged off, no notice). Any player with BUILD right can press Stop/start a new upgrade; the
  previous starter loses the finish message if replaced (upgradeBy overwritten). The preview is
  requested by any player with BUILD right; no lock prevents two players sending conflicting
  starts (last packet wins because `startUpgrade` resets everything). Craft orders are requested
  with `FuelOrders.request(..., player=null)` -> the terminal picks the first online player
  (`pickPlanner`), not necessarily the starter, and `FuelOrders.OPEN` keys per player/pos/row
  with a 60 s TTL; `stonePlanned` doesn't check the player. Remote view is read-only for
  upgrade controls (`stopButton.active = !remote`, tier buttons disabled in remote).

### 6.7 Effects and messages

- `UpgradeEffect.play(level, pos, fromColour, toColour, targetTier.step())` on the server
  creates a shot (max 24 running), broadcasts `UpgradeFxPayload` to players within 64 blocks,
  and plays:
  - at age 0: level event 2001 (block break particles of the fresh state), FX payload (client
    particles), anvil-use sound (0.7, 1.4);
  - at age 2: player-level-up sound (0.55, 0.9 + step * 0.5);
  - at age 18: amethyst chime (0.5, 1.2 + step * 0.6);
  - total lifetime 19 ticks (`LENGTH = 19`).
  Client `UpgradeFxClient.start(pos, from, to)` (config `sccConfig.upgradeParticles` off /
  reduced / full) spawns flash + explosions + electric sparks, expanding dust rings (fading
  from colour to colour), end rods, enchanting particles spiralling in; reduced mode halves
  particles and skips some rings. `MachineTier` uses the same effect.
- Messages (en_us keys, from lang file):
  - `scc.msg.upgrade.net.started` / `.started.part`, `.nostones`, `.nothing`, `.stopped`;
  - `scc.msg.upgrade.net.done` / `.done.rest`,
    `.halt.failed`/`.halt.nocraft`/`.halt.noplanner`/`.halt.missing`;
  - guide texts `scc.guide.power.upgradeall` / `upgradeall2` describe the feature;
  - screen footer/hints: `scc.gui.controller.upgrade*`, `scc.gui.upgrade.confirm.*`,
    `scc.gui.upgrade.priority.*` (full list in `en_us.json`).
- `UpgradeResult`: kinds `done`, `nocraft`, `noplanner`, `failed`; missing text parsing
  `name*count` (uses `*` as separator since `x` may appear in names; prefixed `@machine`
  entries are ignored by `missingText` and rendered separately as "machine needs" via
  `machineText`). `UpgradeResult.kind` extracts before first `|`.

### 6.8 Unloaded areas and asleep markers

- `NetworkView` records `asleep` codes (`"cable"`, `"rx"`, `"tx"`) for cable links into unloaded
  chunks and wireless endpoints in unloaded/changed dimensions (`NetworkScanner` adds
  `addAsleep`; `AsleepAreas.Spot` records kind, position, dimension, via position/block).
  `AsleepAreas.encode` serialises count + at most 16 spots (`SENT = 16`) sorted by dimension/pos
  as `dim x y z kind viaDim vx vy vz viaBlock` lines; the controller saves it in `asleep` and
  sends it in state (`publish` string). The Blocks/Map screen footer shows
  `scc.gui.controller.asleep` ("Part of the network is not loaded (%s area(s))") in warning
  colour with a tooltip (`AsleepMarker.tooltip`) listing nearby/asleep areas and directions;
  clicking the line marks them (`AsleepMarker.mark`). The tooltip explains machines/storage there
  are missing from upgrades, autocrafting and the item list until loaded, and SCC never loads
  chunks itself (use a chunk loader). `AsleepAreas.lines` and `compass` produce per-spot text.
- The scanner's asleep list is a hint list only; `NetworkView.sites()` holds loaded nodes only,
  so all controller tab data and upgrade candidates exclude unloaded blocks.

### 6.9 Known bugs / reports

- **#220 (1.4.7) Calculator Controller not receiving energy from a fully charged Energy
  Storage**: user saw 63M/64M FE in the network but the controller kept draining its own buffer.
  In 1.7.3 source, the lead bill does draw from storage (`bill` calls `NetworkView.drawSupply`
  on shortfall and `refillFromStorages` every second), and `StorageConnectorBlockEntity`
  `energyStored/drawEnergy` go through the target's `IEnergyStorage` when the connector's flow
  `reads()` (not Export only) and `canExtract`; so either the report predates the fix or the
  user's connector/target `canExtract`/flow was the cause (the user tried Import Only/Export
  Only/Import+Export). Not reproduced here; **GUESS** that 1.7.3 already fixed the refill path
  for the normal case; the source has no obvious "battery ignored" branch except
  `flow.reads()` and `canExtract()` requirements.
- **#193 (user's rule, Stellar Distributor)**: the distributor's scanner (`DistributorScan`)
  classifies blocks as batteries vs machines; the user's rule says a machine with its own
  buffer must never be taken for a battery (or drained/left without power); SCC 1.7.3 tries
  `DistributorScan.battery(...)`: explicit block tags `scc:distributor_battery` (battery),
  `scc:distributor_consumer` (not battery), `scc:distributor_ignored`/`distributor_never`
  (never/ignored), known machine storage class names (`MACHINE_STORAGES`), names containing
  storage words (`battery`, `cell`, `capacitor`, `energy_cube`, ...), and otherwise a small
  buffer heuristic (`<= 25000 FE` if no items/fluids; if it has items/fluids and isn't named
  battery → machine). `scc.gui.distributor.batteries` is a user switch; `DistributorScan`
  `SMALL_BUFFER = 25000`. This is a heuristic and can still misclassify modded machines, which
  is why the 1.7.10 port plan requires the player to choose per block and per block type (see
  `docs/research/notas-maquinas.md` rules 8–12 if present in the scratchpad).
- **#130 (1.4.0) two controllers in one network**: expected/works as election; only the first
  pays and runs rules; `NetCheck.controllers` warns; `scc.gui.controller.idle` explains.
- **#29 (1.4.x) show confirmation before network upgrade**: fixed in 1.7.3 by
  `UpgradeConfirmPanel` and priority panel (sections 6.3–6.5).
- **#108 (1.3.0) dimension-spanning networks**: upgrades in another dimension; in 1.7.3
  candidates include other dimensions but distance is max double (`NetworkUpgrade.candidates`),
  so nearest same-dimension blocks win allocation; the preview's stock/crafting uses the
  terminal nearest the controller level (`FuelOrders.request` uses `view.terminalNear(level)`
  via `encodeStock`/`context`), so cross-dimension storage may not be counted in the preview
  if no terminal/stock is reachable from the controller's dimension (GUESS from
  `FuelOrders.context`/`encodeStock` and `terminalNear`). Need a game test later.
- **#305 / particles**: upgrade particles caused FPS drops when the whole network upgraded; the
  source has `SccConfig.upgradeParticles` off/reduced/full and `UpgradeFxClient` reduced mode
  (max 12 concurrent shots, server max 24, broadcast within 64 blocks) as mitigation.
- **#395 idea**: per-machine upgrade button instead of only whole network; 1.7.3 has
  `MachineTier`/`MachineTierClient` for individual machine windows (section 7), while the
  controller's bulk upgrade only exists at the controller.

### 6.10 Individual machine upgrade (`MachineTier*`, `MachineTierClient`, `TierFamilies`)

- `MachineTier.handle` receives machine-window payloads (`MachineTierPayload` / `16384`-scope
  menus) with `spotOf(menu)` (reflection on menu `pos`/`side`; `blockAt` resolves a cable bus
  part by side), checks the menu is still open and valid, security right BUILD for upgrade /
  ORDER for ordering, `SkyHarvesterBlockEntity` lens upgrades via `LensUpgrade`, and for normal
  blocks:
  - `raise(level, spot, view, target, player)`: `current(state)` (tier or addon property),
    `targets(state)` (higher tiers reachable: same family blocks, or addon integer property
    values), `stones(from, to, multiplier)` (`multiplier` = `Multiblock.units` for a multiblock
    core; direct Basic→target upgrade item is used if `from == BASIC` and one exists, otherwise
    one of each step stone for every tier from→to), checks `allFree(view, stones)`, extracts all
    stones from free stock (`extractFree`), swaps block (addon tier property or
    `TierUpgrades.swap`), gives stones back on failure; plays `UpgradeEffect` and success
    notice; `wait`/`order` paths let a player order missing stones through the order dialog
    (`MachineTierClient` shows a side tab with target rows READY/CRAFT/MISSING/ORDERED and
    `MachineTier` server tick retries `raise` when awaited orders arrive, then reopens the
    window). `MachineTierClient` is mostly UI (tab, rows, `OrderClient` dialog, info payload
    every 10 ticks, `FuelOrders.accept` for order confirmation); `MachineTier.stones` also
    merges `multiplier`.
- `TierFamilies` (client) builds item→tier family map from item registry names (`_red_dwarf`,
  `_yellow_star`, ..., `_basic` suffix, skipping `upgrade_*`) and addon block items with a
  `tier` component, used by item tooltips/recipe display to show tiered variants; `remember`
  keeps last tier per family (used for recipe outputs picking the best tier).
- `MachineTier.WAITING` map keyed by dimension/pos/side with 30 min TTL (`WAIT_MS = 1800000`);
  checked every 20 ticks (`onServerTick`); if chunk loaded and block still below target, tries
  `raise`; if not loaded or expired, removes. Server thread only.

---

## 7. What the 1.7.10 port needs, and differences of 1.7.10

- **Energy**: 1.7.10 has no NeoForge energy capability. RF/FE is `cofh.api.energy.IEnergyReceiver`
  on the tile (method `receiveEnergy(ForgeDirection from, int maxReceive, boolean simulate)`,
  `getEnergyStored`, `getMaxEnergyStored`, `canConnectEnergy`), 1:1 FE = RF; the controller's
  `Buffer` is a `ControllerEnergy` state. An Energy Storage tile exposes
  `IEnergyStorage` (CoFH) or `IEnergyReceiver`/`IEnergyProvider`; Storage Connector energy
  access is a later extension. Optional GregTech EU is **only a note**: GT EU is a different
  unit/voltage/amperage system (GT5U `IEnergyConnected`), converting 1 EU = 4 RF or similar is
  not in the original and must not be silently mixed; if added, it needs a real converter with
  voltage/amperage rules and explosion safety (report #193 rules 12).
- **No capability auto-discovery**: do not scan every tile with `IEnergyReceiver`/`receive` as a
  battery; only storage explicitly chosen by the player (storage connector facing an energy
  storage or a node marked battery) may be drained; a machine with a small internal buffer is
  never a battery by default. The player sets "feed always / never / decide" per block and per
  block type, with the reason shown. Linked blocks stay fed steadily. This follows report #193
  (see `notas-maquinas.md` rules 8–12 in the task scratchpad).
- **World pieces**: in this port the controller is a full block (2.0 hardness / 6.0 resistance,
  metal sound), metadata `active` (0/1) instead of a block state, icons from
  `calculator_controller(.active)`, `_top(.active)`, `_bottom`; ticker every tick + bill every
  20 ticks; server-only logic. A `ControllerEnergy` engine is kept free of
  `net.minecraft.world` so it can be tested with invented `EnergyEndpoint`s.
- **Upgrade engine**: `UpgradePlan` is the pure preview/precomputed plan (candidates → groups,
  selection/priority, steps, needed/stored/craftable/missing, chosen keys); `UpgradeRun` is the
  running state machine (order missing, wait, take one stone, try one block, check, NBT save,
  stop, limited per call) over narrow `UpgradeWorld`, `ItemStorage`, `Autocrafting` interfaces.
  The live block entity adapts `NetworkView`/`NetworkScanner`/`ConnectorRef`/`StorageLogic` to
  those interfaces and uses `SccPort` registration only through `controller-join.md` (the
  reviewer adds the lines to `SccPort`, lang, recipes; this branch does not touch them).

---

## 8. Port plan for the engine package (`io.github.miguelsilvaporto.sccport.controller`)

1. `ControllerTier` (ids/order/colours matching `SccTier`), `UpgradeGroup` (ids/order matching
   `NetworkUpgrade.Group`), `UpgradeSite` (key, group, from tier, distance, block id/name, side),
   `UpgradeSelection` (ordered groups, off groups, excluded single block keys, only-block keys;
   `isEverything()` true only when every group is included, not off, no exclusions and no
   only-list restriction).
2. `UpgradePlan.plan(sites, target, selection, storage, crafting)`: immutable; computes each
   step row `(step tier, stone key, needed, stored, craftable, missing)` for all selected
   sites, then `max`, `allot`, `choose` (fewer steps first, nearest within group), returns
   `chosen` set, `upgradeable`/`wanted` counts and `everything` flag. Pure: no storage
   extraction, no order call; nothing starts before `UpgradeRun.start(plan)` is called by the
   confirmation action.
3. `UpgradeRun.start(plan, world, storage, crafting)`: state machine saved/loaded as NBT:
   pending chosen sites (with from/tier/group/distance/key), target, counters, skipped, tries
   per stone, ordered state, wait counters, result. `tick()` does bounded work: up to
   `SWAPS_PER_TICK = 4` swaps and a bounded number of site probes per call so 10,000 blocks
   cannot stall a tick; validates site live (missing/unloaded/already-at-target → no stone,
   mark skipped/done), extracts one stone, calls `world.tryUpgrade(site, to)`; only CHANGED
   consumes the stone; any other outcome gives it back; records upgraded key so it is never
   attempted twice; ordering uses `Autocrafting.plan`/`order`/`state` when storage is short,
   waiting between attempts (max 2 tries per stone) and finishing `DONE`/`NOCRAFT`/`NOPLANNER`/
   `FAILED`; `stop()` clears the run at once (stones already swapped stay; no held item between
   ticks). NBT stores chosen keys, target, counters, skipped/done, tries/waits/result so a
   restart continues.
4. `ControllerEnergy`: buffer `stored`/`capacity`/`transfer`, `receiveEnergy` (1:1 RF, clamped
   by transfer), `consume`, `spare`, bills every 20 ticks from `costPerTick` of listed
   consumers with `powerFactor`; supply only from explicit `EnergyEndpoint`s marked
   `BATTERY`/player-chosen (never from machines); `online` after 3 missed bills; disabled by
   `power=false` (free/online). `ControllerConfig` holds defaults (`power=true`,
   `requireController=true`, capacity 4,000,000, transfer 100,000, factor 100) and applies
   command/config strings; `ControllerCommandLogic` handles `/scc power [on|off]`,
   `/scc powerFactor <n>`, etc. with operator permission (level 2 in original; command
   required permission 2 for the port or explicit op check). Per-block/per-type feed policy
   (`EnergyPolicy`: FOLLOW/ALWAYS/NEVER) implements report #193 rules without auto-draining
   machines.
5. `ControllerElection`: deterministic ordering by dimension id then position (`asLong`), first
   leads, others rest (report `leadAt`), leader removed → next; buffers of rest can still be
   supply in `ControllerEnergy` as original `spareEnergy`/`acceptFromNetwork`; only leader
   bills and runs rules.
6. World pieces (as far as time allows): `BlockCalculatorController` + `TileEntityCalculatorController`
   (network node via `NetworkBlocks`, tick/bill/upgrade world adapter, save/load NBT, RF
   receive method; metadata active) + `GuiCalculatorController` (title, status/draw/energy
   bar, Blocks tab list, Power tab summary, five tabs or at least Blocks/Power + upgrade dialog
   `GuiUpgradeConfirm` with tier buttons, confirm rows, Start/Stop, priority list) in the
   original 1.7.3 colours/layout (`SccGui`), using controller textures copied with credit.
   Registration lines (block/item/tile/recipe/GUI/command), lang keys and recipes go to
   `docs/research/controller-join.md` for the reviewer; `SccPort`, `lang` files and package
   `tier` are not modified here.

---

## 9. Files and licence credit

Copied/adapted from SCC 1.7.3 (MIT, XxRonaldxX) in this branch: see
`licenses/SuperCoolCalculator-1.7.3-LICENSE.txt` for the list; textures
`calculator_controller*.png` (+ mcmeta), block models, and code adapted from
`CalculatorControllerBlockEntity`, `CalculatorControllerBlock`, `CalculatorControllerScreen`,
`UpgradeConfirmPanel`, `UpgradePriorityPanel`, `ControllerPowerPanel`, `NetworkUpgrade`,
`UpgradeResult`, `UpgradeEffect`, `SccPower`, `PowerLedger` — all listed in that file.
