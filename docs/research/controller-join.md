# Controller join notes

This file has everything the reviewer needs to join the controller branch with the other
branches (`SccPort`, language files, package `tier`, `craft`) without reading the controller
sources twice. The controller package compiles and is tested on its own; block registration,
texts and the tier/autocrafting hooks are listed here.

## 1. Registration lines (`SccPort.java`)

Add the imports:

```java
import java.io.File;
import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfigFile;
import io.github.miguelsilvaporto.sccport.controller.ControllerHooks;
import io.github.miguelsilvaporto.sccport.controller.ControllerNetwork;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
```

Add a field beside `cable`/`storageConnector`:

```java
public static BlockCalculatorController calculatorController;
```

In `preInit(FMLPreInitializationEvent event)`, after the storage connector registration:

```java
calculatorController = new BlockCalculatorController();
GameRegistry.registerBlock(calculatorController, "calculator_controller");
GameRegistry.registerTileEntity(TileEntityCalculatorController.class, MODID + ":calculator_controller");
calculatorController.setCreativeTab(tabStorage);

// Controller settings file (power on/off, powerFactor, controllerCapacity, controllerTransfer,
// requireController, orderTimeout, orderTimeoutMax).
File controllerConfigFile = new File(event.getModConfigurationDirectory(), "scc_unofficial_controller.cfg");
ControllerConfigFile.save(controllerConfigFile, ControllerConfigFile.load(controllerConfigFile));
ControllerConfig.setGlobal(ControllerConfigFile.load(controllerConfigFile));

// C2S action channel used by the controller window (preview/start/stop/cancel).
ControllerNetwork.init();

// The controller block is a network node: NetworkBlocks.isNetworkBlock already includes
// BlockCalculatorController in this branch. If another branch changed NetworkBlocks, add
// `|| block instanceof BlockCalculatorController` there too.
```

The block opens `GuiCalculatorController` directly on the client side in `onBlockActivated`, so
no `GuiHandler` entry or container/menu is needed. The tile entity speaks with the client
through `getDescriptionPacket()/onDataPacket()` (S35) and marks itself for update when state
changes; the window sends C2S actions on `ControllerNetwork` (channel
`scc_unofficial_controller`, message id 0).

Recipe (original 1.7.3 `data/scc/recipe/calculator_controller.json`), add in `preInit`:

```java
GameRegistry.addRecipe(
    new ItemStack(calculatorController, 1),
    "IRI",
    "RDR",
    "IRI",
    'I', Items.iron_ingot,
    'R', Blocks.redstone_block,
    'D', Items.diamond);
```

The upgrade stones and tier blocks come from package `tier` / task 22; their recipes are not
duplicated here. `ControllerHooks.stoneFor` already finds items named
`scc_unofficial:upgrade_basic_to_red_dwarf`,
`upgrade_red_dwarf_to_yellow_star`, `upgrade_yellow_star_to_blue_giant`,
`upgrade_blue_giant_to_neutron_star`, `upgrade_neutron_star_to_singularity`; if the tier package
uses other names, register a `ControllerHooks.StoneAccess` instead (see 4).

## 2. Operator command lines (`CommandNetwork.java`)

`/scc power [on|off]`, `/scc powerFactor <n>`, `/scc controllerCapacity <n>`,
`/scc controllerTransfer <n>`, `/scc requireController [on|off]`, `/scc orderTimeout <n>` and
`/scc orderTimeoutMax <n>` are handled by `ControllerCommandLogic` (operator = permission level
2, same as the original `SccCommands`). Put this at the beginning of
`CommandNetwork.processCommand(ICommandSender sender, String[] args)` before the `network`
check:

```java
ControllerCommandLogic.Result handled = ControllerCommandLogic.handle(
    ControllerConfig.get(),
    args,
    sender.canCommandSenderUseCommand(2, "scc"));
if (handled.handled()) {
    sender.addChatMessage(new ChatComponentText(handled.message()));
    return;
}
```

Also call `ControllerConfigFile.save(file, ControllerConfig.get())` when the command changed a
value (or on server stop) if you want the file updated immediately; the file is loaded in
`preInit` above exactly like the original's `SccServerConfig`. Switching power mode off works
immediately on the next bill: the controller is online and free.

## 3. Language lines

Add to `versions/1.7.10/src/main/resources/assets/scc_unofficial/lang/en_US.lang`:

