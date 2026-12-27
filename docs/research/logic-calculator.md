# Super Cool Calculator 1.7.3 — Logic Calculator node editor (study)

Porting reference for the **Logic Calculator** in the 1.7.10 GTNH port.
Original Java paths are relative to `fonte-1.7.3/de/scc/calculator/`; asset paths to
`x/` (`assets/scc/...`, `data/scc/...`). SCC 1.7.3 is MIT by XxRonaldxX (2026);
files and texts ported or adapted keep that credit
(`licenses/SuperCoolCalculator-1.7.3-LICENSE.txt`). No game or server was started for
this note; all observations below come from the decompiled 1.7.3 sources and assets.

## 1. Original files, block, assets, recipe and texts

### 1.1 Files

- Block/entity: `network/LogicCalculatorBlock.java`,
  `network/LogicCalculatorBlockEntity.java`.
- Plan model, share codes, routes: `network/LogicPlan.java`.
- Packets: `network/LogicPayload.java` (server → client: `OPEN=0`, `LIVE=1`,
  `SAVED=2`), `network/LogicEditPayload.java` (client → server: `SAVE=0`, `PING=1`,
  `CLOSE=2`, 5-tick per-player save throttle, 98,304-char plan limit, 256-entry
  throttle map cleanup).
- Templates: `network/LogicTemplates.java`; radio: `network/LogicRadio.java`.
- Editor: `client/screen/LogicEditorScreen.java` (5,305 lines), template/library
  preview `client/screen/LogicPreview.java` (111), library preferences and files
  `client/LogicLibrary.java` (201), generic item picker
  `client/screen/ItemPickerScreen.java`, guide entries in `client/guide/Guide.java`
  (`GuideScreen` template cards too), Jade provider `compat/jade/LogicCalculatorProvider.java`.
- Recipe (1.7.10 shape): `x/data/scc/recipe/logic_calculator.json` —
  `GCG / PRP / GQG` → 1 `logic_calculator`: G = gold ingot ×4, C = comparator,
  P = repeater, R = `requester`, Q = quartz. No advancement condition beyond the
  requester. No tier variants: one block only.

### 1.2 Block, model, placement, redstone

- `SccRegistry.block("logic_calculator", () -> new LogicCalculatorBlock(deviceProps()))`.
  `deviceProps()`: hardness 2.0, resistance 6.0, metal sound, no occlusion;
  `lightLevel` is not set on the block (0).
- State: horizontal `FACING` (north/east/south/west). Placement uses
  `context.getHorizontalDirection().getOpposite()` (opposite of the player's
  horizontal look, not the clicked face). In 1.7.10: yaw mapping
  `0->north(2), 1->east(5), 2->south(3), 3->west(4)` (same as furnace).
- Model `x/assets/scc/models/block/logic_calculator.json`: 13 boxes identical in
  geometry to the Breaking/Transfer Calculator model (`[0,0,2]..[16,14,14]` body,
  feet/posts/back and top blocks). Texture map: north and south = front/back,
  east/west = side, up = top, down = back; particle = side. Body front, back and
  top faces carry `block_light`/`sky_light` 15 (`neoforge_data` fullbright).
  16×16 PNGs: `logic_calculator_front.png`, `_back.png`, `_side.png`, `_top.png`.
- Right-click opens the editor unless the item is a cable/connector part; the
  original `useWithoutItem` only runs with an empty or non-block-using hand, then
  opens `LogicPayload.open` for a `ServerPlayer` after
  `SccSecurity.check(player, network, Right.BUILD)`.
- `isSignalSource() == true`; `getSignal`/`getDirectSignal` return the tile's
  per-side output (0..15) for the opposite side. `LogicCalculatorBlockEntity`
  stores `int[6] signal` (direction `get3DDataValue`), clamped 0..15, saved in NBT
  `Signal`/`signal`, synced via neighbour updates when changed.
- `setPlacedBy` gives the tile the placer's UUID (`owner`). Jade shows "Empty plan"
  or "`%s` nodes, `%s` actions active" (`scc.jade.logic.empty/nodes`).

### 1.3 Creative tab, NEI/JEI, power, security, settings

- Creative tab: original `SccRegistry.tabOrder()` moves `logic_calculator` right
  after `requester` (`moveAfter(..., REQUESTER, LOGIC_CALCULATOR)`), before
  `interface`.
- JEI: only the vanilla shaped recipe, no dedicated category.
- Upkeep (`SccPower.rawCost`): logic calculator = **100** hundredths of FE/t
  (1 FE/t), not tiered. `SccPower.costOf` multiplies by server `powerFactor`.
  Network requires power/controller according to the existing server settings.
- Original `SccServerConfig` has **no logic-specific setting**. Its `security`
  (rights), `power`, `requireController`, `powerFactor` apply to it like every
  other network block. There is no per-plan setting in the server config.
- `SccSecurity`: `BUILD` right to open editor actions and save plans; `TAKE` also
  required for any plan containing a `surplus` node (`rightstake` error). Ops
  (permission level 2) and the controller owner bypass; default `security=false`
  allows everyone.

### 1.4 Texts

Original EN/PT logic texts are 575 keys (`block.scc.logic_calculator`,
`scc.tip.logic_calculator`, `scc.msg.logic.message`, `scc.jade.logic.*`,
`scc.logic.*` including `help`, `desc`, `io`, `eg`, `node`, `param`, `ptip`,
`port*`, `op`, `side`, `mode`, `what`, `jobend`, `player`, `night`, `destroy`,
`route`, `tpl`, `lib`, `import`, `export`, `err`, `fix`, `status`, `save`,
`rail`, `inspector`, `empty`, `value`, `sum`, `status` and template messages) plus
the guide keys `scc.guide.automation.logic*`. The complete EN list is reproduced
in the appendix; `assets/scc_logic/lang/en_US.lang` and `pt_BR.lang` carry all of
them verbatim (one Portuguese word "buffer" changed to "armazenamento" to keep
the translation test rule). The editor uses no custom sounds; buttons play the
shared `gui.button.click` / SCC UI click sound.

## 2. `LogicPlan` — model, encoding, validation, routes, share codes

### 2.1 Constants

- `HEADER = "SCCLOGIC1"`; `MAX_NODES = 96`; `MAX_LINKS = 256`;
  `MAX_TEXT = 98304` (plan and share text); `MAX_ROUTE_ENTRIES = 16`;
  `MAX_OWN_INPUTS = 9`; `MAX_MESSAGE = 120`; `MAX_COORD = 20000`;
  `MAX_NOTE = 300`; `MAX_CHANNEL = 32`; `MAX_BLINK = 1200`; `MAX_RANGE = 64`;
  `MAX_RATE = 1024`; `SHARE_PREFIX = "SCC-LOGIC:"`.
- Ops: `COMPARE_OPS = {"<","<=","=",">=",">","!="}`,
  `MATH_OPS = {"+","-","*","/","min","max"}`, `SIDES = {"all","down","up","north",
  "south","west","east"}`, `TARGET_SIDES = {"down","up","north","south","west",
  "east"}`.
- `PERIOD = 10` ticks (twice a second); plans containing a `blink` node are
  evaluated every tick (`needsTicks()`), live values still sent only on the
  10-tick evaluation.

### 2.2 Node types (kind, inputs, outputs, defaults)

| type | kind | inputs | outputs | params (default) | memory |
|---|---|---|---|---|---|
| stock | SOURCE | — | out | item="" | no |
| onorder | SOURCE | — | out | item="" | no |
| power | SOURCE | — | out | — | no |
| redstone | SOURCE | — | out | — | no |
| clock | SOURCE | — | out | secs=10 | no |
| daytime | SOURCE | — | out | night=0 | no |
| const | SOURCE | — | out | value=1 | no |
| jobs | SOURCE | — | out | — | no |
| machine | SOURCE | — | out | pos="", what=idle | no |
| jobend | SOURCE | — | out | item="", what=done | no |
| radio_rx | SOURCE | — | out | channel="" | no |
| player | SOURCE | — | out | name="", what=online, range=16 | no |
| compare | LOGIC | a,b | out | op="<", a=0, b=1000 | no |
| and | LOGIC | a,b | out | a=1, b=1 | no |
| or | LOGIC | a,b | out | a=0, b=0 | no |
| xor | LOGIC | a,b | out | a=0, b=0 | no |
| not | LOGIC | a | out | a=0 | no |
| math | LOGIC | a,b | out | op="+", a=0, b=0 | no |
| delay | LOGIC | in | out | secs=5, in=0 | yes |
| edge | LOGIC | in | out | in=0 | no |
| latch | LOGIC | set,reset | out | set=0, reset=0 | yes |
| counter | LOGIC | in,reset | out | in=0, reset=0 | yes |
| blink | LOGIC | on | out | on=1, high=5, low=5 | no |
| order | ACTION | on,target,route | busy | item="", mode=fill, on=1, target=1000, amount=64, batch=0, cooldown=10 | no |
| redstone_out | ACTION | in | — | side=all, mode=switch, in=0 | no |
| message | ACTION | on | — | text="", to=owner, style=chat, cooldown=30, on=0 | no |
| display | ACTION | in | — | in=0 | no |
| radio_tx | ACTION | in | — | channel="", in=0 | no |
| calc | ACTION | on | out | pos="", on=1 | no |
| surplus | ACTION | on | out | item="", keep=1000, side=down, rate=64, destroy=0, on=1 | no |
| route | ROUTE | — | route | n=0 (plus e0..e15 entries) | no |
| note | NOTE | — | — | note="", color=0, w=180 | no |

Port mapping: `portKind(type, port, out)` returns `route` for name `route`; output
is `bool` for `compare,and,or,xor,not,edge,latch,blink,daytime,clock,jobend,order,
calc`; inputs `on/set/reset` are bool; `a/b` bool for and/or/xor; `in` bool for
not/edge/counter; everything else num. `boolOut(node)` is `machine` with
`what!=fill`, `player` with non-blank name, else bool output kind.

### 2.3 Text format and validation

- `encode()`: line 1 `SCCLOGIC1`; one `N <id> <type> <x> <y> <params>` per node,
  params `key=value` separated by `;`, escaped with `%XX` for `% ; = space
  newline CR tab` and any char < 0x20; one `L <from> <out> <to> <in>` per link.
  `decode` skips blank/`#` lines, requires header, splits `N` by max 6 fields and
  `L` by spaces, caps 96 nodes / 256 links, returns null on malformed number or
  missing header.
- `validate()` checks in order: nodes≤96; links≤256; every node kind known
  (`type`); id 1..100000 unique (`id`); |x|,|y|≤20000 (`coord`); ≤48 params, key
  ≤16 chars, value ≤2048 chars (`params`); `text`≤120, `note`≤300, `channel`≤32,
  `name`≤32 (`params`); non-empty `pos` parses as `x,y,z` with |x|,|z|≤30,000,000
  and |y|≤4096 (`params`); route entries ≤16 (`params`); every link endpoints
  exist and differ, out index in source outs, in index in target ins (`link`),
  route-kind link iff target input name is `route` (`routelink`), each target
  input linked at most once (`double`); finally `order()==null` → `cycle`.
- `order()`: Kahn topological sort. Links into a node whose kind has
  `memory==true` (`delay`, `latch`, `counter`) are **not** ordering constraints,
  so feedback loops through them are allowed; all other cycles fail.
- `parsePos` accepts `x,y,z` trimmed ints in those bounds; `posText` writes
  `x,y,z`. `parseNum` trims/parses long, 0 on error/empty.

### 2.4 Routes

`RouteEntry(item, recipeId?, category?, count, inputs, counts)`:
- Known recipe: `own()==false`, non-null `recipeId`, `category==null`, count 0,
  empty inputs/counts. Encoded `R\t<item>\t<recipeId>` (recipeId non-blank,
  ≤256).
- Own machine recipe: `own()==true`, `recipeId==null`; encoded
  `O\t<category>\t<item>\t<count>[\t<input>\t<count>...]`; `count` clamped 1..4096;
  up to 9 inputs each clamped 1..4096. Category must be a resource location
  accepted by `ownCategoryAllowed(cat)`: not `minecraft:crafting`, not
  `scc:extra*`, not `CustomRecipe.isCustomCategory`, not external (`CraftStep.
  isExternal`).
