# What a right click changes in the player's slots

1.7.10 handles a right click in `NetHandlerPlayServer.processPlayerBlockPlacement`: after the item or
block use it sets `EntityPlayerMP.isChangingQuantityOnly = true`, copies the held stack and calls
`openContainer.detectAndSendChanges()`. The container cache is updated but no slot packet is sent;
afterwards only the held slot is compared with the packet's stack. A use that changes any other slot
is therefore invisible until the player relogs or some other code sends that slot.

`container/PlayerItems.changed(player)` marks the inventory dirty and calls `detectAndSendChanges()`
on the open window (or the inventory container when no other window is open) while the use is still
running, before that comparison. `PlayerItems.give(player, stack)` ends with `changed(player)`, so
every item given through it is covered too. The helper also handles the case where the open window
is not the inventory: it refreshes that window, not window 0.

The table lists every use method, entity interaction and key/action message of the mod; "none"
means the place only changes world/chat/tile state or opens a window, so no player slot needs to be
sent from it. All inventory changes go through `PlayerItems.changed` unless the row says otherwise.

## Gravity tools (`gravity`)

| Place | What it changes | Sent how |
|---|---|---|
| `GravityGauntletItem.onItemRightClick` -> `Gauntlet.use` | Held gauntlet energy; worn Stellar Exo chestplate energy when the gauntlet cannot pay (`Gadgets.pay`); clicked/hit entity is held/moved | `PlayerItems.changed(player)` after the server-side use |
| `GravityGrenadeItem.onItemRightClick` | Held stack size -1 (not creative); spawns grenade entity | `PlayerItems.changed(player)` after the decrement |
| `LittleStarItem.onItemUse` | Held stack size -1 (not creative); spawns Little Star | `PlayerItems.changed(player)` after the decrement |
| `StarBubbleItem.onItemUse` -> `release` -> `empty` | Stack size 1: clears the creature NBT on the held bubble. Stack size > 1: decrements held stack and adds an empty bubble to another inventory slot (or drops it); spawns the creature | `PlayerItems.changed(player)` after `empty` |
| `StarLassoItem.onItemRightClick` -> `tryCatch` -> `store` | Empty bubble slot (usually another hotbar/inventory slot) becomes the filled bubble, or free slot gets it while held bubble shrinks; lasso energy and possibly worn Exo chestplate energy via `Gadgets.pay`; closes windows looking into the creature | `PlayerItems.changed(player)` after `store`/`Gadgets.pay` |
| `GadgetEvents.onInteract` (`EntityInteractEvent`) | Remembers the clicked creature for the use that follows; client swing | None (no slot change) |
| `BlockGravityLift.onBlockActivated` | Empty-hand status message/beam info | None (no slot change) |
| `LiftRequestMessage.Handler` (key request) | Starts/checks a lift ride | None (no slot change) |
| `Gauntlet.tick` hold payment | Held gauntlet or worn chestplate energy every 4 ticks while holding | Normal player tick (`EntityPlayerMP.onUpdate` calls `openContainer.detectAndSendChanges()` without the flag) |

## Gear, modules and gear links (`gear`)

