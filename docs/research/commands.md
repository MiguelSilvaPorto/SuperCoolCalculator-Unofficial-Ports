# Super Cool Calculator 1.7.3 — commands and settings

This document describes every command and every server setting of **Super Cool Calculator 1.7.3**
(MIT, XxRonaldxX), as found by reading the decompiled source in `fonte-1.7.3/de/scc/calculator/`.
Nothing was changed and no game or build was run.

Source citations use the form `File.method()`; for example `SccCommands.onRegister()` means
`network/SccCommands.java`, method `onRegister`. Files are relative to
`fonte-1.7.3/de/scc/calculator/` unless another path is shown. Facts about 1.7.10 are suggestions
and are marked as such; guesses are marked **GUESS**.

## 0. Short overview

- Every command of the mod is a **server command**. All registrations use NeoForge
  `RegisterCommandsEvent`; there is no `RegisterClientCommandsEvent` anywhere in the source.
  The root command is `/scc`.
- Five classes add children to `/scc`:
  `SccCommands.onRegister()` (`power`, `list`, `reloadconfig`, `profile`, `doctor`, `selftest`,
  `unstick`, `drain`, `orbitvisuals`, `trust`, `untrust`, `rights`, `guide` and all settings),
  `SccOrderCommand.register()` (`order`), `SccHelp.register()` (`help`),
  `BalanceLoader.onRegisterCommands()` (`balance`), `Meteors.onCommands()` (`meteor`),
  `MeteorShowers.onRegister()` (`sky shower`, `sky shower jump`) and
  `SkyEvents.onRegister()` (`sky`, `sky conjunction`).
  `SccServerConfig.settings()` drives one command literal per setting (190 settings).
- The admin predicate is `CommandSourceStack.hasPermission(2)`
  (`SccCommands.onRegister`, field `ADMIN`), the same level the help text calls
  “permission level 2, like `/gamerule`” (`scc.help.perm.op` in `en_US.json`).
- Server configuration is `config/scc-server.json` (`SccServerConfig.file()`). Client
  configuration is the separate `config/scc-client.json` (`SccConfig.file()`).
- Balance data packs live in `data/scc/scc_balance/<category>/<name>.json`
  (`SccBalance.FOLDER`, `BalanceLoader.Listener.apply()`).

---

## 1. All commands

### 1.1 Command table

`Perm` is the Brigadier gate (`all` = no `requires`, i.e. permission level 0; `OP` = level 2).
Some commands without a gate add their own checks (player only, owner, wireless terminal, …);
those checks are described in “What it really does”. “Keep” says what survives a restart and
where it is stored. Every row names its source.

| Syntax (arguments, allowed values, default) | Perm | Side | What it really does | Scope | Keep (file) | Example |
|---|---|---|---|---|---|---|
| `/scc power` / `/scc power on` / `/scc power off` — no arg shows; `on`/`off`; default `on` | OP | Server | Sets the `power` setting to 1/0 through `SccCommands.set()`; saves config, calls `SccServerConfig.changed()`, sends `ServerConfigPayload` to all players and clears `NetworkCache`. Off makes networks online without FE (controller/`requireController` rules still apply) and makes machines skip their power checks (§2). The same command also exists from the generic setting loop. Source: `SccCommands.onRegister()`, `SccCommands.show()/set()`, `NetworkScanner.checkPower()`, `CalculatorControllerBlockEntity.bill()`. | Whole server | Yes — `config/scc-server.json` (`SccServerConfig.power`, `SccServerConfig.save()`) | `/scc power off` |
| `/scc <setting>` / `/scc <setting> on` / `/scc <setting> off` / `/scc <setting> <value>` — setting is one of the 190 names in §3; on/off only for boolean settings; numeric value must be inside the setting’s min..max; no arg shows current value | OP | Server | The loop over `SccServerConfig.settings()` registers one literal per setting (`Commands.literal(var4.name())`). `set()` writes the value through `Setting.write()`, clamps via `SccServerConfig.save()`, calls `changed()`, sends the config to all players and calls `NetworkCache.invalidate()`; the message is broadcast to operators (`sendSuccess(..., true)`). The literal is registered with the exact camelCase `Setting.name()`; lookup in `find()` is case-insensitive but Brigadier literals are matched as registered (not tested in-game; **GUESS** that lowercase spelling fails to match). Source: `SccCommands.onRegister()/find()/set()`, `SccServerConfig.settings()/save()/changed()`. | Whole server | Yes — `config/scc-server.json` | `/scc powerFactor 50`, `/scc meteorChance 25`, `/scc calcEnergyPerTickBasic 5000` |
| `/scc list` | OP | Server | Builds lines of every setting (`name = value`, help text) from `SccServerConfig.settings()`; a player gets a `DoctorPayload` window (`SccDoctor.show()`), console gets chat lines. Read-only. Source: `SccCommands.list()/toWindow()`. | Whole server (shows global config) | No change | `/scc list` |
| `/scc reloadconfig` | OP | Server | Calls `SccServerConfig.load()` (reads `config/scc-server.json`, clamps, saves, calls `changed()`), sends `ServerConfigPayload.sendToAll()`, calls `NetworkCache.invalidate()`, broadcasts success. Does **not** reload balance data packs (`BalanceLoader.onAddReloadListeners()` uses the resource reload listener, not this command). Source: `SccCommands.reloadConfig()`, `SccServerConfig.load()`, `BalanceLoader.onAddReloadListeners()`. | Whole server | Yes — file re-read and rewritten immediately | `/scc reloadconfig` |
| `/scc profile` / `/scc profile on` / `/scc profile off` / `/scc profile reset` — no arg reports only when the profiler is on | OP | Server | `on`/`off` call `SccProfiler.setOn(boolean)` (which also resets marks); `reset` calls `SccProfiler.reset()`. No arg prints `SccProfiler.report()` to chat and `logs/scc.log` (or a window if the source is a player); when off it says the profiler is not running. JVM-wide, in memory. Source: `SccCommands.onRegister()/profile()/profileSet()`, `SccProfiler.setOn()/reset()/report()`. | Whole server (JVM) | No — static in memory, off after restart | `/scc profile on` |
| `/scc doctor` — player only | OP | Server | Requires a player (`scc.cmd.needplayer`). Finds the nearest block that is a `NetworkNode` within a 12-block cube around the player (`nearestNode()`), scans it with `NetworkScanner.scan()`, builds `NetworkReport.build()` (diagnosis summary, online/offline, machine counts, unknown machines) and sends it to `logs/scc.log` and to the player as a `DoctorPayload` window. Read-only otherwise. Source: `SccCommands.doctor()/nearestNode()`, `NetworkReport.build()`, `Diagnosis.ofNetwork()`. | Nearest network of the player | Report only (written to `logs/scc.log`) | `/scc doctor` |
| `/scc selftest` — player only | OP | Server | Requires a player. Finds a clear 7×7×7 air volume at y+3..y+23 above the player (`findRoom()`/`clear()`), places every registered SCC block at one test position (`testBlocks()`), builds a small test network with controller, cables, storage connector, chest and terminal (`testNetwork()`), tests 7 cobblestone insert/count/extract in that test network, then restores the recorded block states in a `finally` (`restore()`). Failures are logged to `logs/scc.log`, only failures and a total appear in chat. World is edited temporarily. Source: `SccCommands.selftest()`, `SccSelfTest.run()/testBlocks()/testNetwork()/restore()/findRoom()`. | One location above the player | No intended state; blocks restored (caveats in §4) | `/scc selftest` |
| `/scc unstick` — player only | OP | Server | Requires a player. Finds nearest network node within 12 blocks, scans it, then calls `clearStepFilter()` on every `ProcessingCalculatorBlockEntity` in `NetworkView.processors()` (the list is empty while the network is offline). `clearStepFilter()` resets `reservedBy`, `reserveTicks`, `jobFilterTicks`, `stallTicks`, `awaitingResult`, `awaitTicks`, `expectedUnits`, `gotUnits`. Logs a warning and sends the count in chat. Does not move items itself. Source: `SccCommands.unstick()/nearestNode()`, `NetworkView.processors()`, `ProcessingCalculatorBlockEntity.clearStepFilter()`. | Nearest network | Yes — the changed machine fields are saved in the block entity NBT (`ProcessingCalculatorBlockEntity.saveAdditional()`) | `/scc unstick` |
| `/scc drain [chunks]` — `chunks` integer 1..32, default 8 | OP | Server | Takes the source position and level, converts it to a chunk coordinate and loops the square chunk radius `chunks` around it. For every chunk where `ServerLevel.hasChunk()` is true it counts the chunk and walks all block entities; for each `NetworkBlockEntity` whose block state is waterlogged (`Waterlog.wet()`) it replaces the block with `Waterlog.dry(state)` using `setBlock(..., 3)`. Reports drained count and searched chunk count; broadcasts to operators (`sendSuccess(..., true)`). Source: `SccCommands.drain()`, `Waterlog.wet()/dry()`. | One dimension, square chunk radius around the command position | Yes — block states in world chunk data | `/scc drain 4` |
| `/scc orbitvisuals` / `/scc orbitvisuals status` / `/scc orbitvisuals on` / `/scc orbitvisuals off` — default is current status | OP | Server | Without argument or with `status` shows `orbitVisualsEnabled`. `on`/`off` writes the field directly, saves config, calls `changed()`, sends `ServerConfigPayload` to all players and broadcasts to operators. Visual only; the orbit formation still works (help text and `OrbitLook`). Source: `SccCommands.orbitVisuals()`, `SccServerConfig.orbitVisualsEnabled`. | Whole server | Yes — `config/scc-server.json` (`orbitVisualsEnabled`) | `/scc orbitvisuals off` |
| `/scc trust <player> [rights]` — `player` = online player (`EntityArgument.player()`); `rights` optional string | all (no `requires`); actual check: OP 2 or controller owner | Server | Requires a nearby controller: `controllerNear()` finds nearest `NetworkNode` within 12 blocks, scans, takes the first controller; if none, fails `scc.msg.security.nocontroller`. `mayManage()` allows OP 2, or a player who is owner (or controller has no owner). `SccSecurity.parse()` splits on `[,;+ ]`, recognizes `take`=1, `put`=2, `order`=4, `build`=8; blank or no recognized right returns 15 (all). Stores UUID, name and bits in controller (`CalculatorControllerBlockEntity.trust()`). Works whether `security` is on or off; rights are only enforced while `security=true`. Source: `SccCommands.trust()/controllerNear()/mayManage()`, `SccSecurity.parse()/show()/may()/check()`, `CalculatorControllerBlockEntity.trust()/saveAdditional()`. | One network (its controller) | Yes — controller block entity NBT (`owner`, `ownerName`, `trusted` list) in world save | `/scc trust Steve take,order` |
| `/scc untrust <player>` — `player` = online player | all (no `requires`); OP 2 or controller owner | Server | Same `controllerNear()`/`mayManage()` checks. Removes the player’s UUID and name from the controller rights (`untrust()`); does not remove team rights (`trustedTeams`). Source: `SccCommands.untrust()`, `CalculatorControllerBlockEntity.untrust()`, `saveAdditional()`. | One network | Yes — controller block entity NBT | `/scc untrust Steve` |
| `/scc rights` | all (no `requires`); OP 2 or controller owner | Server | Same controller lookup. Shows owner name (or `?`) and the controller’s `trustList()` (player entries plus `[team]` entries) with `SccSecurity.show()`; read-only. Source: `SccCommands.rightsList()`, `CalculatorControllerBlockEntity.ownerName()/trustList()`. | One network | No change | `/scc rights` |
| `/scc guide [chapter] [head]` — `chapter` and `head` are single words (`StringArgumentType.word()`); default empty | all | Server, opens client screen | Requires a player (console fails with literal “Only players can open the SCC Manual.”). Sends `GuideOpenPayload(chapter, head)` truncated to 64 characters; client `GuideOpener.open()` opens `GuideScreen` and `GuideScreen.at()` selects a chapter whose id equals `chapter` and scrolls to a heading whose key ends with `.head`. Unknown chapter leaves the current/default chapter. Source: `SccCommands.guide()`, `GuideOpenPayload.handle()`, `GuideOpener.open()`, `GuideScreen.at()`. | One player | No change | `/scc guide quarry` |
| `/scc help` / `/scc help <command>` / `/scc help settings` / `/scc help settings <page>` — `command` single word; `page` integer ≥1, default 1 | `help`, `help <command>`: all; `help settings`: OP | Server | Lists the visible topics (`SccHelp.TOPICS`, 22 entries) with syntax, description, click-to-fill and click-to-open help; `help <command>` shows syntax, description, example, who may use it, or setting details for an operator. `help settings` shows settings 8 per page (`(190+7)/8 = 24` pages) with current value, default (built via Gson from `{}`), range/on-off and meaning; page is clamped to 1..page count. Suggestions for `<command>` are topic ids visible to the caller plus setting names for operators. Read-only. Source: `SccHelp.register()/overview()/detail()/settings()/settingLines()/defaultShow()/suggestions()/fill()`. | One player/source | No change | `/scc help order`, `/scc help settings 2` |
| `/scc order <item> [amount]` — `item` = item resource location; `amount` integer 1..1,000,000, default 1 | all (no `requires`); actual checks below | Server (planning happens on the player’s client) | Requires a player (`scc.cmd.needplayer`), a registered non-air item, a linked Wireless Terminal (crafting or regular) in hand/inventory/Curios (`WirelessAccess.findAny()`), its antenna loaded and in range (`WirelessAccess.antenna()` loads the chunk; `inRange()`), security right `ORDER` (`SccSecurity.check()`), and an online network (`scc.cmd.order.offline`). Calls `FuelOrders.request(..., row -11)` which sends `PlanRequestPayload` to the player; client `RequesterPlanner` replies with `RequesterPlanPayload`; server validates the pending request with `FuelOrders.askedIn()/claim()` and calls `SccOrderCommand.planned()`. On a non-gap plan it starts a `CraftJob` through `TerminalBlockEntity.startJobTracked()`, verifies missing ingredients against the network, records recent order and sends “Order started” with ETA; otherwise reports missing/norecipe/job full. Suggestions: stock items first, then all registered items except air. Pending planner entry lives 60 s in memory; started job is saved in the terminal NBT. Source: `SccOrderCommand.register()/suggest()/order()/planned()`, `FuelOrders.request()/askedIn()/claim()`, `RequesterPlanPayload.handle()`, `RequesterPlanner.handle()`, `TerminalBlockEntity.accept()/startJobTracked()`, `SccSecurity.check()`. | One player, applied to the network linked by that player’s wireless terminal | Pending plan: no (static `OPEN` map, 60 s TTL, `SccOrderCommand.OPEN`). Started job: yes — terminal block entity NBT (`CraftJob.save()/load()`) | `/scc order minecraft:iron_ingot 64` |
| `/scc sky` | all | Server | Reads `overworld.getDayTime()`. If `conjunctions` is off, replies `scc.msg.conjunction.off` and returns 0. Otherwise lists active conjunctions (label + remaining time) and the next conjunction (label + time to start). Read-only. Source: `SkyEvents.onRegister()/report()`, `Conjunctions.enabled()/active()/next()`. | Whole server clock, reply to source | No change | `/scc sky` |
| `/scc sky conjunction` | OP | Server | If `conjunctions` is off, fails `scc.msg.conjunction.off`. Gets `Conjunctions.next(overworld.getDayTime())` and calls `setDayTime(event.peak())` on **every** `ServerLevel`; broadcasts `scc.msg.conjunction.jumped` to operators. Source: `SkyEvents.onRegister()/jump()`, `Conjunctions.next()`. | Whole server (all dimensions) | Yes — level day time in world data | `/scc sky conjunction` |
| `/scc sky shower` | all | Server | Enabled only when `meteors && meteorShowers` (`MeteorShowers.enabled()`); otherwise replies off and returns 0. If shower is active now replies `scc.msg.meteor_shower.now`; otherwise computes next shower day and reports the time to `day*24000 + 13000`. Read-only. Source: `MeteorShowers.onRegister()/report()/enabled()/active()/nextShowerDay()`. | Whole server clock, reply to source | No change | `/scc sky shower` |
| `/scc sky shower jump` | OP | Server | If `MeteorShowers.enabled()` is false, fails `scc.msg.meteor_shower.off`. Otherwise takes `nextShowerDay(overworld.getDayTime())` and sets every level’s day time to `max(now, day*24000 + 12000 - 200)` (just before sunset of the shower night); broadcasts to operators. Source: `MeteorShowers.onRegister()/jump()/nextShowerDay()`. | Whole server (all dimensions) | Yes — level day time in world data | `/scc sky shower jump` |
| `/scc meteor [x y z]` — optional `target` block position (`BlockPosArgument.blockPos()`, accepts relative coordinates; must be loaded) | OP | Server | Without target only a player can run it (console gets “Give a target position…”); the player becomes the source point. Launches a meteor with radius 2–3: with a target uses `groundAt()` and checks `Crater.fits()`; without target tries 16 random spots 24–48 blocks around the player checking `Crater.fits()`, `farFromPlayers()` and `allowed()`. At arrival checks loaded, `Crater.fits()`, `allowed()`, then either a `SkyHarvester` catches it (requires ready & 10,000 FE when power is on, `Meteors.ready()/pay()`) or `Crater.dig()` creates a crater; otherwise fizzles. Broadcasts “Meteor launched - …” to operators. Manual command does **not** check the `meteors` setting (`Meteors.command()`/`launch()`). Source: `Meteors.onCommands()/command()/launch()/arrive()/allowed()/catcher()/deliver()`, `Crater.fits()/dig()`. | One dimension (source level), around player or at target | Crater block changes in world chunk data; meteor entity is transient | `/scc meteor ~ ~ ~20` |
| `/scc balance` | OP | Server | Prints every line of `SccBalance.get().describe()`: tier values (with `[server config]` when overridden by `scc-server.json`), lens values, sky objects, star classes and orbital values. Read-only; data-pack balance is loaded by resource reload (`BalanceLoader`), not by this command. Source: `BalanceLoader.onRegisterCommands()`, `SccBalance.describe()`, `SccBalance.withConfig()`. | Whole server (global current balance) | No change | `/scc balance` |