- `routeEntries(node)` decodes `e0..e{n-1}` with `n` clamped 0..17 (at most 17
  read, 16 enforced by validation/set); `setRouteEntries` clears existing `e<digit>`
  params and writes `eN` + `n`; `routeText(node)` returns one encoded entry per
  line, replacing own-recipe ids with `O\tscc:logic/<nodeId>/<index>\t...` when
  handed to the planner (`isOwnRecipeId`).

### 2.5 Share codes and missing mods

- `shareCode(text)`: UTF-8 bytes, CRC32 of uncompressed bytes written big-endian
  (4 bytes), then zlib `Deflater(9)` stream, base64 URL-safe without padding,
  prefixed `SCC-LOGIC:`. `unpack` accepts text containing the prefix anywhere,
  takes URL-safe/base64 chars after it, rejects >196,608 encoded chars
  (`toolarge`), bad base64/<5 bytes/CRC mismatch/inflate error (`damaged`),
  inflates capped at 98,304 bytes (`toolarge`), otherwise returns text.
  Raw text containing `SCCLOGIC1` is accepted up to 98,304 chars; otherwise
  `notcode`; blank → `empty`.
- `missingMods(plan)`: scans `item` params and `eN` route params; for each item id
  prefix checks item registry and fluid registry; unknown namespace counted in a
  `TreeMap`. Own/route text is also scanned by colon-containing parts if entry
  decoding fails. Used only to warn "`scc.logic.import.mods`" (shown in red in the
  editor when items are missing).

## 3. Block entity — evaluation and all actions

### 3.1 State and persistence

- Fields: `plan`, `planText` (default `"SCCLOGIC1\n"`), cached topological
  `order`, `inbound` map keyed `(nodeId<<8)|inputIndex`, `owner` UUID, `tick`,
  `values` (`nodeId -> long[]`, always one value for nodes), `state` (`nodeId ->
  long[]` memory), `errors` (`nodeId -> error text`), `jobs` (`nodeId -> CraftJob`),
  `signal[6]`, `viewers` (UUID → expire game time, TTL 80 ticks),
  `activeActions`, `everyTick`, transient `radioScope`, `pendingEdges` set,
  `gapBase` map.
- `setPlan` detaches state/values/errors/jobs for nodes whose `type|item` changed
  (keeping memory of unchanged nodes), sets `everyTick = plan.needsTicks()`, builds
  `order` (empty if cycle), inbound lookup.
- `applyFromEditor(player, text)`: text non-null ≤98,304; decode; validate; any
  `surplus` needs TAKE right; set plan; first save sets owner; log plan saved.
- NBT: `plan` string (text), `memory` compound of long arrays keyed by node id,
  `signal` int array (6, clamped 0..15), `owner` UUID. Load: invalid/undecodable
  plan falls back to empty `SCCLOGIC1\n`; restores memory/signal/owner. Port must
  not query the world before `blockExists` in load/validate.
- `getUpdateTag` removes `plan`/`memory`, only writes node count (port: no
  metadata sync packet with full plan; client uses payload).

### 3.2 Tick cadence and evaluation

- `serverTick`: `(++tick + (posAsLong & 7)) % 10 == 0` → evaluate `sendLive=true`;
  if plan `everyTick` (contains `blink`) evaluate on every tick with `sendLive =
  due` (live only on 10-tick boundary). Evaluation order = topological `order`.
- Inputs: for each input index, follow inbound link and take source node's value
  at out index (0 if missing); unconnected input = `node.num(inputName)` (default
  or stored param).
- After computing value `v`, store `[v]`; count active actions using `isActive`
  (order: v!=0; redstone_out: v>0; message/radio_tx: input[0]!=0; calc: v==0 and
  has input; surplus: v>0).
- Signal array = max per side from redstone_out nodes (clamped 0..15); if any side
  changed, mark dirty and call `updateNeighborsAt` for the block and all six
  neighbours.
- Errors are stored per node (`errors.put`) and sent live; exceptions in compute
  become `"internal"` and value 0.
- `sendLive` sends `LogicPayload LIVE` to viewers whose expiry ≥ now, in same
  world, removes stale viewers; `liveText` lines: `S\t<activeActions>\t<errors>`,
  `V\t<nodeId>\t<value>`, `E\t<nodeId>\t<error with newlines replaced>` and
  `B\t<nodeId>\t1` for active blinker nodes. `watch(player)` puts viewer expiry
  now+80; `unwatch` removes.
- Some nodes cache values on non-period ticks: if not the 10-tick evaluation and
  a previous value exists, `stock,onorder,power,jobs,machine,player` return the
  previous value and `surplus` returns 0 (so expensive scans only happen on the
  10-tick pass). Everything else still computes each tick (needed for blinker
  timing/edge/counter etc.).

### 3.3 Node semantics

- `stock`: decode `item`; item: network stock count of exact key; fluid: network
  fluid count in mB. Missing item key → error `noitem` and 0. (Port: stock of
  fluid counts mB via `NetworkFluids`; explicit item stock via `NetworkView.count`.)
- `onorder`: sum of outstanding amounts of the item across all network terminals'
  active+queued craft jobs. Port has no terminal job queue: uses active
  `ProcessingOrderJob`s anchored in the network view plus (documented) the
  remaining amount; fluid returns 0.
- `power`: `round(min(1, stored/capacity)*100)`, 0 if capacity≤0.
- `redstone`: max of `level.getSignal(neighborPos, opposite)` over six neighbours,
  ignoring sides where this block's own `signal[dir]>0`.
- `clock`: `secs` clamped 1..86400; returns 1 when `gameTime % (secs*20) <
  (everyTick ? 1 : 10)`, else 0 (pulse stays on for one evaluated tick).
- `daytime`: `isDay()` XOR `night!=0` → 1 during day (night=0) or night (night≠0).
- `const`: `num("value")`.
- `jobs`: sum of each terminal's active+queued job count. Port: active
  `ProcessingOrderJob` count anchored in the network.
- `machine`: processor at parsed `pos` in network processors (error `nocalc` if
  no/invalid pos, `calcgone` if not found). `what=idle`: 1 when calculator holds
  no job, not still working and machine not running else 0. `what=full`: 1 when
  fill ≥100. `what=fill`: integer 0..100 of machine inventory fullness: sum over
  item handler slots of `min(65536, slotLimit or stack max)` as capacity and
  `min(cap,count)` as used; no inventory → error `noinventory`, 0. Port: fill is
  computed on the machine target's inventory (or front block inventory) using
  available port APIs; idle uses calculator `isWorking()`/active engine/external.
- `jobend`: memory[2] (seq, initialized); polls global `JobEndLog.latest()`
  (global sequence of finished terminal jobs). On first eval records latest and
  initialized=1, returns 0. If latest ≤ saved seq returns 0. Else examines ends
  since saved seq with terminal positions belonging to this network, item match
  if node item set (`item` or same item ignoring damage? original
  `item.equals(other) || item.item()==other.item()`), not cancelled, and `what`:
  `done` only ok, `failed` only not ok, `any` either; returns 1 for one evaluation
  if any match. Saves latest seq. Port: add `LogicJobLog` recording finished
  network orders with anchor = terminal/logic block; match by network sites.
- `radio_rx`: channel non-blank else error `nochannel` 0; read `LogicRadio`
  value for scope (owner UUID or FTB team) and channel within 25 ticks (returns
  max value from senders sent at time ≤ now and ≥ now-25).
- `player`: `what=near`: range clamp 1..64, count non-spectator `ServerPlayer`s
  within range of block centre matching optional name (case-insensitive), else
  online: if name blank count all online players, else 1 if named player online.
- `compare`: `<,<=,=,>=,>,!=`; default `<`.
- `and/or/xor/not`: boolean on long !=0.
- `math`: saturating `+,-,*`; `/` truncating integer division (x/0=0,
  MIN/-1=MAX); min/max; default +.
- `delay`: memory[3]: [lastInput, changedAt, output]. If input changed, store
  input and now. If `now - changedAt >= secs*20` store output=input. Return
  memory output. `secs` 0..86400.
- `edge`: memory[1]; output 1 only on transition 0→nonzero (at evaluation
  cadence); stores current as 0/1. Note: with a 10-tick cadence pulses last one
  evaluation (10 ticks) unless a blinker makes everyTick; matches original.
- `latch`: memory[1]; Reset (input1) wins and clears; else Set (input0) sets 1;
  returns state.
- `counter`: memory[2] = [count, lastInput]; Reset (input1) clears count; else if
  input≠0 and last==0 count++ (saturating long wrap not guarded); stores last;
  returns count.
- `blink`: memory[1] (start time). Input 0 clears memory and returns 0. On first
  nonzero input, start=now+1. `high`/`low` clamp 0..1200: high=0 → 0; low=0 → 1;
  else `floorMod(now - (start-1), high+low) < high` → 1. Needs `everyTick`.
- `calc`: processor at `pos` (same lookup/errors as machine). If input==0:
  `processor.holdByLogic(now+25)`, memory[1]=1, returns 0. If input!=0: clear hold
  if memory was set; returns `processor.logicPaused() ? 0 : 1` (1 while runs).
- `surplus`: if input 0 returns 0. Decode item; missing → `noitem`; fluid →
  error `nofluid` and 0. `keep=max(0,num("keep"))`; excess = stock - keep; if ≤0
  clear error and 0. `limit=min(excess, clamp(1..1024, num("rate")))` items per
  evaluation, chunked to item max stack size. `destroy==1`: extractFree-like
  removal from network up to limit (port: extract from network into nothing; log
  at most once per 1200 ticks). Else side direction (`sideOf` defaults DOWN), target
  = block at side; if target is a network block or a storage connector's
  storagePos → error `loop`; no item handler → `notarget`. Simulate insert up to
  limit (stacked), then extract from network and insert for real; remainder
  returned to network/giveBack; moved >0 marks network stale; moved==0 → error
  `targetfull`. Returns moved.
- `order`: memory[5] = [onPrev, backoffUntil, busyUntil, failures, failStreak].
  Clamp target input `(input1)` 0..Long.MAX/4. Edge detection `on && !prev`;
  `mode=edge` queues an edge event (`pendingEdges`) when turning on. If item key
  valid and network:
  - `watchJob`: drop job if terminal no longer has it; if finished: cancelled →
    clear errors; failed → failures++ (cap 30), backoff = min(600, 30 <<
    min(failures-1,5)) seconds, error=job status; else clear errors/streak.
  - If backoff expired and no active job: clear busy; if edge mode or (on and
    `target - stock - onOrder > 0`): gap retry: if still before backoff but
    previous failure error was `missing...` and network stock now covers the
    missing ingredient snapshot (`gapBase`), allow retry early by resetting
    backoff. For edge mode consume pending edge (return 0 if none) and order
    `max(1,amount)`; otherwise require on, compute `gap=target-stock-onOrder`; if
    ≤0 clear errors/busy and return 0; `gap=min(gap,100000)`; batch 0..99999:
    `step` mode → min(gap,max(1,batch)); else if batch>0 round gap up to multiple
    of batch. Clamp order 1..100000. Need terminal in view else error `noterminal`
    backoff 100 ticks; planner player = owner online? Original requires any
    planner player from `FuelOrders.request` (prefers owner, falls back to any
    online); if none error `noplanner` backoff 100 ticks. On success busyUntil
    now+600, backoffUntil now+max(1,min(86400,cooldown))*20, return 1. Else
    (no gap): if error existed and failures/streak >0 bring backoff earlier;
    clear gapBase/streak; return 0. If item missing → `noitem`; if job active →
    return 1.
  - `acceptPlan(nodeId, planText)`: called when client planner finishes or a
    result arrives. Only if node `order` and busyUntil > now. Set busyUntil=0.
    `#route:` failure text → refused with route text; `#gap:` → refused with up to
    4 `count x i:<item>` entries; else parse CraftJob; invalid → `norecipe`; if
    result doesn't match node item or node item's result → ignore; verify plan
    against network view: missing ingredients map → refused with gap text
    (sorted? order of map); else find terminal; start tracked job; null → refused
    `rejected`; success: set job routes, release result, store job, clear
    failures, log order. `refused` increments failures, backoff = max(30<<min(n-1,
    4), cooldown) seconds capped 600 (min cooldown *20), logs.
  - Port: planning is server-side on `OrderWorker`; on success executes
    immediately (table-only plans via `CraftExecutor`; machine plans via
    `ProcessingOrders.start` and store `ProcessingOrderJob`). `#route`/`#gap`/
    refusal semantics ported to local planning result; need no online player
    (documented difference; terminal still required).
- `redstone_out`: `v=clamp(input0,0,15)`; mode != level and input!=0 → 15; side
  `all` or direction name sets `signal[side]=max(current,v)`; returns v.