| Place | What it changes | Sent how |
|---|---|---|
| `StarShieldItem.onItemRightClick` | Sets item in use (blocking); opens settings screen on client when sneaking | None (no slot change) |
| `StellarBladeItem.onItemUseFirst` -> `GearLink.tryLink` | Link NBT on held gear | `PlayerItems.changed(player)` in `GearLink.tryLink` |
| `StellarBladeItem.onItemRightClick` | Sets item in use for Time Stop, or `BladeAbilities.flash` spends held blade energy | `PlayerItems.changed(player)` in `BladeAbilities.flash` |
| `StellarBladeItem.onUsingTick` | Client charge chime only | None |
| `StellarBladeItem.onPlayerStoppedUsing` | `BladeAbilities.timeStop` spends held energy and consumes one Chronon from an inventory slot (or linked network); `flash` spends held energy | `PlayerItems.changed(player)` in `BladeAbilities.timeStop`/`flash` |
| `StellarDrillItem.onItemRightClick` | Client settings screen when sneaking | None |
| `StellarDrillItem.onItemUseFirst` -> `GearLink.tryLink` | Link NBT on held drill | `PlayerItems.changed(player)` in `GearLink.tryLink` |
| `StellarBowItem.onItemRightClick` | Sets item in use; old bow path for non-plasma | None (no slot change yet) |
| `StellarBowItem.onPlayerStoppedUsing` | `BowAbilities.fire` spends held bow energy; normal bow path consumes arrows from inventory slots | `PlayerItems.changed(player)` in `BowAbilities.fire` and after the normal bow path |
| `StellarExoItem.onItemRightClick` | Equips into armor slot and sets held stack size 0 (vanilla `ItemArmor`) | `PlayerItems.changed(player)` once equipped; sends armor and held slots |
| `StellarModuleItem.onItemRightClick` | Install: consumes a module stack (possibly another inventory slot) and writes module NBT on a gear stack in main/armor inventory. Remove: clears gear NBT and puts a module stack into the hand/inventory or inventory slots | `PlayerItems.changed(player)` after install/remove (also in creative) |
| `GearActionMessage.Handler` / `apply` (settings key/screen message) | Gear NBT on the selected main-hand, armor or main-inventory gear slot | `PlayerItems.changed(player)` |
| `ModuleActionMessage.Handler` / `apply` (module key/screen message) | Install/remove changes a module stack and gear slot; toggle/level changes gear NBT | `PlayerItems.changed(player)` when changed |
| `GearSwingMessage.Handler` / `handle` (swing key message) | `BladeAbilities.sickle` spends held blade energy | `PlayerItems.changed(player)` in `BladeAbilities.sickle` |
| `BladeAbilities.flash` / `sickle` / `gravity` / `timeStop` | Held blade energy; `timeStop` also takes a Chronon stack from another main-inventory slot | `PlayerItems.changed(player)` on success |
| `GearLink.tryLink` | Writes link NBT on the held gear stack | `PlayerItems.changed(player)` after `setLink` on the server |
| `GearDesign.apply` through the brush | Design NBT on the painted gear stack | `PlayerItems.changed(player)` in `DesignBrushItem.paint` (all callers) |

## Pocket, scanner, brush and socket (`tools`)

| Place | What it changes | Sent how |
|---|---|---|
| `ItemStellarPocket.onItemRightClick` -> `StellarPocket.open` | Opens `ContainerPocket` window; contents are read from the pocket item | Window-open packet sends the container contents; no player slot change |
| `StellarPocket.take` (`PocketActionHandler` TAKE / BEST_TOOL) | Selected hand slot, possibly a free main-inventory slot, pocket item contents NBT | `PlayerItems.changed(player)` at the end of `take` |
| `StellarPocket.putAway` (`PocketActionHandler` PUT_AWAY / fallback) | Selected hand slot cleared, pocket item contents NBT | `PlayerItems.changed(player)` at the end of `putAway` |
| `StellarPocket.bestTool` / `bestToolFor` | Calls `take` or `putAway`; no separate slot change | `PlayerItems.changed(player)` through `take`/`putAway` |
| `StellarPocket.open` (`PocketActionHandler` OPEN) | Opens the pocket window | Window-open packet; no player slot change |
| `PortableScannerItem.onItemUse` | Sends a read-only scan view to the scanning player; chat message when nothing found | None (no slot change) |
| `ScannerRefreshHandler` (client refresh key/message) | Re-reads storage and sends a view; distance/permission checked | None (no slot change) |
| `ScannerViewHandler` | Client-only screen update | None |
| `DesignBrushItem.onItemRightClick` | With a paintable offhand: paints the offhand gear NBT. Otherwise client opens `DesignBrushScreen` on the client | `PlayerItems.changed(player)` in `paint`; client screen path changes no slot |
| `BrushPaintHandler.Handler` / `handle` (brush window message) | Design NBT on gear in an armor or main-inventory slot (not the brush) | `PlayerItems.changed(player)` in `DesignBrushItem.paint` |
| `BrushDesignHandler.Handler` / `handle` (brush window message) | Design NBT on the held or offhand brush | `PlayerItems.changed(player)` |
| `BlockEnergizingSocket.onBlockActivated` | With a rod in hand: decrements/clears the held rod and copies one rod into the socket tile. Otherwise opens the socket window | `PlayerItems.changed(player)` after the rod decrement; open window uses normal GUI/open packet |
| `ContainerEnergizingSocket` slot clicks | Rod slots and player slots follow normal `Container.slotClick` | Vanilla `processClickWindow` / `container.detectAndSendChanges()` |