```properties
tile.calculator_controller.name=Calculator Controller
scc.tip.calculator_controller=The heart of a network - and the only place power goes in.
scc.gui.controller.title=Calculator Controller
scc.gui.controller.tab.blocks=Blocks
scc.gui.controller.tab.map=Map
scc.gui.controller.tab.power=Power
scc.gui.controller.tab.rules=Rules
scc.gui.controller.tab.recipes=Recipes
scc.gui.controller.running=Network running
scc.gui.controller.stopped=Network stopped - out of power
scc.gui.controller.nopowermode=Power off - network runs free
scc.gui.controller.off=no power needed
scc.gui.controller.draw=Draw: %s
scc.gui.controller.blocks=%s blocks connected
scc.gui.controller.blocks.one=1 block connected
scc.gui.controller.empty=Nothing connected yet.
scc.gui.controller.energy.buffer=Controller: %s / %s FE
scc.gui.controller.energy.buffer.short=Controller: %s / %s FE
scc.gui.controller.energy.storages=Energy Storages: %s / %s FE
scc.gui.controller.energy.nostorage=No Energy Storage in the network - add one to store more power
scc.gui.controller.energy.feed=Power comes in through a cable or Flux Point on the Controller or an Energy Storage, or from batteries behind a Storage Connector.
scc.gui.controller.idle=Resting - the controller at %s runs this network
scc.gui.controller.idle.short=Resting - second controller
scc.gui.controller.idle.tip=This network has a second Calculator Controller (at %s) - only the first one pays for power and runs standing orders.
scc.gui.controller.tab.map.empty=Map view is not part of this first controller window.
scc.gui.controller.tab.rules.empty=Standing orders are not part of this first controller window.
scc.gui.controller.tab.recipes.empty=Recipe and material rules are not part of this first controller window.
scc.gui.controller.upgrade=Upgrade the whole network to:
scc.gui.controller.upgrade.none=Nothing in this network can be upgraded.
scc.gui.controller.upgrade.nothing=Nothing to do at this tier.
scc.gui.controller.upgrade.running=Upgrading to %s - %s of %s
scc.gui.controller.upgrade.skipped=(%s skipped)
scc.gui.controller.upgrade.stop=Stop
scc.gui.controller.upgrade.last.done=Done: %s of %s blocks now %s
scc.gui.controller.upgrade.last.halt=Stopped: %s of %s blocks now %s
scc.gui.controller.upgrade.hint=%s blocks, %s upgrade stones to reach %s. Click to see what it needs and how many blocks the stones cover - nothing starts before you confirm.
scc.gui.controller.upgrade.wait.ordered=Crafting %s ...
scc.gui.power.buffer=Controller: %s / %s FE
scc.gui.power.storages=Energy Storages: %s / %s FE
scc.gui.power.gen=Generation %s
scc.gui.power.use=Use %s
scc.gui.power.use.title=Consumption by group
scc.gui.power.balanced=Balanced - generation equals use
scc.gui.power.surplus=Surplus %s - the stock is growing
scc.gui.power.deficit=Deficit %s - empty in about %s
scc.gui.power.nopowermode=Power mode is off - nothing is charged
scc.gui.upgrade.confirm.title=Upgrade network to %s?
scc.gui.upgrade.confirm.max=Can upgrade %s of %s blocks
scc.gui.upgrade.confirm.limited=There are stones for %s of %s blocks. Exactly those are upgraded, then the controller stops - it does not wait for stones that can't be made. The rest keeps its tier.
scc.gui.upgrade.confirm.ready=Everything is available - missing stones are crafted automatically.
scc.gui.upgrade.confirm.nostones=Not a single block can be upgraded completely with the stones in storage and what the network can craft.
scc.gui.upgrade.confirm.nostone=Missing upgrade stone
scc.gui.upgrade.confirm.start=Start
scc.gui.upgrade.confirm.startn=Upgrade %s
scc.gui.upgrade.confirm.cancel=Cancel
scc.gui.upgrade.priority.button=Priority
scc.gui.upgrade.priority.title=What gets upgraded first?
scc.gui.upgrade.priority.intro=Stones for %s of %s blocks. Put the groups in order, untick what should wait.
scc.gui.upgrade.priority.reset=Reset
scc.gui.upgrade.priority.done=Done
scc.gui.upgrade.priority.row.off=Left out: %s blocks
scc.gui.upgrade.priority.row.will=%s of %s will be upgraded
scc.gui.upgrade.priority.row.tip=Click to leave this group out. Inside a group, blocks with the fewest steps come first, then those nearest the controller.
scc.gui.upgrade.priority.row.tip.off=Click to include this group again.
scc.gui.upgrade.priority.will=Will upgrade: %s
scc.gui.upgrade.priority.will.none=Nothing will be upgraded with this selection.
scc.gui.upgrade.group.processing=Processing Calculators
scc.gui.upgrade.group.advanced=Advanced Processing Calculators
scc.gui.upgrade.group.custom=Custom Processing Calculators
scc.gui.upgrade.group.crafter=Calculation Crafters
scc.gui.upgrade.group.transfer=Transfer Calculators
scc.gui.upgrade.group.breaking=Breaking Calculators
scc.gui.upgrade.group.distributor=Stellar Distributors
scc.gui.upgrade.group.item_storage=Item Storages
scc.gui.upgrade.group.fluid_storage=Fluid Storages
scc.gui.upgrade.group.other_storage=Energy, Chemical & Source Storages
scc.gui.upgrade.group.other=Other blocks
scc.power.group.cables=Cables
scc.power.group.storage=Storage
scc.power.group.machines=Machines
scc.power.group.other=Other
scc.tier.basic=Basic
scc.tier.red_dwarf=Red Dwarf
scc.tier.yellow_star=Yellow Star
scc.tier.blue_giant=Blue Giant
scc.tier.neutron_star=Neutron Star
scc.tier.singularity=Singularity
scc.tier.short.basic=Basic
scc.tier.short.red_dwarf=Red
scc.tier.short.yellow_star=Yellow
scc.tier.short.blue_giant=Blue
scc.tier.short.neutron_star=Neutron
scc.tier.short.singularity=Singul.
scc.msg.upgrade.net.started=Upgrading the network to %s: %s blocks, %s upgrade stones. Whatever is missing gets ordered and built.
scc.msg.upgrade.net.started.part=Upgrading %s of %s blocks to %s: %s upgrade stones. Missing stones are crafted for exactly these blocks.
scc.msg.upgrade.net.nostones=Not a single block can be upgraded completely with the stones there are - nothing started.
scc.msg.upgrade.net.stopped=Network upgrade stopped.
scc.msg.upgrade.net.done=Network upgrade finished: %s blocks are now %s.
scc.msg.upgrade.net.done.rest=Network upgrade finished: %s of %s blocks are now %s - the other %s keep their tier.
scc.msg.upgrade.net.halt.failed=Network upgrade stopped after %s of %s blocks reached %s: crafting %s did not deliver the stones.
scc.msg.upgrade.net.halt.nocraft=Network upgrade stopped after %s of %s blocks reached %s: the network can't craft %s.
scc.msg.upgrade.net.halt.noplanner=Network upgrade stopped after %s of %s blocks reached %s: %s is missing and nobody can plan it - the network needs a terminal and a player online.
scc.msg.upgrade.net.halt.missing=Missing: %s
```