- `message`: memory[2] = [onPrev, nextAt]. On rising edge and now≥nextAt: set
  nextAt=now+clamp(1..86400,cooldown)*20; text truncated to 120; message
  `scc.msg.logic.message` = `[<block title>] <text>`; `to=all` all online players
  with TAKE right; `to=owner` owner player if online; `style=bar` action bar
  (`displayClientMessage(text,true)`), else chat. Port: chat via
  `addChatMessage`; action bar via `S01PacketChatMessage`? 1.7.10 has
  `EntityPlayerMP` action bar? Check port's existing action bar helper (likely
  `SccNotices` or `Order`); if none use `ChatComponentTranslation` chat and
  `S02PacketChat` action bar? 1.7.10 vanilla has no action bar packet; mods may
  use `ChatComponentText` via `S02PacketChat` type 2? Actually 1.7.10
  `S02PacketChat` only type 1; action bar can be sent with `S02PacketChat`? 1.7.10
  added action bar in 1.8. Forge 1.7.10 has `ChatComponentTranslation` etc. Search
  port for "bar".
- `display`: returns input value (UI draws it big).
- `radio_tx`: channel non-blank else error `nochannel`; sends input value on
  `LogicRadio` under key `dimension@posAsLong#nodeId` with timestamp now; returns
  input value.
- `note`: always 0, never evaluated useful.

### 3.4 Radio, templates, library, preview

- `LogicRadio`: per-server channels map `(scope, channel trimmed lowercase) ->
  senderKey -> Sent(value, at)`; scope = owner UUID (`p<uuid>`) or FTB team
  (`t<team>`) if optional FTB Teams present; `FRESH=25` ticks; `read` returns max
  value of fresh entries (sent at ≤ now); `senders` counts fresh; stale entries
  removed on read. Port: no FTB Teams dependency; scope = owner UUID only
  (`p<uuid>`) when owner non-null; channels across dimensions and networks on the
  same server. Sync via `WeakHashMap<MinecraftServer,...>`; cleanup on stop.
- `LogicTemplates.IDS = {iron_alarm, keep_stock, overflow, power_saver,
  night_shift, storage_display}`. Each builds nodes with fixed ids/coords/params
  and links (documented in §5). `key(itemId)` returns item key encode if item
  registered else empty. Iron route: if iron ingot+raw iron exist and
  `mekanism:dust_iron` exists → own entries: dust_iron (category
  `mekanism:enriching`, output 4, inputs raw_iron×3), iron_ingot (category
  `minecraft:smelting`, output 1, inputs dust_iron×1); else if iron_ingot+raw
  iron exist → iron_ingot (category `minecraft:blasting`? Actually code uses
  `minecraft:blasting`, inputs raw iron, output 1). Port 1.7.10 GTNH: raw iron
  doesn't exist; template uses empty route if raw iron missing, or adapts to
  `minecraft:iron_ore` with `minecraft:furnace`? We will build the route only
  when required items exist; with GTNH we can additionally construct an own route
  from `minecraft:iron_ore` -> `minecraft:furnace` when raw iron is absent? Keep
  original keys logic and note adaptation in code; tests can register test items
  and verify route building.
- `LogicLibrary`: config dir `config/scc/logic_plans`, extension `.txt`, list
  `.txt` files (≤500, sorted newest modified first), read file ≤196,608 bytes,
  parse `# name:` / `# description:` comments, `#` lines skipped, unpack share
  code or raw text, decode. Errors: `toolarge`, `damaged`, `notcode`, `empty`,
  `format`, `read`. `fileName` keeps letters/digits/space/-/_/. up to 48 chars,
  trims leading dots, fallback `plan`; saves header comments + text (caller
  checks exists). `delete` deletes entry file. Prefs file
  `config/scc/logic_editor.txt`: `palette`, `inspector`, `inspectorAuto`
  booleans loaded once and saved on toggle. Port: same under
  `FMLPaths` equivalent (`Minecraft.getMinecraft().mcDataDir`/config dir? Use
  `FMLCommonHandler`? In 1.7.10 config dir is `new File(Minecraft.getMinecraft().mcDataDir, "config")` or `Loader.instance().getConfigDir()`; ensure only inside config folder and normalize path before read/write/delete; tests inject base dir via setter or use temp dir.)
- `LogicPreview`: draws plan in a box: `StarFx.stage` background; empty text
  `scc.logic.preview.empty`; scales bounding box of all kind!=null nodes into box
  with 8px margin, max scale 0.9; scissored links as 3 straight segments (star
  colored by source kind, 0.85 alpha), nodes as shadowed rectangles (3 offset),
  kind/note color 0.75 alpha, inner dark fill, note strip + wrapped text, node
  header band + icon + name at scale clamp(0.5..0.75, zoom*1.2) when zoom≥0.25.

## 4. Editor window (`LogicEditorScreen`)

### 4.1 Layout and chrome

- Full-screen panel screen (`designW=720`, `designH=400`), **does not pause the
  game** (`isPauseScreen=false`). Window: `panelW=max(320,width-16)`,
  `panelH=max(200,height-16)`, centered; panel + header (14 px) + moving frame
  `StarFx.frame(..., 15909198)`; title block name in ACCENT, header buttons on
  right: `Templates` (T), `Library` (Ctrl+L), `Export` (Ctrl+E), `Import`
  (Ctrl+I), `Undo` (Ctrl+Z), `Redo` (Ctrl+Y), `Fit` (F), `?` (F1).
- Constants: `PAL_W=120` (collapsed 12), `INS_W=168` (collapsed 12), `RAIL=12`,
  `STATUS_H=13`, `NODE_W=112`, `HEAD=14`, `ROW=11`, `ITEM_H=21`, `BIG_H=18`,
  `GRID=24`, zoom `0.3..2.0`, save delay 450 ms, palette row 15 px / top 19,
  template row 30, library row 24, overlay title/list widths (help 470×300,
  templates/library 540×310, pick-calc 300 wide).
- Panels: palette left at `(left+4, top+18, palW, panelH-18-13-6)`, inspector
  right at `(left+panelW-4-insW, top+18, insW, palH)`, canvas between them;
  rail arrows 10×10 on panel edges (palette bottom-right `‹`, inspector bottom-right
  `›` when open; opposite `›`/`‹` full-height strips when closed); collapsed
  palette shows five kind color dots at `palX+6`, vertical center +14+9i.
- Status bar bottom `top+panelH-13-3`, inset; status dot left, text:
  empty (`status.empty`), errors (`status.errors active, errors`), running
  (`status.running active`), idle (`status.idle`); appends
  `· evaluated every tick (Blinker)` if `plan.needsTicks()`; right shows note
  (2.5/7 s), save pending/ok/error and hint (`hint` or `hint.short`) fitted.
- Palette: search box at `(palX+3,palY+3,114,12)`, max 40, hint
  `scc.logic.search`; rows grouped by Kind order (SOURCE, LOGIC, ACTION, ROUTE,
  NOTE), collapsible headers with ▾/▸, colored left bar, icon 12px, node name;
  scroll with wheel (2 rows) clamped; stats bottom `inspector.stats` (nodes/96,
  links).
- Canvas: `StarFx.stage(cx,cy,cw,ch, 11832575, pos.asLong())`; grid dots every
  24 world px when `24*zoom>=8`, big dot every 4 cells; links Bezier curves
  (cubic horizontal control points max(30*zoom, |dx|*0.5); 28 segments; thick
  glow alpha .22 when live else .08, core alpha .95 live / .45 off; three bright
  pulses when live; route links always "live"; line width 1.4*zoom). Nodes drawn
  at world coordinates under translate/scale: shadow offset (+2,+3), selection
  halo color alpha .3, border 2px, title bar 14 px with kind color gradient
  (darkened .3/.62), highlight line, icon 11 px, node name, live value right
  (off color -4668714, on -4589882), error badge `!` red -1019528; body: item
  slot 18×18 at +5 with item icon and label/missing/any/pick; display node big
  value 2× scale; summary line; blink dot; route lines (up to 5, +N overflow);
  inputs left dots (round num / square bool / green route), labels `port name`
  plus fixed param value when unconnected; outputs right dots, labels right
  aligned. Colors: SOURCE `6281464`, LOGIC `11832575`, ACTION `15909198`, ROUTE
  `8118415`, NOTE `13220234`; NOTE_RGB = {13220234, 6281464, 11832575, 15909198,
  8118415}; text colors TEXT `-1511947`, MUTED `-7497813`, ACCENT `-10499592`,
  GOOD `-8660849`, WARN `-868018`, BAD `-1019528`.
- Empty state (no nodes): centered 300×(...) card with title, three example
  cards (`stock->compare->order`) with arrows, body text, two buttons "Start with
  a template" / "Open my library", hint line.
- Node geometry: note width `clamp(96..360, num("w"))`, height
  `max(24, wrappedLines*10+10)`; other nodes width 112, bodyTop = 17 + (hasItem ?
  21) + (hasSummary ? 11) + (display ? 18) + routeLines*11; height = bodyTop +
  max(1,max(inputs,outputs))*11 + 3; port Y = y + bodyTop + index*11 + 5.
- Icons/glyphs: glyphs `and &`, `or ≥1`, `xor =1`, `not !`, `math ±`, `edge ↑`,
  `counter #`, `const 42` drawn as colored box; otherwise vanilla item icons
  mapped to node types (chest, minecart, lightning rod→port vanilla equivalent,
  redstone, clock, daylight detector, crafting table, furnace, bell, sculk
  sensor→port substitute, player head, comparator, repeater, lever, redstone
  lamp, terminal item, redstone torch, writable book, item frame, blue giant
  processing calculator, hopper, map, sign). Port maps these to available 1.7.10
  items/blocks (e.g. chest, furnace, comparator, repeater, lever, redstone lamp,
  redstone torch, book & quill, item frame, hopper, map, sign, clock, redstone,
  block of redstone/emerald, player skull/furnace for player) and uses 1.7.10
  icons.
- Header buttons render and tooltip; overlay modal over `top+16..` with dark
  veil `0x90000000`, modal panel centered `min(panelW-40, sizes)`, header, frame
  color by overlay (templates/calc ACTIONS gold, library SOURCE cyan, help LOGIC
  violet), title, close button 52×12 at top-right (`overlay.close`).
- Overlays:
  - Templates: list 196 px wide with icon + name + short desc, 30px rows,
    double click/Enter/Insert inserts selected template at free spot; preview box
    max 150 high, name, wrapped desc (10 px lines), hint `tpl.hint` (nodes ·
    Ctrl+Z undoes it).
  - Library: name field (`lib.name`, max 48) at oy+32, description field
    (`lib.desc`, max 160) at oy+47, save button (Save plan / Save selection,
    14 high) at oy+62, list inset starting oy+82 height oh-82-24 with 24px rows
    (name, error or entry `nodes · yyyy-MM-dd HH:mm`; grey-styled filename
    tooltip), preview panel width ow-listW-24, max 150 high, selected name +
    wrapped desc (or broken message), buttons Load/Insert/Delete (three equal
    buttons at bottom oh-38; Delete arms for 3 s changing to "Sure? Click again"
    and red), Open folder button (bottom-left oh-20) opens directory. File path
    label at bottom right. Save uses selection if any; warns noname/empty/write;
    load replaces plan with snapshot/note/load; insert imports.
  - Help: two columns each (ow-24)/2 wide; left "Controls" 10 wrapped lines
    (`help.c1..c10`) with 13px heading; right "Legend": five kind swatches + name
    + kind description, then 3 port samples (num round, bool square, route green)
    with labels, then two wrapped notes (`help.lit`, `help.values`), bottom
    button toggles `inspectorAuto` (`help.auto.on/off`).
  - Pick calculator: list of processor entries (pos, label, machine id), row
    22px, icon from machine block or furnace; click sets node `pos`.