### 1.2 Notes about the command tree

- Running `/scc` alone has no `.executes` handler in any registration; Brigadier can only show
  an incomplete-command error (not verified in game; **GUESS** about the exact vanilla message).
- `on`/`off` are separate literal branches for `power`, `profile`, settings and `orbitvisuals`;
  `help` also has a literal `settings`; `sky` is created by two classes (`SkyEvents.onRegister`
  adds `sky` + `conjunction`, `MeteorShowers.onRegister` adds `sky` + `shower`) and both add
  children under the root `scc`. The source clearly expects all children to coexist; how
  Brigadier treats the duplicate root registration was not tested in-game (**GUESS**: all five
  handlers are registered before commands are used and the children remain reachable). Source:
  the five `RegisterCommandsEvent` methods.
- `SccOrderCommand.register()` and `SccHelp.register()` are called from `SccCommands.onRegister()`
  with the same `/scc` builder; the other four classes call
  `event.getDispatcher().register(...)` with their own `/scc` root (see the previous bullet).
  Source: `SccCommands.onRegister()`, `Meteors.onCommands()`, `MeteorShowers.onRegister()`,
  `SkyEvents.onRegister()`, `BalanceLoader.onRegisterCommands()`.
- All narrative text in the command table is from the helpers named; the permission labels come
  from the `requires(...)` calls listed in “Literal audit” at the end.

---

## 2. Energy (FE)

### 2.1 How the network energy model works

1. **Where FE lives.** Storage connectors can hold FE (`NetworkView.energyStored()/energyCapacity()`
   sum over `StorageConnectorBlockEntity`; `NetworkView.drawSupply()/giveEnergy()` move it).
   Each `CalculatorControllerBlockEntity` has its own FE buffer (`Buffer extends EnergyStorage`,
   `newBuffer()` uses `controllerCapacity` as capacity and `controllerTransfer` as max receive;
   `Buffer` has max extract 0 and is filled by external FE capabilities or from network storage).
   Source: `CalculatorControllerBlockEntity.Buffer/newBuffer()`, `NetworkView.energyStored()/drawSupply()/giveEnergy()`.
2. **Who sets the bill.** Every 20 ticks `CalculatorControllerBlockEntity.serverTick()` calls
   `bill()`. On the first bill (or when the cached view or `powerFactor` changes) `recount()`
   sums `SccPower.costOf(blockEntity)` over every site of the network into `groupCost` (by power
   group) and `fullRate`/`ratePerTick`. `ratePerTick` is the sum of groups not currently shed
   (`PowerLedger.isShed`); the controller then charges for one second:
   `carry += ratePerTick * 20`, `need = carry / 100` (integer division), and
   `carry -= charged * 100`. Source: `CalculatorControllerBlockEntity.serverTick()/bill()/recount()`,
   `PowerLedger`.
3. **Units.** `SccPower.rawCost(BlockEntity)` returns **hundredths of FE per tick**:
   `SccPower.costOf()` multiplies by `powerFactor / 100` and the result is fed as hundredths
   (`distBaseCost` help: “in 1/100 FE per tick (400 = 4 FE/t)”; `SccPower.format()` divides by
   100). `SccPower.toFe()` rounds hundredths up to whole FE. Source: `SccPower.rawCost()/costOf()/toFe()/format()`,
   `SccServerConfig.settings()` (`distBaseCost` help).
4. **Raw cost table** (`SccPower.rawCost()`, `SccPower.scale()`):
   - controller 0; cable/cable bus 10; storage connector 50; calculator/storage monitors and
     redstone emitter 50; item collector, requester, logic calculator 100; terminal 100;
     crafting terminal 150; just gooey / just transformation / chisel calculator 150;
     network antenna 200 + reach cost; wireless transmitter 200 + reach cost; wireless receiver
     200; breaking calculator `scale(200, tier)`; great crafter `scale(200, tier) * (complete ? units : 1)`;
     calculation crafter `scale(200, tier)`; transfer calculator `scale(100, tier)`;
     processing calculator `scale(150 if modules != 0 else 100, tier)`; job accelerator 500;
     wormhole gate 300; sky harvester 0 in photon mode else 200; star forge 0; stellar distributor
     `powerCost()`; any other `NetworkNode` 50; everything else 0.
   - `scale(base, tier)` multiplies by 1 (Basic), 1.5 (RedDwarf), 2 (YellowStar), 3 (BlueGiant),
     4 (NeutronStar), 6 (Singularity), integer arithmetic `base * n / 2` etc.
   - `reachCost(upgrades, infinite, dimensional)`: dimensional 9600; else infinite 4000; else
     `max(0, upgrades) * 400` (again hundredths of FE/t). Source: `SccPower.rawCost()/reachCost()/scale()`.
5. **Buffer limits and online state.** `newBuffer()` uses `controllerCapacity` and
   `controllerTransfer`. `bill()` recreates the buffer when `controllerCapacity` changes,
   preserving `min(stored, newCapacity)` — any FE above the new capacity is discarded
   (`Buffer` constructor `Math.min(var4, var2)`). `controllerTransfer` is used both as the
   `EnergyStorage` maxReceive when a buffer is created (`newBuffer()`) and live as
   `controllerTransfer * 20` in `refillFromStorages()`; existing buffers keep their old
   `maxReceive` until recreated (capacity change, world load, new controller). When a bill
   fails to collect the required FE three times in a row (`misses >= 3`), `online` becomes false;
   a successful bill resets misses to 0. `online()` also returns true whenever `power` is off.
   Source: `CalculatorControllerBlockEntity.newBuffer()/Buffer/bill()/refillFromStorages()/online()`.
6. **Network online check.** `NetworkScanner.checkPower(NetworkView)`:
   - if `requireController && controllers().isEmpty()` → offline `nocontroller`;
   - else if `!power` → offline `""` (online);
   - else if any controller’s `online()` is true → online;
   - else offline `controllers().isEmpty() ? "nocontroller" : "nopower"`.
   When offline, `NetworkView.ifOnline()` makes `storages()`, `crafters()`, `processors()` and
   `terminals()` return empty lists. Source: `NetworkScanner.checkPower()`, `NetworkView.ifOnline()`.

### 2.2 Commands and settings that switch energy off, raise it, or lower it

All of these are ordinary settings changed by `/scc <setting> ...` (or by editing
`config/scc-server.json` and `/scc reloadconfig`); every row cites the formula and application.