Portuguese (`pt_BR.lang`) — original 1.7.3 translations where they existed; the few new keys
follow the original style:

```properties
tile.calculator_controller.name=Controlador de Rede
scc.tip.calculator_controller=O coração de uma rede - e o único lugar por onde entra energia.
scc.gui.controller.title=Controlador de Rede
scc.gui.controller.tab.blocks=Blocos
scc.gui.controller.tab.map=Mapa
scc.gui.controller.tab.power=Energia
scc.gui.controller.tab.rules=Regras
scc.gui.controller.tab.recipes=Receitas
scc.gui.controller.running=Rede funcionando
scc.gui.controller.stopped=Rede parada - sem energia
scc.gui.controller.nopowermode=Energia desligada - rede grátis
scc.gui.controller.off=não precisa de energia
scc.gui.controller.draw=Consumo: %s
scc.gui.controller.blocks=%s blocos conectados
scc.gui.controller.blocks.one=1 bloco conectado
scc.gui.controller.empty=Nada conectado ainda.
scc.gui.controller.energy.buffer=Controlador: %s / %s FE
scc.gui.controller.energy.buffer.short=Controlador: %s / %s FE
scc.gui.controller.energy.storages=Armazenamentos de Energia: %s / %s FE
scc.gui.controller.energy.nostorage=Nenhum Armazenamento de Energia na rede - adicione um para guardar mais energia
scc.gui.controller.energy.feed=A energia entra por um cabo ou Flux Point no Controlador de Rede ou num Armazenamento de Energia, ou de baterias atrás de um Conector de Armazenamento.
scc.gui.controller.idle=Em repouso - o controlador em %s comanda esta rede
scc.gui.controller.idle.short=Em repouso - 2º controlador
scc.gui.controller.idle.tip=Esta rede tem um segundo Controlador de Rede (em %s) - só o primeiro paga a energia e roda as ordens fixas.
scc.gui.controller.tab.map.empty=O mapa não faz parte desta primeira janela do controlador.
scc.gui.controller.tab.rules.empty=Ordens fixas não fazem parte desta primeira janela do controlador.
scc.gui.controller.tab.recipes.empty=Regras de receita e materiais não fazem parte desta primeira janela do controlador.
scc.gui.controller.upgrade=Aprimorar a rede inteira para:
scc.gui.controller.upgrade.none=Nada nesta rede pode ser aprimorado.
scc.gui.controller.upgrade.nothing=Nada a fazer neste nível.
scc.gui.controller.upgrade.running=Aprimorando para %s - %s de %s
scc.gui.controller.upgrade.skipped=(%s ignorados)
scc.gui.controller.upgrade.stop=Parar
scc.gui.controller.upgrade.last.done=Pronto: %s de %s blocos agora em %s
scc.gui.controller.upgrade.last.halt=Parado: %s de %s blocos agora em %s
scc.gui.controller.upgrade.hint=%s blocos, %s pedras de aprimoramento para chegar a %s. Clique para ver o que é necessário e quantos blocos as pedras cobrem - nada começa antes da sua confirmação.
scc.gui.controller.upgrade.wait.ordered=Fabricando %s ...
scc.gui.power.buffer=Controlador: %s / %s FE
scc.gui.power.storages=Armazenamentos de Energia: %s / %s FE
scc.gui.power.gen=Geração %s
scc.gui.power.use=Consumo %s
scc.gui.power.use.title=Consumo por grupo
scc.gui.power.balanced=Equilibrado - geração igual ao consumo
scc.gui.power.surplus=Sobra %s - a reserva está crescendo
scc.gui.power.deficit=Déficit %s - vazio em cerca de %s
scc.gui.power.nopowermode=Modo de energia desligado - nada é cobrado
scc.gui.upgrade.confirm.title=Aprimorar a rede para %s?
scc.gui.upgrade.confirm.max=Pode aprimorar %s de %s blocos
scc.gui.upgrade.confirm.limited=Há pedras para %s de %s blocos. Exatamente esses são aprimorados, depois o controlador para - ele não espera por pedras que não podem ser feitas. O resto mantém o nível.
scc.gui.upgrade.confirm.ready=Tudo disponível - as pedras que faltam são fabricadas automaticamente.
scc.gui.upgrade.confirm.nostones=Nenhum bloco pode ser aprimorado por completo com as pedras no armazenamento e o que a rede consegue fabricar.
scc.gui.upgrade.confirm.nostone=Pedra de aprimoramento ausente
scc.gui.upgrade.confirm.start=Iniciar
scc.gui.upgrade.confirm.startn=Aprimorar %s
scc.gui.upgrade.confirm.cancel=Cancelar
scc.gui.upgrade.priority.button=Prioridade
scc.gui.upgrade.priority.title=O que é aprimorado primeiro?
scc.gui.upgrade.priority.intro=Pedras para %s de %s blocos. Ordene os grupos, desmarque o que deve esperar.
scc.gui.upgrade.priority.reset=Redefinir
scc.gui.upgrade.priority.done=Pronto
scc.gui.upgrade.priority.row.off=Fora: %s blocos
scc.gui.upgrade.priority.row.will=%s de %s serão aprimorados
scc.gui.upgrade.priority.row.tip=Clique para deixar este grupo de fora. Dentro de um grupo, os blocos com menos passos vêm primeiro, depois os mais próximos do controlador.
scc.gui.upgrade.priority.row.tip.off=Clique para incluir este grupo de novo.
scc.gui.upgrade.priority.will=Será aprimorado: %s
scc.gui.upgrade.priority.will.none=Nada será aprimorado com esta seleção.
scc.gui.upgrade.group.processing=Calculadoras de Processamento
scc.gui.upgrade.group.advanced=Calculadoras de Processamento Avançadas
scc.gui.upgrade.group.custom=Calculadoras de Processamento Personalizadas
scc.gui.upgrade.group.crafter=Calculadores de Fabricação
scc.gui.upgrade.group.transfer=Calculadoras de Transferência
scc.gui.upgrade.group.breaking=Calculadoras de Quebra
scc.gui.upgrade.group.distributor=Distribuidores Estelares
scc.gui.upgrade.group.item_storage=Armazenamentos de Itens
scc.gui.upgrade.group.fluid_storage=Armazenamentos de Fluidos
scc.gui.upgrade.group.other_storage=Armazenamentos de Energia, Químicos e Source
scc.gui.upgrade.group.other=Outros blocos
scc.power.group.cables=Cabos
scc.power.group.storage=Armazenamento
scc.power.group.machines=Máquinas
scc.power.group.other=Outros
scc.tier.basic=Básico
scc.tier.red_dwarf=Anã Vermelha
scc.tier.yellow_star=Estrela Amarela
scc.tier.blue_giant=Gigante Azul
scc.tier.neutron_star=Estrela de Nêutrons
scc.tier.singularity=Singularidade
scc.tier.short.basic=Básico
scc.tier.short.red_dwarf=Verm.
scc.tier.short.yellow_star=Amar.
scc.tier.short.blue_giant=Azul
scc.tier.short.neutron_star=Nêut.
scc.tier.short.singularity=Singul.
scc.msg.upgrade.net.started=Aprimorando a rede para %s: %s blocos, %s pedras de aprimoramento. O que faltar será pedido e fabricado.
scc.msg.upgrade.net.started.part=Aprimorando %s de %s blocos para %s: %s pedras de aprimoramento. As pedras que faltam são fabricadas exatamente para esses blocos.
scc.msg.upgrade.net.nostones=Nenhum bloco pode ser aprimorado por completo com as pedras disponíveis - nada foi iniciado.
scc.msg.upgrade.net.stopped=Aprimoramento da rede interrompido.
scc.msg.upgrade.net.done=Aprimoramento da rede concluído: %s blocos agora estão em %s.
scc.msg.upgrade.net.done.rest=Aprimoramento da rede concluído: %s de %s blocos agora estão em %s - os outros %s mantêm o nível.
scc.msg.upgrade.net.halt.failed=Aprimoramento da rede interrompido depois que %s de %s blocos chegaram a %s: a fabricação de %s não entregou as pedras.
scc.msg.upgrade.net.halt.nocraft=Aprimoramento da rede interrompido depois que %s de %s blocos chegaram a %s: a rede não consegue fabricar %s.
scc.msg.upgrade.net.halt.noplanner=Aprimoramento da rede interrompido depois que %s de %s blocos chegaram a %s: falta %s e ninguém pode planejá-la - a rede precisa de um terminal e de um jogador online.
scc.msg.upgrade.net.halt.missing=Falta: %s
```