## Processing modules (`processing`)

| Place | What it changes | Sent how |
|---|---|---|
| `ProcessingActionMessage.Handler` (calculator window action) INSTALL_MODULE | `ProcessingModules.takeFromPlayer`: removes one module from the carried cursor stack or a main-inventory slot | `PlayerItems.changed(player)` inside `takeFromPlayer` |
| `ProcessingActionMessage.Handler` REMOVE_MODULE | `ProcessingModules.giveToPlayer`: gives a module back through `PlayerItems.give` | `PlayerItems.give` -> `changed(player)` |
| `ProcessingActionMessage.Handler` other actions | Tile settings/tasks only (no player slot change) | None |

## Network parts, links, cards, wrench and network tool (`parts`)

| Place | What it changes | Sent how |
|---|---|---|
| `ItemNetworkTool.onItemUse` | Shift-click distributor binds held tool NBT (`bind`); shift-click with bound tool toggles distributor links/exclusions (tile state); normal click sends network report | `syncHeld` -> `PlayerItems.changed(player)` after bind |
| `ItemNetworkTool.onItemRightClick` | Shift + air clears held tool bind NBT (`unbind`) | `syncHeld` -> `PlayerItems.changed(player)` |
| `ItemSettingsCard.onItemUse` | Shift copy/paste stores or removes settings NBT on the held card | `markDirty` -> `PlayerItems.changed(player)` |
| `ItemSettingsCard.onItemRightClick` | Shift clears held card NBT | `markDirty` -> `PlayerItems.changed(player)` |
| `ItemWrench.onItemUseFirst` / `onItemUse` | Turn: block metadata/tile only. Shift dismantle: collects drops and gives each stack to the player/drops remainder | Turning: none; dismantle `PlayerItems.give` -> `changed(player)` |
| `PartWrenchLogic.turn` / `dismantle` / `giveAll` | `turn` metadata/tile; `dismantle` breaks block, `giveAll` loops `PlayerItems.give` | Dismantle/`giveAll`: `PlayerItems.give` -> `changed(player)` |
| `ItemPartsBlock.onItemUse` | Places the part block (super consumes held stack); settings and legacy tile data are restored by the block's placement hook | `PlayerItems.changed(player)` after successful placement on server |
| `ItemCable.onItemUse` | Inserts cable into connector/cable host (custom branch) or places cable; consumes held stack | Custom `consume` calls `PlayerItems.changed(player)`; vanilla block placement held-slot path handles the rest |
| `ItemStorageConnector.onItemUse` | Places connector on host/adjacent block; consumes held stack | `PlayerItems.changed(player)` after decrement |
| `ItemMonitor.onItemUse` | Places monitor on cable side or wall; consumes held stack | `PlayerItems.changed(player)` after decrement in both paths |
| `ItemTerminalPanel.onItemUse` | Places wall terminal/crafting panel on cable side or wall; consumes held stack | `PlayerItems.changed(player)` after decrement in both paths |
| `BlockInterface`, `BlockItemCollector`, `BlockPartMachine`, `BlockRedstoneEmitter`, `BlockRequester`, `BlockToggleBus` `onBlockActivated` | Open their GUI or chat info; `BlockToggleBus` returns false | None (no player slot change) |
| `PartActionMessage.Handler` (part window action) | Tile settings/tasks and chat; no player inventory | None |
| `PartReportMessage.Handler` | Client-only network tool report window | None |

