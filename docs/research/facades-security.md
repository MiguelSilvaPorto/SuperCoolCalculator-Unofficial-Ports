# Super Cool Calculator 1.7.3 — cable facades and the Security Terminal

This document describes the cable **facade** and the **Security Terminal** of **Super Cool
Calculator 1.7.3** (MIT, XxRonaldxX), as found in the decompiled source in
`fonte-1.7.3/de/scc/calculator/` and the assets under `x/`. It is the porting reference for
the 1.7.10 port in `versions/1.7.10`, including what 1.7.10 and GT New Horizons cannot have
and what the port puts in its place. Research only for the original facts; the port section
was added after the implementation.

Conventions:

- Source paths are relative to `fonte-1.7.3/de/scc/calculator/` unless stated. Asset paths
  are relative to `x/`.
- **GUESS** marks something inferred and not proven from the source.
- **Port** marks a deliberate difference in the 1.7.10 port.

---

## 1. What already exists in the port (checked with `git grep` before coding)

The 1.7.10 port already had these building blocks and this task builds on them instead of
copying them:

| Port piece | Where | Relation to this task |
|---|---|---|
| Cable host block and tile | `block/BlockCable.java`, `block/TileEntityCable.java` | Holds cable flag, six connector parts (`ConnectorState`) and six panels (`TerminalPanelState`) in one block, as the original's `CableBlock`/`CableBusBlock` pair does. Gets the facade state, the covered full-cube block variant, drops and pick-block. |
| Panel shapes and renderer | `block/CableBoxes.java`, `client/CableRenderer.java`, `terminal/client/TerminalPanelRenderer.java` | 12×12×2 wall plate and neck, 1/16 block boxes; the Security Terminal is added as one more panel kind with its own textures. |
| Panel placement | `terminal/ItemTerminalPanel.java`, `terminal/ItemMonitor.java` | Right-click a cable side puts the panel into the cable tile entity; otherwise places a standalone wall block. Security Terminal copies this rule. |
| Standalone panel blocks | `terminal/BlockTerminalPanel.java` (terminal/crafting terminal), `terminal/BlockMonitor.java` | Facing in metadata, wall shape, network node, opening a screen. Security Terminal copies this pattern. |
| Screen helpers | `client/SccGui.java`, `client/SccButton.java`, `client/GuiConnector.java`, `terminal/client/SccContainerScreen.java` | Same flat colours, frames, buttons, scroll bar and tooltip drawing as the original `SccPanelScreen`/`SccGui`. The Security screen is drawn with these. |
| Wrench | `parts/ItemWrench.java`, `parts/PartWrenchLogic.java`, `parts/WrenchDrops.java` | Shift + right-click dismantle already lives here. It takes the facade first, then a panel/part, then the block. |
| Controller and `/scc` | `controller/TileEntityCalculatorController.java`, `controller/BlockCalculatorController.java`, `controller/ControllerConfig.java`, `controller/ControllerCommandLogic.java`, `CommandNetwork.java`, `SccHelp.java` | Controller gets the owner and the per-player rights map; `/scc` gets the `security` setting and `trust`/`untrust`/`rights` subcommands. |
| Network scan and storage | `storage/NetworkScanner.java`, `storage/NetworkCache.java`, `storage/NetworkView.java`, `storage/ConnectorRef.java` | A network is found from any cable/connector position without loading chunks; the first `TileEntityCalculatorController` in the view is the controller that decides rights. |
| Network registry and tab | `block/NetworkBlocks.java`, `SccTab.java`, `SccPort.java` | New blocks/items join the common list, the creative tab order and the mod registration; the port had no facade or security terminal before (`git grep` found no `facade`/`security` classes, only unrelated words in comments/texts). |
| NEI and recipe tests | `nei/NeiPage.java`, `nei/NeiRecipePages.java`, `nei/NeiRecipePagesTest.java` | Recipe pages for the facade in NEI; Shaped/Shapeless recipes for the Security Terminal are normal 1.7.10 recipes NEI reads from the crafting manager. |
| Translation guard | `TranslationTest.java` | Every new literal key needs English and Brazilian Portuguese, same placeholders, no leftover English in Portuguese. |

The original's own `docs/research/network-blocks.md` §2.3 and `commands.md` already described
the modern code; this file restates the facade and security parts with the 1.7.10 mapping.

---

## 2. Item: Facade (`scc:facade`)

Source: `network/FacadeItem.java`, `network/Facades.java`, `network/FacadeRecipe.java`,
`network/FacadeDisplayRecipes.java`, `client/FacadeItemRenderer.java`,
`client/FacadeBakedModel.java`, `client/FacadeLevelView.java`, `client/FacadeRefresh.java`,
`client/FacadeTracker.java`, `client/CableFacadeRenderer.java`, `network/WrenchItem.java`,
`network/NetworkBlockEntity.java`, `network/FacadeShell.java`, `network/FacadeFaces.java`.

### 2.1 Identity, stack data and name

- Plain item, max stack 64 (`new Item.Properties()`), registered as `scc:facade`. It is not a
  block item.
- A facade is either **blank** or **stamped**: the stamped form stores the target block id in
  the data component `scc:facade_block` (`ResourceLocation`), the blank form has no component
  (`FacadeItem.of(Block)`, `blockOf(ItemStack)`). `blockOf` returns null for air or a missing
  id.
- Display name: blank → item name (`Facade` / `Fachada`); stamped →
  `scc.tip.facade.of` = `"Looks like: %s"` / `"Aparência: %s"` with the block's own name
  (`FacadeItem.getName()`).
- Tooltip: the mod-wide tooltip hook adds `scc.tip.facade` for the item id
  (`client/SccTooltips.java` derives `scc.tip.<path>`); `scc.tip.facade.empty` exists in the
  1.7.3 language files but is referenced by no Java code in 1.7.3 (dead text).
- Item model: custom `builtin/entity` model; `FacadeItemRenderer` draws the frame
  `item/facade_frame` (bars, 11×1.5 px, texture `facade_frame.png`) and inside it a cube of
  the stamped block scaled to `0.3125` (5/16) and translated `(0.34375, 0.34375, 0.3125)`
  (`11/32, 11/32, 10/32`). Blank shows the frame only. The frame model is six boxes:
  top bar `[2.5,2.5,7.3]–[13.5,4,8.7]`, bottom bar `[2.5,12,7.3]–[13.5,13.5,8.7]`, left bar
  `[2.5,4,7.3]–[4,12,8.7]`, right bar `[12,4,7.3]–[13.5,12,8.7]`, back plate
  `[3.9,3.9,7.4]–[12.1,12.1,8.0]`.
- If a stamped block's model throws while drawing, the client logs one warning per block and
  falls back to the frame (session-only blacklist `FacadeItemRenderer.BROKEN`).

### 2.2 Which blocks can be a facade

`Facades.canCover(Block)` / `Facades.blockFrom(ItemStack)`:

- false for `EntityBlock` (any block with a block entity);
- false for the cable itself (`SCCRegistry.CABLE`);
- false when the default block state has a fluid;
- true only when the default state's shape is a full block (`Block.isShapeFullBlock`),
  measured on an empty world view; exceptions count as false.
- `blockFrom(ItemStack)` extracts `BlockItem#getBlock` and then applies `canCover`. Other
  items (not block items) are rejected.

So plain full cubes of vanilla and mods work, including GregTech casings. A block with a
tile entity (chest, machine, GT tile casing) cannot be a facade.

### 2.3 Applying, removing, drops and picking

- `FacadeItem.useOn` (also `onItemUseFirst`, so shift-clicking a block still applies it):
  1. client: returns `SUCCESS` (handled by server);
  2. blank (`blockOf == null`): `scc.msg.facade.noblock` (action bar), `FAIL`;
  3. target block state must have the `CableBlock.COVERED` property *and* the block entity
     must be a `NetworkBlockEntity`, otherwise `scc.msg.facade.nocable`, `FAIL`;
  4. if `facade() != null`: `scc.msg.facade.already`, `FAIL`;
  5. stores the block (`setFacade`), plays **the facade block's own place sound**
     (`block.defaultBlockState().getSoundType().getPlaceSound()`, volume 1, pitch 1), shrinks
     the stack by 1 unless creative, sends `scc.msg.facade.on` (action bar), `CONSUME`.
- The `COVERED` property exists on the cable, the cable bus, the storage connector, the
  controller and every wall panel/part block (`CableWiring.add` adds it; `FacadeFaces` is
  implemented by all blocks with it). So in 1.7.3 a facade can go on a cable/bus **or** on any
  network device that carries that property, not on foreign blocks.
- `NetworkBlockEntity.setFacade(Block)` stores the block id string in NBT key `"Facade"`,
  sets `COVERED=true` on the block state if it has the property, marks changed and syncs. If
  the block entity is hosted in a cable bus it delegates to the bus, so the bus stores one
  facade for the whole block. `loadFacade` restores it, asks for a model-data refresh and
  refreshes the client chunk.
- Dropping/breaking: `Facades.addFacadeDrop` appends `FacadeItem.of(facade)` to the block's
  drops (`CableBlock.getDrops`, `CableBusBlock.getDrops`, `WallPanel.addDrops`,
  `StorageConnectorBlock.getDrops`, ...). Thus breaking a covered block gives the cable/parts
  back **and** the facade item. Breaking the cable bus with parts drops all parts too.