The original `en_us.json` / `pt_br.json` also contain the remaining `scc.gui.controller.upgrade.wait.*`
and `scc.gui.upgrade.confirm.*` keys; the listing above is what this branch's GUI and chat
messages actually use (plus the original keys are compatible if you copy the whole block).

## 4. Connecting `tier` and `craft` (`ControllerHooks`)

The engine and the window run with no tier/craft classes and simply report "Nothing in this
network can be upgraded" / "no planner". To make network upgrades real, the reviewer adds a
small adapter in `tier` (or a join class) and registers it before the first tick, e.g. in
`SccPort.preInit` after block registration:

```java
ControllerHooks.setTierAccess(new ControllerHooks.TierAccess() {
    @Override public ControllerTier tierAt(World world, int x, int y, int z, int side) {
        // Resolve the block entity (and cable-bus part when side >= 0), return the
        // ControllerTier matching SccTier.id() or null when the block is not tiered.
    }
    @Override public boolean upgrade(World world, int x, int y, int z, int side, ControllerTier to) {
        // Call TierUpgrades.swap / swapPart / NetworkUpgrade.raiseAddon with SccTier.byId(to.id());
        // return true only when the block really changed and its settings survived.
    }
    @Override public UpgradeGroup groupOf(World world, int x, int y, int z, int side) {
        // Map the block to the same group as NetworkUpgrade.Group (id strings match 1:1).
    }
    @Override public int rawCost(Block block) {
        // SccPower.rawCost of the block; 0 lets the controller use its cable/connector defaults.
    }
});
ControllerHooks.setStoneAccess(stepTier -> {
    // TierUpgrades.stepStone(SccTier.byId(stepTier.id())) as ItemKey, or null.
});
```