## Terminal, network blocks, monitors and wireless (`terminal`, `wireless`, and block activations)

| Place | What it changes | Sent how |
|---|---|---|
| `MonitorActions.applyResult` (reached from `MonitorActions.useStorage` / `leftClickStorage`) | Player main inventory slots: takes a stack/bucket, stores held/matching stacks, changes held slot; overflow is dropped | `PlayerItems.changed(player)` when `outcome.isChanged()` |
| `MonitorEvents.onLeftClick` (left-click monitor gesture) | Calls `MonitorActions.leftClickStorage` | `PlayerItems.changed(player)` through `applyResult` |
| `BlockCable.onBlockActivated` | Opens part/panel GUI; storage monitor panel calls `MonitorActions.useStorage`; crafting monitor report is chat | Monitor storage path via `MonitorActions.applyResult` -> `changed`; other paths none |
| `BlockMonitor.onBlockActivated` | Storage monitor: `MonitorActions.useStorage`; calculator monitor: opens GUI or cycles tile slot; crafting monitor: chat report | Storage path via `applyResult` -> `changed`; other paths none |
| `BlockNetworkAntenna.onBlockActivated` | Wireless terminal: writes link NBT on held terminal (`WirelessLink.write`); upgrade item: consumes held stack and raises antenna range; sneak empty hand: gives back upgrade stacks through `PlayerItems.give`; otherwise status chat | `PlayerItems.changed(player)` after link write; `applyUpgrade` -> `changed`; `takeAll` -> `PlayerItems.give` -> `changed` |
| `BlockWirelessTransmitter.onBlockActivated` | Receiver item: consumes/shrinks held stack, binds copy and gives it through `PlayerItems.give`; upgrade item: consumes held stack; sneak empty hand: gives upgrades back; otherwise status chat | `PlayerItems.give`/`changed` on bound item; `applyUpgrade` -> `changed`; `takeAll` -> `PlayerItems.give` -> `changed` |
| `WirelessUpgradeUse.applyUpgrade` | Decrements/clears held upgrade stack (not creative) and changes antenna/transmitter range state | `PlayerItems.changed(player)` after held stack change |
| `WirelessUpgradeUse.takeAll` | Gives range/infinite/dimensional upgrade stacks via `PlayerItems.give` | `PlayerItems.give` -> `changed(player)` |
| `BlockWirelessReceiver.onBlockActivated` | Relinks receiver tile from held receiver item, unlinks tile, or status chat | None (no player slot change) |
| `WirelessTerminalItem.onItemRightClick` -> `WirelessAccess.open` | Opens a wireless terminal GUI after validating the link; no slot change | Window-open packet; none |
| `BlockCraftingTerminal`, `BlockTerminalPanel`, `BlockStorageTerminal`, `BlockStorageConnector`, `BlockTransferCalculator`, `BlockProcessingCalculator`, `BlockBreakingCalculator`, `BlockCalculatorController`, `BlockCalculationCrafter`, `BlockCrafterPart`, `BlockGreatCrafter`, `BlockStellarDistributor`, `BlockVaultStorage` `onBlockActivated` | Open GUI or show chat/state; no player slot change | None |
| `BlockFocusPylon`, `BlockStarAnvil`, `BlockStarForge`, `BlockStarForgeFrame` `onBlockActivated` | Open Star Forge/Star Anvil GUI; `BlockStarAnvil` shift-place guard | None |
| `BlockSkyHarvester`, `BlockHarvesterMast`, `BlockHarvesterMirror`, `BlockStarQuarry` `onBlockActivated` | Open sky harvester/quarry GUI; `BlockStarQuarry` sets owner if unset; no player slot | None |
| `ForgeActionMessage.Handler` -> `ContainerStarAnvil.handleAction` | Anvil upgrade/resonance/module-removal changes player main inventory (pocket upgrade, Chronon payment, module return) while the anvil window is open | `ContainerStarAnvil.detectAndSendChanges()` (the open window itself) |
| `SkyActionMessage.Handler` | Sky harvester/quarry tile toggles/settings; no player inventory | None |
| `DistributorActionMessage.Handler` | Distributor tile settings/rules; no player inventory | None |
| `ControllerActionMessage.Handler` | Controller settings/upgrade actions; no player inventory | None |
| `TierUpgradeItem.onItemUse` -> `TierUpgrades.useOn` | Swaps block/tile preserving data; consumes the held upgrade stack by `upgradeCost` (not creative) | `PlayerItems.changed(player)` after the stack decrement |
| `QuarrySurveyItem.onItemUse` | Writes survey NBT on held stack; sets quarry owner tile; chat/sound | `PlayerItems.changed(player)` after `write` |
| `StarChartItem.onItemRightClick` | Client opens the star chart screen | None (no server slot change) |
| `ProcessingModules.takeFromPlayer` / `giveToPlayer` | Removes one module from cursor/main inventory / gives module through `PlayerItems.give` | `PlayerItems.changed(player)` / `PlayerItems.give` |
| `CustomRecipeMessage.Handler` | Saves/deletes a custom recipe in the calculator tile; no player slot | None |
| `CraftingActionHandler`, `CraftingTransferHandler` | Add homeless crafted/transfer items to player main inventory while the crafting terminal window is open; cursor update | `PlayerItems.changed(player)` (targets the open crafting-terminal window), `container.detectAndSendChanges()` for the open window and `player.updateHeldItem()` for the cursor |
| `TerminalClickHandler`, `TerminalFluidClickHandler` | Terminal storage/player clicks modify player main inventory and cursor while the terminal window is open | Open terminal `container.detectAndSendChanges()` + `player.updateHeldItem()` |
| `GuideOpenMessage.Handler` / `ItemGuide.onItemRightClick` | Server asks client to open the manual screen; no player slot | None |
| `GuideClientEvents` key / tooltip | Client opens the manual screen; no server slot | None |