- Inspector: when no node selected shows title "Inspector", hint none/many,
  "How a plan works" steps 1..4. For one selected node: header band tinted kind
  color, icon, node name, right `#id`, wrapped description max 5 lines (hover
  shows full if cut), error box red border/text + fix italic if error,
  parameters in declared order if `shows(node,param)`: label from
  `scc.logic.param.<p>`, `?` help marker right, tooltip title + `ptip.<type>.<p>`
  or `ptip.<p>`; fields built per param:
  - hidden: `n`; unconnected inputs hide fixed value; order shows target/amount/
    batch by mode; player range only near; surplus side hidden when destroy=1.
  - `item`/`pos`: 18×18 inset slot + icon/label (click opens item picker with
    substances / calculator picker; right-click clears); missing shows
    `item.missing` red; jobend empty shows "any item"; others "Click to choose".
  - `op`: buttons split 156px across compare/math ops, selected current, tooltip
    `scc.logic.op.<key>`.
  - `mode` redstone_out: switch/level; others fill/step/edge. `what`
    machine idle/full/fill, jobend done/failed/any, player online/near. `to`
    owner/all; `style` chat/bar; `night` 0/1; `destroy` 0/1 (+ warning box when
    1); `color` 5 swatches; `side` cycle button with "  ↻"; text/number fields:
    `text` max 120, `note` 300, `channel`/`name` 32, else 12 with filter
    `-?\d{0,11}` and non-text params reject empty; hints channel/name; responders
    snapshot once per typing burst; route node has "Edit route..." button;
    delete button bottom.
  - Live section (except notes and routes): if outputs/display/redstone_out/
    message/radio_tx; section title `live`, dot green when live on, text value
    (`blink` shows blinking/off); route node shows used count + entries with
    icon, name, own mark ✎.
- Undo/redo stacks max 60 snapshots (encoded text); typing snapshots once per
  focus burst; copy/paste selection with share code clipboard; Ctrl+V pastes
  share code at mouse or internal clipboard; Ctrl+A select all; Tab toggle both
  panels; Del/Backspace delete; Ctrl+Z/Y/S, Ctrl+C/V, Ctrl+E/I/L, T, F1; F fit;
  arrow keys in templates; Esc closes overlay/route, clears focus. Document
  mouse: left drag palette→canvas adds node; left drag output→input links (snap
  port radius max(5,6/zoom)); drag from connected input removes/re-routes; drag
  node moves selection snapped to 4 px grid, snapshot only after 2 px movement;
  shift+click toggles selection, shift+drag band selects intersecting nodes;
  drag empty pans; right mouse (button 1) pans only (no selection clear); wheel
  on canvas zooms around cursor by ×1.15 / 0.869565; wheel palette scroll 2 rows;
  wheel overlay scroll 1; wheel inspector fields uses text field scrolling. Node
  creation drops at mouse or canvas center + (nodes.size()%5)*12 when clicked
  palette row; max 96 shows `err.nodes`. Links reject self/wrong kind
  (`err.routelink`), cycles (`err.cycle`), duplicate input replaces old link.
- Auto-save: after any change dirty; `tick` flushes after 450 ms (not while
  dragging MOVE); ping mode 1 every 40 ticks; `removed` flushes + sends CLOSE;
  `saveState` shows pending/ok/error from server.
- Library prefs and templates:
  - `LogicPreview` used for template and library cards.
  - Route editor (`Overlay`-like full modal): w=min(panelW-40,560),
    h=min(panelH-40,310); header title+cost; intro; chain inset (w-12 × 52) with
    horizontal scroll by 84px per cell: start cell 84 px, then per entry a
    168px pair (arrow + recipe/step cell 84 + output item cell 84) and "+" cell
    if start exists and <16 entries; step icon box 20×20, step name, index,
    tooltip step/broken/click; chain scroll indicators ◀/▶; detail area below:
    - sel=-1: "Raw material" picker button, current start icon/name, hint text.
    - sel==entries.size: add step: title "What happens to X next?", search box
      (w-170) for recipes consuming before(), recipe list 24px rows with recipe
      card (inputs icons, arrow, output count, catalyst icon, category · output
      name, runs/noruns line based on network categories), no recipes message;
      "Own step..." button bottom-right opens item picker for output and adds own
      entry using previous item as first input, count 1, category first category.
    - sel existing: step title; Choose recipe / Own toggle buttons and Remove;
      known view shows recipe list for item choices (recipes using before + using/
      making current item), selected recipe highlighted, click sets entry R;
      own view: category search + grid of category icons (18px), selected
      category name/icon, inputs label, up to 9 input slots 18×18 horizontally
      before output slot (click slot chooses item; right-click removes; scroll
      changes count 1 (Shift 8) clamp 1..4096; "+" on next empty slot), output
      label + 18×18 output slot, arrow between, own hint text, runs/noruns line;
      output item click picks item. Replace own clamps count 1..4096.
  - Route editor `dev*` hooks in original are test hooks; port exposes pure
    route rules in `LogicRouteRules` for tests instead.
- Item picker (`ItemPickerScreen` in original, port `LogicItemPicker`): generic
  full-screen panel max 400×300 centered, title `scc.gui.pick.title`, search
  max 64 at top, `craftable only` toggle (only if recipe book exists; port
  hides/omits if no client recipe book? Could keep button disabled? No dead
  button; better omit toggle in port and document, or implement craftable via
  server? We'll omit craftable toggle and its text? Text unused fine.), grid of
  items 18×18 cells scrollable, hover tooltip item name, click chooses, Esc/right
  click returns parent; `.withSubstances()` adds fluid keys sorted after items
  (port: fluids with icons via bucket/synthetic display).
- Port GUI scale: screen requests `wantedGuiScale()` so the 320×200 minimum fits
  at every display scale; `SccWindowEvents` handles restore.

## 5. Templates (exact nodes/coords/links)

1. `iron_alarm`: note (0,-86 note,w=300,color=3); stock (0,0 iron_ingot);
   compare (150,0 `<` 1000); order (300,0 iron_ingot target=1000 batch=64);
   route (150,96 iron route); blink (450,0 high=5 low=5); redstone_out (600,0
   all/switch). Links: stock→compare.a; compare→order.on; route→order.route;
   order→blink.on; blink→redstone_out.in.
2. `keep_stock`: note (0,-76 w300 color1); stock (0,0 iron_ingot); compare
   (150,0 `<` 1000); order (300,0 iron_ingot target 1000); display (150,96).
   Links stock→compare.a, compare→order.on, stock→display.in.
3. `overflow`: note (0,-76 w300 color3); stock (0,0 cobblestone); compare
   (150,0 `>` 10000); message (300,0 text `scc.logic.tpl.overflow.msg` translated,
   cooldown=300, style=bar); redstone_out (300,96 all/switch). Links stock→
   compare.a; compare→message.on; compare→redstone_out.in.
4. `power_saver`: note (0,-86 w300 color2); power (0,30); compare `<` 20
   (150,0); compare `>` 50 (150,96); latch (300,30); redstone_out (450,30
   all/switch). Links power→both compares.a; below20→latch.set; above50→
   latch.reset; latch→redstone_out.in.
5. `night_shift`: note (0,-76 w300 color2); daytime (0,0 night=1); order
   (150,0 stone_bricks target=4096 batch=512 cooldown=30); stock (0,96
   stone_bricks); display (150,120). Links daytime→order.on; stock→display.in.
6. `storage_display`: note (0,-86 w300 color1); stock (0,0 cobblestone); math
   `/ 1000` (150,0); math `min 15` (300,0); redstone_out (450,0 all/level);
   display (150,96); compare `>= 15000` (300,96); message (450,96 text
   `scc.logic.tpl.storage_display.msg`, cooldown 600, style bar). Links
   stock→div, div→min, min→redstone_out.in, stock→display.in, stock→compare.a,
   compare→message.on.

## 6. What does not exist in 1.7.10 / GTNH and what takes its place

- **StackKey data components** (1.7.3) do not exist in 1.7.10: items are
  `Item + damage + NBTTagCompound` (`ItemKey`). Logic node item parameters are
  stored as readable strings (`<registry name>`, optional `|<damage>`, optional
  `|<base64 NBT>`; fluids as `fluid:<fluid name>`), parsed by `LogicItemKey`.
  This keeps plans readable and avoids component hashes. Damage/NBT variants
  count separately as everywhere else in the port.
- **SubstanceItem / Mekanism chemicals**: 1.7.10 GTNH has Forge fluids and GT
  gases, not the 1.7.3 substance item. `stock` accepts any registered Forge
  fluid as `fluid:<name>` and counts mB through `NetworkFluids`; chemicals are
  not separate (`chemical:` not supported; use the fluid name if GT exposes it
  as a fluid). `order`/`surplus` are item-only because the port's order/planner
  and inventory adapters are item-based (same as Requester: fluid rows are not
  implemented); surplus returns the original `nofluid` error for fluids.
- **Client-side recipe book / client planner**: 1.7.3 computes plans in the
  client `RequesterPlanner` and the server only verifies; the port has a
  server-side `RecipePreparer` + `CraftPlanner` on `OrderWorker` threads. Order
  nodes plan there (no player online required; a terminal must exist). Machine
  steps run as persistent `ProcessingOrders` jobs; table-only plans run
  immediately with `CraftExecutor`. Route entries are forced by wrapping the
  network `RecipeSource` (known recipe id -> only that recipe for its output;
  own entry -> synthetic machine `CraftRecipe` with the route's inputs/count/
  category). For this the port route editor queries the server recipe source
  for candidates instead of a client recipe book; machine categories come from
  `NetworkMachines` instead of client recipe catalysts (text labels instead of
  catalyst block icons; the UI still shows the recipe cards with input/output
  item icons).
- **Terminal CraftJob queue**: the port has no persistent in-terminal craft job
  queue; `onorder`/`jobs` use active `ProcessingOrderJob`s anchored in the
  network, and `jobend` uses a small `LogicJobLog` fed by completed processing
  jobs and immediate order results (same one-tick pulse, done/failed filter,
  cancelled ignored). Requester rows use the same server planner; logic orders
  and Requester orders do not see each other as terminal jobs.
- **Security rights tree**: the port has no `SccSecurity`/controller rights
  (`Trust`), so the logic calculator uses `LogicAccess`: the block owner (set on
  placement) and ops (permission level 2) may save plans/pause/remove surplus;
  everyone within 12 blocks may open the window. Missing rights return the
  original errors `rights`/`rightstake`. The guide text about Build/Take rights
  is kept but means owner/op in this port; documented here.
- **FTB Teams**: not a dependency in 1.7.10 GTNH; radio scope is the owner UUID
  only. Channels still work across networks and dimensions on the same server.
  FTB Teams channels (`t<team>`) cannot be used; players sharing one account/UUID
  only. No external team mod is loaded at startup.
- **Fullbright/fancy block model**: 1.7.10 block models are not JSON. The port
  registers an ISBRH renderer with the same 13 boxes and texture/UV table as the
  1.7.3 JSON (same geometry as Breaking Calculator), fullbright on the body
  front/back/top faces (renderer brightness `0xF000F0`), like the Breaking
  Calculator renderer. Item renders as the block item with the same renderer.
  Metal step sound, hardness/resistance and facing metadata match.
- **Inventory capability**: 1.7.10 has `IInventory`/`ISidedInventory`/Forge
  `IFluidHandler` instead of NeoForge capabilities. Surplus uses the port's
  `StorageAccess`/`InventoryStore`-style adapters on the chosen side, and
  respects refused storage types and side rules; loop detection checks network
  blocks and storage connector target positions. `machine` fill reads the
  machine's `IInventory`/`ISidedInventory` slots (same capacity/count formula
  with 65,536 cap) and idle checks the Processing Calculator's engine/external
  job. `machine.pos` stores `x,y,z` text; the processor picker lists processing
  calculators of the current network (position, label, front machine id).
- **Action-bar messages**: 1.7.10 has no vanilla action bar packet. The port
  shows `style=bar` messages through the closest 1.7.10 mechanism available in
  this repository (chat if no action-bar helper exists; we will use the port's
  message helper if one exists, otherwise chat and document the difference).
  Chat messages use the original `scc.msg.logic.message` `[<block title>] text`.
- **Sounds**: no custom logic sounds in 1.7.3; buttons use the shared UI click
  sound. Nothing to copy.
- **Config settings**: no logic-specific server settings exist in 1.7.3.
  `power`, `requireController` and `powerFactor` from `ControllerConfig`/`/scc`
  apply (raw upkeep 100 hundredths FE/t). No dead settings are added.
- **Server tick cost**: 1.7.3 evaluates every 10 ticks per block (offset by
  position low bits) or every tick only when a Blinker is present; the port
  keeps that and skips all work for empty plans (still clearing signals once if
  they were set). Live payloads are sent only on the 10-tick boundary to open
  viewers, never every tick. Memory/value maps are reused; evaluation allocates
  no per-tick lists beyond small `long[]` inputs/buffers (goal: 200 nodes below
  0.1 ms average in tests).