Autocrafting: register a `ControllerHooks.AutocraftingProvider` that adapts the `craft` package
(`RecipeSource`/`CraftPlanner`/`CraftExecutor`) and the terminal order queue to
`Autocrafting.plan/order/state`. `plan(item, amount, stock)` must be read-only and return
`CraftProbe.of(craftable, consumedMaterials, missingMaterials)`; `order(item, amount)` starts a
normal terminal crafting order (like original `FuelOrders.request` with row -4) and returns true
when it was accepted; `state(item)` reports `QUEUED/RUNNING/DONE/FAILED/NONE`. Until this is
registered, missing stones end the run as `noplanner` (no terminal/planner) without taking any
stone.

Batteries and report #193: the controller never searches tiles for energy handlers. Only
endpoints returned by `ControllerHooks.BatteryProvider` and accepted by
`EnergyPolicy.isBattery` are drained; default policy uses only `EnergyEndpoint.Kind.BATTERY`,
never a `MACHINE` with its own buffer. The player's choice is `EnergyPolicy.setBatteryForType` /
`setBatteryForBlock` (`YES`/`NO`/`AUTO`) and `setFeedForType` / `setFeedForBlock`
(`ALWAYS`/`NEVER`/`DECIDE`), with `setLinked(key, true)` for linked blocks that must always be
fed and `reasonFor(...)` for the list. Provide endpoints for the real Energy Storage blocks
behind Storage Connectors (and the CoFH `IEnergyReceiver`/`IEnergyStorage` adapter).