- Wrench (`WrenchItem.useOn`): sneak + right-click first calls `dismantle`, which checks
  `SccSecurity.checkBreak`, then if the block is a `NetworkBlockEntity` with a facade removes
  the facade (`setFacade(null)`), gives `FacadeItem.of(facade)` straight to the player's
  inventory, plays `SoundEvents.ITEM_FRAME_REMOVE_ITEM` and says `scc.msg.wrench.facade`
  ("Facade taken off"). The next shift-click takes the cable/part.
- Pick block: `CableBusBlock.getCloneItemStack` returns the part item under the crosshair or
  the cable item; it does **not** return the facade item. A covered plain cable returns the
  cable item. (The facade is an extra drop, not the picked item.)

### 2.4 Shape, light, culling, appearance while covered

- `FacadeShell`:
  - shape `Shapes.block()` while covered (collision, selection and occlusion);
  - `lightBlock` returns 15 while covered (blocks light like a wall);
  - `propagatesSkylightDown` false while covered;
  - occlusion shape full block, so neighbours hide the faces they share with it;
  - `appearance` returns the facade block's default state for neighbour tint/grass-style
    checks.
- `FacadeFaces.hidesNeighborFace` makes a neighbour hide its face when the facade is an
  occluding full face; `skipRendering` uses the facade's own state.
- Colour tint: block colour handler asks the facade block's colour handler
  (`SccClientSetup.onBlockColors`), so grass/leaves facades get biome colour.
- Rendering on the client:
  - `FacadeBakedModel` wraps the block model; while covered it returns the facade block's
    quads/model data instead of the cable model. `FacadeLevelView` gives the facade model a
    world view in which neighbouring covered cables already report their facade state, so
    connected glass-style models/fences/culling see the right neighbours. Model data is
    computed through a 5×5×5 view around the block.
  - `CableBusModel.panelsOnFacade` still draws every non-flipped panel on top of the facade:
    each panel model is translated outward by `FACADE_LIFT = 0.03125` (0.5 px) along its
    facing and scaled perpendicular to its facing by
    `1 - 2 * (FACADE_SHRINK + cornerInset)` with `FACADE_SHRINK = 0.009375`, so the panel
    sits proud of the facade with a visible rim of facade around it.
  - With a `WrenchItem` in the main **or off-hand** (`FacadeBakedModel.xray()`), the facade
    model is hidden and `CableFacadeRenderer` draws only a coloured wireframe box (colour from
    the facade's map colour, at most 32 blocks away) so the cable and panels underneath can
    be seen. `FacadeTracker` marks positions and refreshes chunks when the wrench is switched
    in or out.
  - `FacadeRefresh.after` refreshes the model data of the six neighbours and the chunk
    section when a facade changes.
- The block keeps working as a cable/panel underneath: network scan, storage, power and
  panel interaction are unchanged.

### 2.5 Recipes and recipe display

`FacadeRecipe` (custom recipe `scc:facade`, category building/misc):

| Recipe | Shape | Ingredients | Result |
|---|---|---|---|
| Cross, block | 3×3 `" N " / "NBN" / " N "` | 4 × iron nugget (N), 1 × any coverable full block item (B) | 4 × facade stamped with B |
| Cross, blank | 3×3 `" N " / "N N" / " N "` | 4 × iron nugget (N), centre empty | 4 × blank facade |
| Stamp | shapeless 2 slots | 1 × facade + 1 × any coverable full block item | 1 × facade stamped with that block |

- `FacadeRecipe.matches()` is true when `assemble()` is non-empty. `getRemainingItems` is the
  default (no container left). `canCraftInDimensions(w,h)` requires `w*h >= 2`.
- **Discrepancy found in 1.7.3:** `FacadeRecipe.fromStamp()` only checks that one item is a
  `FacadeItem`, not that it is blank. So in the 1.7.3 code an already stamped facade + another
  block matches and overwrites the facade (old block lost), although `scc.jei.facade` says
  "A blank facade can be stamped once; an already stamped one is not accepted, so a facade is
  never repainted with the old block lost." The port follows the written rule (blank only) so
  items are never repainted/lost; this is documented as a 1.7.3 bug not copied.
- Display recipes (`FacadeDisplayRecipes`, JEI): synthetic recipe ids
  `scc:jei/facade_cross_blank`, `scc:jei/facade_cross_<block path>` for every coverable block
  (with the vanilla/registry path; lookup tries `minecraft:<path>` then any registry path) and
  `scc:jei/facade_stamp_<block path>`. The display recipes point at the same ingredients as the
  real recipe; the JEI category attaches `scc.jei.facade` to the facade item. NEI in 1.7.10
  cannot use synthetic JEI ids; the port exposes the same two families as NEI-independent page
  data (`sccport.nei`) and the real recipes are in the 1.7.10 crafting manager.

### 2.6 Sounds, messages and language keys (facade)

| Key | English | Português (BR) |
|---|---|---|
| `item.scc.facade` / `tile.facade.name` (port item name key) | Facade | Fachada |
| `scc.tip.facade` | Put it on a cable - or on a storage connector, collector, redstone emitter, antenna, monitor or wireless block - and it looks like that block. Craft it with any block you like, or blank, and stamp it with a block later. | Coloque-a em um cabo - ou em um conector de armazenamento, coletor, emissor de redstone, antena, monitor ou bloco sem fio - e ele fica com a aparência daquele bloco. Fabrique-a com qualquer bloco que quiser, ou em branco, e aplique um bloco depois. |
| `scc.tip.facade.empty` (unused in 1.7.3 Java) | No block set - craft it together with the block you want. | Nenhum bloco definido - fabrique-a junto com o bloco desejado. |
| `scc.tip.facade.of` | Looks like: %s | Aparência: %s |
| `scc.msg.facade.noblock` | That is not a full block - a facade needs one. | Isso não é um bloco inteiro - a fachada precisa de um. |
| `scc.msg.facade.nocable` | A facade needs a cable or a network block with room under it. | A fachada precisa de um cabo ou de um bloco de rede com espaço embaixo. |
| `scc.msg.facade.already` | There is already a facade on this block. | Já existe uma fachada neste bloco. |
| `scc.msg.facade.on` | Facade applied | Fachada aplicada |
| `scc.msg.wrench.facade` | Facade taken off | Fachada removida |
| `scc.jei.facade` | Two ways to a facade. Four iron nuggets around any full block, vanilla or modded, give four facades that look like that block. Four iron nuggets around an empty middle give four blank facades - craft a blank one together with any block and it takes that block's look, one for one. A blank facade can be stamped once; an already stamped one is not accepted, so a facade is never repainted with the old block lost. Put one on a cable with right-click and the cable vanishes into the wall - it keeps a full block's shape, blocks light like a wall, and neighbouring blocks connect to it. The network keeps running underneath. The wrench takes the facade off again with shift + right-click. | Dois caminhos para uma fachada. Quatro pepitas de ferro em volta de qualquer bloco inteiro, vanilla ou de mod, dão quatro fachadas com a aparência desse bloco. Quatro pepitas de ferro em volta de um meio vazio dão quatro fachadas em branco - fabrique uma em branco junto com qualquer bloco e ela assume a aparência desse bloco, uma por uma. Uma fachada em branco pode ser estampada uma vez; uma já estampada não é aceita, então uma fachada nunca é repintada perdendo o bloco antigo. Coloque uma num cabo com clique direito e o cabo some na parede - ela mantém o formato de um bloco inteiro, bloqueia a luz como uma parede e os blocos vizinhos se conectam a ela. A rede continua funcionando por baixo. A chave inglesa tira a fachada de novo com shift + clique direito. |

Guide texts (`scc.guide.tools.facade`, `scc.guide.tools.wrench` entries about facades) exist in
`en_us.json`/`pt_br.json`; the ported manual chapter `tools` already has entries for wrench
and facade, extended with the facade paragraph.

---

## 3. Block: Security Terminal (`scc:security_terminal`)

Sources: `network/SecurityTerminalBlock.java`, `network/SecurityTerminalBlockEntity.java`,
`network/SccSecurity.java`, `network/SecurityViewPayload.java`,
`network/SecurityEditPayload.java`, `client/screen/SecurityScreen.java`,
`client/screen/RightGlyphs.java`, `network/SccCommands.java`, `SccServerConfig.java`,
`SccEvents.java`, `network/CalculatorControllerBlockEntity.java`, `compat/jade/SecurityProvider.java`.

### 3.1 Block, placement and identity

- `SecurityTerminalBlock extends Block implements EntityBlock, SimpleWaterloggedBlock, CablePart,
  FacadeFaces`, properties `panelProps()`: hardness 2.0, resistance 6.0, metal sound,
  no occlusion. Shape/placement/light/occlusion/drops come from `WallPanel`/`FacadeShell`
  exactly like the wall terminal: 12×12×1.8/2 px plate facing the block it is attached to,
  neck when on a cable, covered by a facade like any panel; breaking drops the terminal item
  (+ cable if it was hosted on one, via `WallPanel.addDrops`).
- The block is a **panel** (`CablePart`), so right-clicking a cable side with the item puts it
  into the cable bus beside the cable, keeping the cable; otherwise it is placed against the
  wall facing the clicked block. It is a network node (`NetworkBlockEntity`), so it joins the
  network through its neighbours.
- Its block entity is `SecurityTerminalBlockEntity extends NetworkBlockEntity`;
  `controller()` returns the first controller in `network().controllers()`.
- Right-click (server): `SecurityViewPayload.open(player, be)`
  - no controller → chat `scc.msg.security.nocontroller`;
  - not `mayManage(player, controller)` → chat `scc.msg.security.notowner`;
  - otherwise sends `SecurityViewPayload` to the player, which opens/updates
    `SecurityScreen` (no inventory, no menu slots).
- Textures: `security_terminal_front/back/side_l/side_r/top/bottom.png` (16×16, copied from
  `x/assets/scc/textures/block`). Model `security_terminal.json`: one box from
  `[2,2,0.2]` to `[14,14,2]`, north/front UV `0,0,16,16`, back `0,0,16,16`; sides use
  `side_l`/`side_r`, top/bottom as in the JSON; `part_neck_2` when `neck=true`. Item model
  inherits the block model with GUI display `rotation [25, 205, 0]`, `translation [-2.77,
  2.51, 0]`, `scale 0.95`.
- Recipe (shaped 3×3, `scc:security_terminal`, category misc):
  `"IRI" / "GDG" / "III"` with I = iron ingot, R = redstone, G = gold ingot, D = terminal
  (`scc:terminal` in 1.7.3; port: `storage_terminal`). Output: 1 Security Terminal.
  Original recipe unlock advancement: inventory contains terminal (1.7.10 has no recipe book).
- Loot: drops itself (survives explosion); copy custom name. In 1.7.10: normal block drop.
- Creative tab: directly after `wall_crafting_terminal` (registration order in
  `SccRegistry`: cable, storage_connector, terminal, crafting_terminal, wall_terminal,
  wall_crafting_terminal, security_terminal, then processing...). Facade item is registered
  after the wrench and before the network tool.

### 3.2 Rights model (`SccSecurity`)

Four rights, bit values and ids:

| Right | Bit | id | Tooltip key / English / Português |
|---|---|---|---|
| TAKE | 1 | `take` | `scc.gui.security.right.take` — Take: may take items and fluids out of the network's storage. / Retirar: pode tirar itens e fluidos do armazenamento da rede. |
| PUT | 2 | `put` | `scc.gui.security.right.put` — Put: may put items and fluids into the network's storage. / Guardar: pode colocar itens e fluidos no armazenamento da rede. |
| ORDER | 4 | `order` | `scc.gui.security.right.order` — Order: may start crafting jobs on this network. / Pedir: pode iniciar tarefas de fabricação nesta rede. |
| BUILD | 8 | `build` | `scc.gui.security.right.build` — Build: may open and change the blocks of this network. / Construir: pode abrir e alterar os blocos desta rede. |

`ALL = 15`. Text names for denial: `scc.right.take/put/order/build` = "take out" / "put in" /
"order" / "change blocks" (pt: "retirar" / "depositar" / "pedir" / "alterar blocos").

- `SccSecurity.may(player, network, right)`:
  - true if player or network null; true if server config `security` is false; true if the
    player has permission level 2 (operator);
  - takes the **first** controller in `network.controllers()`; with no controller → true;
  - true if the controller's owner is that player; if owner is null → true (network without
    owner is open); otherwise `(effectiveRights(uuid) & right.bit()) != 0`.