| Setting / command | Default / range | Exact formula and where applied |
|---|---|---|
| `power` (`/scc power`, `/scc power on` or `off`) | true; 0–1 | Master switch (`SccServerConfig.power`). `NetworkScanner.checkPower()` makes every network online when false (subject to `requireController`, see §3); `CalculatorControllerBlockEntity.bill()` sets `online = true`, resets misses/carry and charges 0; `Controller` `online()` returns true when off. Machines that check the flag skip their FE need: `Meteors.ready()/pay()` return true; `GravityLift.pay()` returns true (also in creative); `StarQuarryBlockEntity.pay()` returns true; `LensItem.energyPerTickScaled()` returns 0; `StarForgeBlockEntity.begin()` sets `energyNeeded=0` and `tickCharge()` sets `energyHave=energyNeeded`; `StellarCradleBlockEntity.tickIgnite()/tickSupernova()` set have=need; `WormholeTravel.cost()` returns 0; `Ae2Bridge.extractAEPower()` returns input unchanged; `WormholeTravel`, `StarForge`, `SkyHarvester`, `Meteors`, `StellarCradle`, `StarQuarry`, `GravityLift` all consult it. Source: `SccServerConfig.settings()`, `NetworkScanner.checkPower()`, `CalculatorControllerBlockEntity.bill()/online()`, `Meteors.java`, `GravityLift.java`, `StarQuarryBlockEntity.pay()`, `LensItem.energyPerTickScaled()`, `StarForgeBlockEntity.begin()/tickCharge()`, `StellarCradleBlockEntity.java`, `WormholeTravel.cost()`, `Ae2Bridge.extractAEPower()`. |
| `powerFactor` | 100; 0–10000 | Percentage multiplier on network upkeep and wormhole costs. `SccPower.costOf()`: if `rawCost <= 0` → 0, else `max(0, min(2147483647, rawCost * powerFactor / 100))` (integer division, hundredths of FE/t). `WormholeTravel.cost()`: if power off → 0, else `max(0, baseOrDimensionCost * powerFactor / 100)`. `FactoryLog.costOf()`: `rawCost * powerFactor / 100`, or 0 if power off. It is **not** applied to SkyHarvester, StarForge, StellarCradle, StarQuarry, GravityLift, Meteors, AE2 or Processing/Transfer calculator tier budgets (those use their own settings). `bill()` detects a changed `powerFactor`, calls `recount()` and uses the new cost on the next bill. 0 = free; 100 = normal; 10000 = 100× cost. Source: `SccPower.costOf()`, `WormholeTravel.cost()`, `FactoryLog.costOf()` (line ~424), `CalculatorControllerBlockEntity.bill()`. |
| `requireController` | true; 0–1 | Only in `NetworkScanner.checkPower()`. With `power` **on**, a network without a controller is still offline `nocontroller` even if this is false (the final branch sets `offline(controllers().isEmpty() ? "nocontroller" : "nopower")`). With `power` **off** and no controller, setting this false makes the network online; with a controller present it was already online when power is off. Source: `NetworkScanner.checkPower()`. |
| `controllerCapacity` | 4,000,000 FE; 1000–100,000,000 | Buffer size passed to `EnergyStorage` for each controller (`newBuffer()`). Changing it while running makes `bill()` replace the buffer, keeping `min(oldStored, newCapacity)`; FE above the new capacity is lost. Source: `SccServerConfig.settings()`, `CalculatorControllerBlockEntity.newBuffer()/bill()/Buffer`. |
| `controllerTransfer` | 100,000 FE/t; 1–10,000,000 | Max FE received into a controller buffer per tick (`EnergyStorage` maxReceive in `newBuffer()`), and `refillFromStorages()` may pull `controllerTransfer * 20` per bill from network storage. Existing buffers only get the new maxReceive when recreated (capacity change, load, new controller); the `controllerTransfer * 20` network refill uses the live setting. Source: `CalculatorControllerBlockEntity.newBuffer()/refillFromStorages()/bill()`. |
| `calcEnergyPerTick<Tier>` (6 settings) | All -1; -1..9,007,199,254,740,991 | `-1` means use the data-pack `scc_balance/tier/<tier>.json` `energy_per_tick`; `0` means unlimited; a positive value sets `SccTier.energyRate` (via `SccBalance.withConfig()` → `TierValues.energyRate()` returns `Long.MAX_VALUE` for `<= 0`; `SccTier.balance()` stores `max(1, value)`). Used by `ProcessingCalculatorBlockEntity.tickEnergyFuel()` to fuel an adjacent FE machine: `rate = max(1, min(Integer.MAX_VALUE, energyRate / max(1, 20 / max(1, intervalTicks))))` FE per operation where `intervalTicks` is the calculator’s current step interval; and by `TransferCalculatorBlockEntity.moveEnergy()/serverTick()` as the per-operation FE transfer budget (`inletBudget = energyRate`). It does **not** change `SccPower.costOf()` network upkeep. Source: `SccServerConfig.settings()/clamp()`, `SccBalance.withConfig()/TierValues.energyRate()`, `SccTier.balance()`, `ProcessingCalculatorBlockEntity.tickFuel()/tickEnergyFuel()`, `TransferCalculatorBlockEntity.moveEnergy()/serverTick()`. |
| `forgeEnergy` | 100; 0–10000 | Star Forge energy cost percent. `StarForgeBlockEntity.begin()`: `energyNeeded = power ? recipe.energy() * forgeEnergy / 100 * sets * energyPercent() / 100 : 0`; `tickCharge()` draws up to `250000 * pylonCount * chargePercent() / 100` per tick from the network’s `forge` group via `SccPowerGrid.drawPower()`. `energyPercent()` = `max(50, 100 + 12*overclock - 7*regulator)`; `chargePercent()` = `100 + 50*overclock`. 0 = free. `energyNeeded` is fixed at `begin()`, so changing `forgeEnergy` mid-charge takes effect on the next forge (unless `power` is toggled off, which completes it). Source: `StarForgeBlockEntity.begin()/tickCharge()/energyPercent()/chargePercent()`. |
| `harvestEnergy` | 100; 0–10000 | Sky Harvester power cost percent. `LensItem.energyPerTickScaled()` returns `power ? lens.energyPerTick() * harvestEnergy / 100 : 0` (integer division). In `SkyHarvesterBlockEntity` every 20-tick cycle: `rate = round(energyPerTickScaled * energyFactor())`, then if harvesting without sky and `skyHarvesterNoSky` allows it: `rate = rate * skyHarvesterNoSkyCost / 100`; draws `rate * 20` FE from the `harvesters` group (simulate then consume); if not enough, status `lowpower` and no harvesting. `energyFactor()` = 1 for normal harvester, `max(1, matterFactor * 0.75)` for 3×3/5×5 (`GreatHarvester.energyFactor()`); `matterFactor` is `bigHarvesterMatter/100` or `hugeHarvesterMatter/100`. Source: `LensItem.energyPerTickScaled()`, `SkyHarvesterBlockEntity.tick()` (20-tick branch), `GreatHarvester.matterFactor()/energyFactor()`, `SccServerConfig.settings()`. |
| `skyHarvesterNoSky` / `skyHarvesterNoSkyCost` | false; 0–1 / 200; 100–10000 | `skyHarvesterNoSky` lets a Sky Harvester harvest matter without open sky or in a non-sky world (status `blind`); its cost is multiplied by `skyHarvesterNoSkyCost / 100` (default 200 = double). Photon mode still requires sky. Source: `SkyHarvesterBlockEntity.noSkyAllowed()/tick()`, `SccServerConfig.settings()`. |
| `quarryFe<Tier>` (6 settings) | 800 / 1000 / 1200 / 1500 / 2000 / 2500; 0–10,000,000 | Star Quarry FE per block before hardness and cards. `StarQuarryBlockEntity.stats()` uses `max(0, quarryFe(tier))`; `cost()` = `ceil(fePerBlock * (1 + clamp(destroySpeed, 0, 50)/10) * (100 + cardSurcharge()) / 100)`; `nominalCost()` = `ceil(fePerBlock * (100 + cardSurcharge) / 100)`; `pay()` returns true immediately if `power` is off, otherwise needs internal buffer or draws from network group `machines`; insufficient power sets status `nopower`. 0 = free block breaking (still subject to `power` check if on? cost 0 → `pay` succeeds with 0). Source: `StarQuarryBlockEntity.stats()/cost()/nominalCost()/pay()/refill()/cardSurcharge()`, `SccServerConfig.settings()`. |
| `distRate<Tier>` (6 settings), `distBaseCost`, `distTargetCost` | 2000 / 8000 / 32000 / 128000 / 512000 / 0 FE/t (Singularity 0 = unlimited); 1..2,000,000,000 (Singularity 0..2,000,000,000). `distBaseCost` 400 (4 FE/t), 0–1,000,000; `distTargetCost` 10 (0.1 FE/t), 0–100,000 | Stellar Distributor: `rate()` returns `Long.MAX_VALUE` if `distRate <= 0`, else the value; `tickBudget()` uses that as FE per tick for distribution and charging. `powerCost()` = `min(Integer.MAX_VALUE, distBaseCost + distTargetCost * (targets.size() + sourceCount()))` in **hundredths of FE/t**, entered into the controller upkeep via `SccPower.rawCost()` and therefore scaled by `powerFactor`. It draws FE from network storage via `SccPowerGrid.drawPower(..., "distributor"/"charging", ...)`; `power` off makes network online but it still needs actual FE in storage to distribute/charge. Source: `StellarDistributorBlockEntity.rate()/tickBudget()/powerCost()/run()/feedTick()`, `SccPower.rawCost()`, `SccServerConfig.settings()`. |
| `wormholeBase`, `wormholePerBlock`, `wormholeDimension`, `wormholeRemoteCost` | 1000; 0–100,000,000 / 10; 0–1,000,000 / 50,000; 0–1,000,000,000 / 150%; 0–10,000 | `WormholeTravel.cost(from, to)`: if `power` off return 0; `distance` = rounded Euclidean distance, `-1` if dimensions differ; raw cost = `distance < 0 ? wormholeDimension : wormholeBase + wormholePerBlock * distance`; result `max(0, raw * powerFactor / 100)`. Wormhole Remote uses `WormholeTravel.destinations(..., wormholeRemoteCost)`, multiplying the gate cost by `wormholeRemoteCost / 100` when it is not 100. `WormholeTravel.jump()` spends via `drawPower` from network storage; Remote `openPortal()` checks `spendable()` and draws. Source: `WormholeTravel.cost()/destinations()/jump()`, `WormholeRemote.targets()/openPortal()`, `SccServerConfig.settings()`. |
| `skyHarvesterNoSkyCost` | 200; 100–10000 | See `skyHarvesterNoSky` above. Source as above. |
| Photon mode (`photonOutput`, `photonRange`) — generates FE | `photonOutput` 100; 0–10000; `photonRange` 16; 0–256 | Not a cost: a Sky Harvester in photon mode produces FE. `Photons.rate(lens, dayTime)` = `photonOutput <= 0 ? 0 : lens.photonPerTick() * skyFactor(lens, time) * photonOutput / 100.0`; `skyFactor` averages height/bonus/conjunction factors over reachable sky objects. `Photons.share()` = 1 if `photonRange <= 0`, else `0.5 ^ min(count, 30)` where `count` is nearby active harvesters with a higher rate within `photonRange + reach(self) + reach(other)`. `SkyHarvesterBlockEntity.photonTick()` (every 20 ticks) computes `fe = round(rate * share * 20)` and feeds it into controllers (`acceptFromNetwork`) or network storage (`giveEnergy`), logging a `photons` source. Source: `Photons.rate()/share()`, `SkyHarvesterBlockEntity.photonTick()`. |

### 2.3 Other FE consumers / formulas (not controlled by a dedicated setting)

| Place | Formula / behaviour | Source |
|---|---|---|
| Gravity Lift | Each ride costs `50 + 5 * movedBlocks` FE where `movedBlocks = ceil(abs(destinationY - currentY))`; paid from Gravity Lift buffer first, else from network group `other`; free if `power` off or player is in creative (`instabuild`). Status text uses the same `50 + 5 * max(1, up)`. | `GravityLift.java` (`pay()`, ride creation around line 178; `status()`) |
| Meteor catch | A ready Sky Harvester needs 10,000 FE (test and then consume) from group `harvesters` when `power` is on; free when off. Catch range is 64 + tier ordinal × 64/5 (Basic 64 … Singularity 140). | `Meteors.java` (`ready()`, `pay()`, `catchRange()`, `CATCH_FE`) |
| AE2 provider | `Ae2Bridge.extractAEPower()`: if `power` off or requested power ≤ 0.1 returns input; else requires network online and draws `ceil(min(power * 2, 2.305843E18))` FE via `drawPower`; if enough returns input, if short returns `multiplier.divide(drawn / 2.0)`, and if network offline returns `0.0`. | `Ae2Bridge.extractAEPower()` |
| Stellar Cradle ignition / supernova barrier | `igniteNeed = power ? star.igniteFe * mult : 0`; charges up to `250000 * mult` per tick via `drawPower`; `barrierNeed = power ? blueGiantBarrierFe * mult : 0`; charges up to `max(1, barrierNeed/150)` per tick; `power` off sets have=need each tick. Defaults `blueGiantBarrierFe = 2,000,000` from `SccBalance.blueGiantBarrierFe`, `igniteFe` per star class from `SccBalance`. | `StellarCradleBlockEntity.tickEmpty()/tickIgnite()/startSupernova()/tickSupernova()`, `SccBalance.java` |
| Stellar Distributor losses / targets | `distTargets` limits supplied blocks (1–1024, clamped by `maxTargets()`); `distLossFree`/`distLossStep`/`distLossMax` define same-dimension loss `if dist <= distLossFree: 0 else min(distLossMax, ceil((dist - distLossFree) / max(1, distLossStep)))`; cross-dimension `distDimensionalLoss`; `distInfiniteLoss` for infinite range. | `StellarDistributorBlockEntity.java` (`maxTargets()`, loss helper around lines 400–410), `SccServerConfig.settings()` |
| Transfer Calculator | Transfers up to `tier().energyRate()` FE per operation (`moveEnergy()`, `inletBudget`); `batch()` = max(32, `wormholeCap`) for Singularity, else `32 * tier.parallelJobs`. | `TransferCalculatorBlockEntity.moveEnergy()/serverTick()/batch()` |
| Processing Calculator fuel module | When `supplyModule()` and `fuelEnergy` are true, `tickFuel()` → `tickEnergyFuel()` sends up to `tier().energyRate() / max(1, 20 / max(1, intervalTicks))` FE into the adjacent machine’s `IEnergyStorage`, drawing from network group `machines`. There is no `power` check inside `tickEnergyFuel()` itself (only the network must be online for storages to be visible). | `ProcessingCalculatorBlockEntity.tickFuel()/tickEnergyFuel()` |
| Breaking Calculator / overdrive | Network upkeep by `SccPower.rawCost()` (`scale(200, tier)`); overdrive itself costs Chronon, see §2.4. | `SccPower.rawCost()`, `BreakingCalculatorBlockEntity.overdriveTick()`, `BreakingOverdrive.java` |

### 2.4 Chronon costs (not FE, but the other resource cost)

Chronon is an item (`SccRegistry.CHRONON`) taken from network storage; it is not FE. These
settings raise/lower or disable Chronon costs:

- **Time Dilation** (`ProcessingCalculatorBlockEntity`):
  `stepFactor(dilation) = if dilation > 0 && timeDilationEnabled then max(1, min(dilationStep(min(3, dilation)), max(1, timeDilation))) else 1`.
  `chrononCost(factor)`: `factor < 2` → 0; otherwise starts at `chrononCost2x` and for steps 1..3
  where `factor >= dilationStep(step)` uses the matching `chrononCost2x/4x/8x` (defaults 1/4/16,
  range 0–10000). `payChronon(cost)` extracts `cost` Chronon from the network (`extractFree`),
  credits `count * 20`, and if it cannot pay, the machine does not get the extra dilated ticks
  (starved, retries after 20 ticks). `timeDilation` default 8 range 1–16; `dilationStep1..3`
  defaults 2/4/8 range 2–16; `timeDilationEnabled` default true. Source:
  `ProcessingCalculatorBlockEntity.chrononCost()/stepFactor()/payChronon()/dilate()`,
  `SccServerConfig.settings()`.
- **Chronon Overdrive (Singularity Breaking Calculator)**: `BreakingOverdrive.available()`
  requires `overdrive`, grade Singularity and `overdriveMax > grade.blocksPerSecond()`.
  `rate(grade, step) = base * (overdriveMax / base)^(step / 4.0)` for step 1..4;
  `cost(step) = overdriveCost(step)` Chronon per second (0 free); `rampTicks = overdriveRampSeconds * 20`.
  Defaults: `overdrive=true`, `overdriveMax=128` (1–100000), `overdriveRampSeconds=15` (0–3600),
  `overdriveCost1..4=1/2/4/8` (0–10000). When Chronon runs out, step drops by one and a 20-tick
  grace applies. Source: `BreakingOverdrive.available()/rate()/cost()/rampTicks()`,
  `BreakingCalculatorBlockEntity.overdriveTick()`, `SccServerConfig.settings()`.