## Third-version-only code checked

The joined third version also carries the Logic Calculator and the block settings added after this
branch was written. Their use and dismantle paths were checked the same way:

- `ItemLogicCalculator.placeBlockAt` and `ItemGravityLift` use the vanilla block placement path;
  `BlockLogicCalculator.onBlockActivated` opens the editor and `BlockGravityLift.onBlockActivated`
  prints the beam status. None changes another player slot.
- `BlockLogicCalculator` and `BlockGravityLift` get their drops and settings through
  `SettingsBlockContainer`; dismantling with the wrench gives every drop through
  `PlayerItems.give`, which ends in `changed(player)`.
- `BlockLogicCalculator`'s plan and `TileEntityGravityLift`'s beam/energy travel in the block item;
  placing them restores them in `SettingsBlockContainer.onBlockPlacedBy` without touching a player
  slot.
- Vault items (including the versioned file reference) are dropped while the tile still exists;
  the wrench gives them through `PlayerItems.give` and the hand/explosion paths spawn world items,
  so no player slot changes outside `PlayerItems.changed(player)`.
- `ProcessingCalculator` wrench dismantling uses the same `PartWrenchLogic`/`PlayerItems.give` path;
  pending machine returns are captured by `WrenchDrops` and given to the player.

## Client use answers audited

A use that returns true on the client for `onItemUseFirst`, or cancels a client
`PlayerInteractEvent`, never reaches the server. The third-version audit found and fixed these
places; `ClientUseAnswersTest` calls every mod item that overrides `onItemUseFirst` with a client
world and demands `false`.