- `mayId(uuid, network, right)`: same for a stored player id; null network/security off/no
  controller/owner → true; controller with owner but null uuid → false; same owner/rights test.
- `mayManage(player, controller)`: false for null player; true for OP 2; true when controller
  is null? No: original returns false when controller null; true when owner is null or equals
  the player. (The security terminal block already reports "no controller" first.)
- `check(player, network, right)`: `may(...)`, otherwise sends action-bar/chat
  `scc.msg.security.denied` with `Component.translatable("scc.right." + right.id())`.
- `checkBreak(player, NetworkBlockEntity block)`: security off → true; controller → only
  `mayManage` else message `scc.msg.security.controller`; any other network block →
  `check(player, network, BUILD)`.
- `mayJoin(player, network, placedPos)`: security off/op true; for every controller in the
  network not at `placedPos`, if owner is another player and that player has no BUILD bit →
  false. Used when placing an SCC block next to a network.
- `inReach(player, pos)`: server player, chunk loaded (`level.isLoaded(pos)`), squared distance
  from player block position ≤ 144 (12 blocks).
- `parse(text)`: splits on `[,;+ ]`, ORs known right ids (case-insensitive), blank or no
  known right → 15 (all).
- `show(bits)`: `"all"` for 15, `"none"` for 0, otherwise comma-separated right ids in enum
  order take,put,order,build.

### 3.3 Controller storage and owner

`CalculatorControllerBlockEntity` (in the port `TileEntityCalculatorController`) owns:

- `owner` UUID, `ownerName` string; `rights` map UUID→bits; `names` map UUID→name;
  `teamRights`/`teamNames` maps for FTB Teams (not available in 1.7.10/GTNH, see §4).
- `rightsOf(uuid)` → bits or 0; `effectiveRights(uuid)` ORs team rights if FTB Teams has one
  for the player.
- `trust(uuid, name, bits)`, `untrust(uuid)`, `trusts(uuid)`, `trusted()` list of
  `Trusted(id, name, bits)`; same for teams; `trustList()` strings `"name: rights"` and
  `"[team] name: rights"`.
- `setOwner(uuid, name)`.
- NBT: controller `"owner"` UUID, `"ownerName"` string, `"trusted"` list of
  `{id, bits, name}`, `"trustedTeams"` list. Client update tag, `copySettings()` and block
  settings copies **remove** owner/rights (`getUpdateTag`, `copySettings` remove `owner`,
  `ownerName`, `trusted`, `trustedTeams`); `pasteSettings()` keeps the controller's owner and
  rights while applying the rest (so pasting settings from a dropped controller item never
  steals ownership).
- Owner is set in `CalculatorControllerBlock.setPlacedBy` from the placing player
  (`player.getUUID()` and profile name). A controller placed by a machine/dispenser has no
  owner; the Security Terminal then shows "owner: nobody" and the Claim button.

### 3.4 Security Terminal window (`SecurityScreen`)

Layout numbers (all in GUI pixels, panel `248 × 202` centred; `sccRender` draws original
`SccGui` style):

| Element | Position / size |
|---|---|
| Panel | 248 × 202, header 18 |
| Title | x+10, y+5, accent colour `scc.gui.security.title` |
| Status line (on/off, wrapped max 2 lines) | x+10, y+22, width 228; colour GOOD when on, WARN off |
| Owner line | x+10, y+44: `scc.gui.security.owner`, value or `owner.none` |
| Divider | y+56, from x+6 width 236 |
| Column header | x+10, y+58+2: `players` or `players_teams` (muted) |
| Four right glyph columns | `x = 157 + ordinal * 15`, y+58, 12×12 each, glyph 8×8 at +2,+2, tooltip right text |
| List | starts y+72, 6 rows × 14 high, row background on odd rows (`ROW_ALT`), hit areas name x+10..151, boxes 12×12 at y+1, remove 12×12 at x+220 |
| Scrollbar | x+240, y+72, height 84, 6 visible rows |
| Name field | x+10, y+162, height 14, width `178` without teams; with teams `118` |
| Add button | right of field: bottom x = 248-10-44, width `max(44, min(80, font.width("Add")+24))`, h 14, icon "add", tooltip `scc.gui.security.add.tip` |
| Refresh button | x+6, y+182, 70×15, icon "cycle", `scc.gui.security.refresh` / tooltip |
| Close button | x+248-66, y+182, 60×15, icon "close", `scc.gui.report.close` |
| Claim button | shown only when owner empty: x+80, y+182, 96×15, icon "flag", `claim`, alert style, tooltip `claim.tip` |
| Field hint | `addhint` ("Player name") without teams; `addhint.teams` with teams |
| Empty list | y+76, wrapped 3 lines, `empty` / `empty.teams` (muted) |
| Team glyph | 8×8 art `.##..##.`/`.##..##.`/`........`/`###..###`/`###..###`/`###..###`/`........`/`........` at x+10, y+3 (team rows only) |
| Row name | clipped to 130 px for team rows (plus count `" (N)"` or `" (-)"` for gone team), 141 px for players; players' tooltip full name, team tooltip `team.tip` / `team.gone` |
| Right box | 12×12 inset, 10×10 fill if set (`CHECK_ON` when enabled server, `CHECK_OFF` when security off), bright border when set and enabled, glyph colour on/off, hover overlay (`ROW_HOVER`) |

Right glyph pixel art (`RightGlyphs`, 8 rows × 8 columns, `#` = drawn pixel):

- TAKE: `" ...##..."`, `"..####.."`, `".######."`, `"...##..."`, `"...##..."`, `"........"`, `"########"`, `"########"`
- PUT: `"...##..."`, `"...##..."`, `"...##..."`, `".######."`, `"..####.."`, `"...##..."`, `"########"`, `"########"`
- ORDER: `"##......"`, `"####...."`, `"######.."`, `"########"`, `"########"`, `"######.."`, `"####...."`, `"##......"`
- BUILD: `"..#####."`, `".######."`, `"..#####."`, `"....#..."`, `"....#..."`, `"...#...."`, `"...#...."`, `"..#....."`

Interaction:

- Left/right click buttons; click right box toggles that bit for that row: client sends the
  row's bits `^ right.bit()` with `SET` (player) or `SET_TEAM` (team); click cross removes
  player/team. `refresh` sends `REFRESH`; claim sends `CLAIM`; add button sends `ADD` with
  trimmed field text and bits 0 (server turns 0 into 15); Enter in field adds typed player.
  Field max length 16 (players) / 64 (teams). Mouse wheel scrolls one row, clamped.