- **Chrono Dial**: `chronoSkipCost` (skip day/night), `chronoHoldCost` (hold a fixed time),
  `chronoWeatherCost` (weather change), defaults all 1, range 0–64; used as Chronon amounts in
  `ChronoDialBlockEntity` (`pay()` calls at lines ~236–295). Source: `ChronoDialBlockEntity.java`,
  `SccServerConfig.settings()`.
- **Star Anvil**: `chrononResonanceMax` default 50, range -1..1,000,000; 0 = off, -1 = unlimited;
  caps Chronon Resonance upgrades (each +1 damage, nth costs n Chronon) in `StarAnvilMenu.java`.
- **Black hole cradle**: `cradleFoodPerChronon` default 40, range 0–1,000,000; number of eaten
  food items that make one Chronon (`digestChronon()`); 0 = none. `cradleHoleMergeBonus` default
  10,000 adds `bonus * merges` to `holeCap()` (FE/t limit per absorbed hole).

### 2.5 What happens to running jobs when energy settings change

- **Command change sequence.** `SccCommands.set()` (and the settings loop) writes the setting,
  calls `SccServerConfig.save()`, then `SccServerConfig.changed()`, sends
  `ServerConfigPayload.sendToAll()`, then `NetworkCache.invalidate()`. `reloadConfig()` calls
  `SccServerConfig.load()` (which ends in `changed()`), then sends the payload and invalidates
  the cache. `orbitVisuals()` calls `save()/changed()` and sends the payload without cache
  invalidation (visual setting only). Source: `SccCommands.set()/reloadConfig()/orbitVisuals()`,
  `SccServerConfig.changed()`.
- **`changed()` effects are immediate.** `SccServerConfig.changed()` calls
  `StorageTier.reloadLimits()` and `SccBalance.reapplyTiers()`. The latter updates
  `SccTier.ticksPerOperation`, `parallelJobs`, `energyRate` and `rangeBonus` for every tier from
  the current data-pack balance plus the `calc*` settings. Running machines read these fields
  live: `ProcessingCalculatorBlockEntity.serverTick()` reads `tier().ticksPerOperation` each
  cycle, `CalculationCrafterBlockEntity.speed()/capacity()` read the tier fields, `CraftJob`
  sorts machines by `ticksPerOperation` and computes branch limits from `parallelSteps` and
  network accelerators. `StorageTier.reloadLimits()` only changes the numeric limits; it does
  not delete stored contents (help text: a fuller storage keeps contents and only refuses new
  inserts). Source: `SccServerConfig.changed()`, `SccBalance.reapplyTiers()/withConfig()`,
  `SccTier.balance()`, `ProcessingCalculatorBlockEntity.serverTick()`,
  `CalculationCrafterBlockEntity.speed()/capacity()`, `CraftJob.machineFor()/branchLimit()`,
  `StorageTier.reloadLimits()`, `SccStorageBlockEntity.java`.
- **Power off → on.** Turning `power` off makes controllers report online immediately
  (`online()` returns true; `bill()` clears misses/carry and charges 0) and `checkPower()` marks
  networks online; machines that check `power` become free. Turning `power` back on makes
  `bill()` charge again; if no FE can be collected for 3 consecutive bills (3 seconds), the
  controller goes offline, `NetworkScanner.checkPower()` returns `nopower`, and `NetworkView`
  hides storages/machines/terminals (`ifOnline`). Running `CraftJob`s then cannot find machines
  or storage; `CraftJob.ownEta()` reports `eta|w|nopower` and the job waits while `idleTicks`
  grows. If it exceeds `timeout()` (built-in 1200 ticks = 60 s when no repairs/in-flight/branches,
  else 7200 ticks = 6 min; or `orderTimeout`/`patienceTicks` if set), the context calls
  `CraftJob.fail()`: it releases crafters, releases machines (`abandon(..., true)` marks leftover
  items to return), clears carried refs and marks failed. When FE is restored before timeout,
  the next scan makes the network online and the job can continue. Jobs are not deleted from the
  terminal just because power went off; only the normal idle timeout can fail them. Source:
  `CalculatorControllerBlockEntity.bill()/online()`, `NetworkScanner.checkPower()`,
  `NetworkView.ifOnline()`, `CraftJob.ownEta()/timeout()/builtInTimeout()/fail()/releaseMachines()`,
  `ProcessingCalculatorBlockEntity.abandon()/tickLeftovers()`, `TerminalBlockEntity.saveAdditional()`.
- **Changing `powerFactor`, `calcEnergyPerTick`, `forgeEnergy`, `harvestEnergy`, `quarryFe`,
  `dist*`, `wormhole*` mid-run.** `powerFactor`: `bill()` sees the mismatch, calls `recount()`,
  and the next bill uses the new upkeep; wormhole cost is read at each jump; `FactoryLog` reads
  it per call. `calcEnergyPerTick*`: `reapplyTiers()` changes the static tier energy rate,
  which `tickEnergyFuel()` and `TransferCalculator.moveEnergy()` read live. `forgeEnergy` is
  captured into `energyNeeded` at `StarForgeBlockEntity.begin()`, so it applies to the next
  forge; `harvestEnergy`/`skyHarvesterNoSkyCost` are read in the Sky Harvester’s 20-tick cycle;
  `quarryFe` is read in `stats()` per block; cradle ignition/barrier needs are captured at stage
  start (`igniteNeed`/`barrierNeed`) except when `power` off overrides each tick; wormhole costs
  are read per jump. None of these changes cancel a running `CraftJob` directly. Source:
  `CalculatorControllerBlockEntity.bill()/recount()`, `SccServerConfig.changed()`,
  `SccTier.balance()`, `ProcessingCalculatorBlockEntity.tickEnergyFuel()`,
  `TransferCalculatorBlockEntity.moveEnergy()`, `StarForgeBlockEntity.begin()/tickCharge()`,
  `SkyHarvesterBlockEntity.tick()`, `StarQuarryBlockEntity.stats()/cost()`,
  `StellarCradleBlockEntity.tickIgnite()/tickSupernova()`, `WormholeTravel.cost()`.
- **Lowering `controllerCapacity`** discards FE above the new capacity in the controller buffer
  (`newBuffer()` passes `min(stored, capacity)`); lowering `storageEnergy*` limits does not
  delete stored FE (limit reload only). Source: `CalculatorControllerBlockEntity.bill()/Buffer`,
  `StorageTier.reloadLimits()`, `SccServerConfig.settings()` help for storage.

---

## 3. All server settings

### 3.1 Where settings come from and how they are changed

- The server config class is `SccServerConfig` (Gson JSON, file `config/scc-server.json` via
  `FMLPaths.CONFIGDIR.resolve("scc-server.json")` in `SccServerConfig.file()`).
- It is loaded on `ServerStartingEvent` by `SccCommands.onServerStarting()`, lazily by
  `SccServerConfig.get()`, and by `/scc reloadconfig` (`SccCommands.reloadConfig()`).
  `load()` reads the file, sets `INSTANCE` (defaults if null/malformed), calls `clamp()`, clears
  the cached settings map (`settings = null`), then `save()` and `changed()`. A malformed file
  logs a warning and falls back to a fresh default config, then `save()` overwrites the file
  (`SccServerConfig.load()`).
- `SccServerConfig.settings()` returns a `LinkedHashMap` of **190** `Setting` records. Each
  record has name, help, `bool` (on/off command style versus numeric), min, max, read supplier
  and write consumer. `add()` stores the map key lowercased; the command literal uses the
  camelCase `name` (`SccServerConfig.settings()`/`add()`, `SccCommands.onRegister()`).
- **Every one of the 190 settings is changeable by command while the game runs** through
  `/scc <name> [on|off|<value>]` (`SccCommands.onRegister()/set()`). All settings are also
  saved immediately to `config/scc-server.json` and sent to all players
  (`ServerConfigPayload.sendToAll()`); there is no server setting that requires a restart to
  change, though some live-update details differ (see §2.5 and the notes below).
- `SccServerConfig` also has three internal version fields that are **not** in `settings()` and
  cannot be changed by command: `powerVersion` (default 0; `clamp()` migrates old power values
  and forces `power=true` for `powerVersion < 2`), `breakVersion` (default 0; fills zero break/
  quarry/dilation/overdrive values from defaults), `distVersion` (default 0; fills zero
  distributor values from defaults). Source: `SccServerConfig` field declarations and
  `clamp()`.
- The command table’s numeric `LongArgumentType` range is the `min..max` in `settings()`; the
  JSON file can contain values outside those ranges, and `clamp()` then applies its own rules
  (some settings only clamp below a lower bound or reset to a default, not to min; see
  §3.5). `Setting.show()` displays boolean-style settings as `on`/`off` and numeric ones as
  decimal (`SccServerConfig.Setting.show()`).

### 3.2 Fixed server settings (81)

In this table `bool` means Java boolean / command style `on|off`; `int`/`long` means numeric
command style with the shown min..max. The “Source” column gives `SccServerConfig.settings()`
for the metadata and the main application method when it is not obvious. Default values are
the field initialisers of `SccServerConfig` for a new config; `clamp()` migrations can change
old configs.

#### General, network, power, security, display and data collection

| Name | Type | Default | Range | Effect | Source |
|---|---|---|---|---|---|
| `power` | bool | true | on/off | Does the network require FE? Off makes networks online and makes machines skip power checks (§2). | `SccServerConfig.settings()/clamp()`; `NetworkScanner.checkPower()`; see §2.2 |
| `requireController` | bool | true | on/off | Whether networks need a Calculator Controller. Actual code: with power on, no controller is still `nocontroller`; only with power off does false allow controller-less networks online. | `SccServerConfig.settings()`; `NetworkScanner.checkPower()` |
| `controllerCapacity` | int | 4,000,000 | 1000–100,000,000 | FE held by each Calculator Controller buffer; resize in `bill()` preserves stored FE up to new capacity. | `SccServerConfig.settings()`; `CalculatorControllerBlockEntity.newBuffer()/bill()` |
| `controllerTransfer` | int | 100,000 | 1–10,000,000 | FE accepted per tick by controller buffer (`EnergyStorage` maxReceive) and used as `×20` per bill for refilling from network storage; see live-update note in §2.2. | `SccServerConfig.settings()`; `CalculatorControllerBlockEntity.newBuffer()/refillFromStorages()` |
| `security` | bool | false | on/off | Turns on right checks (`take`/`put`/`order`/`build`) for network interaction, breaking, placing and storage monitors. Off (default) lets everyone do everything. | `SccServerConfig.settings()`; `SccSecurity.may()/mayId()/check()/checkBreak()/mayJoin()`; `SccEvents.onSecurityCheck()/onSecurityBreak()/onSecurityPlace()` |
| `powerFactor` | int | 100 | 0–10000 | Percent multiplier for network upkeep (`SccPower.costOf()`), wormhole costs (`WormholeTravel.cost()`) and factory log cost (`FactoryLog.costOf()`). 100 normal, 0 free, 10000 = 100×. | `SccServerConfig.settings()`; `SccPower.costOf()`; see §2.2 |
| `storageWarnings` | bool | true | on/off | Warn players with terminal access when storage reaches `storageWarnPercent` and when full. | `SccServerConfig.settings()`; `StorageAlerts.java`; `NetCheck.java` |
| `storageWarnPercent` | int | 90 | 50–100 | Percent full at which storage warning triggers; warns again after dropping 5 points below. | `SccServerConfig.settings()`; `StorageAlerts.java`; `NetCheck.java`; `TerminalBlockEntity.java` |
| `orderTimeout` | int | 0 | 0–604800 s | Autocrafting wait limit for players who chose Default in F7 and orders without a player; 0 = built-in 1 min/6 min while a machine works. | `SccServerConfig.settings()`; `OrderTimeouts.ticks()`; `CraftJob.java` |
| `orderTimeoutMax` | int | 0 | 0–604800 s | Longest wait players (F7) and Processing Calculators may choose; 0 = no limit, Never allowed. | `SccServerConfig.settings()`; `OrderTimeouts.ticks()` |
| `instantCrafts` | int | 256 | 0–100,000 | Single-step crafts a Singularity crafter finishes in the tick they arrive (`CalculationCrafterBlockEntity.horizon()` loop). | `SccServerConfig.settings()`; `CalculationCrafterBlockEntity.horizon()` |
| `parallelSteps` | int | 8 | 0–32 | Independent steps of one order that run at the same time as their own orders; each Job Accelerator adds 2; 0 = one step after another. | `SccServerConfig.settings()`; `CraftJob.branchLimit()` |
| `littleStarLightBlocks` | bool | false | on/off | Little Star places invisible light blocks in dark places when true; false = client glow only. | `SccServerConfig.settings()`; `LittleStarEntity.java` |
| `bredSeedsAsIngredients` | bool | true | on/off | Bred seeds (items differing only by breeding traits) count as plain items in recipes; weakest used first. | `SccServerConfig.settings()`; `BredTraits.java` |
| `enchantedAsIngredients` | bool | true | on/off | Whether players may let orders use enchanted copies of an item (their own F7 switch, off by default). Off = never. | `SccServerConfig.settings()`; `BredTraits.java`; `EnchantedUse.java` |
| `furnaceXp` | bool | true | on/off | Processing Calculator sends a furnace’s experience into the network as liquid experience. | `SccServerConfig.settings()`; `FurnaceXp.java` |
| `ae2Provider` | bool | true | on/off | Network Antenna offers what SCC can build to an AE2 network it touches, so AE2 jobs can use it. | `SccServerConfig.settings()`; `Ae2Bridge.java` |
| `stockTooltips` | bool | true | on/off | Show players with a linked Wireless Terminal how many of an item their network holds in tooltips. | `SccServerConfig.settings()`; `StockTooltips.java`; `SccTooltips.java` |
| `stockHistory` | bool | true | on/off | Terminal tooltips record a 24-hour stock history per item (only items that change or are looked at). | `SccServerConfig.settings()`; `StockHistory.java`; `StockHistoryClient.java` |
| `factoryLog` | bool | true | on/off | Stellar Observatory records machine activity (a few machines per second, kept 30 days). | `SccServerConfig.settings()`; `FactoryLog.java`; `SccEvents`/observatory code |
| `orbitVisualsEnabled` | bool | true | on/off | Show orbiting satellites to everyone; off hides animation for all players, effects stay. Also changed by `/scc orbitvisuals`. | `SccServerConfig.settings()`; `SccCommands.orbitVisuals()`; `OrbitLook.java` |
| `orbitMagicResistPerStrength` | int | 15 | 0–100 | Magic Ward satellite: percent less magic damage per strength (one satellite = 1). | `SccServerConfig.settings()`; `OrbitRole.java` line ~202 |
| `orbitMagicResistCap` | int | 60 | 0–100 | Magic Ward: highest magic damage reduction percent. | `SccServerConfig.settings()`; `OrbitRole.java` line ~202 |