- **Network packets**: 1.7.3 `CustomPacketPayload` → 1.7.10 `IMessage` on the
  `scc_logic` channel (`LogicPayload` server→client with modes OPEN/LIVE/SAVED,
  `LogicEditPayload` client→server SAVE/PING/CLOSE/RECIPE_QUERY/RECIPE_ANSWER
  if recipe lists are sent on demand). All texts capped (98,304 bytes plan; 120
  message; etc.); server re-validates reach, block entity, throttle (5 ticks),
  plan decode/validate/node kinds/coordinates/param limits and permissions. No
  optional mod is referenced by the logic package; it depends only
  `after:scc_unofficial`.
- **Item icons for nodes/containers**: 1.7.3 registry items replaced by 1.7.10
  `Item`/`Block` lookups; where a 1.7.3 item has no 1.7.10 counterpart (e.g.
  sculk sensor, lightning rod, oak sign) the port uses the closest vanilla
  1.7.10 icon (noted in code) so every node still has a picture.

## 7. Appendix — all 575 original logic texts (English)

Values are verbatim from `x/assets/scc/lang/en_us.json`; Portuguese files carry
the original `pt_br.json` translations (with `scc.logic.desc.power` "buffer"
replaced by "armazenamento"). Keys without `logic` in the name but used by the
editor's item picker (`scc.gui.pick*`) are also copied.