- No pause (`isPauseScreen` false), so opening keeps the world running.
- Team rows/buttons only exist when `teamsOn` (FTB Teams loaded on the server); with no FTB
  Teams the window shows only players, header `players`, no Team button.

### 3.5 Packets and server checks (`SecurityViewPayload`, `SecurityEditPayload`)

`SecurityEditPayload(pos, action, target, name, bits)` client→server; fields limited:
name ≤ 64 chars; UUID optional. Actions: `REFRESH=0`, `ADD=1`, `SET=2`, `REMOVE=3`,
`CLAIM=4`, `ADD_TEAM=5`, `SET_TEAM=6`, `REMOVE_TEAM=7`. Constants in server: max entries 256,
max name 16, max team name 64, max known teams 24.

Server handling:

1. `inReach(player, pos)` must be true (otherwise silently ignored).
2. Find the Security Terminal at `pos` (panel on a cable / standalone) and its controller;
   no controller → message `scc.msg.security.nocontroller`.
3. `CLAIM` (only when controller has no owner): `setOwner(player uuid, player name)`, then
   message `scc.msg.security.claimed` and send view. If owner already set, nothing changes.
4. Any other action requires `mayManage(player, controller)`; otherwise message
   `scc.msg.security.notowner` and no change.
5. `bits = bits & 15`.
   - ADD: trim name; empty ignored. Find online player by name, else server profile cache
     (1.7.3 does this lookup async and re-checks reach, not removed, still mayManage before
     applying; not found → `scc.msg.security.unknown`). If target is owner → message
     `scc.msg.security.isowner` with name. If not already trusted and list size ≥ 256 →
     `scc.msg.security.full` with 256. Else `trust(uuid, name, bits == 0 ? 15 : bits)` and
     chat `scc.msg.security.trusted` (name, `show(bits)`: `"all"` for 15).
   - SET: target != null, trusted, and not the owner → `trust(target, existingName, bits)`.
   - REMOVE: target != null and trusted → `untrust(target)`; message `scc.msg.security.untrusted`
     with name or UUID string if name empty.
   - ADD_TEAM / SET_TEAM / REMOVE_TEAM: FTB Teams only (see §4); ADD_TEAM empty name uses the
     owner's team or the player's team, else `scc.msg.security.noownteam`; unknown team
     `unknownteam`; 256 limit `full`; success `trustedteam`; remove `untrustedteam`; no FTB
     Teams → `scc.msg.security.noteams`.
6. Every modification sends a fresh `SecurityViewPayload` back.

`SecurityViewPayload(pos, enabled, owner, entries, teamsOn, ownTeam, teams, known)` server→client:

- `enabled` = current `/scc` `security` setting; `owner` = resolved owner name (profile cache /
  online player / stored name); `entries` sorted: online/known names first, empty names last,
  by name ignoring case; each `{uuid, name ≤16, bits}`; max 256.
- `teamsOn` = FTB Teams running; `ownTeam` = owner/player's team name (clipped 64); `teams`
  list `{uuid, name ≤64, bits, members string ("a, b, ..." clipped to 200, or ""), count
  (size, -1 if team gone)}` sorted by name, max 256; `known` = up to 24 team names clipped 64.
- Opening the screen / refresh re-sends this.

### 3.6 Commands and settings

- `/scc` setting `security` (bool, default **false**, range on/off) in server config
  (`config/scc-server.json` in 1.7.3; port in `config/scc_unofficial_controller.cfg`).
  Under FML 1.7.10 the port uses `ControllerConfig.security`; default false so without
  changing it everything behaves as before.
- `/scc trust <player> [rights]`, `/scc untrust <player>`, `/scc rights`: all players may
  invoke (permission 0); actual check: operator (level 2) or controller owner
  (`mayManage`). Finds the controller within 12 blocks (nearest network node scanned, first
  controller) — port: `NetworkCache.view` at player's position, first controller.
  - `trust`: `<player>` online player; optional rights string; `parse()`; `trust(uuid, name,
    bits)`; success `scc.msg.security.trusted` (name, show(bits)), works whether `security`
    is on or off.
  - `untrust`: removes player UUID/name (not team rights); success `scc.msg.security.untrusted`.
  - `rights`: prints `scc.msg.security.owner` (owner name or `?`), then `scc.msg.security.none`
    if empty, else `scc.msg.security.list` + two-space indented `trustList()` lines.
  - no controller: `scc.msg.security.nocontroller`; not owner: `scc.msg.security.notowner`.
- `/scc help` topics `trust`, `untrust`, `rights`; settings help includes `security`.
- Jade/WTHIT tooltip (not in 1.7.10): shows `scc.jade.security.off/on`, owner, "Only the owner
  can open this", "No Calculator Controller in this network"; no 1.7.10 equivalent is required
  (the port has no WTHIT integration).

### 3.7 Rights enforcement in 1.7.3

All checks run on the **server**. With security off (`SccServerConfig.security = false`) or
without a controller/owner, every check passes. OP level 2 passes every check; the owner
passes every check and is refused as a target of trust/untrust rights changes.

| Place / packet | Right / rule | Source |
|---|---|---|
| Right-click a terminal, crafting terminal, any monitor (`StorageMonitor`, `CalculatorMonitor`, `CraftingMonitor`) | TAKE | `SccEvents.onSecurityCheck` (terminals and monitors use TAKE; all other network blocks BUILD) |
| Right-click any other network block (controller, storage connector, interfaces, requester, internal calculators, antenna, wireless, quantum, etc.) | BUILD | same |
| Left-click a Storage Monitor's watched item (hand out a stack) | TAKE | `SccEvents.onLeftClickMonitor` |
| Break a network block | `checkBreak`: BUILD; controller only owner/OP | `SccEvents.onSecurityBreak` |
| Placing an SCC block next to an existing network | BUILD on every other controller in the touched network (`mayJoin`) | `SccEvents.onSecurityPlace` |
| Wrench shift-click dismantle (facade, panel, block) | `checkBreak` | `WrenchItem.useOn` |
| Connector filter/priority packets (cable side or standalone), constructors/destructors, interfaces, star quarry filter, collectors, breaking calculator filter, transfer calculator tags | BUILD + reach | `ConnectorFilterPayload`, `SccEvents`, `StorageConnectorMenu`, etc. |
| Controller settings/rules/recipes/upgrade packets | ORDER for standing-order rules; BUILD for the rest + reach | `ControllerConfigPayload`, `ControllerUpgradePayload`, `RecipeRulePayload` |
| Custom processing recipes menu/actions | BUILD + reach | `CustomRecipeMenu`, `CustomRecipePayload`, `ProcessorModules` |
| Part blocks (Interface, Requester, Redstone Emitter, Toggle Bus, Item Collector, Constructor, Destructor) opening/actions | BUILD; opening checks reach | `InterfaceBlock`, `RequesterBlock`, `RedstoneEmitterBlock`, `ConstructorBlock`, `DestructorBlock`, `ItemCollectorBlock`, `LogicCalculatorBlock` |
| Interface whole-network/subnet take views and exports | TAKE (`mayId(placedBy, network, TAKE)`) | `InterfaceBlockEntity.mayTakeWhole` |
| Terminal item click: take, extract to inventory, face | TAKE; put into storage | PUT; order | ORDER; fill carried fluid/chemical | TAKE? (mode 7/8 uses TAKE in 1.7.3 because the check chooses ORDER for mode 3, PUT for mode 21, else TAKE) | `TerminalItemPayload.handle` |
| Order book / craft tree / recent / rules requests | ORDER | `OrderBookPayload` |
| `/scc order` | ORDER | `SccOrderCommand` |
| Storage Monitor right-click store/fluid handling | TAKE for interaction (block right-click gate); actual item moves go through `WirelessAccess`/monitor logic with PUT where it inserts | `SccEvents.onSecurityCheck`, `WirelessAccess` |
| Wireless access / terminals / antennas inserting items or taking from network | PUT on insert, TAKE on take (nested in `WirelessAccess`, `GearLink`, `AntennaNetworkItems`) | `WirelessAccess`, `GearLink` |
| Gear modules/link | PUT when linking/inserting, right on extraction | `GearLink` |
| Storage connector into Interface claim reach | GT protection/claims only, not SCC rights | `SccProtection.Reach` |
| Logic calculator events | BUILD for editing, TAKE for surplus withdrawal | `LogicCalculatorBlock`, `LogicCalculatorBlockEntity` |
| Chrono dial, wormhole gate/remote/portal, observatory, distributor, star quarry, sky harvester, lens upgrade, stellar module actions | BUILD (and ORDER where a craft starts) | `ChronoDialMenu`, `Wormhole*`, `ObservatoryPayload`, `DistributorLinks`, `StarQuarryBlock`, `StellarDistributorBlock`, `SkyHarvesterMenu`, `LensUpgrade`, `ModuleSlots` |
| Portable scanner | TAKE on the scanned network | `PortableScannerItem` |
| `HoleDumpPayload` (quarry hole dump) | TAKE/BUILD chosen by dump kind via `may`/`check` | `HoleDumpPayload` |
| Refill/charging distributor (gear/fluid top-up) | TAKE on network | `StellarDistributorBlockEntity` |
| Break controller | only owner/OP (`checkBreak` controller rule) | `SccSecurity.checkBreak` |

### 3.8 Text keys (Security Terminal)

All keys exist in both languages; `%s` placeholders match.