#### Time dilation, overdrive and Chronon

| Name | Type | Default | Range | Effect | Source |
|---|---|---|---|---|---|
| `timeDilation` | int | 8 | 1–16 | Highest Time Dilation a Singularity Processing Calculator may use (1 = off, 8 = up to 8×); also caps `stepFactor()`. | `SccServerConfig.settings()`; `ProcessingCalculatorBlockEntity.stepFactor()` |
| `timeDilationEnabled` | bool | true | on/off | Whether Time Dilation exists at all (Singularity Processing Calculator); off = no button, no machine sped up. | `SccServerConfig.settings()`; `ProcessingCalculatorBlockEntity.stepFactor()` |
| `chrononCost2x` | int | 1 | 0–10000 | Chronon per second for Time Dilation 2× (0 = free). | `SccServerConfig.settings()`; `ProcessingCalculatorBlockEntity.chrononCost()/payChronon()` |
| `chrononCost4x` | int | 4 | 0–10000 | Chronon per second for Time Dilation 4× (0 = free). | `SccServerConfig.settings()`; `ProcessingCalculatorBlockEntity.chrononCost()` |
| `chrononCost8x` | int | 16 | 0–10000 | Chronon per second for Time Dilation 8× (0 = free). | `SccServerConfig.settings()`; `ProcessingCalculatorBlockEntity.chrononCost()` |
| `overdrive` | bool | true | on/off | Whether the Singularity Breaking Calculator has Chronon Overdrive. | `SccServerConfig.settings()`; `BreakingOverdrive.available()` |
| `overdriveMax` | int | 128 | 1–100,000 | Chronon Overdrive: blocks per second at top step. | `SccServerConfig.settings()`; `BreakingOverdrive.rate()/available()` |
| `overdriveRampSeconds` | int | 15 | 0–3600 | Chronon Overdrive: seconds per step while speeding up (4 steps). | `SccServerConfig.settings()`; `BreakingOverdrive.rampTicks()` |
| `chrononResonanceMax` | int | 50 | -1–1,000,000 | Stellar Blade Chronon Resonance: upgrades allowed (+1 damage each, nth costs n Chronon); 0 = off, -1 = unlimited. | `SccServerConfig.settings()`; `StarAnvilMenu.java` |
| `chronoSkipCost` | int | 1 | 0–64 | Chrono Dial: Chronon per skipped night/day; 0 = free. | `SccServerConfig.settings()`; `ChronoDialBlockEntity.java` |
| `chronoHoldCost` | int | 1 | 0–64 | Chrono Dial: Chronon per day fixed time is held; 0 = free. | `SccServerConfig.settings()`; `ChronoDialBlockEntity.java` |
| `chronoWeatherCost` | int | 1 | 0–64 | Chrono Dial: Chronon per weather change; 0 = free. | `SccServerConfig.settings()`; `ChronoDialBlockEntity.java` |
| `justTransformMaxKeep` | int | 100,000,000 | 1000–300,000,000 | Just Transformation Calculator: most one row may keep ready, in mB (1000 mB = 1 bucket). | `SccServerConfig.settings()`; `JustTransformationCalculatorBlockEntity.java` line ~47 |

#### Sky, harvesters, weather and meteors

| Name | Type | Default | Range | Effect | Source |
|---|---|---|---|---|---|
| `conjunctions` | bool | true | on/off | Sky conjunctions give Sky Harvester double yield of the two objects; also enables `sky` command report/jump and `Conjunctions.factor()`. | `SccServerConfig.settings()`; `Conjunctions.enabled()/factor()`; `SkyEvents.java` |
| `harvestSpeed` | int | 100 | 1–10000 | Sky Harvester matter harvest speed in percent (100 = normal); used in `SkyHarvesterBlockEntity` matter output formula. | `SccServerConfig.settings()`; `SkyHarvesterBlockEntity.tick()` |
| `harvestEnergy` | int | 100 | 0–10000 | Sky Harvester power cost percent (0 = free); see formula in §2.2. | `SccServerConfig.settings()`; `LensItem.energyPerTickScaled()` |
| `forgeEnergy` | int | 100 | 0–10000 | Star Forge power cost percent (0 = free); see formula in §2.2. | `SccServerConfig.settings()`; `StarForgeBlockEntity.begin()` |
| `photonOutput` | int | 100 | 0–10000 | Sky Harvester photon mode output percent (0 = photon mode off); also scales generated FE rate. | `SccServerConfig.settings()`; `Photons.rate()/allowed()` |
| `photonRange` | int | 16 | 0–256 | Blocks within which Sky Harvesters in photon mode share the sky (0 = no sharing); formula `0.5^count`. | `SccServerConfig.settings()`; `Photons.share()` |
| `skyHarvesterNoSky` | bool | false | on/off | Allows Sky Harvester to harvest matter without open sky (worlds without sky, e.g. StoneBlock); uses more power via `skyHarvesterNoSkyCost`; photon mode still needs sky. | `SccServerConfig.settings()`; `SkyHarvesterBlockEntity.noSkyAllowed()/tick()` |
| `skyHarvesterNoSkyCost` | int | 200 | 100–10000 | Sky Harvester power cost without sky, percent of normal (200 = double). | `SccServerConfig.settings()`; `SkyHarvesterBlockEntity.tick()` |
| `bigHarvesterPhotons` | int | 800 | 100–100,000 | Big Sky Harvester (3×3): photon output percent of normal harvester with same lens. | `SccServerConfig.settings()`; `GreatHarvester.photonFactor()` |
| `hugeHarvesterPhotons` | int | 2500 | 100–100,000 | Huge Sky Harvester (5×5): photon output percent of normal harvester with same lens. | `SccServerConfig.settings()`; `GreatHarvester.photonFactor()` |
| `bigHarvesterMatter` | int | 400 | 100–100,000 | Big Sky Harvester (3×3): matter harvesting speed percent; power cost rises by 3/4 of it. | `SccServerConfig.settings()`; `GreatHarvester.matterFactor()/energyFactor()` |
| `hugeHarvesterMatter` | int | 1200 | 100–100,000 | Huge Sky Harvester (5×5): matter harvesting speed percent; power cost rises by 3/4 of it. | `SccServerConfig.settings()`; `GreatHarvester.matterFactor()/energyFactor()` |
| `meteors` | bool | true | on/off | Whether natural meteors fall at night (craters or caught by Sky Harvester). The manual `/scc meteor` command does not check this setting. | `SccServerConfig.settings()`; `Meteors.onServerTick()/launch()`; `MeteorShowers.enabled()` |
| `meteorChance` | int | 12 | 0–100 | Chance per player and night that a meteor falls nearby, percent (natural meteor check every 200 ticks, 50 checks/night → chance per check `meteorChance/100/50`). | `SccServerConfig.settings()`; `Meteors.onServerTick()` |
| `meteorsAvoidClaims` | bool | true | on/off | Meteors avoid claimed chunks (FTB Chunks, Open Parties and Claims) and protected areas; false makes `Meteors.allowed()` return true immediately. | `SccServerConfig.settings()`; `Meteors.allowed()` |
| `meteorShowers` | bool | true | on/off | Every new moon night (see `meteorShowerEvery`) is an announced meteor shower; combined with `meteors` in `MeteorShowers.enabled()`. | `SccServerConfig.settings()`; `MeteorShowers.enabled()/showerDay()` |
| `meteorShowerEvery` | int | 1 | 1–100 | Meteor showers every how many new moon nights (1 = every new moon, every 8 days). | `SccServerConfig.settings()`; `MeteorShowers.showerDay()` |
| `meteorShowerMeteors` | int | 4 | 0–20 | Real meteors per player in a shower night (0 = only shooting stars in the sky). | `SccServerConfig.settings()`; `Meteors.onServerTick()/showerTick()` |

#### Quarry, distributor and Stellar Cradle

| Name | Type | Default | Range | Effect | Source |
|---|---|---|---|---|---|
| `quarryLoadsWorkChunk` | bool | true | on/off | Star Quarry keeps the chunk it is mining loaded (max 2 chunks; own chunk controlled by `quarryLoadsOwnChunk`); off = mines only loaded chunks and returns later. | `SccServerConfig.settings()`; `QuarryChunks.java` lines ~57/226; `StarQuarryBlockEntity.java` line ~1169 |
| `quarryLoadsOwnChunk` | bool | true | on/off | Star Quarry keeps its own chunk loaded and ticking while running; released a few seconds after stop/finish/redstone signal. | `SccServerConfig.settings()`; `QuarryChunks.java` line ~97 |
| `quarrySurveyBonus` | int | 150 | 100–400 | Star Quarry with Quarry Survey Tool: area may be this percent of tier side length (150 = 1.5×, 100 = no bonus). | `SccServerConfig.settings()`; `StarQuarryBlockEntity.java` line ~598 |
| `distBaseCost` | int | 400 | 0–1,000,000 | Stellar Distributor base cost in 1/100 FE/t (400 = 4 FE/t). | `SccServerConfig.settings()`; `StellarDistributorBlockEntity.powerCost()` |
| `distTargetCost` | int | 10 | 0–100,000 | Stellar Distributor cost per supplied block in 1/100 FE/t (10 = 0.1 FE/t). | `SccServerConfig.settings()`; `StellarDistributorBlockEntity.powerCost()` |
| `distLossFree` | int | 16 | 0–100,000 | Stellar Distributor: no transfer loss up to this many blocks. | `SccServerConfig.settings()`; `StellarDistributorBlockEntity.java` loss helper |
| `distLossStep` | int | 16 | 1–100,000 | Stellar Distributor: +1% loss per this many blocks beyond `distLossFree`. | `SccServerConfig.settings()`; `StellarDistributorBlockEntity.java` loss helper |
| `distLossMax` | int | 10 | 0–90 | Stellar Distributor: most loss by distance in percent. | `SccServerConfig.settings()`; `StellarDistributorBlockEntity.java` loss helper |
| `distInfiniteLoss` | int | 15 | 0–90 | Stellar Distributor: loss percent beyond every range tier (Infinite Range). | `SccServerConfig.settings()`; `SccServerConfig.settings()` help; distributor range code |
| `distDimensionalLoss` | int | 25 | 0–90 | Stellar Distributor: loss percent into another dimension (Dimensional). | `SccServerConfig.settings()`; `StellarDistributorBlockEntity.java` loss helper |
| `cradleSpeed` | int | 100 | 1–100,000,000 | Stellar Cradle: how fast star lifetimes run, percent (100 = normal). | `SccServerConfig.settings()` (`cradle()` helper); `StellarCradleBlockEntity.java` speed tick ~line 760 |
| `cradleRange` | int | 64 | 0–1024 | Stellar Cradle: range of gravitational interference and black hole mergers, blocks. | `SccServerConfig.settings()`; `StellarCradleBlockEntity.mergeHoles()` |
| `cradleHoleMerges` | int | 1 | 0–1000 | Stellar Cradle: how many other black holes one black hole may absorb (0 = never merge). | `SccServerConfig.settings()`; `StellarCradleBlockEntity.mergeHoles()` |
| `cradleHoleMergeBonus` | int | 10,000 | 0–100,000,000 | Stellar Cradle: FE/t more limit for each absorbed black hole (10,000 = 10 more items eaten per second) — added in `holeCap()`. | `SccServerConfig.settings()`; `StellarCradleBlockEntity.holeCap()` |
| `cradleFoodPerChronon` | int | 40 | 0–1,000,000 | Stellar Cradle: how many eaten food items make one Chronon in a black hole (0 = none). | `SccServerConfig.settings()`; `StellarCradleBlockEntity.digestChronon()` |
| `cradleBlast` | bool | false | on/off | Stellar Cradle: does a failed supernova explode and break blocks (explosion power 4, `ExplosionInteraction.BLOCK`)? Off still destroys pillars/coils via `destroyBlock(..., true)`. | `SccServerConfig.settings()`; `StellarCradleBlockEntity.loseSupernova()` |

#### Wormhole and preview