```text
block.scc.logic_calculator = Logic Calculator
scc.gui.pick = Item...
scc.gui.pick.count = %s items
scc.gui.pick.craftable = craftable only
scc.gui.pick.search = Search...
scc.gui.pick.title = Select item
scc.guide.automation.logic = The Logic Calculator is a node editor for the whole network. Drag nodes from the palette onto the board and connect outputs to inputs: sources read what SCC already knows (stock, items on order, power, redstone, time, jobs, machines, players), logic nodes compare and combine numbers, actions order items, emit redstone, send messages, pause calculators or remove surplus. The plan runs on the server twice a second - every tick if it contains a Blinker - with no chests and no extra cables.
scc.guide.automation.logic2 = Recipe routes are the special part: connect a Recipe Route node to an Order node, and every order of that node uses exactly the recipes in the route - a known recipe you pick, or your own machine recipe such as "3 Raw Iron in the Enrichment Chamber give 4 Iron Dust". The network default stays the same for every other order.
scc.guide.automation.logic3 = Planning orders needs a player online, like the Requester. Plans hold up to 96 nodes and are checked again on the server; editing needs the Build right on secured networks (Remove surplus also the Take right).
scc.guide.automation.logic_ex_iron_alarm = Below 1000 Iron Ingots, the plan orders iron along YOUR recipe route (with Mekanism: Enrichment Chamber 3 Raw Iron -> 4 Iron Dust, then the furnace; otherwise the Blast Furnace). While it produces, a Blinker flashes the redstone output - put a lamp next to the block.
scc.guide.automation.logic_ex_keep_stock = Below the target (1000 Iron Ingots), the network orders what is missing - with the normal recipe of your network. The display shows the stock live. Pick your own item in the Stock and Order nodes.
scc.guide.automation.logic_ex_night_shift = Only at night the plan keeps 4096 Stone Bricks in stock, in batches of 512 - your machines work while you sleep and stay free for you during the day. Change the item for your own building project.
scc.guide.automation.logic_ex_overflow = Above 10,000 Cobblestone, a message appears above your hotbar (at most every 5 minutes) and the redstone output switches on - e.g. a warning lamp or a Toggle Bus that stops the quarry.
scc.guide.automation.logic_ex_power_saver = Below 20 % power the redstone output switches on and stays on until power is back above 50 % (the Latch remembers it). Put a Toggle Bus next to the block to cut off less important parts of your network.
scc.guide.automation.logic_ex_storage_display = The stock becomes a redstone strength: every 1000 Cobblestone add one level, up to 15 at 15,000. Lay redstone dust with lamps from the block - the further the light reaches, the fuller your storage. At 15,000 a short message tells you it is full.
scc.guide.automation.logic_examples = Example plans (Templates)
scc.guide.automation.logic_nodes = Handy nodes: Blinker (flashes a lamp at an adjustable rate in ticks), Machine (is a calculator's machine idle or full), Job finished (fires when an order completes or fails), Radio send/receive (values between your Logic Calculators, also across networks and dimensions - only your own or your team's channels), Calculator on/off (pauses one Processing Calculator), Player (online or nearby), Remove surplus (moves everything above an amount into a chest next to the block; destroying only with an explicit setting) and Note (text that explains your plan).
scc.guide.automation.logic_share = Sharing: Export copies a short share code (SCC-LOGIC:...) of the selection or the whole plan, Import inserts one next to your plan and tells you if items from missing mods are inside. The Library saves plans with a name as readable text files in config/scc/logic_plans - load, insert or delete them in any world, or swap files with friends.
scc.guide.automation.logic_start = First steps
scc.guide.automation.logic_start1 = Open the editor and click "Start with a template" - each template shows a preview and says what it does.
scc.guide.automation.logic_start2 = Click a node: the inspector on the right edits it. Hover any field, palette entry or dot for an explanation.
scc.guide.automation.logic_start3 = Round dots carry numbers, square dots carry on/off (0 = off). Connections light up while their value is not 0.
scc.guide.automation.logic_start4 = Tab hides the side panels for more room; F1 shows all controls.
scc.jade.logic.empty = Empty plan
scc.jade.logic.nodes = %s nodes, %s actions active
scc.logic.blink.running = blinking
scc.logic.blink.stopped = off (input is 0)
scc.logic.btn.export = Export
scc.logic.btn.export.tip = Copy a share code of the selection - or of the whole plan - to the clipboard (Ctrl+E)
scc.logic.btn.fit = Fit
scc.logic.btn.fit.tip = Show the whole plan (F)
scc.logic.btn.help = ?
scc.logic.btn.help.tip = Controls and legend (F1)
scc.logic.btn.import = Import
scc.logic.btn.import.tip = Insert a share code from the clipboard next to your plan (Ctrl+I)
scc.logic.btn.library = Library
scc.logic.btn.library.tip = Save plans with a name and load them again - also in other worlds (Ctrl+L)
scc.logic.btn.redo = Redo
scc.logic.btn.redo.tip = Redo (Ctrl+Y)
scc.logic.btn.templates = Templates
scc.logic.btn.templates.tip = Ready-made example plans with preview (T)
scc.logic.btn.undo = Undo
scc.logic.btn.undo.tip = Undo (Ctrl+Z)
scc.logic.calc.choose = Click to choose
scc.logic.calc.nomachine = no machine
scc.logic.calc.none = no calculator chosen
scc.logic.calc.noprocs = This network has no Processing Calculator yet. Place one in front of a machine and connect it to the network.
scc.logic.calc.off = paused
scc.logic.calc.on = runs
scc.logic.calc.pick = Choose a Processing Calculator
scc.logic.cat.action = Actions
scc.logic.cat.logic = Logic
scc.logic.cat.note = Notes
scc.logic.cat.route = Recipe route
scc.logic.cat.source = Sources
scc.logic.channel.hint = e.g. alarm
scc.logic.channel.none = no channel set
scc.logic.copied.nodes = %s node(s) copied - also as a share code in the clipboard
scc.logic.delete = Delete node
scc.logic.desc.and = 1 if both inputs are not 0.
scc.logic.desc.blink = Switches on and off while its input is on - adjustable on and off time in ticks (20 ticks = 1 second).
scc.logic.desc.calc = Pauses one Processing Calculator of this network while the input is 0: nothing new goes in, results still come out.
scc.logic.desc.clock = Gives 1 once every N seconds, otherwise 0 - a heartbeat for counters and repeated actions.
scc.logic.desc.compare = 1 if A and B fulfil the comparison, otherwise 0.
scc.logic.desc.const = A fixed number.
scc.logic.desc.counter = Counts how often the input jumps from 0 to something else; Reset sets it back to 0.
scc.logic.desc.daytime = 1 during the day - or during the night, if switched.
scc.logic.desc.delay = Passes the input on only after it stayed the same for N seconds.
scc.logic.desc.display = Shows the input big in the node - for watching values live. Does nothing else.
scc.logic.desc.edge = 1 for one tick when the input jumps from 0 to something else.
scc.logic.desc.jobend = Gives 1 for one tick when an order of this network finishes (or fails). Optionally only for one item.
scc.logic.desc.jobs = Number of running and waiting jobs in the network.
scc.logic.desc.latch = Remembers: Set turns it on, Reset turns it off. Loops through it are allowed.
scc.logic.desc.machine = Watches one Processing Calculator of this network: is its machine idle, full, or how full in percent.
scc.logic.desc.math = A + B, A - B, A * B, A / B, minimum or maximum.
scc.logic.desc.message = Sends the text when the input switches on - to the owner or everyone with network access, in chat or above the hotbar.
scc.logic.desc.not = 1 if the input is 0, otherwise 0.
scc.logic.desc.note = Just text - explain what your plan does. Notes are never evaluated.
scc.logic.desc.onorder = How many of the item running and waiting orders will still deliver.
scc.logic.desc.or = 1 if at least one input is not 0.
scc.logic.desc.order = Orders the item through the network planner. "Fill up" orders target - stock - on order; "Bit by bit" orders one order size at a time like a Requester; "On edge" orders a fixed amount when the input switches on. Never two open orders at once.
scc.logic.desc.player = Online: how many players are online, or 1 if the named player is. Nearby: players within range of this block.
scc.logic.desc.power = Fill level of the network power buffer in percent (0-100).
scc.logic.desc.radio_rx = Receives the value sent on a channel by another Logic Calculator of yours (or your team) - even in another network or dimension.
scc.logic.desc.radio_tx = Sends its input on a channel. Every Logic Calculator of yours (or your team) can receive it.
scc.logic.desc.redstone = The strongest redstone signal reaching this block, 0-15. Sides it powers itself are ignored.
scc.logic.desc.redstone_out = Emits redstone on one side or all sides - e.g. to a lamp or a Toggle Bus. The mode sets the strength.
scc.logic.desc.route = The exact path through your machines: raw material, then machine after machine (e.g. Raw Iron -> Enrichment Chamber -> Furnace). Connect it to the Route input of Order nodes; only their orders go this way.
scc.logic.desc.stock = How many of the item are in the network right now. Fluids count in mB.
scc.logic.desc.surplus = Moves everything above the kept amount into an inventory next to this block. Destroying is a separate setting.
scc.logic.desc.xor = 1 if exactly one input is not 0.
scc.logic.destroy.0 = Move
scc.logic.destroy.0.tip = Into the inventory on the chosen side. If it is full, nothing is removed.
scc.logic.destroy.1 = Destroy
scc.logic.destroy.1.tip = Deletes the surplus for good - only if you really mean it.
scc.logic.destroy.warn = Warning: everything above the kept amount is deleted for good. It cannot be brought back.
scc.logic.eg.blink = e.g. Order Busy -> Blinker -> Redstone out (alarm light)
scc.logic.eg.calc = e.g. Power < 20 % -> NOT -> Calculator on/off (pause a hungry machine)
scc.logic.eg.clock = e.g. Clock 60 s -> Counter
scc.logic.eg.compare = e.g. Stock < 1000 -> Order
scc.logic.eg.jobend = e.g. Job failed -> Message "Check the furnace!"
scc.logic.eg.latch = e.g. on below 20 % power, off above 50 %
scc.logic.eg.machine = e.g. Machine idle -> Redstone out (a lamp that says "done")
scc.logic.eg.order = e.g. Fill up Iron Ingot to 1000
scc.logic.eg.player = e.g. Player nearby -> AND -> Order (only while you are home)
scc.logic.eg.radio_rx = e.g. Radio "alarm" -> Redstone out in your base
scc.logic.eg.radio_tx = e.g. Compare (power < 10) -> Radio send "alarm"
scc.logic.eg.redstone_out = e.g. Compare -> Redstone out -> a lamp next to the block
scc.logic.eg.route = e.g. Iron Ingot <- Blast Furnace only
scc.logic.eg.stock = e.g. Stock (Iron Ingot) -> Compare < 1000
scc.logic.eg.surplus = e.g. keep 10,000 Cobblestone, the rest into a chest below
scc.logic.empty.body = A plan reads the network, decides and acts - left to right. The quickest start is a template: insert it, then click its nodes and adjust them.
scc.logic.empty.help = Or drag a node from the palette · F1: controls
scc.logic.empty.library = Open my library
scc.logic.empty.templates = Start with a template
scc.logic.empty.title = Your plan is empty
scc.logic.err.calcgone = The chosen Processing Calculator is not in this network (any more).
scc.logic.err.coord = node too far out
scc.logic.err.cycle = loop without Latch or Delay
scc.logic.err.double = an input can only have one connection
scc.logic.err.format = not a readable plan
scc.logic.err.id = invalid node number
scc.logic.err.internal = This node hit an error - see logs/scc.log.
scc.logic.err.jobfailed = Last order failed (%s) - waits before ordering again.
scc.logic.err.link = invalid connection
scc.logic.err.links = too many connections (at most 256)
scc.logic.err.loop = The target belongs to this network - items would only go round in circles.
scc.logic.err.missing = Ingredients missing: %s
scc.logic.err.nocalc = No Processing Calculator chosen.
scc.logic.err.nochannel = No channel name set.
scc.logic.err.nodes = too many nodes (at most 96)
scc.logic.err.nofluid = Fluids cannot be removed this way.
scc.logic.err.noinventory = The machine shows no inventory.
scc.logic.err.noitem = No item chosen.
scc.logic.err.noplanner = No player online to plan with.
scc.logic.err.norecipe = No buildable path found.
scc.logic.err.notarget = No inventory on that side of the block.
scc.logic.err.noterminal = No terminal in the network - orders need one.
scc.logic.err.params = a setting is too long
scc.logic.err.rejected = The terminal did not accept the order (queue full or plan outdated) - tries again.
scc.logic.err.rights = you lack the Build right on this network
scc.logic.err.rightstake = you lack the Take right on this network (needed for Remove surplus)
scc.logic.err.route = Recipe not runnable: no machine for %s in the network.
scc.logic.err.routelink = a recipe route only fits the Route input
scc.logic.err.size = plan too large
scc.logic.err.targetfull = The target inventory is full.
scc.logic.err.type = unknown node type
scc.logic.export.empty = Nothing to export - the plan is empty.
scc.logic.export.plan = Share code of the whole plan copied (%s nodes, %s characters)
scc.logic.export.selection = Share code of the selection copied (%s nodes, %s characters)
scc.logic.fix.calcgone = Choose the calculator again - it was removed, moved or is cut off from the network.
scc.logic.fix.internal = Please report it with logs/scc.log.
scc.logic.fix.jobfailed = Open the terminal's job list to see why; the node waits longer after each failure.
scc.logic.fix.loop = Put a chest, trash can or another network's interface on that side instead.
scc.logic.fix.missing = Put the missing ingredients into the network - it tries again by itself.
scc.logic.fix.nocalc = Click the calculator field in the inspector and pick one from the list.
scc.logic.fix.nochannel = Type a channel name in the inspector - the same name on sender and receiver.
scc.logic.fix.nofluid = Choose an item - for fluids use a Rules entry of the controller.
scc.logic.fix.noinventory = Use Idle instead - this machine does not show its slots.
scc.logic.fix.noitem = Click the item field in the inspector and choose one.
scc.logic.fix.noplanner = Orders are planned on a player's game - it continues as soon as someone with access is online.
scc.logic.fix.norecipe = Check in the terminal whether the item can be crafted at all (recipe, machines).
scc.logic.fix.notarget = Place a chest (or any inventory) on the chosen side, or choose another side.
scc.logic.fix.noterminal = Place a Network Terminal anywhere in this network.
scc.logic.fix.rejected = Usually the terminal's queue is full - it tries again by itself.
scc.logic.fix.route = Connect that machine to the network with a Processing Calculator, or change the route.
scc.logic.fix.targetfull = Empty the target or use a bigger one - nothing is lost meanwhile.
scc.logic.help.auto.off = Open the inspector when I select a node: off
scc.logic.help.auto.on = Open the inspector when I select a node: on
scc.logic.help.auto.tip = With the inspector hidden, selecting a node opens it - and it hides again when you deselect.
scc.logic.help.c1 = Drag a node from the palette onto the board - or click it to place it in the middle.
scc.logic.help.c10 = There is no save button: every change is saved a moment later.
scc.logic.help.c2 = Drag from an output dot (right) to an input dot (left) to connect.
scc.logic.help.c3 = Drag a connected input away to remove the connection.
scc.logic.help.c4 = Mouse wheel zooms at the cursor, dragging the empty board pans, F fits everything.
scc.logic.help.c5 = Shift+drag selects several nodes; Del deletes; Ctrl+A selects all.
scc.logic.help.c6 = Ctrl+Z / Ctrl+Y undo and redo; Ctrl+C / Ctrl+V copy nodes - also between worlds.
scc.logic.help.c7 = Tab hides or shows both side panels; the arrows hide one of them.
scc.logic.help.c8 = T templates · Ctrl+L library · Ctrl+E export · Ctrl+I import.
scc.logic.help.c9 = Hover anything - palette entries, fields, dots - for an explanation.
scc.logic.help.controls = Controls
scc.logic.help.kind.action = do something
scc.logic.help.kind.logic = decide
scc.logic.help.kind.note = explain
scc.logic.help.kind.route = force recipes
scc.logic.help.kind.source = read the network
scc.logic.help.legend = Legend
scc.logic.help.lit = A connection lights up and carries pulses of light while its value is not 0.
scc.logic.help.port.bool = square dot: on/off (0 = off)
scc.logic.help.port.num = round dot: a number
scc.logic.help.port.route = green dot: recipe route
scc.logic.help.title = Logic Calculator - controls and legend
scc.logic.help.values = Every node shows its live value in its title bar. A red node has a problem - hover it to see what to do.
scc.logic.hint = Wheel: zoom · Drag: pan · Shift+drag: select · Del · Ctrl+Z/Y/C/V · Tab: panels · F1: help
scc.logic.hint.short = Tab: panels · F1: help
scc.logic.import.damaged = The share code is damaged or cut off - copy it again completely.
scc.logic.import.empty = The clipboard is empty - copy a share code (SCC-LOGIC:...) first.
scc.logic.import.format = Not a readable plan.
scc.logic.import.full = No room: the code has %s nodes, only %s more fit (at most 96).
scc.logic.import.invalid = The plan is not valid: %s
scc.logic.import.mods = %s node(s) imported; %s item(s) from missing mods (%s) shown in red
scc.logic.import.notcode = The clipboard holds no plan - a share code starts with SCC-LOGIC:
scc.logic.import.ok = Imported %s node(s) next to your plan
scc.logic.import.read = The file cannot be read.
scc.logic.import.toolarge = Too large for a plan.
scc.logic.import.types = This plan uses nodes this SCC version does not know (%s) - update SCC.
scc.logic.inspector = Inspector
scc.logic.inspector.how = How a plan works
scc.logic.inspector.many = %s nodes selected - drag to move them, Del deletes, Ctrl+C copies.
scc.logic.inspector.none = Select a node to edit it.
scc.logic.inspector.stats = %s/%s nodes · %s links
scc.logic.inspector.step1 = Sources (cyan) read the network: stock, power, machines, players.
scc.logic.inspector.step2 = Logic (violet) compares and combines - e.g. stock < 1000.
scc.logic.inspector.step3 = Actions (gold) do something: order, redstone, message, pause a calculator.
scc.logic.inspector.step4 = Drag from an output dot to an input dot. Square dots are on/off, round dots are numbers.
scc.logic.io.and = In: A, B (on/off) · Out: on/off
scc.logic.io.blink = In: On (unconnected = always) · Out: on/off
scc.logic.io.calc = In: On (0 = pause) · Out: running?
scc.logic.io.clock = Out: on/off pulse
scc.logic.io.compare = In: A, B · Out: on/off
scc.logic.io.const = Out: the number
scc.logic.io.counter = In: pulses, Reset · Out: count
scc.logic.io.daytime = Out: on/off
scc.logic.io.delay = In: value · Out: the value, N seconds later
scc.logic.io.display = In: any value
scc.logic.io.edge = In: on/off · Out: one-tick pulse
scc.logic.io.jobend = Out: on/off pulse
scc.logic.io.jobs = Out: number of jobs
scc.logic.io.latch = In: Set, Reset · Out: on/off
scc.logic.io.machine = Out: on/off (idle, full) or percent (fill)
scc.logic.io.math = In: A, B · Out: result
scc.logic.io.message = In: On (sends when it switches on)
scc.logic.io.not = In: on/off · Out: the opposite
scc.logic.io.note = No inputs or outputs
scc.logic.io.onorder = Out: amount on the way
scc.logic.io.or = In: A, B (on/off) · Out: on/off
scc.logic.io.order = In: On, Target, Route · Out: Busy
scc.logic.io.player = Out: number of players
scc.logic.io.power = Out: 0-100 %
scc.logic.io.radio_rx = Out: received number (0 if nobody sends)
scc.logic.io.radio_tx = In: the value to send
scc.logic.io.redstone = Out: signal 0-15
scc.logic.io.redstone_out = In: value (0-15 or on/off)
scc.logic.io.route = Out: Route - only into the Route input of Order
scc.logic.io.stock = Out: amount
scc.logic.io.surplus = In: On · Out: items moved
scc.logic.io.xor = In: A, B (on/off) · Out: on/off
scc.logic.item.any = any item
scc.logic.item.any.pick = Any item (click to limit)
scc.logic.item.missing = Missing: %s
scc.logic.jobend.any = Both
scc.logic.jobend.any.tip = Fires when an order ends, done or failed.
scc.logic.jobend.done = Done
scc.logic.jobend.done.tip = Fires when an order is completed.
scc.logic.jobend.failed = Failed
scc.logic.jobend.failed.tip = Fires when an order gives up (missing items, no machine ...). Orders cancelled by a player do not count.
scc.logic.lib.broken = This file cannot be loaded: %s
scc.logic.lib.delete = Delete
scc.logic.lib.delete.confirm = Sure? Click again
scc.logic.lib.delete.tip = Deletes the file - click twice
scc.logic.lib.deleted = Deleted "%s"
scc.logic.lib.desc = Short description (optional)...
scc.logic.lib.empty = No saved plans yet. Give your plan a name above and save it - it ends up as a text file you can back up and share.
scc.logic.lib.entry = %s nodes · %s
scc.logic.lib.err.noname = Give the plan a name first.
scc.logic.lib.err.write = Could not write the file - is the folder read-only?
scc.logic.lib.folder = Open folder
scc.logic.lib.folder.tip = Opens %s - back up plans or drop in files from friends
scc.logic.lib.insert = Insert
scc.logic.lib.insert.tip = Add it next to your plan (double-click works too)
scc.logic.lib.intro = Plans you save here are files in your game folder - they stay when you change worlds or servers.
scc.logic.lib.load = Load
scc.logic.lib.load.tip = Replace the current plan with this one (Ctrl+Z brings yours back)
scc.logic.lib.loaded = Loaded "%s" - Ctrl+Z brings your old plan back
scc.logic.lib.name = Name...
scc.logic.lib.nodesc = No description.
scc.logic.lib.noname = Give the plan a name first.
scc.logic.lib.replaced = Replaced "%s" (%s nodes)
scc.logic.lib.save = Save plan
scc.logic.lib.save.sel = Save selection
scc.logic.lib.save.tip = Saves as a readable text file - a plan with the same name is replaced
scc.logic.lib.saved = Saved "%s" (%s nodes)
scc.logic.lib.savehead = Save the current plan
scc.logic.lib.title = Plan library
scc.logic.live = Live value
scc.logic.mode.edge = On edge
scc.logic.mode.edge.tip = Orders a fixed amount each time the On input switches on.
scc.logic.mode.fill = Fill up
scc.logic.mode.fill.tip = Keeps the item at the target: orders what is missing.
scc.logic.mode.step = Bit by bit
scc.logic.mode.step.tip = Like a Requester: orders one order size at a time (0 = 1 piece) until the target is reached. Keeps going even when the ingredients never cover everything at once.
scc.logic.night.0 = Day
scc.logic.night.1 = Night
scc.logic.node.and = AND
scc.logic.node.blink = Blinker
scc.logic.node.calc = Calculator on/off
scc.logic.node.clock = Clock
scc.logic.node.compare = Compare
scc.logic.node.const = Constant
scc.logic.node.counter = Counter
scc.logic.node.daytime = Time of day
scc.logic.node.delay = Delay
scc.logic.node.display = Display
scc.logic.node.edge = Edge
scc.logic.node.jobend = Job finished
scc.logic.node.jobs = Jobs
scc.logic.node.latch = Latch
scc.logic.node.machine = Machine
scc.logic.node.math = Math
scc.logic.node.message = Message
scc.logic.node.not = NOT
scc.logic.node.note = Note
scc.logic.node.onorder = On order
scc.logic.node.or = OR
scc.logic.node.order = Order
scc.logic.node.player = Player
scc.logic.node.power = Power
scc.logic.node.radio_rx = Radio receive
scc.logic.node.radio_tx = Radio send
scc.logic.node.redstone = Redstone in
scc.logic.node.redstone_out = Redstone out
scc.logic.node.route = Recipe route
scc.logic.node.stock = Stock
scc.logic.node.surplus = Remove surplus
scc.logic.node.xor = XOR
scc.logic.note.empty = Empty note - type your text in the inspector.
scc.logic.op.add = A plus B
scc.logic.op.div = A divided by B (whole numbers; B = 0 gives 0)
scc.logic.op.eq = A equal to B
scc.logic.op.ge = A greater than or equal to B
scc.logic.op.gt = A greater than B
scc.logic.op.le = A less than or equal to B
scc.logic.op.lt = A less than B
scc.logic.op.max = The larger of A and B
scc.logic.op.min = The smaller of A and B
scc.logic.op.mul = A times B
scc.logic.op.ne = A not equal to B
scc.logic.op.sub = A minus B
scc.logic.overlay.close = Close
scc.logic.param.a = A when not connected
scc.logic.param.amount = Amount per order
scc.logic.param.b = B when not connected
scc.logic.param.batch = Order size (0 = exact gap)
scc.logic.param.channel = Channel
scc.logic.param.color = Colour
scc.logic.param.cooldown = Cooldown (seconds)
scc.logic.param.destroy = What happens to the surplus
scc.logic.param.high = On time (ticks)
scc.logic.param.in = Input when not connected
scc.logic.param.item = Item
scc.logic.param.keep = Keep in the network
scc.logic.param.low = Off time (ticks)
scc.logic.param.mode = Mode
scc.logic.param.name = Player name
scc.logic.param.night = Active
scc.logic.param.note = Text
scc.logic.param.on = On when not connected
scc.logic.param.op = Operation
scc.logic.param.pos = Processing Calculator
scc.logic.param.range = Range (blocks)
scc.logic.param.rate = Items per half second
scc.logic.param.reset = Reset when not connected
scc.logic.param.secs = Seconds
scc.logic.param.set = Set when not connected
scc.logic.param.side = Side
scc.logic.param.style = Show in
scc.logic.param.target = Target amount
scc.logic.param.text = Text
scc.logic.param.to = Recipients
scc.logic.param.value = Value
scc.logic.param.w = Width
scc.logic.param.what = Watch for
scc.logic.pick = Click to choose an item
scc.logic.player.anyone = anyone
scc.logic.player.near = Nearby
scc.logic.player.near.tip = Players within the range of this block, in this dimension.
scc.logic.player.online = Online
scc.logic.player.online.tip = Players on the server, anywhere.
scc.logic.port.a = A
scc.logic.port.b = B
scc.logic.port.busy = Busy
scc.logic.port.in = In
scc.logic.port.on = On
scc.logic.port.out = Out
scc.logic.port.reset = Reset
scc.logic.port.route = Route
scc.logic.port.set = Set
scc.logic.port.target = Target
scc.logic.portdesc.blink.on = While on, the output blinks.
scc.logic.portdesc.calc.out = 1 while the calculator runs, 0 while it is paused.
scc.logic.portdesc.latch.reset = On switches the latch off again.
scc.logic.portdesc.latch.set = On switches the latch on - it stays on.
scc.logic.portdesc.order.busy = 1 while an order of this node is being planned or running.
scc.logic.portdesc.order.route = Connect a Recipe route: its recipes are forced for this node's orders.
scc.logic.portdesc.order.target = The target stock as a number - overrides the Target field.
scc.logic.portdesc.surplus.out = How many items were moved in the last half second.
scc.logic.portkind.bool = On/off: 0 = off, anything else = on
scc.logic.portkind.num = Expects a number
scc.logic.portkind.route = Takes a Recipe route
scc.logic.porttip.drag.in = Drop a connection here; drag it away to remove it.
scc.logic.porttip.drag.out = Drag from here to an input.
scc.logic.porttip.fixed = not connected - uses the value set in the inspector
scc.logic.porttip.from = from %s #%s
scc.logic.porttip.in = Input: %s
scc.logic.porttip.out = Output: %s
scc.logic.porttip.value = Now: %s
scc.logic.preview.empty = empty plan
scc.logic.ptip.a = Value used for A while nothing is connected to A.
scc.logic.ptip.amount = How many to order each time the input switches on.
scc.logic.ptip.b = Value used for B while nothing is connected to B - e.g. the limit of a comparison.
scc.logic.ptip.batch = Round every order up to a multiple of this (0 = exactly the gap). Bigger batches mean fewer machine runs. In Bit by bit: the amount per order (0 = 1).
scc.logic.ptip.blink.on = 1 = blink, 0 = off. Unconnected it blinks all the time.
scc.logic.ptip.calc.on = 1 = the calculator runs, 0 = paused. A pause ends by itself about a second after this block stops sending it.
scc.logic.ptip.calc.pos = The Processing Calculator to pause. Only calculators of this network can be chosen.
scc.logic.ptip.channel = Channel name. Senders and receivers with the same name are connected - only between your own (or your team's) Logic Calculators.
scc.logic.ptip.clock.secs = Pulse every N seconds (1 to 86,400).
scc.logic.ptip.color = Colour of the note's edge.
scc.logic.ptip.cooldown = Minimum seconds between two actions of this node.
scc.logic.ptip.delay.secs = The input must stay the same this long before the output follows.
scc.logic.ptip.destroy = Move into the inventory next to the block, or destroy. Destroying cannot be undone.
scc.logic.ptip.high = How long the output stays on, in ticks (20 = 1 second). 0 = never on.
scc.logic.ptip.in = Value used while the input is not connected.
scc.logic.ptip.item = The item this node works with. Click to choose, right-click to clear.
scc.logic.ptip.jobend.item = Empty = any order of this network. Otherwise only orders of this item.
scc.logic.ptip.keep = This many stay in the network; only what is above gets removed.
scc.logic.ptip.low = How long the output stays off, in ticks. 0 = always on while the input is on.
scc.logic.ptip.machine.pos = The Processing Calculator whose machine is watched. Only calculators of this network can be chosen.
scc.logic.ptip.message.cooldown = Minimum seconds between two messages - so an alarm does not flood the chat.
scc.logic.ptip.message.on = The message is sent when this switches from 0 to on.
scc.logic.ptip.mode = How this node works - hover a button for details.
scc.logic.ptip.name = Empty = any player. Otherwise exactly this player name.
scc.logic.ptip.night = Day: 1 during the day. Night: 1 during the night.
scc.logic.ptip.note = What you want to explain. Long text wraps inside the note.
scc.logic.ptip.on = 1 = on, 0 = off - used while the On input is not connected.
scc.logic.ptip.onorder.item = The item whose open orders are counted.
scc.logic.ptip.op = The operation - hover a button to see what it does.
scc.logic.ptip.order.cooldown = Minimum seconds between two orders of this node - also after a failed attempt.
scc.logic.ptip.order.item = The item to order. It is planned with the whole recipe tree, like in the terminal.
scc.logic.ptip.order.mode = Fill up: keeps the item at the target. On edge: orders a fixed amount each time On switches on.
scc.logic.ptip.order.on = 1 = this order may run. Usually connected to a Compare.
scc.logic.ptip.pos = Which Processing Calculator of this network. Click to choose from the list, right-click to clear.
scc.logic.ptip.range = How far from this block a player may be, at most 64 blocks.
scc.logic.ptip.rate = At most this many items per half second (1-1024) - keeps the server smooth.
scc.logic.ptip.redstone_out.mode = On/off: any value except 0 gives full strength 15. Strength: the value itself, 0-15.
scc.logic.ptip.redstone_out.side = Which side gives the signal - or all sides. A lamp or Toggle Bus right next to the block reacts directly.
scc.logic.ptip.reset = 1 switches it off (or back to 0) - Reset wins over Set.
scc.logic.ptip.secs = Time in seconds.
scc.logic.ptip.set = 1 switches the latch on - while the Set input is not connected.
scc.logic.ptip.side = Which side of the block. Sides are world directions (north, east ...), not where the block faces.
scc.logic.ptip.stock.item = The item (or fluid) to count.
scc.logic.ptip.style = Chat line or a short text above the hotbar.
scc.logic.ptip.surplus.item = The item whose surplus is removed. Fluids are not supported.
scc.logic.ptip.surplus.on = 1 = remove surplus now, 0 = wait. Unconnected it always works.
scc.logic.ptip.surplus.side = The side where the target inventory (chest, trash can, another network's interface) touches this block.
scc.logic.ptip.target = Stock to reach: orders target - stock - on order. Connect the Target input to make it variable.
scc.logic.ptip.text = The message text (up to 120 characters).
scc.logic.ptip.to = Owner = only who placed the block. Everyone = all players with access to this network.
scc.logic.ptip.value = The number this node gives.
scc.logic.ptip.w = Width of the note on the board (96-360).
scc.logic.ptip.what = What this node reacts to - hover a button for details.
scc.logic.rail.inspector.hide = Hide the inspector (Tab hides both sides)
scc.logic.rail.inspector.show = Show the inspector (Tab)
scc.logic.rail.palette.hide = Hide the palette (Tab hides both sides)
scc.logic.rail.palette.show = Show the palette (Tab)
scc.logic.route.add = + Add item
scc.logic.route.add.none = No known recipe uses %s. Add an own step and tell SCC what the machine makes.
scc.logic.route.add.own = Own step...
scc.logic.route.add.title = What happens to %s next? Pick the machine:
scc.logic.route.broken = This step does not use %s - the route is broken here
scc.logic.route.category = Machine category
scc.logic.route.catsearch = Search categories...
scc.logic.route.choose = Known recipe
scc.logic.route.chosen = This recipe is used for this step
scc.logic.route.click = Click to change or remove this step
scc.logic.route.done = Done
scc.logic.route.edit = Edit route...
scc.logic.route.empty = No items yet - add the items whose recipe you want to fix.
scc.logic.route.end.tip = End of the route - this is what the order makes
scc.logic.route.full = A route has at most %s steps.
scc.logic.route.inputs = Inputs
scc.logic.route.intro = Build the exact path: pick the raw material, then add machine after machine. Orders through this route go exactly this way - before the network rules and your own recipe choices.
scc.logic.route.next = Next machine
scc.logic.route.next.tip = Add the next machine to the route
scc.logic.route.nocats = No machine categories - the network needs a terminal and machines.
scc.logic.route.none = no entries yet
scc.logic.route.noruns = No machine for this in the network
scc.logic.route.nostart = Choose the raw material first - click the first field of the route.
scc.logic.route.output = Result
scc.logic.route.own = Own recipe
scc.logic.route.own.hint = Click a slot to choose an item, scroll to change the amount (Shift: 8), right-click to clear. The machine does the real work - SCC only plans with your numbers.
scc.logic.route.pick.tip = Click to use this recipe
scc.logic.route.recipe.none = The recipe catalogue knows no recipe for this item - use an own recipe.
scc.logic.route.remove = Remove
scc.logic.route.runs = A machine for this is in the network
scc.logic.route.search = Search machine or item...
scc.logic.route.slot.tip = Click: choose item - scroll: amount (Shift: 8) - right-click: clear
scc.logic.route.start = Raw material
scc.logic.route.start.hint = Where does the route begin? For example Raw Iron. After that you add the machines one by one - each step shows only recipes that really use the item before it.
scc.logic.route.start.pick = Choose raw material...
scc.logic.route.start.tip = Click to change the raw material
scc.logic.route.step = Step %s: %s
scc.logic.route.title = Recipe route
scc.logic.route.used = Used by
scc.logic.route.users = %s order node(s)
scc.logic.rsmode.level = Strength
scc.logic.rsmode.level.tip = The value itself is the signal strength (0-15) - for fill-level lamp chains.
scc.logic.rsmode.switch = On/off
scc.logic.rsmode.switch.tip = Any value except 0 gives full strength 15 - like a lever.
scc.logic.save.error = Not saved: %s
scc.logic.save.ok = Saved
scc.logic.save.pending = Saving...
scc.logic.search = Search nodes...
scc.logic.side.all = All sides
scc.logic.side.down = Bottom
scc.logic.side.east = East
scc.logic.side.north = North
scc.logic.side.south = South
scc.logic.side.up = Top
scc.logic.side.west = West
scc.logic.status.empty = Empty plan - start with a template or drag nodes from the palette
scc.logic.status.errors = Running - %s active, %s node(s) need attention
scc.logic.status.idle = Running - no action active
scc.logic.status.running = Running - %s action(s) active
scc.logic.status.ticks = evaluated every tick (Blinker)
scc.logic.style.bar = Action bar
scc.logic.style.chat = Chat
scc.logic.sum.blink = on %s t · off %s t
scc.logic.sum.channel = Channel: %s
scc.logic.sum.clock = every %s s
scc.logic.sum.delay = after %s s
scc.logic.sum.order.edge = %sx on edge
scc.logic.sum.order.fill = fill up to %s
scc.logic.sum.player.count = players online
scc.logic.sum.player.near = ≤%s blocks: %s
scc.logic.sum.player.online = %s online?
scc.logic.sum.surplus = keep %s → %s
scc.logic.sum.surplus.destroy = keep %s, DESTROY rest
scc.logic.to.all = Everyone
scc.logic.to.owner = Owner
scc.logic.tpl.hint = %s nodes · Ctrl+Z undoes it
scc.logic.tpl.insert = Insert
scc.logic.tpl.insert.tip = Insert at a free spot next to your plan (double-click or Enter works too)
scc.logic.tpl.inserted = Template inserted: %s - click a node to adjust it
scc.logic.tpl.iron_alarm = Iron alarm with own route
scc.logic.tpl.iron_alarm.desc = Below 1000 Iron Ingots, the plan orders iron along YOUR recipe route (with Mekanism: Enrichment Chamber 3 Raw Iron -> 4 Iron Dust, then the furnace; otherwise the Blast Furnace). While it produces, a Blinker flashes the redstone output - put a lamp next to the block.
scc.logic.tpl.iron_alarm.note = Iron below 1000: produce it along my route (left). While the order runs, the lamp next to this block blinks. Adjust the route via 'Edit route...'.
scc.logic.tpl.iron_alarm.short = Own iron route + alarm light
scc.logic.tpl.keep_stock = Keep in stock
scc.logic.tpl.keep_stock.desc = Below the target (1000 Iron Ingots), the network orders what is missing - with the normal recipe of your network. The display shows the stock live. Pick your own item in the Stock and Order nodes.
scc.logic.tpl.keep_stock.note = Keeps 1000 Iron Ingots in stock. Change the item in 'Stock' and 'Order', the amount in 'Compare' and 'Order'.
scc.logic.tpl.keep_stock.short = Never run out of an item
scc.logic.tpl.night_shift = Night shift
scc.logic.tpl.night_shift.desc = Only at night the plan keeps 4096 Stone Bricks in stock, in batches of 512 - your machines work while you sleep and stay free for you during the day. Change the item for your own building project.
scc.logic.tpl.night_shift.note = At night: fill Stone Bricks up to 4096 in batches of 512. During the day the machines stay free for you.
scc.logic.tpl.night_shift.short = Big orders only at night
scc.logic.tpl.overflow = Overflow warning
scc.logic.tpl.overflow.desc = Above 10,000 Cobblestone, a message appears above your hotbar (at most every 5 minutes) and the redstone output switches on - e.g. a warning lamp or a Toggle Bus that stops the quarry.
scc.logic.tpl.overflow.msg = Too much Cobblestone in storage!
scc.logic.tpl.overflow.note = Warns when more than 10,000 Cobblestone pile up: message + redstone. The message waits 5 minutes before it repeats.
scc.logic.tpl.overflow.short = Message + lamp when too full
scc.logic.tpl.power_saver = Power saver
scc.logic.tpl.power_saver.desc = Below 20 % power the redstone output switches on and stays on until power is back above 50 % (the Latch remembers it). Put a Toggle Bus next to the block to cut off less important parts of your network.
scc.logic.tpl.power_saver.note = Power below 20 %: redstone on (e.g. Toggle Bus cuts off a part of the network). Only above 50 % it switches off again - no flickering.
scc.logic.tpl.power_saver.short = Low power: cut big consumers
scc.logic.tpl.storage_display = Storage gauge
scc.logic.tpl.storage_display.desc = The stock becomes a redstone strength: every 1000 Cobblestone add one level, up to 15 at 15,000. Lay redstone dust with lamps from the block - the further the light reaches, the fuller your storage. At 15,000 a short message tells you it is full.
scc.logic.tpl.storage_display.msg = Cobblestone storage is full.
scc.logic.tpl.storage_display.note = Cobblestone as a lamp chain: 1 level per 1000, at most 15. Display shows the exact number; at 15,000 a message says it is full.
scc.logic.tpl.storage_display.short = Fill level as a lamp chain
scc.logic.tpl.title = Templates - pick one to see what it does
scc.logic.value.off = off
scc.logic.value.on = on
scc.logic.what.fill = Fill %
scc.logic.what.fill.tip = How full the machine's slots are, 0-100 %.
scc.logic.what.full = Full
scc.logic.what.full.tip = 1 when every slot of the machine is full - it cannot take more.
scc.logic.what.idle = Idle
scc.logic.what.idle.tip = 1 while no order uses the calculator and its machine shows no work.
scc.msg.logic.message = [%s] %s
scc.tip.logic_calculator = A node editor for your network: sources, logic and actions. Orders items on its own, forces your own recipe routes, blinks lamps, pauses machines and talks to other Logic Calculators by radio.
```