| Key | English | Português (BR) |
|---|---|---|
| `tile.security_terminal.name` (port) / `block.scc.security_terminal` | Security Terminal | Terminal de Segurança |
| `scc.tip.security_terminal` | Hands out the rights of the network - who may take, put, order and build. Only the owner can open it. | Distribui os direitos da rede - quem pode tirar, colocar, pedir e construir. Só o dono pode abri-lo. |
| `scc.gui.security.title` | Security Terminal | Terminal de Segurança |
| `scc.gui.security.on` | Rights are enforced on this server. | Os direitos são aplicados neste servidor. |
| `scc.gui.security.off` | Rights are switched off on this server - nothing in this list has any effect yet. | Direitos desativados neste servidor - esta lista ainda não tem efeito. |
| `scc.gui.security.owner` | Owner: %s | Dono: %s |
| `scc.gui.security.owner.none` | nobody | ninguém |
| `scc.gui.security.players` | Players | Jogadores |
| `scc.gui.security.players_teams` | Players & teams | Jogadores e equipes |
| `scc.gui.security.empty` | Nobody except the owner has rights here. Type a name below to add somebody. | Ninguém além do dono tem direitos aqui. Digite um nome abaixo para adicionar alguém. |
| `scc.gui.security.empty.teams` | Nobody except the owner has rights here. Type a name and press Player - or press Team to let your whole FTB team in. | Ninguém além do dono tem direitos aqui. Digite um nome e clique em Jogador - ou clique em Equipe para liberar toda a sua equipe do FTB Teams. |
| `scc.gui.security.add` | Add | Adicionar |
| `scc.gui.security.add.tip` | Add this player with all four rights.\nTake rights away afterwards by clicking the boxes. | Adiciona este jogador com os quatro direitos.\nDepois, retire direitos clicando nas caixas. |
| `scc.gui.security.addhint` | Player name | Nome do jogador |
| `scc.gui.security.addhint.teams` | Player or team name | Nome do jogador ou da equipe |
| `scc.gui.security.addplayer` | Player | Jogador |
| `scc.gui.security.addteam` | Team | Equipe |
| `scc.gui.security.addteam.tip` | Add an FTB team: every member gets the ticked rights. Joining or leaving the team takes effect at once. | Adiciona uma equipe do FTB Teams: todos os membros recebem os direitos marcados. Entrar na equipe ou sair dela vale na hora. |
| `scc.gui.security.addteam.known` | Teams on this server: %s | Equipes neste servidor: %s |
| `scc.gui.security.addteam.none` | Empty name field: your own team - but neither you nor the owner is in one. | Campo de nome vazio: sua própria equipe - mas nem você nem o dono estão em uma. |
| `scc.gui.security.addteam.own` | Empty name field: your team, %s. | Campo de nome vazio: sua equipe, %s. |
| `scc.gui.security.claim` | Claim network | Reivindicar rede |
| `scc.gui.security.claim.tip` | This network has no owner, so right now everyone may do everything on it. That happens when the controller was placed by a machine rather than by hand. Claiming makes it yours. | Esta rede não tem dono, então no momento qualquer um pode fazer tudo nela. Isso acontece quando o controlador foi colocado por uma máquina e não à mão. Reivindicar a torna sua. |
| `scc.gui.security.refresh` | Refresh | Atualizar |
| `scc.gui.security.refresh.tip` | Ask the server for the list again. | Pede a lista ao servidor novamente. |
| `scc.gui.security.remove` | Remove %s from this network | Remover %s desta rede |
| `scc.gui.security.right.take/put/order/build` | see §3.2 | see §3.2 |
| `scc.gui.security.team.gone` | The FTB team %s no longer exists - this line has no effect. Remove it with the cross. | A equipe %s do FTB Teams não existe mais - esta linha não tem efeito. Remova-a com o X. |
| `scc.gui.security.team.tip` | FTB team %s - %s member(s): %s | Equipe do FTB Teams %s - %s membro(s): %s |
| `scc.msg.security.claimed` | This network is yours now. | Esta rede agora é sua. |
| `scc.msg.security.controller` | Only the owner of this network can remove its controller. | Só o dono desta rede pode remover o controlador dela. |
| `scc.msg.security.denied` | You are not allowed to do that on this network (%s). | Você não tem permissão para fazer isso nesta rede (%s). |
| `scc.msg.security.full` | This list holds %s players at most. | Esta lista comporta no máximo %s jogadores. |
| `scc.msg.security.isowner` | %s owns this network already and may do everything. | %s já é dono desta rede e pode fazer tudo. |
| `scc.msg.security.list` | Rights on this network: | Permissões nesta rede: |
| `scc.msg.security.nocontroller` | Stand in front of a Calculator Controller - rights belong to the network, and the controller is where it is decided. | Fique em frente a um Controlador de Rede - as permissões pertencem à rede, e é no controlador que elas são definidas. |
| `scc.msg.security.none` | Nobody except the owner has rights here. | Ninguém além do dono tem permissões aqui. |
| `scc.msg.security.noownteam` | Neither you nor the owner of this network is in an FTB team. Type the team's name instead. | Nem você nem o dono desta rede estão em uma equipe do FTB Teams. Digite o nome da equipe. |
| `scc.msg.security.noteams` | FTB Teams is not running on this server. | O FTB Teams não está rodando neste servidor. |
| `scc.msg.security.notowner` | Only the owner of this network can hand out rights. | Só o dono desta rede pode conceder permissões. |
| `scc.msg.security.owner` | This network belongs to %s. | Esta rede pertence a %s. |
| `scc.msg.security.trusted` | %s may now: %s | %s agora pode: %s |
| `scc.msg.security.trustedteam` | Team %s may now: %s | A equipe %s agora pode: %s |
| `scc.msg.security.unknown` | No player called %s has ever been on this server. | Nenhum jogador chamado %s já esteve neste servidor. |
| `scc.msg.security.unknownteam` | There is no FTB team called %s. | Não existe nenhuma equipe do FTB Teams chamada %s. |
| `scc.msg.security.untrusted` | %s may no longer do anything on this network. | %s não pode mais fazer nada nesta rede. |
| `scc.msg.security.untrustedteam` | Team %s may no longer do anything on this network. | A equipe %s não pode mais fazer nada nesta rede. |
| `scc.right.take/put/order/build` | take out / put in / order / change blocks | retirar / depositar / pedir / alterar blocos |
| `scc.help.setting.security` | Do players need rights on a network that is not theirs? | Jogadores precisam de direitos numa rede que não é deles? |
| `scc.help.cmd.trust` / `.more` | Gives a player rights on your network. / Stand next to your network (within 12 blocks of an SCC block). Rights are take, put, order and build, separated by commas; without rights the player gets all of them. Only matters while the setting security is on. The Security Terminal does the same in a window. | Dá direitos a um jogador na sua rede. / Fique perto da sua rede (até 12 blocos de um bloco do SCC). Os direitos são take, put, order e build, separados por vírgula; sem direitos, o jogador recebe todos. Só importa com a configuração security ligada. O Terminal de Segurança faz o mesmo numa janela. |
| `scc.help.cmd.untrust` / `.more` | Takes all rights on your network away from a player. / Stand next to your network. While security is on, the player can no longer use it. | Remove todos os direitos de um jogador na sua rede. / Fique perto da sua rede. Com security ligado, o jogador não pode mais usá-la. |
| `scc.help.cmd.rights` / `.more` | Shows the owner of the network and who has which rights. / Stand next to your network. Only the owner (or an operator) may see the list. | Mostra o dono da rede e quem tem quais direitos. / Fique perto da sua rede. Só o dono (ou um operador) pode ver a lista. |
| `scc.help.perm.owner` | the owner of the network or an operator (only matters while /scc security is on) | o dono da rede ou um operador (só importa com /scc security ligado) |
| `scc.jade.security.*` | off/on/owner/notyours/nocontroller (not ported: no WTHIT) | same meaning |
| `scc.guide.tools.facade` | full paragraph see §2.6 | — |
| `scc.guide.terminals.rights1..7` | see guide-book; 1–5 owner/rights, 6 Security Terminal, 7 setting switch | — |
| `scc.guide.terminals.security` | Hands out the rights of the network - who may take, put, order and build. Only the owner can open it. | — |

---

## 4. What 1.7.10 / GT New Horizons cannot have and what the port does instead