| Name | Type | Default | Range | Effect | Source |
|---|---|---|---|---|---|
| `wormholeCap` | int | 16384 | 64–1,000,000 | Most items a Singularity Transfer Calculator moves per run (`batch()` = `max(32, wormholeCap)` for Singularity; other tiers `32 * parallelJobs`). | `SccServerConfig.settings()`; `TransferCalculatorBlockEntity.batch()` |
| `wormholeBase` | int | 1000 | 0–100,000,000 | Wormhole Gate: FE every jump costs, however short. | `SccServerConfig.settings()`; `WormholeTravel.cost()` |
| `wormholePerBlock` | int | 10 | 0–1,000,000 | Wormhole Gate: FE per block of distance within one dimension. | `SccServerConfig.settings()`; `WormholeTravel.cost()` |
| `wormholeDimension` | int | 50,000 | 0–1,000,000,000 | Wormhole Gate: FE for a jump into another dimension (replaces base and distance). | `SccServerConfig.settings()`; `WormholeTravel.cost()` |
| `wormholeCooldown` | int | 5 | 0–3600 s | Wormhole Gate: seconds before a player may jump again (stored in player persistent data `scc_wormhole_ready`). | `SccServerConfig.settings()`; `WormholeTravel.cooldownLeft()/jump()` |
| `wormholeLeashed` | bool | true | on/off | Whether leashed animals travel along through a Wormhole Gate. | `SccServerConfig.settings()`; `WormholeTravel.travel()`/`leashedTo()` |
| `wormholeRemoteCost` | int | 150 | 0–10,000 | Wormhole Remote: price percent of gate price for the same jump. | `SccServerConfig.settings()`; `WormholeRemote.targets()`/`WormholeTravel.destinations()` |
| `wormholeRemoteCooldown` | int | 30 | 0–3600 s | Wormhole Remote: seconds before a player may open the next pocket rift. | `SccServerConfig.settings()`; `WormholeRemote.cooldownLeft()`/`openPortal()` |
| `wormholeRemoteOpen` | int | 10 | 2–120 s | Wormhole Remote: seconds a pocket rift stays open. | `SccServerConfig.settings()`; `WormholeRemote.openPortal()` |
| `wormholeRemoteShared` | bool | true | on/off | Whether other players may walk through someone else's pocket rift. | `SccServerConfig.settings()`; `WormholePortalEntity.java` line ~170; `WormholeView.java` |
| `wormholePreview` | bool | true | on/off | Whether Wormhole Gate/Remote sends a live picture of the destination inside the portal. | `SccServerConfig.settings()`; `WormholeView.java`; `WormholeViewClient.java` |

### 3.3 Step-number settings (7)

| Name pattern | Type | Default | Range | Effect | Source |
|---|---|---|---|---|---|
| `dilationStep1`, `dilationStep2`, `dilationStep3` | int | 2 / 4 / 8 | 2–16 | Time Dilation step N: how many times faster the machine runs; its cost is `chrononCost<N>x` (via `chrononCost()` matching thresholds). | `SccServerConfig.settings()` loop; `ProcessingCalculatorBlockEntity.chrononCost()/stepFactor()` |
| `overdriveCost1` … `overdriveCost4` | int | 1 / 2 / 4 / 8 | 0–10000 | Chronon Overdrive: Chronon per second on step 1..4 (0 = free). | `SccServerConfig.settings()` loop; `BreakingOverdrive.cost()`; `BreakingCalculatorBlockEntity.overdriveTick()` |

### 3.4 Tiered settings (17 families × 6 tiers = 102)

Tier suffixes in `SccServerConfig.TIER_SUFFIXES` are `Basic`, `RedDwarf`, `YellowStar`,
`BlueGiant`, `NeutronStar`, `Singularity`. The command name is the prefix + suffix, e.g.
`breakBlocksBasic` … `breakBlocksSingularity`; values are all numeric (long argument). `-1`
in the `calc*` families means “use data-pack `scc_balance/tier`” (`SccBalance.withConfig()`).
Defaults below are the field defaults for a new config:

| Family (prefix + tier) | Type | Range | Basic / RedDwarf / YellowStar / BlueGiant / NeutronStar / Singularity defaults | Effect | Source |
|---|---|---|---|---|---|
| `breakBlocks<Tier>` | int | 1–1024 | 1 / 1 / 1 / 4 / 8 / 16 | Breaking Calculator: blocks per operation. | `SccServerConfig.settings()`; `BreakingCalculatorBlockEntity` uses `breakBlocks(tier)` |
| `breakTicks<Tier>` | int | 1–1200 | 40 / 20 / 10 / 10 / 10 / 10 | Breaking Calculator: ticks between two operations (20 = 1 s). | `SccServerConfig.settings()`; `BreakingCalculatorBlockEntity` uses `breakTicks(tier)` |
| `quarryTicks<Tier>` | int | 1–1200 | 10 / 5 / 2 / 1 / 1 / 1 | Star Quarry: ticks per operation (lower = faster). | `SccServerConfig.settings()`; `StarQuarryBlockEntity.stats()` |
| `quarryFe<Tier>` | int | 0–10,000,000 | 800 / 1000 / 1200 / 1500 / 2000 / 2500 | Star Quarry: FE per block before hardness and cards. | `SccServerConfig.settings()`; `StarQuarryBlockEntity.stats()/cost()` |
| `distRate<Tier>` | int | 1–2,000,000,000 (Singularity 0–2,000,000,000) | 2000 / 8000 / 32000 / 128000 / 512000 / 0 | Stellar Distributor FE per tick for power and charging together (0 = unlimited). | `SccServerConfig.settings()`; `StellarDistributorBlockEntity.rate()/tickBudget()` |
| `distTargets<Tier>` | int | 1–1024 | 16 / 32 / 64 / 128 / 256 / 1024 | Stellar Distributor: most blocks it supplies. | `SccServerConfig.settings()`; `StellarDistributorBlockEntity.maxTargets()` |
| `storageItems<Tier>` | long | 0–1,000,000,000,000,000,000 | 4000 / 16000 / 64000 / 256000 / 1000000 / 0 | Item Storage: items it holds, counted in items, not slots (0 = unlimited). | `SccServerConfig.settings()`; `StorageTier.reloadLimits()`/`items()` |
| `storageTanks<Tier>` | long | 0–1,000,000 | 4 / 6 / 8 / 10 / 12 / 0 | Fluid/Chemical Storage tanks (how many different fluids/chemicals); Item Storage also uses it as number of slots for the “one slot per type” void mode (0 = unlimited). | `SccServerConfig.settings()`; `StorageTier.reloadLimits()`/`tanks()` |
| `storageFluidPerTank<Tier>` | long | 0–2,000,000,000 | 4000 / 8000 / 16000 / 32000 / 64000 / 0 | Fluid Storage: mB per tank (0 = unlimited, max 2,000,000,000). | `SccServerConfig.settings()`/`clamp()`; `StorageTier` |
| `storageChemicalPerTank<Tier>` | long | 0–1,000,000,000,000,000,000 | 64000 / 256000 / 1000000 / 4000000 / 16000000 / 0 | Chemical Storage: mB per tank (0 = unlimited). | `SccServerConfig.settings()`; `StorageTier` |
| `storageEnergy<Tier>` | long | 0–1,000,000,000,000,000,000 | 1000000 / 4000000 / 16000000 / 64000000 / 256000000 / 0 | Energy Storage: FE it holds (0 = unlimited). | `SccServerConfig.settings()`; `StorageTier` |
| `storageSource<Tier>` | long | 0–1,000,000,000,000,000,000 | 40000 / 160000 / 640000 / 2560000 / 10240000 / 0 | Source Storage: Source it holds (0 = unlimited). | `SccServerConfig.settings()`; `StorageTier` |
| `storageSouls<Tier>` | long | 0–1,000,000,000,000,000,000 | 5000 / 20000 / 80000 / 320000 / 1280000 / 0 | Soul Storage: souls it holds (0 = unlimited). | `SccServerConfig.settings()`; `StorageTier` |
| `calcTicksPerOperation<Tier>` | long | -1–72000 | all -1 | Calculators and devices: ticks per work step, 1–72000 (-1 = use data-pack `scc_balance/tier`). | `SccServerConfig.settings()`/`clamp()`; `SccBalance.withConfig()`; `SccTier` |
| `calcParallelJobs<Tier>` | long | -1–4096 | all -1 | Calculators: jobs at the same time, 1–4096 (-1 = use data pack). | `SccServerConfig.settings()`/`clamp()`; `SccBalance.withConfig()`; `CalculationCrafterBlockEntity.capacity()` |
| `calcEnergyPerTick<Tier>` | long | -1–9,007,199,254,740,991 | all -1 | Calculators and devices: FE per tick a device moves (0 = unlimited, -1 = use data pack). Applied as `SccTier.energyRate` for Processing Calculator fuel delivery and Transfer Calculator movement; see §2.2 for the actual per-operation division. | `SccServerConfig.settings()`/`clamp()`; `SccBalance.withConfig()`; `ProcessingCalculatorBlockEntity.tickEnergyFuel()`; `TransferCalculatorBlockEntity.moveEnergy()` |
| `calcRangeBonus<Tier>` | long | -1–1,000,000 | all -1 | Network devices: range in blocks a device adds to the network (-1 = use data pack). | `SccServerConfig.settings()`/`clamp()`; `SccBalance.withConfig()`; `SccTier.rangeBonus()` |

`SccServerConfig.settings()` `GROUP_BEFORE` only marks two UI group headings:
`storageItemsBasic` → `scc.gui.report.settings.group.storage`, and
`calcTicksPerOperationBasic` → `scc.gui.report.settings.group.calc`.

### 3.5 Clamp behaviour on hand-edited files (`SccServerConfig.clamp()`)

The command argument range is the `min..max` above; `clamp()` in `SccServerConfig` is the final
guard when loading or saving the JSON file. Differences worth knowing:

- Migrations: `powerVersion < 1` changes old controller defaults 200000→4,000,000 and
  5000→100,000; `powerVersion < 2` forces `power=true` and logs a message; `breakVersion < 1`
  replaces zero/negative break, quarry, dilation step and overdrive cost values with defaults;
  `distVersion < 1` replaces zero/negative distributor values with defaults.
- Lower-only / reset-to-default rules: `controllerCapacity <1000` → 1000;
  `controllerTransfer <1` → 1; `powerFactor` 0..10000; `timeDilation <1` → 8, `>16` → 16;
  `chrononCost* <0` → default (1/4/16); `overdriveCost* <0` → 0; `quarryFe <0` → 0;
  `harvestSpeed <1` → 100; `forgeEnergy <0` → 100; `harvestEnergy <0` → 100;
  `photonOutput <0` → 100; `photonRange <0` → 16, `>256` → 256;
  `skyHarvesterNoSkyCost <100` → 200; `bigHarvester*`/`hugeHarvester* <100` → defaults;
  `wormholeCap <64` → 16384; `instantCrafts <0` → 256; `parallelSteps <0 || >32` → 8;
  `wormholeBase <0` → 1000; `wormholePerBlock <0` → 10; `wormholeDimension <0` → 50000;
  `wormholeCooldown <0` → 5; `wormholeRemoteCost <0` → 150; `wormholeRemoteCooldown <0` → 30;
  `wormholeRemoteOpen <2` → 10; `cradleSpeed <1` → 100; `cradleRange <0` → 64;
  `cradleHoleMerges <0` → 1; `cradleHoleMergeBonus <0` → 10,000;
  `justTransformMaxKeep <1000` → 100,000,000; `chronoSkipCost/HoldCost/WeatherCost <0` → 1;
  `quarrySurveyBonus <=0` → 150 then 100..400; `storageWarnPercent <=0` → 90 then 50..100;
  `quarryFe <0` → 0; `distLossMax/InfiniteLoss/DimensionalLoss` 0..90; `distLossStep <1` → 1;
  `distBaseCost/TargetCost <0` → 0; `meteorShowerEvery` 1..100; `meteorShowerMeteors` 0..20;
  `orbitMagicResist*` 0..100; `orderTimeout*` 0..604800; `overdriveMax` 1..100,000;
  `chrononResonanceMax` -1..1,000,000; `overdriveRampSeconds` 0..3600; `dilationStep*` 2..16;
  `breakBlocks*` 1..1024; `breakTicks*`/`quarryTicks*` 1..1200; `distRate* <0` → 0;
  `distTargets*` 1..1024; `storageFluidPerTank* >2,000,000,000` → 2,000,000,000;
  `storageTanks* >1,000,000` → 1,000,000; storage tier values `<0` → defaults;
  `calcTicksPerOperation* <=0` → -1 else min 72,000; `calcParallelJobs* <=0` → -1 else min
  4096; `calcEnergyPerTick* <0` → -1 else min 9,007,199,254,740,991; `calcRangeBonus* <0` →
  -1 else min 1,000,000. (Upper bounds are not applied to every numeric setting, especially if
  hand-edited; the command itself enforces the table ranges via `LongArgumentType`.)
- `meteorChance` has no explicit clamp call in `clamp()`; the command range is 0..100.

### 3.6 Client config and balance data pack (not server settings)

- `SccConfig` is the per-client config `config/scc-client.json` (`SccConfig.file()`), with
  UI/behaviour fields such as `searchHistory`, `useJei`, `useEmi`, `terminalSort`,
  `jobToast`, `guis`, `design`, `font`, `orbitOwn`, `orbitHideFromOthers`, `analysisMillis*`,
  `logToFile`, `logDetail`, `enchantedAsIngredients`, `bredSeedsAsIngredients`, etc.
  `SccConfig.load()`/`save()` manage it; the client settings screen edits it; **no `/scc`
  command reads or writes it**. Some values are used by server payload handlers or sent to the
  server: `OrderTimeouts.sendMine()` sends the client’s `orderTimeout` choice; `EnchantedUse`
  sends `enchantedAsIngredients`; `ServerConfigPayload.handle()` reads `orbitHideFromOthers`
  and `enchantedAsIngredients` and calls `OrbitHide.sendMine()`/`EnchantedUse.sendMine()`;
  `SccEvents.onPlayerJoin()` sends server config to a joining player. Source: `SccConfig.java`,
  `OrderTimeouts.sendMine()`, `EnchantedUse.sendMine()`, `ServerConfigPayload.handle()`,
  `SccEvents.onPlayerJoin()`.
- `SccBalance` data packs are at `data/scc/scc_balance/<category>/<name>.json` for categories
  `tier`, `lens`, `sky_object`, `star_class`, `orbital` (`SccBalance.read()`).
  `BalanceLoader.Listener.apply()` ignores files outside namespace `scc`, warns, and calls
  `SccBalance.load(map, "server")`; `BalanceLoader.onDatapackSync()` sends the JSON to clients
  where `SyncPayload.handle()` calls `SccBalance.load(..., "client")`. Values are clamped on
  read (`SccBalance.Fields`). `/scc balance` only prints `SccBalance.describe()`; changing
  balance requires a data pack and a resource reload, not `/scc reloadconfig`
  (`BalanceLoader.onAddReloadListeners()`, `SccBalance.java`).