## 8. Final 1.7.10 port decisions

- **Own mod and registration:** the package is `scc_logic` (`LogicMod`, `after:scc_unofficial`,
  no optional-mod dependency). The single untiered block is registered through
  `LogicBlocks` into `SccPort.tabStorage` and inserted in `SccTab.ORDER` right after
  `requester` and before `interface`. Its recipe is the exact 1.7.10 table translation of
  `GCG / PRP / GQG` (`SccRecipes`: gold ingot, comparator, repeater, requester, quartz).
  No new `/scc` setting exists; the existing power/controller settings apply. Raw upkeep
  is 100 in `ControllerHooks` and `ControllerJoin` (`LiveTierAccess`). It is a network block
  in `NetworkBlocks`.
- **Plan, limits and packets:** `LogicPlan` keeps every original limit (96 nodes, 256
  links, 98,304 text chars, 16 route steps, 9 own inputs, 120 message chars, 20,000 coordinate
  units, 300 note chars, 32 channel/player chars, 1,200 blink ticks, 64 range, 1,024 surplus
  rate) and all 32 node types. Share codes keep the CRC/deflate/Base64url format; raw plan
  text is accepted too. `LogicPayload` (OPEN/LIVE/SAVED/BAR/ROUTE_RECIPES) and
  `LogicEditPayload` (SAVE/PING/CLOSE/ROUTE_RECIPES) use chunked Base64 bodies below the
  1.7.10 custom-payload limit; chunks carry their id/part/total and are reassembled with
  pending/stale caps. The client reassembler lives in common `LogicPayloadHandler` and only
  talks to the sided proxy (no client classes in common). Server `LogicEditHandler` queues
  work on the server thread and checks chunk consistency, total size, `LogicAccess.inReach`
  (12 blocks), loaded tile type, owner/op permission (owner UUID or permission level 2; a
  null owner is open), the 5-tick per-player save throttle, and `rightstake` for plans with
  a surplus node. Malformed/forged packets are dropped without disconnecting.