| 1.7.3 feature | Why not in 1.7.10/GTNH | Port replacement |
|---|---|---|
| Block state property `COVERED` | 1.7.10 has 4-bit metadata + tile entities, no arbitrary state properties | Facade state lives in `TileEntityCable` (block id + metadata NBT); covered cable is a registered block `BlockCableCovered extends BlockCable` (no item) with opaque (`cable_covered`) and clear (`cable_covered_clear`) instances used while a facade is set. |
| `FacadeBakedModel` / baked model wrapper, `ModelData`, `FacadeLevelView` 5×5×5 | 1.7.10 uses static `IIcon` + `ISimpleBlockRenderingHandler`, no per-block baked model data | `CableRenderer` renders the facade through vanilla `RenderBlocks.renderBlockByRenderType` with a stateless `FacadeBlockAccess` view in which every covered cable appears as its facade (block, metadata, delegated light, no tile entity). Per-side neighbour light, smooth lighting/AO, `colorMultiplier`, bounds and render type match a real block; custom ISBRH facade blocks still go through `renderBlockByRenderType`, TESR-only models remain outside 1.7.10 static rendering. |
| Neighbour face hiding via `FacadeFaces.hidesNeighborFace` and `skipRendering` | 1.7.10 culling is `Block.isOpaqueCube()` per block class, not per state | Two covered instances: opaque (`isOpaqueCube/renderAsNormalBlock/isNormalCube = true`, AO light `0.2`, full collision/selection) and clear for glass/leaves (`false`, AO light `1.0`, full collision/selection); both keep `getLightOpacity() = 15` and `isSideSolid = true`. `BlockCableCovered.shouldSideBeRendered` delegates to the facade with the wrapped view; the clear instance keeps real neighbour faces rendered (no holes behind glass). |
| Per-state light block/skylight | 1.7.10 `getLightOpacity(IBlockAccess,x,y,z)` exists but `isOpaqueCube()` is positionless; covered block is opaque, uncovered cable is transparent (`isOpaqueCube=false`, `lightOpacity=0`) | Same tile entity preserved by `shouldRefresh` and a swap-aware `breakBlock`; applying, removing or changing a facade swaps the variant as needed, recalculates light (`World.func_147451_t` on server and client packet) and marks the 3×3×3 area for render update so neighbours redraw without a flicker. |
| Facade colour handler (biome tint) | 1.7.10 `Block.colorMultiplier(IBlockAccess,x,y,z)` exists per block; no colour registry for arbitrary blocks | The vanilla renderer calls `facadeBlock.colorMultiplier(view,x,y,z)` with the facade at the covered position, so biome tints (grass, leaves) and metadata colours work as on a real block. |
| Off-hand wrench xray | 1.7.10 has no off-hand | Main-hand wrench only, local client player only; while held the facade is hidden and the cable/panels are drawn with a coloured wireframe outline within 32 blocks. `FacadePositions` tracks covered cables and the client tick only marks positions dirty when the held-wrench state changes. |
| Facade item custom renderer (`BlockEntityWithoutLevelRenderer`) | 1.7.10 uses `IItemRenderer` | `IItemRenderer` draws the frame texture `facade_frame` and a 5/16 cube of the facade block's icons at `(11/32, 11/32, 10/32)` like the original transform. |
| Data component `scc:facade_block: ResourceLocation` | 1.7.10 item NBT tags | NBT string `FacadeBlock` (`mod:name`) + integer `FacadeMeta` on the item stack; blank has no tags. Meta is kept because 1.7.10 modded blocks such as GT casings select texture by damage. |
| Exact 1.7.3 `Block.isShapeFullBlock` check on an `EmptyBlockGetter` | No empty block getter in 1.7.10 | Accept a block when it is not air/liquid, has no tile entity (`ITileEntityProvider`/`hasTileEntity(meta)`), is not our cable, not replaceable, and its default block bounds are the full 0..1 cube (so slabs/stairs/chests/machines with tile entities are rejected, plain full blocks incl. GT casings accepted). |
| JEI synthetic display recipes `scc:jei/facade_*` | NEI 1.7.10 reads real `IRecipe`s; no JEI API | Real custom `IRecipe` (`FacadeRecipe`) in the crafting manager + port page data for NEI (`FacadeRecipePages` / `NeiRecipePages`) showing the cross blank, cross block and stamp families; `sccport.nei` tests cover them. |
| `/scc set security on` generic JSON setting & `/scc` permission tree | 1.7.10 uses `ICommand` with permission level; the port already has `ControllerConfig` properties file and `/scc <setting> <value>` | `security` added to `ControllerConfig`/`ControllerCommandLogic` (bool, default off), `/scc trust|untrust|rights` added to `CommandNetwork` with tab completion and help topics. |
| FTB Teams (`teamsOn`, `trustedTeams`, team rows/buttons, `ownTeam`, `known`) | GTNH 1.7.10 pack has no FTB Teams; the original also hides team UI when `FtbTeamsHooks.ready` is false | Always `teamsOn=false`; Security window shows players only, team texts/buttons not shown and not shipped as dead keys. Team action packet ids are rejected/ignored. |
| Async profile cache (`getProfileCache().getAsync`) | 1.7.10 `MinecraftServer` has a synchronous `UserCache` (`func_152358_ax()`) on the server thread | Server handler looks up online players first, then the 1.7.10 user cache (synchronous), on the server/main thread. No worker thread and no foreign mod item queries. |
| 1.7.3 `ServerPlayer`/`Component` chat/action bar | 1.7.10 `ChatComponentTranslation` (`addChatMessage`, `addChatMessage` action bar? 1.7.10 has `setChatStyle` but no action bar API in vanilla; `EntityPlayerMP.addChatMessage` only) | Messages go to chat (`addChatMessage(new ChatComponentTranslation(...))`); action-bar-only messages (`scc.msg.facade.*`, `scc.msg.security.denied`) also go to chat so the player sees them. |
| 1.7.3 permission level 2 in `CommandSourceStack` | 1.7.10 `canCommandSenderUseCommand(2, ...)` works for operators; `CommandNetwork` already overrides `canCommandSenderUseCommand` to allow all and checks level 2 itself | `CommandNetwork` uses `sender.canCommandSenderUseCommand(2, "scc")` like the existing settings. |
| 1.7.3 `SoundEvents.ITEM_FRAME_REMOVE_ITEM` / `ITEM_FRAME_ROTATE_ITEM` / block place sounds | 1.7.10 has no item frame sounds; block sounds exist as `Block.stepSound` | Facade apply plays `facadeBlock.stepSound.func_150496_b()` (matches the original "facade block's own place sound"); wrench facade removal plays `random.click`/`gui.button.press` equivalent (closest 1.7.10 click); wrench break uses existing `playBreakSound`. |
| 1.7.3 `MinecraftServer.getProfileCache().get(uuid)` name resolution | 1.7.10 has `UserCache.func_152654_a(GameProfile[], Date)` / `func_152655_a(String)`; no simple get-by-UUID API | Names are stored on the controller when trusted (`names` map); view resolves online player name if available else stored name; unknown offline names stay as stored. |
| 1.7.3 `SecurityScreen` as `SccPanelScreen` (NeoForge `Screen`) | 1.7.10 `GuiScreen` + `openGui`/`IGuiHandler` | `ContainerSecurity` (empty menu) + `GuiSecurityTerminal extends GuiScreen`, drawn with `SccGui`/`SccButton`, own `SecurityNetwork` channel (`scc_security`) with `SecurityActionMessage` (client→server) and `SecurityViewMessage` (server→client). All clicks are validated again on the server (container open, reach, mayManage, list bounds, owner check). |
| 1.7.3 menu `SecurityScreen` updates in place via payload when same pos | 1.7.10 client screen gets sync messages | `SecurityViewMessage` handler updates an open `GuiSecurityTerminal` with the same position or opens a new one; the screen re-requests the view on init and on the Refresh button. |
| 1.7.3 waterlogging of panels | 1.7.10 has no waterlogged blocks | Panels are dry; placing in water replaces water like other blocks (documented difference, same as wall terminal in the port). |
| Connected textures and facade view | 1.7.10 mods ask `IBlockAccess` directly, and Chisel/CTMLib ask an optional `com.cricketcraft.chisel.api.IFacade` (`getFacade`/`getFacadeMetadata`) | `FacadeBlockAccess` is a stateless per-lookup view (facade block, metadata, delegated light, no tile entity) passed to `facade.getIcon(world,x,y,z,side)`, `facade.shouldSideBeRendered` and `BlockCableCovered.getIcon`/`shouldSideBeRendered`, also at chunk borders and off the main thread. `BlockCable` implements `IFacade` under `@Optional.Interface(iface=..., modid="chisel")` so the mod still starts without Chisel. |
| 1.7.3 `NetworkBlockEntity` facade on every panel/device (controller, connector, monitors, parts) | Port's network blocks are separate block classes and the port only has one cable host with parts/panels; a full cube facade renderer on every device class would be needed | **Port scope:** facade applies to the `BlockCable` host (cable with any combination of arms, connectors and panels), which also covers every device sitting *in* the cable (in-cable terminal, crafting terminal, monitors, security terminal, connectors). Standalone blocks (controller, standalone connectors, wall panels, machines, etc.) do not take a facade in this port; documented limitation. |
| 1.7.3 equipment / modules / right `may` on every action of huge modern mod | Not all those systems exist in the port; the port enforces rights on every window/packet/block action that it *does* have | See §5 port implementation list. |

---

## 5. Port implementation summary (after coding)

### 5.1 Files and responsibilities

- `facade/FacadeItem.java` — item, NBT `FacadeBlock`/`FacadeMeta`, display name, tooltip,
  right-click apply (BUILD check, messages, sound, stack shrink), helpers `of`, `stackFor`,
  `lookOf`, `isBlank`, `blank`.
- `facade/FacadeBlocks.java` — coverable block test (no cable, no `ITileEntityProvider`/
  `hasTileEntity`, no liquid/air/replaceable, full block bounds), `lookFromStack`, `nameOf`,
  `blockFromName`; `FacadeLook` value class.
- `facade/FacadeRecipe.java` — `IRecipe`: cross blank/block (4 nuggets + full block -> 4
  facades; empty centre -> 4 blank), shapeless blank facade + block -> 1 facade of block
  (stamped facades are not accepted: the 1.7.3 written rule, avoids losing the old block).
  Iron nugget is OreDictionary `nuggetIron` with iron-ingot fallback for packs without it.
  Switchable via recipe config key `facade` (`FacadeRecipes`).