---

## 4. Dangerous commands and settings

There is no `/scc give`, `/scc clear`, `/scc kill`, `/scc tp` or `/scc time` command
(all command literals are listed at the end). Item and world risks come from the commands and
settings below.

| Item / setting | What can go wrong | What the mod does against it / exact behaviour | Source |
|---|---|---|---|
| `/scc order` | Starts a `CraftJob` that will consume ingredients from the network and produce results; amount is 1..1,000,000 (clamped to `CraftOrders.limit`, 1,000,000 normal / 1,000,000,000 for SubstanceItem in `FuelOrders.request()`). Huge orders can load the server; a wrong recipe chain can consume stock. | Requires a player, a linked wireless terminal in range, an online network, and `ORDER` right when `security=true` (`SccSecurity.check()`). `TerminalBlockEntity.accept()` verifies the plan against current stock (`CraftJob.verify()`); `admit` limits active work: `jobSlotsUsed() < 12 && mainActive() < 32`; queue max 32 (`MAX_QUEUE=32`, `MAX_ADMITTED=32`); `CraftJob` branch limit is `min(32, parallelSteps) + 2*accelerators` with min 0 (`branchLimit()`); job idle timeout applies. Pending plan is in memory with 60 s TTL and only answers for pending requests (`FuelOrders.askedIn()/claim()`). A failed/released job returns machine leftovers via `abandon(..., true)`/`tickLeftovers()`. The command handler itself never edits inventories. | `SccOrderCommand.order()/planned()`, `FuelOrders.request()/claim()`, `TerminalBlockEntity.accept()/MAX_*`, `CraftJob.verify()/branchLimit()/fail()/releaseMachines()`, `ProcessingCalculatorBlockEntity.abandon()/tickLeftovers()` |
| `/scc selftest` | Places every registered SCC block and a test network above the player, then restores; needs a 7×7×7 air cube; if another player builds there during the run, `restore()` overwrites those positions; `restore()` clears any `Container` block entity at restored positions before setting the recorded block. | Player-only, OP only, `findRoom()` requires all blocks in a 7×7×7 volume around the test origin to be air and loaded; `put()` records original state; `restore()` runs in `finally` and catches errors; test blocks are placed/removed with direct `setBlock`, no drops; test network inserts/extracts 7 cobblestone in a temporary test storage. | `SccCommands.selftest()`, `SccSelfTest.run()/findRoom()/clear()/testBlocks()/testNetwork()/restore()` |
| `/scc drain` | Edits block states over a square of up to 65×65 chunks (radius 32, default 8) around the source chunk; can drain waterlogged SCC blocks/cables placed under water on purpose; causes block updates. | Only loaded chunks counted by `hasChunk`; only `NetworkBlockEntity` instances with `WATERLOGGED=true` are changed to dry; OP only; counts blocks and chunks in chat. | `SccCommands.drain()`, `Waterlog.wet()/dry()` |
| `/scc unstick` | Clears machine job locks/filters without checking item conservation; help text says running jobs at most repeat one started step; could duplicate a step or leave items in a machine; no direct item movement in `clearStepFilter()`. | Player-only, OP only, nearest network only, and only `NetworkView.processors()` (empty while network offline). Resets `reservedBy`, `reserveTicks`, `jobFilterTicks`, `stallTicks`, `awaitingResult`, `awaitTicks`, `expectedUnits`, `gotUnits`, logs count; chat claims leftovers go back to storage (`scc.cmd.unstick`) but `clearStepFilter()` itself does not move items. | `SccCommands.unstick()`, `ProcessingCalculatorBlockEntity.clearStepFilter()`, `SccServerConfig` lang key `scc.cmd.unstick` |
| `/scc trust`, `/scc untrust`, `/scc rights` | Changes who may access a network (take/put/order/build) or leaks/changes ownership rights; `untrust` leaves team rights untouched; rights are ignored while `security=false` (default). | `mayManage()` allows only OP 2 or the controller owner (or if no owner); nearest controller only; rights bits parsed from known words; no item/world changes. When `security=true`, `SccSecurity` enforces rights on interaction, break, place and monitor handout. | `SccCommands.trust()/untrust()/rightsList()/mayManage()`, `SccSecurity.may()/mayId()/check()/checkBreak()/mayJoin()/parse()`, `SccEvents.onSecurity*()` |
| `/scc reloadconfig` | If `config/scc-server.json` is malformed, `load()` warns, uses a fresh default `SccServerConfig`, then `save()` overwrites the file with defaults; can silently reset `security`, `power`, limits, etc. | Catches read exception and falls back to defaults (`SccServerConfig.load()`), clamps and saves; logs warning; broadcasts config to all players; OP only. No automatic backup or validation message about specific bad fields. | `SccCommands.reloadConfig()`, `SccServerConfig.load()/save()/clamp()` |
| `/scc meteor` | Spawns a meteor that can dig a crater in natural/replaceable terrain: only blocks where `Crater.natural()` is true (soft blocks, flowers/saplings, or blocks in `data/scc/tags/block/meteor_replaceable.json`: dirt/stone/ores/sand/terracotta/…), plus rims and magma/hot meteorite at centre; can hurt living entities in a radius with 4 fire damage and push; places a hot Meteorite block. Manual command ignores `meteors=false`. | OP only; explicit target must be loaded; `Crater.fits()` checks sky, loaded area, no fluids/block entities in crater, above blocks soft and below natural, no block entities within radius+10 horizontally and ±10 Y (“base nearby”); `Meteors.allowed()` checks claims/protected areas when `meteorsAvoidClaims=true` (FakePlayer `SccProtection.mayPlace()`, `ClaimMods.claimed()`, NeoForge `BreakEvent`); `farFromPlayers()` is used for random player-target launches; Sky Harvester can catch if ready and paid; otherwise arrival rechecks `fits`/`allowed` and fizzles if invalid; it never iterates player block drops or removes arbitrary blocks outside natural/replaceable. `meteorsAvoidClaims=false` disables the claim/protection check. | `Meteors.onCommands()/command()/launch()/arrive()/allowed()/farFromPlayers()/ready()/pay()`, `Crater.fits()/natural()/dig()`, `data/scc/tags/block/meteor_replaceable.json` |
| `cradleBlast` setting (`/scc cradleBlast on`) | Enables an explosion (radius 4, `ExplosionInteraction.BLOCK`) when a Stellar Cradle supernova is not contained, which can break blocks around it. Even with it off, `loseSupernova()` calls `destroyBlock(pos, true)` on multiblock pillars and confinement coils (dropping them as items). | Default `false`; OP-only setting; only triggers on a failed supernova. | `SccServerConfig.settings()`, `StellarCradleBlockEntity.loseSupernova()` |
| `littleStarLightBlocks` setting (`/scc littleStarLightBlocks on`) | Little Star places invisible light blocks in dark places, modifying the world. | Default `false`; OP-only; client only glow when off. | `SccServerConfig.settings()`, `LittleStarEntity.java` line ~99 |
| `sky conjunction` / `sky shower jump` | Sets day time in **every** level to an event time, skipping time; can affect mob spawning, daylight sensitive blocks and other mods’ time code. | OP only; disabled with `scc.msg.conjunction.off`/`scc.msg.meteor_shower.off` when `conjunctions`/`meteors`/`meteorShowers` are off; broadcasts to ops. | `SkyEvents.jump()`, `MeteorShowers.jump()` |
| `meteorsAvoidClaims` / `meteorChance` / `meteorShowerMeteors` / `meteors` / `meteorShowers` / `meteorShowerEvery` | Natural meteors can make craters (natural/replaceable blocks only) at night; high chance/showers can cause many meteors and lag; `meteorsAvoidClaims=false` allows checks in claimed/protected areas to be skipped. | Default chance 12%, showers 4 meteors per player on new moons; `Meteors.allowed()` protection when `meteorsAvoidClaims=true`; `Crater.fits()` limits to natural terrain; all settings OP-only and saved. | `SccServerConfig.settings()`, `Meteors.onServerTick()/allowed()`, `MeteorShowers.enabled()/showerDay()` |
| Lag / performance settings | `calcParallelJobs*` up to 4096; `calcTicksPerOperation*` min 1; `instantCrafts` up to 100,000; `parallelSteps` up to 32; `distRate*` up to 2,000,000,000; `wormholeCap` up to 1,000,000; `storage*` up to 1e18 / 2e9 / 1,000,000; `quarryLoadsWorkChunk`/`quarryLoadsOwnChunk` chunk loading; `factoryLog`/`stockHistory` record data; `orderTimeout`/`orderTimeoutMax` up to 604,800 s (or controlled Never); `/scc profile on` enables profiling overhead; `/scc drain` large radius; `/scc selftest`/`/scc meteor` heavy effects. | All are OP-only config changes; `clamp()` caps some values (see §3.5) but the command ranges above are the limits; there is no automatic rate limit or confirmation. | `SccServerConfig.settings()/clamp()`, `SccCommands.set()`, `SccProfiler`, `StorageTier`, `QuarryChunks.java` |
| `security=false` default | With security off any player can take/put/order/build on any network (`SccSecurity.may()` returns true); `trust`/`untrust` have no effect until security is enabled. | Switch to `security=true`; default is off (`SccServerConfig.security = false`), so a fresh server is open. | `SccServerConfig.settings()`, `SccSecurity.may()/mayId()/checkBreak()/mayJoin()` |
| Item creation/deletion via commands | No command directly gives/clears items; `/scc order` only starts recipes, `/scc selftest` creates temporary test stacks in a test network and clears containers only at restore positions, `/scc untrust` only changes rights. However `/scc order` can consume stock legitimately; `/scc unstick` can repeat a craft step; `/scc selftest`/`drain`/`meteor` modify blocks. | Safeguards are the permission checks, security rights, wireless-terminal requirement, plan verification, recipe/storage handling, `Crater.fits()`/`allowed()`, air requirement and `finally` restore as described above. There is no blanket “dry-run” or transaction rollback for a crash during a selftest or a job; review before using admin commands on a live world. | `SccCommands.java`, `SccOrderCommand.java`, `SccSelfTest.java`, `Crater.java`, `SccSecurity.java` |

---

## 5. For the 1.7.10 port

This section is design advice, not a description of 1.7.3. The current 1.7.10 project
(`versions/1.7.10`) is Forge 1.7.10, mod id `scc_unofficial`, package
`io.github.miguelsilvaporto.sccport`, and currently only has the Storage Hub block and tile entity
(`BlockStorageHub`, `TileEntityStorageHub`), storage flood fill (`StorageNetworkFinder`),
storage helpers (`StorageLogic`, `ItemKey`, `StorageSummary`) and tests. It has no commands
and no config yet. Scope steps (`SCOPE.md`) are storage network, terminal, wireless link,
autocrafting, calculator; later fluids/wireless terminals/machine recipes; not planned: Star
Forge/star tiers, Sky Harvester, armor/tools and newer-mod integrations.

### 5.1 Which original commands make sense, which later, which not

| Original command / setting family | 1.7.10 verdict | Suggested 1.7.10 action |
|---|---|---|
| `/scc help` | **Now** | Implement a small `/scc help` chat command listing only implemented subcommands; no GUI needed. |
| Original read-only network report (`/scc doctor` equivalent) / new `/scc storage` | **Now** | Add a read-only chat summary at the player’s position using the existing `StorageNetworkFinder.find(world, x, y, z)` and `StorageLogic.summarize()`/`StorageLogic.list()`; report connected inventories, slots used/total, item count and optionally the item list. Never modify inventories. |
| `/scc order <item> [amount]` | **Now/next**, only once terminal + autocrafting exist (scope steps 2–4) | Implement the command shell now if desired, but enable it only when the storage network and crafting planner exist. In 1.7.10 do the planning on the server from a snapshot of the inventories (`StorageLogic.list()`); do not copy the original client-side `RequesterPlanner`. Validate `amount` 1..1,000,000; use simulate-first operations (`StorageLogic.insert(..., true)`/extract simulate) and start a tick-driven job that consumes/produces atomically; never touch inventories in the command handler before a plan is verified. |
| New `/scc jobs` and `/scc cancel <job>` | **Suggested new (not in 1.7.3)** | Useful for the terminal step because 1.7.10 has no original SCC jobs GUI. `jobs` read-only list; `cancel` only marks a job cancelled and returns unfinished inputs through normal storage insert; if storage is full, leave items in the machine and report, never delete. |
| `/scc reloadconfig`, `/scc <setting> ...`, `/scc list` | **Later**, when a config system exists | If config is added, Forge 1.7.10 has `Configuration`; JSON/Gson like the original is also possible. Keep the original names/meaning where they apply (`orderTimeout` etc.), but do not expose settings for features that do not exist. All settings should be OP-level 2. |
| `power`, `powerFactor`, `controllerCapacity`, `controllerTransfer`, `calcEnergyPerTick*`, `forgeEnergy`, `harvestEnergy`, `requireController` | **Later, only if energy is added** | Energy/FE is not one of the five scope steps (and GTNH uses EU). Do not make the 1.7.10 storage/terminal require FE now. If energy is added later, copy the original defaults and formulas (`power` on, `powerFactor` 100, `power` off = free; controller capacity 4,000,000; transfer 100,000) and expose `/scc power on` / `off` and `/scc powerFactor`. |
| `security`, `/scc trust`, `/scc untrust`, `/scc rights` | **Later** (multiplayer access control, not required for core single-player/server storage) | Add with an owner/rights model if networks need protection; bits `take`/`put`/`order`/`build`, owner or OP may manage; persist in the hub/controller NBT, not in a config file. Do not make `trust` change item ownership. |
| `/scc guide` | **Later or not** | No manual content exists in 1.7.10 scope; a `/scc help` page is enough. If added, open a client GUI; never make it a server-only command that assumes a client screen exists. |
| `/scc selftest` | **Not** (or developer-only, separate from normal command) | It places/removes every block and can overwrite concurrent world changes; 1.7.10 has no reason to expose this to players. If needed for development, put it behind a separate dev-only command and do not ship it as a player command. |
| `/scc drain` | **Not** | 1.7.10 has no waterlogged block states; the original command repairs a newer-version bug. |
| `/scc unstick` | **Later only if autocrafting has machine locks** | If machine locks exist, implement with care: restore leftover items to storage with a full-storage fallback instead of deleting; never clear locks while silently discarding items. |
| `/scc profile` | **Later/optional** | Performance profiling can wait; if added, keep it OP-only and in-memory. |
| `/scc sky`, `/scc sky conjunction`, `/scc sky shower`, `/scc sky shower jump`, `/scc meteor`, `/scc balance`, star/forge/quarry/cradle/wormhole/distributor/chrono settings | **Not in the 1.7.10 scope** | Sky Harvester, Star Forge/star tiers and cosmos features are explicitly not planned (`SCOPE.md`); meteors/time jumps/craters are world-dangerous and tied to those features. `/scc balance` only makes sense if a balance data pack exists. Do not add these to 1.7.10 now. |