| Place | Client behavior | Server behavior |
|---|---|---|
| `StellarBladeItem.onItemUseFirst` / `StellarDrillItem.onItemUseFirst` -> `GearLink.tryLink` | Returns `false` before touching the held stack, NBT or messages | Links the held gear, calls `PlayerItems.changed`, sends the linked message (after the PUT check) |
| `BlockCalculatorController.onBlockActivated` | Does not open the controller window while `GearLink.attemptsLink` says the held blade/drill is linking this block | Checks BUILD and returns true; the link itself is sent by `onItemUseFirst` |
| `MonitorEvents.onLeftClick` | Returns without canceling `PlayerInteractEvent` or setting `useBlock`/`useItem` to DENY | Cancels the server event and runs `MonitorActions.leftClickStorage` |
| `ItemWrench.onItemUseFirst` | Only records the client spin tick and returns `false`; `onItemUse` delegates to `PartWrenchLogic`, which returns on remote before changing the world | Turns/dismantles after the server-side rights check; `ItemWrench.onItemUseFirst` returns true server-side |
| `FacadeItem.onItemUse` | Intentionally not `onItemUseFirst`: answers `true` on the client so the block-use packet still reaches the server | Applies the facade after BUILD and syncs the held stack |
| `BlockStorageTerminal`, `BlockCraftingTerminal`, `BlockTerminalPanel`, `BlockMonitor`, `BlockCable`, `BlockStorageConnector`, `BlockProcessingCalculator`, `BlockLogicCalculator`, `BlockVaultStorage`, `BlockGravityLift` `onBlockActivated` | Only answer `true` or run client-side screen code; no world or inventory answer is accepted as final | Checks rights and opens the window/runs the action on the server |
| `GadgetEvents.onInteract` (`EntityInteractEvent`, not `PlayerInteractEvent`) | Cancels only the local trade/ride fallback and swings; the click packet is already sent | Cancels the server event and records/runs the gauntlet or lasso click |
| `onLeftClickEntity` | No mod item overrides it; `GearClient` only draws particles on `AttackEntityEvent` | `GearEvents.onAttack` cancels out-of-reach blade attacks and spends energy on the server only |
| Key and mouse events (`GearClient.onClientTick` swing, `ToolsClientEvents` pocket key, `LiftClient` ride key, `MultiblockNumberHud` probe, GUI buttons) | Open client screens or send a message; they do not change the server's world instead of a message | The matching message handler validates player, distance and rights before acting |

## Key and action messages checked

- Gravity: `LiftRequestMessage` (ride request; no slots).
- Gear: `GearActionMessage` (gear slot NBT -> `changed`), `ModuleActionMessage` (gear + module slots -> `changed`), `GearSwingMessage` (held blade energy -> `changed` through `BladeAbilities.sickle`).
- Tools: `PocketActionMessage` (pocket/hand/inventory slots -> `changed` through `StellarPocket`), `BrushDesignMessage` (brush NBT -> `changed`), `BrushPaintMessage` (painted gear NBT -> `changed` via `paint`), `ScannerRefreshMessage` (read-only view).
- Processing: `ProcessingActionMessage` (module install/remove changes player inventory -> `changed`; other actions tile only).
- Parts: `PartActionMessage` (tile settings; no player inventory), `PartReportMessage` (client window).
- Terminal/Forge/Sky/Controller/Distributor/Transfer: `ForgeActionMessage` calls the already-syncing open `ContainerStarAnvil`; `SkyActionMessage`, `DistributorActionMessage`, `ControllerActionMessage`, `TransferActionMessage`, `MonitorReportRequestMessage`, `CustomRecipeMessage` change tile/window state only; `TerminalClickMessage`/`TerminalFluidClickMessage` use the open terminal's `detectAndSendChanges()` + `updateHeldItem()`; `CraftingActionMessage`/`CraftingTransferMessage` call `PlayerItems.changed(player)` as well as the open container's `detectAndSendChanges()`.