- `block/BlockCable.java`, `block/TileEntityCable.java`, `block/BlockCableCovered.java` —
  facade storage (NBT `FacadeBlock`/`FacadeMeta`, immutable volatile `FacadeLook`), drops
  include the facade item, `getPickBlock` returns cable/part item, swapping variants
  preserves the tile entity via `shouldRefresh` and the shared cable base class; opaque and
  clear covered instances both have full collision/selection, light opacity 15 and
  `isSideSolid`, while `isOpaqueCube`/AO/render flags follow the facade. `BlockCable`
  offers Chisel's optional `IFacade`; applying/removing/changing a facade swaps the variant,
  recalculates light and marks neighbours dirty. `CableRenderer` renders the facade through
  vanilla `RenderBlocks.renderBlockByRenderType` with `FacadeBlockAccess` (per-side
  neighbour light, smooth lighting/AO, colour, bounds, render type) and lifts/shrinks
  connectors/panels; `client/FacadeXray` hides the facade for a local player holding the
  wrench, draws a coloured outline within 32 blocks and only marks `FacadePositions` dirty
  when the held-item state changes.
- `parts/PartWrenchLogic.java` — wrench turn checks BUILD; shift-click checks `checkBreak`
  and removes a facade first (message, sound, facade item to inventory, parts/panels stay).
- `security/SccSecurity.java` — `Right` enum, parse/show, `may`/`mayId`/`mayManage`/`check`/
  `checkNear`/`checkBreak`/`mayJoin`/`inReach`, controller lookup via `NetworkCache`/
  `NetworkView`; `Trusted` value class. `inReach` uses block coordinates and loaded chunk
  distance <= 144.
- `controller/TileEntityCalculatorController.java` — owner, ownerName, rights/names maps,
  `trust`/`untrust`/`trusts`/`trusted`/`effectiveRights`/`rightsOf`/`trustList` (owner is
  protected from trust rows), NBT save/load, `captureSettings`/`applySettings` exclude
  owner/rights (never copied to item or paste), viewer sync drops players who lost BUILD.
- `controller/BlockCalculatorController.java` — `onBlockPlacedBy` sets owner; `onBlockActivated`
  enforces BUILD before opening; break protection via `BlockEvent.BreakEvent`.
- `controller/ControllerConfig.java`, `ControllerCommandLogic.java` — `security` setting
  (default false) and command list/suggestions/help; settings persistence.
- `security/BlockSecurityTerminal.java`, `security/TileEntitySecurityTerminal.java`,
  `security/ItemSecurityTerminal.java`, `security/ContainerSecurity.java`,
  `security/SecurityView.java`, `security/SecurityNetwork.java`,
  `security/SecurityActionMessage.java`, `security/SecurityViewMessage.java`,
  `security/SecurityServer.java`, `security/SecurityRecipes.java`,
  `security/client/GuiSecurityTerminal.java` — block/panel, textures, GUI, packets and server
  handlers. The GUI uses own channel `scc_security`, only mutates through validated actions,
  requires an open matching `ContainerSecurity`, reach and controller; team controls/keys
  omitted because 1.7.10/GTNH has no FTB Teams.
- `terminal/TerminalPanelState.java` — `KIND_SECURITY = 5`, `security()` helper, serialization;
  `terminal/PanelModel.java` (panel facing/icons/side mapping) lets `BlockSecurityTerminal`
  share `TerminalPanelRenderer` and `PanelItemRenderer`; `GuiHandler` maps
  `GUI_SECURITY` (14) and `GUI_SECURITY_BASE + side` (15..20), clear of `Sky` GUI ids 12/13.
- Enforcement hooks: see §5.2.
- `CommandNetwork.java` / `SccHelp.java` — `/scc trust|untrust|rights`, help topics and
  owner/operator rules; tab completion for online players.
- `SccPort.java`, `GuiHandler.java`, `NetworkBlocks.java`, `SccTab.java`, `BlockIcons.java`,
  `NetworkEvents.java`, `PartsGuiHandler.java`, `TerminalGuiHandler.java`, `CableRenderer`,
  `TerminalPanelRenderer`, `PanelItemRenderer` — registration and shared wiring.
- Recipes: Security Terminal shaped recipe (`SecurityRecipes`, key `security_terminal`:
  IRI/GDG/III with iron/redstone/gold/storage terminal); facade custom recipe added with
  config key `facade`.
- NEI pages: `nei/NeiPage` and `nei/NeiRecipePages` add `Kind.FACADE` pages (blank cross +
  cross/stamp pages for stone, planks, glass and stonebrick, with `scc.jei.facade` text) and
  `client/nei/NeiRecipeAdapter` renders them; no CraftingManager or NEI types in page data.
- Lang: new keys in `scc_unofficial/lang/en_US.lang` and `pt_BR.lang` for tile/item/tips/
  messages/rights/settings/help/NEI and in `scc_terminals/lang` for the Security Terminal
  GUI. No unused team keys.
- License: `licenses/SuperCoolCalculator-1.7.3-LICENSE.txt` lists copied textures, adapted
  Java files and texts for this task.

### 5.2 Server checks in the port (every window and packet that exists)

Every server-bound packet and container action first checks that the player is really
operating the menu/block they opened (existing checks) and then calls `SccSecurity`:

| Port entry point | Checked right / rule |
|---|---|
| `GuiHandler` storage terminal | TAKE |
| `GuiHandler` connector part/standalone | BUILD |
| `GuiHandler` transfer calculator, processing calculator | BUILD |
| `GuiHandler` star anvil, star forge, sky harvester, star quarry | BUILD (`checkNear` for anvil/forge, so only a touching network is checked; outside a network the check passes as before) |
| `GuiHandler` security terminal/panel | `mayManage` (owner or OP) + reach <= 12; no controller/not owner messages |
| `PartsGuiHandler` interface, requester, emitter, collector, constructor, destructor | BUILD |
| `TerminalGuiHandler` crafting terminal, wall terminal panels (standalone and on cable), calculator monitor | TAKE |
| `TerminalGuiHandler` wireless terminal/crafting terminal | TAKE on the resolved antenna network |
| `TerminalClickHandler` | PUT when inserting cursor into storage or shift-clicking player->storage; TAKE when extracting; local player-slot moves need no network right |
| `TerminalFluidClickHandler` | PUT for carried container store/empty; TAKE for row fill/extract; other carried clicks classified by fluid/button |
| `CraftingActionHandler`, `CraftingTransferHandler`, `CraftingGridRequestHandler` | TAKE for result/grid/request; PUT for clear and for transfer with occupied grid |
| `TerminalResyncHandler`, `TerminalLayoutHandler` | TAKE |
| `Order*RequestHandler` / `OrderServer`, `RecentOrders`, `AvailableServer` | ORDER for plan, order, recipes/tree/fixes, recent and available requests; BUILD for recipe-rule actions (`OP_RULE`) |
| `ConnectorActionMessage` | BUILD |
| `ControllerActionMessage` | ORDER for `rule:*` standing rules, BUILD for all other actions; `onBlockActivated` BUILD |
| `TransferActionMessage` | BUILD |
| `ProcessingActionMessage` | BUILD |
| `CustomRecipeMessage` | BUILD |
| `BreakingActionMessage` | BUILD |
| `DistributorActionMessage` | BUILD |
| `ForgeActionMessage` | BUILD (`checkNear`) |
| `PartActionMessage` | BUILD on the part block |
| `SkyActionMessage` | BUILD on the harvester/quarry |
| `MonitorReportRequestHandler` | TAKE on the monitor |
| `MonitorActions` useStorage/useCalculator/leftClickStorage/report/reportCalculator | TAKE (hand-out/take/open) or PUT when storing a held item/container into the network |
| `MonitorEvents` left-click monitor | TAKE (via `leftClickStorage`) |
| `Tools` scanner refresh/open | TAKE on the scanned network; pocket/brush packets touch only the player's own items |
| `Gear` packets | only the player's own gear; `GearLink` linking requires PUT and linked views use TAKE/PUT |
| Block right-click (`NetworkEvents`) | terminal/crafting terminal/wall panel/monitor/cable panel TAKE; connectors/parts/cable body/controller/connector/transfer/processing/breaking/sky/quarry/distributor/forge blocks BUILD; security terminal/panel skipped here and validated by `SecurityServer.openTerminal` |
| Block break (`BlockEvent.BreakEvent` + creative left click) | `checkBreak`: BUILD, controller owner/OP |
| Block place of SCC block next to a network (`BlockEvent.PlaceEvent`) | `mayJoin` BUILD on every other controller; internal cable swaps skipped |
| Facade apply/remove | BUILD (`check` / `checkBreak`) |
| Wrench turn/dismantle | BUILD (turn and dismantle via `checkBreak`) |
| `/scc trust/untrust/rights` | owner or OP + controller within 12 blocks; owner cannot be trusted/untrusted away; target must be online for the command |
| Network scan / storage connector internal transfers | Not a player action; network automation is not restricted (same as 1.7.3) |

Default behaviour without changing anything: `security=false` in config, so all checks pass
exactly as before this task. A controller without owner is also open (as 1.7.3). OP (level 2)
and the controller owner always pass all checks and can always manage the Security Terminal;
the owner cannot be added as a trusted player or have rights removed, and the controller
cannot be broken by non-owner/non-OP while security is on. `PlayerInteractEvent` denial sets
`useBlock/useItem = DENY` (the 1.7.10 Forge contract) and only the cancel flag when available.

### 5.3 Tests in the port