### 5.2 How to implement with Forge 1.7.10 `CommandBase`

- Create one command class (suggestion: `io.github.miguelsilvaporto.sccport.command.CommandScc`)
  extending `net.minecraft.command.CommandBase`, and register it from the mod with
  `FMLServerStartingEvent.registerServerCommand(...)` (add an `@Mod.EventHandler` method to
  `SccPort`; 1.7.10 Forge uses `FMLServerStartingEvent`, not the newer
  `RegisterCommandsEvent`). Source for current mod structure: `SccPort.java` (`preInit` only).
- Implement `getCommandName()` returning `"scc"`, `getCommandUsage(ICommandSender)` (short
  usage string), and `processCommand(ICommandSender sender, String[] args)`. Use
  `CommandException` with `ChatComponentTranslation` for errors and
  `sender.addChatMessage(new ChatComponentTranslation(...))` for replies (the current mod uses
  `player.addChatComponentMessage(...)` in `BlockStorageHub.onBlockActivated()` with a comment
  that `addChatMessage` crashes for fake players; be aware of that when replying to
  non-player/fake senders).
- **Permissions.** Forge 1.7.10 `CommandBase` has `getRequiredPermissionLevel()` and
  `ICommandSender.canCommandSenderUseCommand(int level, String command)`. Either:
  - use one `CommandBase` with `getRequiredPermissionLevel()` returning 0 and manually check
    `sender.canCommandSenderUseCommand(2, getCommandName())` before admin subcommands
    (`reloadconfig`, settings, any future `power`/`trust` administration), or
  - split admin subcommands into separate `CommandBase` classes with
    `getRequiredPermissionLevel()` returning 2 and register them separately (e.g.
    `sccadmin`). Mark OP commands clearly in `getCommandUsage()`.
  Check `args.length` before indexing and send usage on unknown subcommands.
- **Tab completion.** Override the tab-completion method of `ICommand`/`CommandBase` as your
  1.7.10 Forge API defines it (the exact parameter list differs between versions; **GUESS**
  only about the signature, not about `getListOfStringsMatchingLastWord`). Use
  `CommandBase.getListOfStringsMatchingLastWord(args, candidates)`:
  - first argument: subcommands filtered by permission;
  - `on`/`off` for boolean-like commands;
  - setting names for `/scc <setting>` and rights words `take`, `put`, `order`, `build` for
    `trust` (split the current token on commas and suggest remaining rights);
  - player names from `MinecraftServer.getServer().getConfigurationManager()` (exact 1.7.10
    field/method names are mapping-dependent: **GUESS**; use the server’s player list);
  - item names for `/scc order`: `Item.itemRegistry.getKeys()` (1.7.10 item registry) filtered
    by the current prefix; optionally put items present in the player’s nearby storage first,
    but a full scan must stay cheap or be cached;
  - `amount`: suggest small common values (`1`, `8`, `16`, `32`, `64`) after the item ID.
  Tab completion must never perform world edits or expensive network scans on every keystroke.
- **Command safety rules for the port** (from the original’s risks):
  - Read-only commands (`help`, `storage`, `jobs`, `list`) may inspect inventories with
    `StorageLogic.summarize()/list()` only.
  - `/scc order` must validate the item against `Item.itemRegistry`, validate amount
    1..1,000,000 (and clamp by available ingredients), plan without changing anything
    (`StorageLogic.insert(..., true)` for space simulation; do not call `extract` unless you
    understand it mutates), and only then start a job that ticks on the server. Never call
    `setInventorySlotContents` or `setBlock`/`destroyBlock` directly in a command handler.
  - If storage is full or a job fails, return items to storage with a full-storage fallback
    (leave them in the machine/inventory rather than spawning `EntityItem` or deleting them).
  - Do not port `/scc selftest`, `/scc drain`, `/scc meteor`, `/scc sky ...` to 1.7.10; they
    edit the world or time and belong to features outside the scope.
- **Suggested names for 1.7.10** (some are new; marked):
  - Keep the root `/scc` to match SCC 1.7.3 (mod id is `scc_unofficial`, but players and the
    original guide use `/scc`; **GUESS** no conflict check was done).
  - `/scc help`
  - `/scc storage` or `/scc network` (**new**) — read-only summary of the storage network at
    the sender/player; `/scc storage <player>` could be OP-only if needed.
  - `/scc order <item> [amount]` — same name/syntax as original, only after terminal and
    autocrafting exist.
  - `/scc jobs` and `/scc cancel <id>` (**new**, optional) — read-only list/cancel.
  - `/scc reloadconfig` and `/scc <setting> [value|on|off]` — later, when config exists.
  - `/scc power [on|off]` and `/scc powerFactor <0..10000>` — later, only if FE/EU energy is
    implemented.
  - `/scc trust <player> [rights]`, `/scc untrust <player>`, `/scc rights` — later, if
    multiplayer security is added.
  - Do **not** add `/scc give`, `/scc take`, `/scc clear` or `/scc fill`: they would create
    or delete items by design and are not in SCC 1.7.3.

---

## 6. Not found or unclear

1. **No command to cancel or list jobs, give items, set time/weather, heal, kill or teleport**
   in SCC 1.7.3. The complete `Commands.literal("...")` search below has no such node; jobs are
   managed in the original’s GUIs (`TerminalBlockEntity`, `JobsPanel`), not by chat commands.
2. **`/scc unstick` and item return.** The chat text `scc.cmd.unstick` says “whatever is left
   inside goes back to storage”, but `ProcessingCalculatorBlockEntity.clearStepFilter()` only
   resets flags and does not move items or set `leftoverPending`; the actual return path in
   normal job/machine flow (`abandon()/tickLeftovers()`) was not observed end-to-end in game.
   Treat the return as unproven from the command code alone.
3. **`calcEnergyPerTick` units.** The help text says “FE per tick a device moves”
   (`SccServerConfig.settings()`), but `ProcessingCalculatorBlockEntity.tickEnergyFuel()`
   divides `tier().energyRate()` by `max(1, 20 / max(1, intervalTicks))`, which averages to
   `energyRate / 20` FE/t when the operation interval is at most 20 ticks (and less at longer
   intervals). `TransferCalculatorBlockEntity` uses the value as a per-operation budget
   (`moveEnergy()/serverTick()`). The exact intended unit is not stated consistently in the
   source; the formulas above are what the code does.
4. **`requireController` name versus behaviour.** With `power=true`, a network without a
   controller is still offline `nocontroller` even when `requireController=false`; only
   `power=false` + `requireController=false` makes a controller-less network online
   (`NetworkScanner.checkPower()`). Whether this is intentional is not documented.
5. **Controller transfer live change.** `controllerTransfer` is captured in the controller’s
   `EnergyStorage` maxReceive when the buffer is created; existing controllers do not recreate
   the buffer on a transfer change (only `controllerCapacity` changes do, in `bill()`). The
   network-storage refill uses the live `controllerTransfer * 20`; exact in-game effect on an
   existing controller’s external FE ports was not run/observed.
6. **`/scc` root with no arguments** has no handler; the exact Brigadier/vanilla error text was
   not observed. Command literal case sensitivity (camelCase registration versus lowercase
   `find()`/help lookup) was not tested in game. The five separate `RegisterCommandsEvent`
   handlers that each call `register` with a root `Commands.literal("scc")` (§1.2) were not
   run; how the dispatcher combines them is inferred from the source structure (**GUESS** that
   all children remain available).
7. **`/scc order` client dependency.** Planning runs on the player’s client
   (`RequesterPlanner.handle()` responds only to `PlanRequestPayload`; queue max 48, slice
   4 ms/frame, max busy 4 s, max age 25 s, 4 tries). If the client is slow or does not answer,
   the server has no timeout message; the pending `OPEN` entry is only cleaned lazily and
   expires after 60 s. `SccOrderCommand.planned()` polls the first pending entry for the
   player, not a request id; with rapid multiple orders the FIFO pairing can differ from the
   order of answers. Not observed in game.
8. **`/scc selftest` failure count.** `SccSelfTest.run()` appends a final `total` line with
   `ok = failures == 0`; `SccCommands.selftest()` counts every `!ok()` line as a failure and
   sends it in chat, so when there are failures the summary line is also counted/messaged.
   Minor reporting quirk; not observed in game.
9. **`/scc drain` “loaded chunks”.** Code uses `ServerLevel.hasChunk(x, z)` and then
   `getChunk(x, z)`; the exact vanilla 1.21 loaded/available semantics of `hasChunk` were not
   run-tested. The help text calls them loaded chunks (`scc.help.cmd.drain.more`).
10. **Balance overrides and `/scc reloadconfig`.** `SccBalance` reads data packs via the
    resource reload listener; `/scc reloadconfig` does not touch balance files. `SccBalance`
    tier values are overridden by `calc*` server settings in `withConfig()`, which can make
    `/scc balance` show `[server config]`; exact data-pack reload timing on a dedicated server
    was not run-tested.
11. **1.7.10 API details.** The exact 1.7.10 Forge method signatures for
    `addTabCompletionOptions`/player-list access are mapping-dependent and were not compiled or
    tested in this task; anything marked **GUESS** in §5 should be checked against the 1.7.10
    workspace before coding.
12. **`SccConfig` client values.** The client config has 100+ fields; only the fields relevant
    to server sync were traced (`orderTimeout`, `enchantedAsIngredients`,
    `orbitHideFromOthers`). Its full GUI wiring is outside this task.

---

## 7. Literal audit

A search of the whole decompiled source tree
(`fonte-1.7.3`, `--include=*.java`) for `literal("` gives:

- **116 occurrences** in total.
- **38** are `Commands.literal("...")` — command-tree literal nodes.
- **78** are `Component.literal("...")` — chat/UI component text, not commands.
- No other `...literal("` prefix exists.

The 38 `Commands.literal("...")` occurrences are all covered in §1. Listed by file/literal:

| File | Literal | Occurrences | Covered by |
|---|---|---|---|
| `network/SccCommands.java` | `scc` (root) | 1 | §1.1 command table; root notes |
| | `power`, `on`, `off` | 3 | `/scc power` row (and §3 `power`) |
| | `list` | 1 | `/scc list` |
| | `reloadconfig` | 1 | `/scc reloadconfig` |
| | `profile`, `on`, `off`, `reset` | 4 | `/scc profile` |
| | `doctor` | 1 | `/scc doctor` |
| | `selftest` | 1 | `/scc selftest` |
| | `unstick` | 1 | `/scc unstick` |
| | `drain` | 1 | `/scc drain` |
| | `on`, `off` (inside the settings loop) | 2 | `/scc <setting>` row |
| | `orbitvisuals`, `status`, `on`, `off` | 4 | `/scc orbitvisuals` |
| | `trust` | 1 | `/scc trust` |
| | `untrust` | 1 | `/scc untrust` |
| | `rights` | 1 | `/scc rights` |
| | `guide` | 1 | `/scc guide` |
| `network/SccOrderCommand.java` | `order` | 1 | `/scc order` |
| `network/SccHelp.java` | `help`, `settings` | 2 | `/scc help` |
| `data/BalanceLoader.java` | `scc`, `balance` | 2 | `/scc balance` |
| `cosmos/Meteors.java` | `scc`, `meteor` | 2 | `/scc meteor` |
| `cosmos/MeteorShowers.java` | `scc`, `sky`, `shower`, `jump` | 4 | `/scc sky shower`, `/scc sky shower jump` |
| `star/SkyEvents.java` | `scc`, `sky`, `conjunction` | 3 | `/scc sky`, `/scc sky conjunction` |
| **Total** | | **38** | all covered |

Additional command nodes are generated, not literal-string calls in the `literal("...")`
search:

- **190 setting literals** registered in a loop from `SccServerConfig.settings()` via
  `Commands.literal(var4.name())` in `SccCommands.onRegister()`; every one is in §3.
- **12 argument nodes** (`Commands.argument("...")`): `target` (`Meteors.java`), `chunks`,
  `value`, `player`, `rights`, `player` (`SccCommands.java`), `chapter`, `head` (`SccCommands.java`),
  `page`, `command` (`SccHelp.java`), `item`, `amount` (`SccOrderCommand.java`). Each is shown
  in the syntax column of §1.1.
- Dynamic argument values and command branches (`on`/`off` for the setting loop, the setting
  names themselves) are covered by the `/scc <setting>` row and §3.

Every `literal("...")` occurrence in the source is therefore accounted for: 38 command literals
covered in the command table, and 78 `Component.literal("...")` occurrences are non-command
display strings.