RF/FE: the tile entity already has `receiveEnergy(int, boolean)`, `getEnergyStored()`,
`getMaxEnergyStored()`, `canConnectEnergy(ForgeDirection)` and `extractEnergy(int, boolean)`
(always 0) with 1 RF = 1 FE, matching CoFH 1.7.10 `IEnergyReceiver`. CoFH API is not on the
current compile classpath; if the reviewer's GTNH setup provides it, change the class line to
`implements cofh.api.energy.IEnergyReceiver` (and add the CoFH dependency in
`dependencies.gradle`); otherwise an RF cable that checks the interface can be bridged by a
small wrapper or by implementing the same methods through the mod's own energy hook. GregTech
EU is explicitly not mixed in (1 EU is a different unit/voltage/amperage system and would need
a real converter; see `docs/research/controller.md` section 7).

## 5. Files and credit

Controller package files new in this branch:

- engine: `ControllerTier`, `UpgradeGroup`, `UpgradeSite`, `UpgradeSelection`, `ControllerStorage`,
  `Autocrafting`, `TierStones`, `ItemCodec`, `UpgradeWorld`, `UpgradePlan`, `UpgradeRun`,
  `ControllerConfig`, `ControllerConfigFile`, `ControllerCommandLogic`, `ControllerEnergy`,
  `EnergyEndpoint`, `EnergyPolicy`, `BatteryPool`, `ControllerElection`;
- game pieces: `ControllerHooks`, `ControllerPos`, `BlockCalculatorController`,
  `TileEntityCalculatorController`, `GuiCalculatorController`, `ControllerNetwork`,
  `ControllerActionMessage`, `NetworkStorage`, `ControllerWorldAdapter`,
  `ControllerDynamicStorage`, `ControllerCraftingAdapter`, `RegistryItemCodec`,
  `ControllerText`;
- tests under `src/test/.../controller/`.

Copied from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX) and listed in
`licenses/SuperCoolCalculator-1.7.3-LICENSE.txt`: textures
`calculator_controller.png`, `calculator_controller_active.png` (+mcmeta),
`calculator_controller_top.png`, `calculator_controller_top_active.png` (+mcmeta),
`calculator_controller_bottom.png`; block shape inspiration from the block models; code adapted
from `CalculatorControllerBlock`, `CalculatorControllerBlockEntity`, `CalculatorControllerScreen`,
`UpgradeConfirmPanel`, `UpgradePriorityPanel`, `ControllerPowerPanel`, `NetworkUpgrade`,
`TierUpgrades`, `UpgradeResult`, `UpgradeEffect`, `SccPower` and `PowerLedger`.