- `facade/FacadeTest`: coverable rules (full block accepted; slab, air, liquid, tile metadata
  and cable rejected), facade NBT blank/stamped/meta/invalid-name round-trip, cable tile
  facade NBT round-trip, cross and stamp recipe truth table (blank, stamped, metadata, wrong
  corners/edges, stamped restamp rejected, double facade rejected), covered swap preserving
  the tile and drops containing the facade once, apply/wrench-remove conservation with parts
  and panels present, BUILD right security denial/allowance, blank/non-cable messages.
- `facade/FacadeWorldTest`: wrapped view (facade block/meta/light/no tile entity, chunk
  border), neighbour-driven icon and `shouldSideBeRendered` through the view, optional
  Chisel `IFacade` annotation/methods, per-side brightness with a fake world through
  `CableRenderer`, opaque/clear variants with opacity, `isSideSolid`, AO and neighbour face
  culling, snow/torch support, light recalculation and 3×3×3 redraw on apply/remove/change
  and client packet, and wrench click rules (shift removes, plain click says cannot turn).
- `client/FacadeXrayTest`: main-hand wrench visibility per player, redraw only on held-item
  state change, and `FacadePositions` packing/clear.
- `facade` covered flags are also exercised by `block/BlockCableCovered` in the full wrench
  fixture (`parts/WrenchAllBlocksTest` now includes `BlockCableCovered` and
  `BlockSecurityTerminal`).
- `security/SecuritySystemTest`: right bits/parse/show, owner/operator/security-off/no-owner
  rules, `mayManage`, `mayId`, block-coordinate `inReach` boundary and unloaded chunks,
  `checkBreak` controller-vs-block rule, `mayJoin`, controller owner/trust protection and
  NBT round-trip, action/view message wire validation and round-trip, `openTerminal`
  owner/op/stranger/reach/unloaded/no-controller/standalone/cable-panel cases,
  forged action position/side/container/out-of-reach rejections, set/remove/unknown add,
  claim ownership and no stealing, GUI handler window checks, config default/persistence and
  command logic, Security panel state NBT, `NetworkEvents` TAKE/BUILD right-click violations,
  controller `watch` BUILD action and unwatch.
- `nei/NeiRecipePagesTest`: facade page count/ids/slots/NBT results, catalyst and usage lookup,
  tab order length 223 and coverage for facade/security_terminal, custom `FacadeRecipe`
  allowance, plus the existing recipe/NEI/translation/bytecode guards.
- `SccHelpTest`, `TranslationTest`, `SccTabTest`, `ServerSideTest`, `RenamedMethodsTest`,
  `SubscribedEventsTest`, `LoadingBlocksTest`, `GuiHandlerWindowsTest`, `ChannelNameTest`
  run with the new content.

### 5.4 Known differences (honest list)

- Facade works on the cable host (cable + parts + in-cable panels); standalone devices do not
  take a facade (original allowed on any block with `COVERED`). The 1.7.3 tooltip/message
  texts and the NEI facade text are kept verbatim for parity; the tooltip/message mention
  network devices that this port does not cover as facade hosts.
- Custom-shader/TESR-looking block models are not reproduced as facade; static block
  renderers (`getRenderType`) and icons of full blocks are used instead (GT casings and
  vanilla blocks look right).
- No cross-mod facade colour registry; biome tint uses `Block.colorMultiplier` at the cable
  position.
- No off-hand wrench xray (1.7.10 has no off-hand); main hand only, local player only.
- Connected textures: facade-side neighbours see a stateless `FacadeBlockAccess` view (so
  blocks using `getIcon(world...)` / `shouldSideBeRendered` connect in facade-to-facade cases
  and Angelica icon-based CTM), and Chisel/CTMLib real blocks use the optional `IFacade` on
  `BlockCable`. Real blocks themselves still read the raw `World`/`ChunkCache`; vanilla glass
  and Tinkers' connected glass compare `IBlockAccess.getBlock` by identity, so they do not see
  a facade from the real-block side. Section 5.5 explains why and what a mixin would require.
- No FTB Teams / WTHIT / JEI; Security Terminal shows players only; NEI pages are read-only
  page data. The security window has no team button/team rows and no FTB messages.
- Message action bar uses the common `SccNotices` helper (client `GuiIngame.func_110326_a`), not chat.
- Facade item uses its 2D frame icon + the normal item name/tooltip; no custom item renderer.
- Waterlogging is absent; security terminal/panels are dry blocks.
- Security Terminal GUI uses own channel `scc_security` and server-pushed view; team keys and
  `ADD_TEAM`/`SET_TEAM`/`REMOVE_TEAM` actions are not present. Offline trusted names resolve
  from the server profile cache without blocking HTTP lookups; an uncached name reports
  "No player called ...".

### 5.5 Why real glass faces cannot be hidden without a mixin

The remaining visual problem is on the **real** glass side, not on the facade's own
`FacadeBlockAccess` view. A real `Blocks.glass`, `Blocks.stained_glass`, or
`tconstruct.smeltery.blocks.GlassBlockConnected` block is rendered by its own
`shouldSideBeRendered(IBlockAccess, int, int, int, int)`, which is called with the real
`World` or `ChunkCache`:

- `BlockBreakable.shouldSideBeRendered` reads `worldIn.getBlock(x, y, z)` and
  `worldIn.getBlockMetadata(x, y, z)` for the neighbour. Its glass special case compares
  `block == this` (where `this` is `Blocks.glass` or `Blocks.stained_glass`) and the
  metadata; otherwise it calls `Block.shouldSideBeRendered`, which only asks the neighbour
  for `isOpaqueCube()`. The position next to the real glass must hold `BlockCableCovered`
  (or a Job Accelerator / Wormhole Gate block) so the tile entity, cable, parts, wrench,
  collision, light and drops keep working; it cannot also be the `Blocks.glass` instance.
  `getBlock` is a world/chunk method, not a per-block hook, and Forge 1.7.10 has no hook for
  neighbour face culling or block lookup during chunk rendering. Giving the clear covered
  block `isOpaqueCube() == true` would make it cull **every** neighbouring block face (holes
  in walls) and break light/solidity semantics, not just hide glass-to-glass faces.
- Tinkers' `GlassBlockConnected.shouldSideBeRendered` returns false only when
  `worldIn.getBlock(...) == this`. `GlassBlockConnected.getConnectedBlockTexture` /
  `GlassBlockConnectedMeta.getConnectedBlockTexture` call `shouldConnectToBlock` for every
  neighbour; `GlassBlockConnected` compares `block == this` and the Meta subclass additionally
  compares metadata. They never ask Chisel's `IFacade` (which our `BlockCable` implements) and
  do not use our `FacadeBlockAccess`; `FacadeBlockAccess` only wraps the view passed to the
  facade's own renderer. Chisel/CTMLib consult `IFacade`, but vanilla glass and Tinkers do not.
- `IBlockAccess` is passed by the renderer to each block render call; replacing it globally
  for real blocks would require changing `World`/`ChunkCache.getBlock` (coremod, mixin or a
  new dependency), and returning the facade block globally would also break tile-entity
  lookup, network logic, collision and every other mod's world view. `ISimpleBlockRenderingHandler`
  only runs for the render type of the block being rendered; it cannot change another mod's
  block's face decision. `FacadeFaces.hidesNeighborFace` from the original is not available
  as a 1.7.10 Forge hook.

A UniMixins mixin (GTNH already ships UniMixins/SpongePowered Mixin) would need at least:

1. A mixin config in the mod (`mixins.sccport.json`, `refmap`, client-side mixin package) and
   a late/optional mixin for Tinkers; no new library is needed if UniMixins is accepted, but
   this task explicitly forbids adding a mixin.
2. A client mixin into `net.minecraft.block.BlockBreakable` (SRG target
   `func_149646_a`, signature `(Lnet/minecraft/world/IBlockAccess;IIII)Z`), at HEAD or
   redirecting its `getBlock`/`getBlockMetadata` calls. It would ask a small safe helper
   (without creating tiles during chunk load) whether `(x, y, z)` is a covered facade and,
   if so, treat the neighbour as that facade block and metadata: hide the face when the
   facade is the same glass block/meta (or an opaque facade), and otherwise delegate to the
   facade's own `shouldSideBeRendered`. This is needed for both clear and opaque covered
   blocks and the facade host blocks.
3. Optional Tinkers mixins into `tconstruct.smeltery.blocks.GlassBlockConnected` and
   `GlassBlockConnectedMeta` (both `shouldSideBeRendered` and `shouldConnectToBlock`, or a
   redirect of the `IBlockAccess.getBlock` calls in `getConnectedBlockTexture` and
   `shouldSideBeRendered`) so a covered facade of the same Tinkers glass/meta counts as
   `block == this` for face culling and connected textures. They must be optional (separate
   mixin config or `@Pseudo`/conditional plugin) because Tinkers is not a hard dependency.

Risks of doing that: SRG/obfuscated method and field names differ between Forge/MCP
versions and production jars; a wrong target fails at class-load or silently does nothing;
the helper runs for every face of every glass block (must short-circuit cheaply and never
create tiles while lighting/chunk loading); redirecting world lookups changes neighbours
for every mod sharing vanilla glass, and can conflict with Angelica/OptiFine/CTM renderers
that replace or call these methods from worker threads; Tinkers class names and
`shouldConnectToBlock` signatures are Tinkers-version-specific and must be optional;
server/client split means the mixin must be client-only and safe in a dedicated server
environment. For these reasons the port leaves the remaining glass face as documented here
instead of adding a mixin or coremod.