- **Evaluation:** the tile evaluates twice per second (every 10 ticks, offset by position),
  every tick when the plan contains a Blinker, and immediately for an empty plan no longer
  runs. Sources, logic, timers, memory loops (Latch/Delay break cycles), actions, redstone
  and radio are ported in `TileEntityLogicCalculator`. Redstone input queries neighbours
  with `World.getIndirectPowerLevelTo(x,y,z,sideOrdinal)` and ignores sides the block powers
  itself; outputs use `isProvidingWeakPower/StrongPower` with the opposite face. A 200-node
  plan was measured under 0.1 ms per evaluation in the test suite. Unknown node types are
  ignored by the evaluator (validation rejects them at save). Memory, signal, owner and
  persisted job ids round-trip through NBT.
- **Orders and routes:** Order nodes need a terminal in the network (`noterminal`); planning
  runs asynchronously on `OrderWorker("scc-logic", 1)` over a live snapshot of stock, fluids,
  machines and player recipe choices and is delivered back on the server thread. A plan with
  only table steps executes through `CraftExecutor` against the live network; machine steps
  start through `ProcessingOrders.start` anchored at the terminal. `LogicJobLog` records
  finished jobs for the Job finished node and is also fed by the processing-order finish
  hook; `ProcessingCalculator`'s `calc` node pauses/resumes the target machine via
  `holdByLogic`/`ProcessingEngine.setLogicPaused`. Known route entries force one recipe id;
  own entries become synthetic machine recipes from their inputs/counts/category and must
  name a machine category present in the network. `LogicRouteInfo` supplies the route
  editor's known-recipe catalogue from `RecipePreparer` on demand (capped at 64 rows).
  After a refusal or failed job the node backs off exponentially and reports `norecipe`,
  `route`, `missing`, `noplanner`, `rejected` or `jobfailed`; missing-ingredient gaps are
  retried when stock arrives. Orders are server-planned and do not require an online player
  when recipes are ready (the port has no original online-player gate).
- **Surplus and machines:** `surplus` moves items from the network into the inventory on
  its chosen side using `StorageAccess` (side opposite the block), or deletes them when
  `destroy=1`; it refuses targets belonging to the network (`loop`), missing targets
  (`notarget`), full targets (`targetfull`), fluids (`nofluid`), and preserves
  source+target item totals on partial moves. Randomised tests verify no loss/duplication.
  `machine` watches a `ProcessingCalculator` in the network for idle/fill/full (missing
  calculator or inventory gives `calcgone`/`noinventory`); `calc` holds it until released or
  for ~1.25 s after its input turns off. `jobend` consumes `LogicJobLog` entries matching
  the network sites and optional item/what filter. `stock` reads item counts and fluid mB
  through `NetworkView`; `power` reads controller/battery storage percent; `jobs`/`onorder`
  read `ProcessingOrders`; `player` uses the online player list; `message` sends chat or the
  action-bar overlay (3 s client HUD, since 1.7.10 has no action bar packet) to owner/all
  with cooldown; `radio_tx`/`radio_rx` share a per-owner scope over channels trimmed/lowercased
  with 25-tick freshness and maximum merge (no FTB Teams scope in this port).
- **Editor UI:** `LogicEditorScreen` follows the original 336×216 window, palette/inspector
  rail, status bar, colours, node/note/link geometry, zoom limits (0.3–2.0), pan/drag/band
  selection, two-button mouse paths, keyboard shortcuts, tooltips and screen-scale fitting
  via `SccGuiScale` (parent editor restores the user scale on close; picker/route modal do
  not pause the game). It uses `SccGui`/`SccButton`/`StarFx` from the terminal package for
  the visual language. Palette search/collapse, drag/drop, inspector parameter editors,
  live values/blink, template and library overlays, help overlay, route editor, import/export
  share codes, and the calculator picker are ported. `LogicItemPickerScreen` lists registered
  items at metadata 0 plus Forge fluids when allowed, with search and grid scroll (it does
  not include the original optional craftable-only filter). `LogicRouteEditor` lists known
  recipes once the server answers and edits own steps with pickers/counts. Library files
  live only under `config/scc/logic_plans/*.txt` (sanitised names, path checks, size cap),
  preferences in `config/scc/logic_editor.txt`; deletion needs the two-click confirmation
  (`Sure? Click again`). Templates are built in `LogicTemplates`; the iron template uses the
  Mekanism route when present, otherwise vanilla furnace steps (the port has no Blast
  Furnace recipe requirement), with raw-iron/ore fallback.
- **Not ported / deliberately replaced:** no FTB Teams security or radio scope, no Jade
  provider (the 1.7.10 port has no Jade integration for this block), no original guide
  screen (`GuideScreen` entries are covered by the editor Help overlay), no dedicated block
  sounds (the original Logic Calculator asset set has none), and no `world.continues`
  client-side node evaluation copy: the server is authoritative and sends live text to
  watchers. Packets are not sent to unloaded tiles; all world access is guarded by
  `blockExists` and `isRemote` checks.
