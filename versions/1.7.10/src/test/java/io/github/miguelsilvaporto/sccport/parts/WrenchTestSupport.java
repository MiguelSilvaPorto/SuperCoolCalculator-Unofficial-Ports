/*
 * Test harness for the wrench: a small in-memory world with real block break/drop calls.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.ISaveHandler;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.registry.RegistryDelegate;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.accelerator.BlockJobAccelerator;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockCableCovered;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal;
import io.github.miguelsilvaporto.sccport.block.BlockTransferCalculator;
import io.github.miguelsilvaporto.sccport.block.BlockWallTransferCalculator;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageTerminal;
import io.github.miguelsilvaporto.sccport.block.TileEntityTransferCalculator;
import io.github.miguelsilvaporto.sccport.breaking.BlockBreakingCalculator;
import io.github.miguelsilvaporto.sccport.breaking.TileEntityBreakingCalculator;
import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.cosmos.BlockChronoDial;
import io.github.miguelsilvaporto.sccport.cosmos.BlockMeteorite;
import io.github.miguelsilvaporto.sccport.cosmos.BlockObservatory;
import io.github.miguelsilvaporto.sccport.cosmos.BlockPlanetarium;
import io.github.miguelsilvaporto.sccport.cosmos.BlockSkySensor;
import io.github.miguelsilvaporto.sccport.cradle.BlockConfinementCoil;
import io.github.miguelsilvaporto.sccport.cradle.BlockCradleDeck;
import io.github.miguelsilvaporto.sccport.cradle.BlockCradleObelisk;
import io.github.miguelsilvaporto.sccport.cradle.BlockGreatCradle;
import io.github.miguelsilvaporto.sccport.cradle.BlockMiniSun;
import io.github.miguelsilvaporto.sccport.cradle.BlockOrbitLight;
import io.github.miguelsilvaporto.sccport.cradle.BlockStellarCradle;
import io.github.miguelsilvaporto.sccport.crafter.BlockCalculationCrafter;
import io.github.miguelsilvaporto.sccport.crafter.BlockCrafterLattice;
import io.github.miguelsilvaporto.sccport.crafter.BlockCrafterSpire;
import io.github.miguelsilvaporto.sccport.crafter.BlockGreatCrafter;
import io.github.miguelsilvaporto.sccport.crafter.TileEntityGreatCrafter;
import io.github.miguelsilvaporto.sccport.deco.DecoBlocks;
import io.github.miguelsilvaporto.sccport.deco.Starlight;
import io.github.miguelsilvaporto.sccport.distributor.DistributorBlocks;
import io.github.miguelsilvaporto.sccport.facade.FacadeItem;
import io.github.miguelsilvaporto.sccport.fluid.FluidKey;
import io.github.miguelsilvaporto.sccport.fluid.FluidStackFactory;
import io.github.miguelsilvaporto.sccport.forge.BlockFocusPylon;
import io.github.miguelsilvaporto.sccport.forge.BlockStarAnvil;
import io.github.miguelsilvaporto.sccport.forge.BlockStarForge;
import io.github.miguelsilvaporto.sccport.forge.BlockStarForgeFrame;
import io.github.miguelsilvaporto.sccport.forge.ForgeBlocks;
import io.github.miguelsilvaporto.sccport.gear.BlockStarlight;
import io.github.miguelsilvaporto.sccport.gear.Gear;
import io.github.miguelsilvaporto.sccport.gravity.BlockGravityLift;
import io.github.miguelsilvaporto.sccport.gravity.TileEntityGravityLift;
import io.github.miguelsilvaporto.sccport.logic.BlockLogicCalculator;
import io.github.miguelsilvaporto.sccport.logic.TileEntityLogicCalculator;
import io.github.miguelsilvaporto.sccport.notice.ActionBarReceiver;
import io.github.miguelsilvaporto.sccport.orbit.ConstellationPedestalBlock;
import io.github.miguelsilvaporto.sccport.orbit.OrbitLightBlock;
import io.github.miguelsilvaporto.sccport.processing.BlockProcessingCalculator;
import io.github.miguelsilvaporto.sccport.processing.BlockWallProcessingCalculator;
import io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator;
import io.github.miguelsilvaporto.sccport.security.BlockSecurityTerminal;
import io.github.miguelsilvaporto.sccport.sky.BlockStarQuarry;
import io.github.miguelsilvaporto.sccport.sky.Sky;
import io.github.miguelsilvaporto.sccport.sky.TileEntitySkyHarvester;
import io.github.miguelsilvaporto.sccport.sky.TileEntityStarQuarry;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.BlockCraftingTerminal;
import io.github.miguelsilvaporto.sccport.terminal.BlockMonitor;
import io.github.miguelsilvaporto.sccport.terminal.BlockNetworkAntenna;
import io.github.miguelsilvaporto.sccport.terminal.BlockTerminalPanel;
import io.github.miguelsilvaporto.sccport.terminal.BlockWirelessReceiver;
import io.github.miguelsilvaporto.sccport.terminal.BlockWirelessTransmitter;
import io.github.miguelsilvaporto.sccport.terminal.MonitorKind;
import io.github.miguelsilvaporto.sccport.terminal.TerminalMod;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPanelState;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityCraftingTerminal;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityMonitor;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityNetworkAntenna;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityTerminalPanel;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityWirelessReceiver;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityWirelessTransmitter;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tools.BlockEnergizingSocket;
import io.github.miguelsilvaporto.sccport.tools.TileEntityEnergizingSocket;
import io.github.miguelsilvaporto.sccport.tools.ToolsItems;
import io.github.miguelsilvaporto.sccport.transfer.TransferMode;
import io.github.miguelsilvaporto.sccport.vault.BlockVaultStorage;
import io.github.miguelsilvaporto.sccport.vault.TileEntityEnergyVault;
import io.github.miguelsilvaporto.sccport.vault.TileEntityFluidVault;
import io.github.miguelsilvaporto.sccport.vault.TileEntityItemVault;
import io.github.miguelsilvaporto.sccport.vault.VaultStorage;
import io.github.miguelsilvaporto.sccport.wormhole.BlockWormholeGate;
import io.github.miguelsilvaporto.sccport.wormhole.WormholeMod;
import sun.misc.Unsafe;

final class WrenchTestSupport {

    static final int X = 0;
    static final int Y = 64;
    static final int Z = 0;

    private static final Unsafe UNSAFE;
    private static final Field BLOCK_PROVIDER = field(World.class, "provider");

    static {
        try {
            Field unsafe = Unsafe.class.getDeclaredField("theUnsafe");
            unsafe.setAccessible(true);
            UNSAFE = (Unsafe) unsafe.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static Field field(Class<?> type, String name) {
        try {
            Field f = type.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static boolean initialized;
    private static final List<Block> BLOCKS = new ArrayList<Block>();
    private static final Set<Class<?>> COVERED = new LinkedHashSet<Class<?>>();
    private static final Map<String, Object> SAVED_STATICS = new HashMap<String, Object>();
    private static final Map<String, Object[]> SAVED_MAPS = new HashMap<String, Object[]>();
    private static final Map<Object, String> SAVED_DELEGATE_NAMES = new IdentityHashMap<Object, String>();
    private static Object[] savedBlockRegistry;
    private static Object[] savedItemRegistry;
    static Item SAMPLE;
    static Fluid FLUID;
    static Block FACADE_BLOCK;
    static BlockJobAccelerator JOB_ACCELERATOR;
    static final int FACADE_META = 3;
    private static int nextId = 1500;

    private WrenchTestSupport() {}

    static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        try {
            FLUID = new Fluid("wrench_test_fluid");
            if (FluidRegistry.getFluid(FLUID.getName()) == null) {
                FluidRegistry.registerFluid(FLUID);
            } else {
                FLUID = FluidRegistry.getFluid(FLUID.getName());
            }
        } catch (Throwable ignored) {
            FLUID = new Fluid("wrench_test_fluid");
        }

        snapshotRegistries();
        saveStatics();

        BlockCable cable = new BlockCable();
        BlockCableCovered cableCovered = new BlockCableCovered();
        BlockSecurityTerminal securityTerminal = new BlockSecurityTerminal();
        BlockStorageConnector connector = new BlockStorageConnector();
        BlockStorageTerminal storageTerminal = new BlockStorageTerminal();
        BlockCalculatorController controller = new BlockCalculatorController();
        add(cable);
        add(cableCovered);
        add(securityTerminal);
        add(connector);
        add(storageTerminal);
        add(controller);

        SccPort.cable = cable;
        SccPort.cableCovered = cableCovered;
        SccPort.securityTerminal = securityTerminal;
        SccPort.storageConnector = connector;
        SccPort.storageTerminal = storageTerminal;
        SccPort.calculatorController = controller;

        SccPort.facade = new FacadeItem();
        registerItem(SccPort.facade, "scc_wrench_test:facade", nextFreeId());
        FACADE_BLOCK = new Block(Material.rock) {};
        FACADE_BLOCK.setBlockName("wrench_test_facade");
        registerBlock(FACADE_BLOCK, "scc_wrench_test:facade_block", nextFreeId());

        for (SccTier tier : SccTier.values()) {
            BlockTransferCalculator fullTransfer = new BlockTransferCalculator(tier);
            BlockWallTransferCalculator wallTransfer = new BlockWallTransferCalculator(tier);
            BlockProcessingCalculator fullProc = new BlockProcessingCalculator(tier);
            BlockWallProcessingCalculator wallProc = new BlockWallProcessingCalculator(tier);
            add(fullTransfer);
            add(wallTransfer);
            add(fullProc);
            add(wallProc);
            // A fresh instance avoids colliding with BreakingTestSupport, which registers the
            // static BreakingBlocks instances in its own fixture.
            add(new BlockBreakingCalculator(tier));
            add(new io.github.miguelsilvaporto.sccport.growth.BlockGrowthCalculator(tier));
            add(new BlockCalculationCrafter(tier));
            add(new BlockGreatCrafter(tier, BlockGreatCrafter.BIG_SIZE));
            add(new BlockGreatCrafter(tier, BlockGreatCrafter.HUGE_SIZE));
            add(DistributorBlocks.block(tier));
            SccPort.transferCalculators[tier.ordinal()] = fullTransfer;
            SccPort.processingCalculators[tier.ordinal()] = fullProc;
            if (tier == SccTier.BASIC) {
                SccPort.transferCalculator = fullTransfer;
                SccPort.processingCalculator = fullProc;
            }
        }
        add(new BlockCrafterLattice());
        add(new BlockCrafterSpire());

        for (SccTier tier : Starlight.TIERS) {
            add(DecoBlocks.lamp(tier));
            add(DecoBlocks.glass(tier));
            add(DecoBlocks.path(tier));
            add(DecoBlocks.pathDouble(tier));
        }

        BlockStarForge forge = new BlockStarForge();
        BlockStarForgeFrame frame = new BlockStarForgeFrame();
        BlockFocusPylon pylon = new BlockFocusPylon();
        BlockStarAnvil anvil = new BlockStarAnvil();
        add(forge);
        add(frame);
        add(pylon);
        add(anvil);
        ForgeBlocks.STAR_FORGE = forge;
        ForgeBlocks.STAR_FORGE_FRAME = frame;
        ForgeBlocks.FOCUS_PYLON = pylon;
        ForgeBlocks.STAR_ANVIL = anvil;

        BlockStarlight starlight = new BlockStarlight();
        add(starlight);
        Gear.STARLIGHT = starlight;
        add(new BlockGravityLift());
        add(new BlockStellarCradle());
        add(new BlockGreatCradle(5));
        add(new BlockGreatCradle(7));
        add(new BlockConfinementCoil());
        add(new BlockCradleDeck());
        add(new BlockCradleObelisk());
        add(new BlockMiniSun());
        add(new BlockOrbitLight());

        BlockInterface iface = new BlockInterface();
        BlockRequester requester = new BlockRequester();
        BlockRedstoneEmitter emitter = new BlockRedstoneEmitter();
        BlockWallRedstoneEmitter wallEmitter = new BlockWallRedstoneEmitter();
        BlockToggleBus toggle = new BlockToggleBus();
        BlockItemCollector collector = new BlockItemCollector();
        BlockConstructor constructor = new BlockConstructor();
        BlockDestructor destructor = new BlockDestructor();
        add(iface);
        add(requester);
        add(emitter);
        add(wallEmitter);
        add(toggle);
        add(collector);
        add(constructor);
        add(destructor);
        PartsMod.blockInterface = iface;
        PartsMod.blockRequester = requester;
        PartsMod.blockRedstoneEmitter = emitter;
        PartsMod.blockWallRedstoneEmitter = wallEmitter;
        PartsMod.blockToggleBus = toggle;
        PartsMod.blockItemCollector = collector;
        PartsMod.blockConstructor = constructor;
        PartsMod.blockDestructor = destructor;

        BlockCraftingTerminal craftingTerminal = new BlockCraftingTerminal();
        BlockTerminalPanel wallTerminal = new BlockTerminalPanel(false);
        BlockTerminalPanel wallCraftingTerminal = new BlockTerminalPanel(true);
        BlockNetworkAntenna antenna = new BlockNetworkAntenna();
        BlockWirelessTransmitter transmitter = new BlockWirelessTransmitter();
        BlockWirelessReceiver receiver = new BlockWirelessReceiver();
        BlockMonitor storageMonitor = new BlockMonitor(false);
        BlockMonitor craftingMonitor = new BlockMonitor(true);
        BlockMonitor calculatorMonitor = new BlockMonitor(MonitorKind.CALCULATOR);
        add(craftingTerminal);
        add(wallTerminal);
        add(wallCraftingTerminal);
        add(antenna);
        add(transmitter);
        add(receiver);
        add(storageMonitor);
        add(craftingMonitor);
        add(calculatorMonitor);
        TerminalMod.craftingTerminal = craftingTerminal;
        TerminalMod.wallTerminal = wallTerminal;
        TerminalMod.wallCraftingTerminal = wallCraftingTerminal;
        TerminalMod.networkAntenna = antenna;
        TerminalMod.wirelessTransmitter = transmitter;
        TerminalMod.wirelessReceiver = receiver;
        TerminalMod.storageMonitor = storageMonitor;
        TerminalMod.craftingMonitor = craftingMonitor;
        TerminalMod.calculatorMonitor = calculatorMonitor;

        BlockEnergizingSocket socket = new BlockEnergizingSocket();
        add(socket);
        ToolsItems.ENERGIZING_SOCKET = socket;

        add(new BlockLogicCalculator());
        JOB_ACCELERATOR = new BlockJobAccelerator();
        add(JOB_ACCELERATOR);
        BlockWormholeGate wormholeGate = new BlockWormholeGate();
        add(wormholeGate);
        WormholeMod.wormholeGate = wormholeGate;

        for (BlockVaultStorage vault : VaultStorage.blocks()) {
            add(vault);
        }

        add(Sky.SKY_HARVESTER);
        add(Sky.BIG_SKY_HARVESTER);
        add(Sky.HUGE_SKY_HARVESTER);
        add(Sky.HARVESTER_MAST);
        add(Sky.HARVESTER_MIRROR);
        for (SccTier tier : SccTier.values()) {
            add(Sky.STAR_QUARRIES[tier.ordinal()]);
        }

        add(new BlockMeteorite());
        add(new BlockSkySensor());
        add(new BlockChronoDial());
        add(new BlockObservatory());
        add(new OrbitLightBlock());
        add(new ConstellationPedestalBlock());
        add(new BlockPlanetarium());

        for (Block block : BLOCKS) {
            String existing = registeredName(Block.blockRegistry, block);
            if (existing != null) {
                if (blockItem(block) == null) {
                    registerItem(new ItemBlock(block), existing, Block.getIdFromBlock(block));
                }
                continue;
            }
            int id = nextFreeId();
            String name = "scc_wrench_test:" + block.getUnlocalizedName() + "_" + id;
            Item item = new ItemBlock(block);
            registerBlockItem(block, item, name, id);
        }
        SAMPLE = new Item().setMaxStackSize(64)
            .setHasSubtypes(true)
            .setUnlocalizedName("sample");
        registerItem(SAMPLE, "scc_wrench_test:sample_item", nextFreeId());
    }

    private static void saveStatics() {
        // Restore after the single class that uses this fixture has finished.
        saveStatic("SccPort.cable", () -> SccPort.cable, v -> SccPort.cable = (BlockCable) v);
        saveStatic(
            "SccPort.cableCovered",
            () -> SccPort.cableCovered,
            v -> SccPort.cableCovered = (BlockCableCovered) v);
        saveStatic(
            "SccPort.cableCoveredClear",
            () -> SccPort.cableCoveredClear,
            v -> SccPort.cableCoveredClear = (BlockCableCovered) v);
        saveStatic(
            "SccPort.securityTerminal",
            () -> SccPort.securityTerminal,
            v -> SccPort.securityTerminal = (BlockSecurityTerminal) v);
        saveStatic(
            "SccPort.storageConnector",
            () -> SccPort.storageConnector,
            v -> SccPort.storageConnector = (BlockStorageConnector) v);
        saveStatic(
            "SccPort.storageTerminal",
            () -> SccPort.storageTerminal,
            v -> SccPort.storageTerminal = (BlockStorageTerminal) v);
        saveStatic(
            "SccPort.calculatorController",
            () -> SccPort.calculatorController,
            v -> SccPort.calculatorController = (BlockCalculatorController) v);
        saveStatic("SccPort.facade", () -> SccPort.facade, v -> SccPort.facade = (FacadeItem) v);
        saveStatic(
            "SccPort.transferCalculator",
            () -> SccPort.transferCalculator,
            v -> SccPort.transferCalculator = (BlockTransferCalculator) v);
        saveStatic(
            "SccPort.processingCalculator",
            () -> SccPort.processingCalculator,
            v -> SccPort.processingCalculator = (BlockProcessingCalculator) v);
        for (SccTier tier : SccTier.values()) {
            final int index = tier.ordinal();
            saveStatic(
                "SccPort.transferCalculators[" + index + "]",
                () -> SccPort.transferCalculators[index],
                v -> SccPort.transferCalculators[index] = (BlockTransferCalculator) v);
            saveStatic(
                "SccPort.processingCalculators[" + index + "]",
                () -> SccPort.processingCalculators[index],
                v -> SccPort.processingCalculators[index] = (BlockProcessingCalculator) v);
        }
        saveStatic(
            "PartsMod.blockInterface",
            () -> PartsMod.blockInterface,
            v -> PartsMod.blockInterface = (BlockInterface) v);
        saveStatic(
            "PartsMod.blockRequester",
            () -> PartsMod.blockRequester,
            v -> PartsMod.blockRequester = (BlockRequester) v);
        saveStatic(
            "PartsMod.blockRedstoneEmitter",
            () -> PartsMod.blockRedstoneEmitter,
            v -> PartsMod.blockRedstoneEmitter = (BlockRedstoneEmitter) v);
        saveStatic(
            "PartsMod.blockWallRedstoneEmitter",
            () -> PartsMod.blockWallRedstoneEmitter,
            v -> PartsMod.blockWallRedstoneEmitter = (BlockWallRedstoneEmitter) v);
        saveStatic(
            "PartsMod.blockToggleBus",
            () -> PartsMod.blockToggleBus,
            v -> PartsMod.blockToggleBus = (BlockToggleBus) v);
        saveStatic(
            "PartsMod.blockItemCollector",
            () -> PartsMod.blockItemCollector,
            v -> PartsMod.blockItemCollector = (BlockItemCollector) v);
        saveStatic(
            "PartsMod.blockConstructor",
            () -> PartsMod.blockConstructor,
            v -> PartsMod.blockConstructor = (BlockConstructor) v);
        saveStatic(
            "PartsMod.blockDestructor",
            () -> PartsMod.blockDestructor,
            v -> PartsMod.blockDestructor = (BlockDestructor) v);
        saveMap(BlockTransferCalculator.class, "FAMILY");
        saveMap(BlockWallTransferCalculator.class, "WALL_FAMILY");
        saveMap(BlockProcessingCalculator.class, "FAMILY");
        saveMap(BlockWallProcessingCalculator.class, "WALL_FAMILY");
        saveStatic(
            "TerminalMod.craftingTerminal",
            () -> TerminalMod.craftingTerminal,
            v -> TerminalMod.craftingTerminal = (BlockCraftingTerminal) v);
        saveStatic(
            "TerminalMod.wallTerminal",
            () -> TerminalMod.wallTerminal,
            v -> TerminalMod.wallTerminal = (BlockTerminalPanel) v);
        saveStatic(
            "TerminalMod.wallCraftingTerminal",
            () -> TerminalMod.wallCraftingTerminal,
            v -> TerminalMod.wallCraftingTerminal = (BlockTerminalPanel) v);
        saveStatic(
            "TerminalMod.networkAntenna",
            () -> TerminalMod.networkAntenna,
            v -> TerminalMod.networkAntenna = (BlockNetworkAntenna) v);
        saveStatic(
            "TerminalMod.wirelessTransmitter",
            () -> TerminalMod.wirelessTransmitter,
            v -> TerminalMod.wirelessTransmitter = (BlockWirelessTransmitter) v);
        saveStatic(
            "TerminalMod.wirelessReceiver",
            () -> TerminalMod.wirelessReceiver,
            v -> TerminalMod.wirelessReceiver = (BlockWirelessReceiver) v);
        saveStatic(
            "TerminalMod.storageMonitor",
            () -> TerminalMod.storageMonitor,
            v -> TerminalMod.storageMonitor = (BlockMonitor) v);
        saveStatic(
            "TerminalMod.craftingMonitor",
            () -> TerminalMod.craftingMonitor,
            v -> TerminalMod.craftingMonitor = (BlockMonitor) v);
        saveStatic(
            "TerminalMod.calculatorMonitor",
            () -> TerminalMod.calculatorMonitor,
            v -> TerminalMod.calculatorMonitor = (BlockMonitor) v);
        saveStatic("ForgeBlocks.STAR_FORGE", () -> ForgeBlocks.STAR_FORGE, v -> ForgeBlocks.STAR_FORGE = (Block) v);
        saveStatic(
            "ForgeBlocks.STAR_FORGE_FRAME",
            () -> ForgeBlocks.STAR_FORGE_FRAME,
            v -> ForgeBlocks.STAR_FORGE_FRAME = (Block) v);
        saveStatic("ForgeBlocks.FOCUS_PYLON", () -> ForgeBlocks.FOCUS_PYLON, v -> ForgeBlocks.FOCUS_PYLON = (Block) v);
        saveStatic("ForgeBlocks.STAR_ANVIL", () -> ForgeBlocks.STAR_ANVIL, v -> ForgeBlocks.STAR_ANVIL = (Block) v);
        saveStatic("Gear.STARLIGHT", () -> Gear.STARLIGHT, v -> Gear.STARLIGHT = (Block) v);
        saveStatic(
            "WormholeMod.wormholeGate",
            () -> WormholeMod.wormholeGate,
            v -> WormholeMod.wormholeGate = (BlockWormholeGate) v);
        saveStatic(
            "ToolsItems.ENERGIZING_SOCKET",
            () -> ToolsItems.ENERGIZING_SOCKET,
            v -> ToolsItems.ENERGIZING_SOCKET = (Block) v);
    }

    private interface Getter {

        Object get();
    }

    private interface Setter {

        void set(Object value);
    }

    private static void saveStatic(String key, Getter getter, Setter setter) {
        SAVED_STATICS.put(key, new Object[] { getter, setter, getter.get() });
    }

    @SuppressWarnings("unchecked")
    private static Object[] snapshotRegistry(RegistryNamespaced registry) {
        try {
            Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
            objectsField.setAccessible(true);
            Map<String, Object> objects = (Map<String, Object>) objectsField.get(registry);
            Map<String, Object> savedObjects = new HashMap<String, Object>(objects);
            Field idMapField = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
            idMapField.setAccessible(true);
            ObjectIntIdentityMap idMap = (ObjectIntIdentityMap) idMapField.get(registry);
            Field idsField = ObjectIntIdentityMap.class.getDeclaredField("field_148749_a");
            idsField.setAccessible(true);
            IdentityHashMap<Object, Integer> savedIds = new IdentityHashMap<Object, Integer>(
                (IdentityHashMap<Object, Integer>) idsField.get(idMap));
            Field listField = ObjectIntIdentityMap.class.getDeclaredField("field_148748_b");
            listField.setAccessible(true);
            List<Object> savedList = new ArrayList<Object>((List<Object>) listField.get(idMap));
            return new Object[] { objects, savedObjects, idMap, idsField, savedIds, listField, savedList };
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("could not snapshot registry", e);
        }
    }

    @SuppressWarnings("unchecked")
    private static void restoreRegistry(Object[] snapshot) {
        if (snapshot == null) {
            return;
        }
        try {
            Map<String, Object> objects = (Map<String, Object>) snapshot[0];
            Map<String, Object> savedObjects = (Map<String, Object>) snapshot[1];
            objects.clear();
            objects.putAll(savedObjects);
            ObjectIntIdentityMap idMap = (ObjectIntIdentityMap) snapshot[2];
            Field idsField = (Field) snapshot[3];
            IdentityHashMap<Object, Integer> savedIds = (IdentityHashMap<Object, Integer>) snapshot[4];
            IdentityHashMap<Object, Integer> ids = (IdentityHashMap<Object, Integer>) idsField.get(idMap);
            ids.clear();
            ids.putAll(savedIds);
            Field listField = (Field) snapshot[5];
            List<Object> savedList = (List<Object>) snapshot[6];
            List<Object> list = (List<Object>) listField.get(idMap);
            list.clear();
            list.addAll(savedList);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("could not restore registry", e);
        }
    }

    private static void snapshotRegistries() {
        savedBlockRegistry = snapshotRegistry(Block.blockRegistry);
        savedItemRegistry = snapshotRegistry(Item.itemRegistry);
    }

    private static void restoreRegistries() {
        restoreRegistry(savedBlockRegistry);
        restoreRegistry(savedItemRegistry);
        for (Map.Entry<Object, String> entry : SAVED_DELEGATE_NAMES.entrySet()) {
            Object object = entry.getKey();
            try {
                Class<?> type = object instanceof Block ? Block.class : Item.class;
                Field delegateField = type.getField("delegate");
                RegistryDelegate.Delegate<?> delegate = (RegistryDelegate.Delegate<?>) delegateField.get(object);
                Field nameField = RegistryDelegate.Delegate.class.getDeclaredField("name");
                nameField.setAccessible(true);
                nameField.set(delegate, entry.getValue());
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException("could not restore delegate name", e);
            }
        }
    }

    private static void saveMap(Class<?> owner, String name) {
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<Object, Object> map = (Map<Object, Object>) field.get(null);
            SAVED_MAPS.put(owner.getName() + "." + name, new Object[] { map, new LinkedHashMap<Object, Object>(map) });
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("could not snapshot " + owner.getName() + "." + name, e);
        }
    }

    @SuppressWarnings("unchecked")
    static void restoreStatics() {
        for (Object entry : SAVED_STATICS.values()) {
            Object[] parts = (Object[]) entry;
            ((Setter) parts[1]).set(parts[2]);
        }
        for (Object[] saved : SAVED_MAPS.values()) {
            Map<Object, Object> map = (Map<Object, Object>) saved[0];
            Map<Object, Object> snapshot = (Map<Object, Object>) saved[1];
            map.clear();
            map.putAll(snapshot);
        }
        restoreRegistries();
        initialized = false;
        BLOCKS.clear();
        COVERED.clear();
        SAVED_STATICS.clear();
        SAVED_MAPS.clear();
        SAVED_DELEGATE_NAMES.clear();
    }

    private static Block add(Block block) {
        BLOCKS.add(block);
        COVERED.add(block.getClass());
        return block;
    }

    static List<Block> allBlocks() {
        return Collections.unmodifiableList(BLOCKS);
    }

    static ItemStack sampleStack(int size) {
        return new ItemStack(SAMPLE, size, 0);
    }

    /** Headless fluid-stack factory for vault placement, without starting Forge's FluidRegistry. */
    static FluidStackFactory fluidStackFactory() {
        return new FluidStackFactory() {

            @Override
            public net.minecraftforge.fluids.FluidStack create(FluidKey fluid, int amount) {
                return fluidStack(amount);
            }

            @Override
            public net.minecraftforge.fluids.FluidStack load(NBTTagCompound row) {
                return row == null || !row.hasKey("Amount") ? null : fluidStack(row.getInteger("Amount"));
            }
        };
    }

    private static int nextFreeId() {
        while (true) {
            int id = nextId++;
            if (Block.blockRegistry.getObjectById(id) == null && Item.itemRegistry.getObjectById(id) == null) {
                return id;
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static String registeredName(RegistryNamespaced registry, Object object) {
        try {
            Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
            objectsField.setAccessible(true);
            Map<String, Object> objects = (Map<String, Object>) objectsField.get(registry);
            for (Map.Entry<String, Object> entry : objects.entrySet()) {
                if (entry.getValue() == object) {
                    return entry.getKey();
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("could not inspect registry", e);
        }
        return null;
    }

    private static Item blockItem(Block block) {
        try {
            return Item.getItemFromBlock(block);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void putRegistry(RegistryNamespaced registry, String name, int id, Object object) {
        try {
            Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
            objectsField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<String, Object> objects = (Map<String, Object>) objectsField.get(registry);
            objects.put(name, object);
            Field idMapField = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
            idMapField.setAccessible(true);
            ObjectIntIdentityMap idMap = (ObjectIntIdentityMap) idMapField.get(registry);
            idMap.func_148746_a(object, id);
            try {
                Field inverseField = RegistryNamespaced.class.getDeclaredField("field_148758_b");
                inverseField.setAccessible(true);
                @SuppressWarnings("unchecked")
                Map<Object, String> inverse = (Map<Object, String>) inverseField.get(registry);
                inverse.put(object, name);
            } catch (NoSuchFieldException ignored) {
                // Older mappings only need the integer map.
            }
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("could not register " + name, e);
        }
    }

    private static void setDelegateName(Class<?> type, Object object, String name) {
        try {
            Field delegateField = type.getField("delegate");
            RegistryDelegate.Delegate<?> delegate = (RegistryDelegate.Delegate<?>) delegateField.get(object);
            Field nameField = RegistryDelegate.Delegate.class.getDeclaredField("name");
            nameField.setAccessible(true);
            if (!SAVED_DELEGATE_NAMES.containsKey(object)) {
                SAVED_DELEGATE_NAMES.put(object, (String) nameField.get(delegate));
            }
            nameField.set(delegate, name);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("could not name " + name, e);
        }
    }

    private static void registerBlock(Block block, String name, int id) {
        putRegistry(Block.blockRegistry, name, id, block);
        setDelegateName(Block.class, block, name);
    }

    private static void registerItem(Item item, String name, int id) {
        putRegistry(Item.itemRegistry, name, id, item);
        setDelegateName(Item.class, item, name);
    }

    private static void registerBlockItem(Block block, Item item, String name, int id) {
        registerBlock(block, name, id);
        registerItem(item, name, id);
    }

    static int defaultMeta(Block block) {
        if (block instanceof BlockCable) {
            return block instanceof BlockToggleBus ? BlockToggleBus.metaFor(false) : BlockCable.META_CABLE;
        }
        if (block instanceof BlockInterface || block instanceof BlockRequester
            || block instanceof BlockStorageTerminal
            || block instanceof BlockBreakingCalculator) {
            return ForgeDirection.NORTH.ordinal();
        }
        if (block instanceof BlockStarQuarry) {
            return 0;
        }
        if (block instanceof BlockStarAnvil) {
            return 0;
        }
        return 0;
    }

    static final class Scenario {

        final WorldTest world;
        final TestPlayer player;
        final Block block;
        final int meta;
        final TileEntity tile;

        Scenario(WorldTest world, TestPlayer player, Block block, int meta, TileEntity tile) {
            this.world = world;
            this.player = player;
            this.block = block;
            this.meta = meta;
            this.tile = tile;
        }
    }

    static Scenario scenario(Block block) {
        int meta = defaultMeta(block);
        WorldTest world = WorldTest.create();
        TestPlayer player = TestPlayer.create(world);
        TileEntity tile = null;
        if (block instanceof net.minecraft.block.ITileEntityProvider) {
            tile = ((net.minecraft.block.ITileEntityProvider) block).createNewTileEntity(world, meta);
        }
        world.putBlock(X, Y, Z, block, meta, tile);
        if (tile != null) {
            fillTile(block, world, tile, meta);
            world.putTile(X, Y, Z, tile);
        }
        return new Scenario(world, player, block, world.getBlockMetadata(X, Y, Z), tile);
    }

    private static void fillTile(Block block, WorldTest world, TileEntity tile, int meta) {
        if (tile instanceof TileEntityCable && !(tile instanceof TileEntityToggleBus)) {
            TileEntityCable cable = (TileEntityCable) tile;
            cable.setHasCable(true);
            ConnectorState part = new ConnectorState();
            part.setFlow(ConnectorState.Flow.IMPORT);
            part.setPriority(123);
            part.filter()
                .set(0, "i:" + itemName(SAMPLE));
            cable.addPart(ForgeDirection.NORTH.ordinal(), part);
            TerminalPanelState crafting = new TerminalPanelState(true);
            crafting.gridState()
                .setStack(0, sampleStack(3));
            cable.addPanel(1, crafting);
            cable.addPanel(3, new TerminalPanelState(TerminalPanelState.KIND_STORAGE_MONITOR));
            cable.addPanel(4, new TerminalPanelState(TerminalPanelState.KIND_CRAFTING_MONITOR));
            cable.addPanel(5, new TerminalPanelState(TerminalPanelState.KIND_CALCULATOR_MONITOR));
            return;
        }
        if (tile instanceof TileEntityStorageConnector) {
            ConnectorState state = ((TileEntityStorageConnector) tile).state();
            state.setFlow(ConnectorState.Flow.EXPORT);
            state.setPriority(77);
            state.filter()
                .set(0, "i:" + itemName(SAMPLE));
            return;
        }
        if (tile instanceof TileEntityInterface) {
            TileEntityInterface iface = (TileEntityInterface) tile;
            iface.setFilterEntry(0, "i:" + itemName(SAMPLE));
            iface.setAmount(0, 42);
            iface.addToBuffer(0, sampleStack(7));
            iface.returns()
                .add(sampleStack(2));
            return;
        }
        if (tile instanceof TileEntityDestructor) {
            TileEntityDestructor destructor = (TileEntityDestructor) tile;
            destructor.setEvery(4);
            destructor.setFilterEntry(0, "i:" + itemName(SAMPLE));
            destructor.setToolInternal(sampleStack(1));
            return;
        }
        if (tile instanceof TileEntityConstructor) {
            ((TileEntityConstructor) tile).setEvery(5);
            ((TileEntityConstructor) tile).setFilterEntry(0, "i:" + itemName(SAMPLE));
            return;
        }
        if (tile instanceof TileEntityRequester) {
            TileEntityRequester requester = (TileEntityRequester) tile;
            requester.setItem(0, ItemKey.of(sampleStack(1)));
            requester.setAmount(0, 99);
            requester.setInterval(0, 2);
            requester.setBatch(0, 8);
            requester.toggle(0);
            return;
        }
        if (tile instanceof TileEntityRedstoneEmitter) {
            TileEntityRedstoneEmitter emitter = (TileEntityRedstoneEmitter) tile;
            emitter.setItem(ItemKey.of(sampleStack(1)));
            emitter.setAmount(55);
            emitter.setMode(1);
            return;
        }
        if (tile instanceof TileEntityItemCollector) {
            TileEntityItemCollector collector = (TileEntityItemCollector) tile;
            collector.setRange(4);
            collector.setEvery(6);
            collector.setFilterEntry(0, "i:" + itemName(SAMPLE));
            return;
        }
        if (tile instanceof TileEntityCraftingTerminal) {
            ((TileEntityCraftingTerminal) tile).gridState()
                .setStack(0, sampleStack(4));
            return;
        }
        if (tile instanceof TileEntityTerminalPanel) {
            CraftingGridStateHolder.fill((TileEntityTerminalPanel) tile);
            return;
        }
        if (tile instanceof TileEntityMonitor) {
            TileEntityMonitor monitor = (TileEntityMonitor) tile;
            if (monitor.monitorKind() == MonitorKind.STORAGE) {
                monitor.monitorState()
                    .setWatched(sampleStack(1));
                monitor.monitorState()
                    .setDisplay3d(true);
            } else if (monitor.monitorKind() == MonitorKind.CALCULATOR) {
                monitor.calculatorState()
                    .setReport("test report");
            }
            return;
        }
        if (tile instanceof TileEntityNetworkAntenna) {
            TileEntityNetworkAntenna antenna = (TileEntityNetworkAntenna) tile;
            antenna.rangeState()
                .addRangeUpgrade();
            antenna.rangeState()
                .addRangeUpgrade();
            antenna.rangeState()
                .addInfiniteUpgrade();
            antenna.rangeState()
                .addDimensionalUpgrade();
            return;
        }
        if (tile instanceof TileEntityWirelessTransmitter) {
            TileEntityWirelessTransmitter transmitter = (TileEntityWirelessTransmitter) tile;
            transmitter.addRangeUpgrade();
            transmitter.addRangeUpgrade();
            transmitter.addRangeUpgrade();
            transmitter.addInfiniteUpgrade();
            transmitter.addDimensionalUpgrade();
            return;
        }
        if (tile instanceof TileEntityWirelessReceiver) {
            ((TileEntityWirelessReceiver) tile).link(12, 70, -8, 0);
            return;
        }
        if (tile instanceof io.github.miguelsilvaporto.sccport.growth.TileEntityGrowthCalculator) {
            ((io.github.miguelsilvaporto.sccport.growth.TileEntityGrowthCalculator) tile).content()
                .setInventorySlotContents(0, sampleStack(1));
            return;
        }
        if (tile instanceof TileEntityBreakingCalculator) {
            TileEntityBreakingCalculator breaking = (TileEntityBreakingCalculator) tile;
            breaking.setInventorySlotContents(0, sampleStack(1));
            breaking.setFilterEntry(0, "i:" + itemName(SAMPLE));
            breaking.setRedstone(2);
            breaking.setKeepTool(false);
            return;
        }
        if (tile instanceof TileEntityProcessingCalculator) {
            TileEntityProcessingCalculator processing = (TileEntityProcessingCalculator) tile;
            processing.settings()
                .setBatchMultiplier(7);
            processing.settings()
                .setPriority(5);
            processing.settings()
                .setAutoPull(false);
            return;
        }
        if (tile instanceof TileEntityTransferCalculator) {
            TileEntityTransferCalculator transfer = (TileEntityTransferCalculator) tile;
            transfer.settings()
                .setMode(TransferMode.IMPORT);
            transfer.settings()
                .setImportBlacklist(true);
            transfer.settings()
                .setEnergyMode(true);
            return;
        }
        if (tile instanceof io.github.miguelsilvaporto.sccport.forge.TileEntityStarAnvil) {
            io.github.miguelsilvaporto.sccport.forge.TileEntityStarAnvil anvil = (io.github.miguelsilvaporto.sccport.forge.TileEntityStarAnvil) tile;
            anvil.setInventorySlotContents(0, sampleStack(3));
            anvil.setInventorySlotContents(1, new ItemStack(SAMPLE, 2, 1));
            return;
        }
        if (tile instanceof io.github.miguelsilvaporto.sccport.forge.TileEntityStarForge) {
            io.github.miguelsilvaporto.sccport.forge.TileEntityStarForge forge = (io.github.miguelsilvaporto.sccport.forge.TileEntityStarForge) tile;
            for (int slot = 0; slot < 5; slot++) {
                forge.setInventorySlotContents(slot, new ItemStack(SAMPLE, 1 + slot, slot % 2));
            }
            return;
        }
        if (tile instanceof io.github.miguelsilvaporto.sccport.distributor.TileEntityStellarDistributor) {
            io.github.miguelsilvaporto.sccport.distributor.TileEntityStellarDistributor distributor = (io.github.miguelsilvaporto.sccport.distributor.TileEntityStellarDistributor) tile;
            distributor.setInventorySlotContents(0, sampleStack(2));
            distributor.setInventorySlotContents(1, new ItemStack(SAMPLE, 1, 1));
            return;
        }
        if (tile instanceof TileEntitySkyHarvester) {
            TileEntitySkyHarvester harvester = (TileEntitySkyHarvester) tile;
            for (int slot = 0; slot < Math.min(3, harvester.getSizeInventory()); slot++) {
                harvester.setInventorySlotContents(slot, new ItemStack(SAMPLE, 1 + slot, 0));
            }
            return;
        }
        if (tile instanceof TileEntityStarQuarry) {
            TileEntityStarQuarry quarry = (TileEntityStarQuarry) tile;
            quarry.core()
                .setStack(0, sampleStack(1));
            quarry.core()
                .overflow()
                .add(sampleStack(5));
            return;
        }
        if (tile instanceof TileEntityEnergizingSocket) {
            TileEntityEnergizingSocket socket = (TileEntityEnergizingSocket) tile;
            socket.setInventorySlotContents(0, sampleStack(3));
            socket.setInventorySlotContents(1, new ItemStack(SAMPLE, 1, 1));
            return;
        }
        if (tile instanceof TileEntityItemVault) {
            TileEntityItemVault vault = (TileEntityItemVault) tile;
            vault.insertKey(ItemKey.of(sampleStack(1)), 1234L, false);
            return;
        }
        if (tile instanceof TileEntityFluidVault) {
            TileEntityFluidVault vault = (TileEntityFluidVault) tile;
            FluidStack stack = fluidStack(5000);
            vault.fill(ForgeDirection.UNKNOWN, stack, true);
            return;
        }
        if (tile instanceof TileEntityEnergyVault) {
            ((TileEntityEnergyVault) tile).receiveEnergy(12345, false);
            return;
        }
        if (tile instanceof TileEntityCalculatorController) {
            ((TileEntityCalculatorController) tile).receiveEnergy(4321, false);
            return;
        }
        if (tile instanceof TileEntityGravityLift) {
            ((TileEntityGravityLift) tile).receiveEnergy(ForgeDirection.UP, 1234, false);
            return;
        }
        if (tile instanceof TileEntityLogicCalculator) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("plan", "SCCLOGIC1\nN 1 const 0 0 value=1\n");
            tile.readFromNBT(tag);
            return;
        }
        if (tile instanceof TileEntityGreatCrafter) {
            return;
        }
        if (tile instanceof io.github.miguelsilvaporto.sccport.crafter.TileEntityCalculationCrafter) {
            return;
        }
        if (tile instanceof TileEntityStorageTerminal) {
            return;
        }
        if (tile instanceof TileEntityToggleBus) {
            return;
        }
        if (tile instanceof net.minecraft.inventory.IInventory) {
            net.minecraft.inventory.IInventory inv = (net.minecraft.inventory.IInventory) tile;
            if (inv.getSizeInventory() > 0 && inv.getStackInSlot(0) == null) {
                inv.setInventorySlotContents(0, sampleStack(4));
            }
        }
    }

    private static final class CraftingGridStateHolder {

        static void fill(TileEntityTerminalPanel panel) {
            if (panel.gridState() != null) {
                panel.gridState()
                    .setStack(0, sampleStack(4));
            }
        }
    }

    private static FluidStack fluidStack(int amount) {
        try {
            return new FluidStack(FLUID, amount);
        } catch (Throwable ignored) {
            // Fall back to an unsafe stack when the fluid registry is unavailable in a headless test.
            try {
                FluidStack stack = (FluidStack) UNSAFE.allocateInstance(FluidStack.class);
                UNSAFE.putObject(stack, UNSAFE.objectFieldOffset(FluidStack.class.getDeclaredField("fluid")), FLUID);
                UNSAFE.putInt(stack, UNSAFE.objectFieldOffset(FluidStack.class.getDeclaredField("amount")), amount);
                UNSAFE.putObject(
                    stack,
                    UNSAFE.objectFieldOffset(FluidStack.class.getDeclaredField("fluidDelegate")),
                    new RegistryDelegate<Fluid>() {

                        @Override
                        public Fluid get() {
                            return FLUID;
                        }

                        @Override
                        public String name() {
                            return FLUID.getName();
                        }

                        @Override
                        public Class<Fluid> type() {
                            return Fluid.class;
                        }
                    });
                return stack;
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("cannot make test fluid stack", e);
            }
        }
    }

    static String itemName(Item item) {
        if (item == null) {
            return "";
        }
        Object name = Item.itemRegistry.getNameForObject(item);
        return name != null ? String.valueOf(name) : "unregistered:" + item.getUnlocalizedName();
    }

    static boolean useWrench(Scenario scenario, boolean sneaking, int side, float hitX, float hitY, float hitZ) {
        scenario.player.setSneaking(sneaking);
        ItemWrench wrench = new ItemWrench();
        return wrench
            .onItemUse(new ItemStack(wrench), scenario.player, scenario.world, X, Y, Z, side, hitX, hitY, hitZ);
    }

    static List<ItemStack> breakByHand(Scenario scenario) {
        Block block = scenario.block;
        int meta = scenario.meta;
        List<ItemStack> collected = new ArrayList<ItemStack>();
        Method capture;
        try {
            capture = Block.class.getDeclaredMethod("captureDrops", boolean.class);
            capture.setAccessible(true);
            capture.invoke(block, Boolean.TRUE);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        boolean removed = false;
        try {
            block.onBlockHarvested(scenario.world, X, Y, Z, meta, scenario.player);
            removed = block.removedByPlayer(scenario.world, scenario.player, X, Y, Z, true);
            if (removed) {
                block.harvestBlock(scenario.world, scenario.player, X, Y, Z, meta);
            }
        } catch (RuntimeException e) {
            throw e;
        } finally {
            try {
                @SuppressWarnings("unchecked")
                List<ItemStack> captured = (List<ItemStack>) capture.invoke(block, Boolean.FALSE);
                if (removed && captured != null) {
                    for (ItemStack stack : captured) {
                        addCopy(collected, stack);
                    }
                }
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
        for (Entity entity : scenario.world.spawned) {
            if (entity instanceof EntityItem) {
                addCopy(collected, ((EntityItem) entity).getEntityItem());
            }
        }
        return collected;
    }

    static List<ItemStack> inventoryItems(TestPlayer player) {
        List<ItemStack> result = new ArrayList<ItemStack>();
        for (ItemStack stack : player.inventory.mainInventory) {
            addCopy(result, stack);
        }
        return result;
    }

    static List<ItemStack> received(TestPlayer player) {
        List<ItemStack> result = inventoryItems(player);
        for (ItemStack stack : player.dropped) {
            addCopy(result, stack);
        }
        return result;
    }

    private static void addCopy(List<ItemStack> out, ItemStack stack) {
        if (stack != null && stack.getItem() != null && stack.stackSize > 0) {
            out.add(stack.copy());
        }
    }

    static Map<String, Integer> signature(List<ItemStack> stacks) {
        Map<String, Integer> map = new TreeMap<String, Integer>();
        for (ItemStack stack : stacks) {
            if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
                continue;
            }
            String key = itemName(stack.getItem()) + "@"
                + stack.getItemDamage()
                + (stack.hasTagCompound() ? "#" + stack.getTagCompound()
                    .toString() : "");
            Integer old = map.get(key);
            map.put(key, Integer.valueOf((old == null ? 0 : old.intValue()) + stack.stackSize));
        }
        return map;
    }

    static String describe(Block block) {
        String name = String.valueOf(Block.blockRegistry.getNameForObject(block));
        return block.getClass()
            .getSimpleName() + "("
            + name
            + ")";
    }

    static Set<Class<?>> concreteBlockClasses() {
        Set<Class<?>> result = new LinkedHashSet<Class<?>>();
        try {
            Path root = Paths.get(
                SccPort.class.getProtectionDomain()
                    .getCodeSource()
                    .getLocation()
                    .toURI());
            Path base = root.resolve("io/github/miguelsilvaporto/sccport");
            List<Path> files;
            try (Stream<Path> all = Files.walk(base)) {
                files = all.filter(
                    p -> p.toString()
                        .endsWith(".class"))
                    .collect(Collectors.toList());
            }
            for (Path file : files) {
                String rel = root.relativize(file)
                    .toString()
                    .replace('\\', '/');
                if (rel.contains("$") || !file.getFileName()
                    .toString()
                    .startsWith("Block")) {
                    continue;
                }
                String className = rel.substring(0, rel.length() - 6)
                    .replace('/', '.');
                Class<?> type = Class.forName(className, false, WrenchTestSupport.class.getClassLoader());
                if (Block.class.isAssignableFrom(type) && !java.lang.reflect.Modifier.isAbstract(type.getModifiers())) {
                    result.add(type);
                }
            }
        } catch (IOException | URISyntaxException | ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
        return result;
    }

    static Set<Class<?>> coveredBlockClasses() {
        return COVERED;
    }

    static String messageKey(IChatComponent component) {
        if (component instanceof ChatComponentTranslation) {
            return ((ChatComponentTranslation) component).getKey();
        }
        return component == null ? "" : String.valueOf(component);
    }

    static final class TestPlayer extends EntityPlayer implements ActionBarReceiver {

        List<IChatComponent> messages;
        List<IChatComponent> actionBars;
        List<ItemStack> dropped;
        private boolean sneaking;

        private TestPlayer() {
            super(null, null);
        }

        static TestPlayer create(WorldTest world) {
            try {
                TestPlayer player = (TestPlayer) UNSAFE.allocateInstance(TestPlayer.class);
                player.worldObj = world;
                player.inventory = new InventoryPlayer(player);
                player.capabilities = new PlayerCapabilities();
                player.messages = new ArrayList<IChatComponent>();
                player.actionBars = new ArrayList<IChatComponent>();
                player.dropped = new ArrayList<ItemStack>();
                player.sneaking = false;
                player.posX = X + 0.5D;
                player.posY = Y + 1.0D;
                player.posZ = Z + 0.5D;
                player.entityUniqueID = UUID.randomUUID();
                field(EntityPlayer.class, "field_146106_i")
                    .set(player, new GameProfile(player.entityUniqueID, "tester"));
                return player;
            } catch (InstantiationException e) {
                throw new IllegalStateException(e);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public boolean isEntityAlive() {
            return true;
        }

        @Override
        public boolean isSneaking() {
            return sneaking;
        }

        @Override
        public void setSneaking(boolean value) {
            sneaking = value;
        }

        @Override
        public void addChatMessage(IChatComponent component) {
            messages.add(component);
        }

        @Override
        public void showActionBar(IChatComponent component) {
            actionBars.add(component);
        }

        @Override
        public EntityItem dropPlayerItemWithRandomChoice(ItemStack stack, boolean trace) {
            if (stack != null && stack.getItem() != null && stack.stackSize > 0) {
                dropped.add(stack.copy());
            }
            return null;
        }

        @Override
        public void addStat(net.minecraft.stats.StatBase stat, int amount) {}

        @Override
        public void addExhaustion(float amount) {}

        @Override
        public ChunkCoordinates getPlayerCoordinates() {
            return new ChunkCoordinates(X, Y, Z);
        }

        @Override
        public boolean canCommandSenderUseCommand(int permissionLevel, String command) {
            return false;
        }
    }

    static final class WorldTest extends WorldServer {

        private static final long serialVersionUID = 1L;
        Map<Long, Block> blocks;
        Map<Long, Integer> metadata;
        Map<Long, TileEntity> tiles;
        List<Entity> spawned;
        GameRules rules;
        Block air;

        private WorldTest() {
            super((MinecraftServer) null, (ISaveHandler) null, "", 0, (WorldSettings) null, (Profiler) null);
        }

        static WorldTest create() {
            try {
                WorldTest world = (WorldTest) UNSAFE.allocateInstance(WorldTest.class);
                world.blocks = new HashMap<Long, Block>();
                world.metadata = new HashMap<Long, Integer>();
                world.tiles = new HashMap<Long, TileEntity>();
                world.spawned = new ArrayList<Entity>();
                world.playerEntities = new ArrayList<net.minecraft.entity.player.EntityPlayer>();
                world.loadedEntityList = new ArrayList<Entity>();
                world.rules = new GameRules();
                world.isRemote = false;
                world.rand = new Random(0x5CC0L);
                world.air = new Block(Material.air) {

                    @Override
                    public boolean isAir(net.minecraft.world.IBlockAccess access, int x, int y, int z) {
                        return true;
                    }
                };
                WorldProvider provider = new WorldProvider() {

                    @Override
                    public String getDimensionName() {
                        return "WrenchTest";
                    }
                };
                provider.setDimension(0);
                try {
                    BLOCK_PROVIDER.set(world, provider);
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException(e);
                }
                return world;
            } catch (InstantiationException e) {
                throw new IllegalStateException(e);
            }
        }

        private static long key(int x, int y, int z) {
            return ((long) x & 0x3FFFFFFL) << 38 | ((long) y & 0xFFFL) << 26 | (z & 0x3FFFFFFL);
        }

        void putBlock(int x, int y, int z, Block block, int meta, TileEntity tile) {
            long key = key(x, y, z);
            blocks.put(Long.valueOf(key), block);
            metadata.put(Long.valueOf(key), Integer.valueOf(meta));
            if (tile != null) {
                tile.xCoord = x;
                tile.yCoord = y;
                tile.zCoord = z;
                tile.blockType = block;
                tile.setWorldObj(this);
                tiles.put(Long.valueOf(key), tile);
            } else {
                tiles.remove(Long.valueOf(key));
            }
        }

        void putTile(int x, int y, int z, TileEntity tile) {
            tiles.put(Long.valueOf(key(x, y, z)), tile);
        }

        @Override
        public boolean blockExists(int x, int y, int z) {
            return y >= 0 && y < 256;
        }

        @Override
        public Block getBlock(int x, int y, int z) {
            Block block = blocks.get(Long.valueOf(key(x, y, z)));
            return block == null ? air : block;
        }

        @Override
        public int getBlockMetadata(int x, int y, int z) {
            Integer meta = metadata.get(Long.valueOf(key(x, y, z)));
            return meta == null ? 0 : meta.intValue();
        }

        @Override
        public TileEntity getTileEntity(int x, int y, int z) {
            return tiles.get(Long.valueOf(key(x, y, z)));
        }

        @Override
        public boolean setBlock(int x, int y, int z, Block block, int meta, int flags) {
            long key = key(x, y, z);
            if (block == null || block == air) {
                blocks.remove(Long.valueOf(key));
                metadata.remove(Long.valueOf(key));
                tiles.remove(Long.valueOf(key));
                return true;
            }
            blocks.put(Long.valueOf(key), block);
            metadata.put(Long.valueOf(key), Integer.valueOf(meta));
            return true;
        }

        @Override
        public boolean setBlockToAir(int x, int y, int z) {
            long key = key(x, y, z);
            Block old = blocks.remove(Long.valueOf(key));
            if (old == null || old == air) {
                return false;
            }
            Integer meta = metadata.remove(Long.valueOf(key));
            old.breakBlock(this, x, y, z, old, meta == null ? 0 : meta.intValue());
            tiles.remove(Long.valueOf(key));
            return true;
        }

        @Override
        public boolean setBlockMetadataWithNotify(int x, int y, int z, int meta, int flags) {
            metadata.put(Long.valueOf(key(x, y, z)), Integer.valueOf(meta));
            return true;
        }

        @Override
        public void setTileEntity(int x, int y, int z, TileEntity tile) {
            tile.setWorldObj(this);
            tile.xCoord = x;
            tile.yCoord = y;
            tile.zCoord = z;
            putTile(x, y, z, tile);
        }

        @Override
        public void removeTileEntity(int x, int y, int z) {
            tiles.remove(Long.valueOf(key(x, y, z)));
        }

        @Override
        public boolean spawnEntityInWorld(Entity entity) {
            spawned.add(entity);
            return true;
        }

        @Override
        public void playSoundAtEntity(Entity entity, String name, float volume, float pitch) {}

        @Override
        public void playSoundEffect(double x, double y, double z, String name, float volume, float pitch) {}

        @Override
        public void playAuxSFX(int event, int x, int y, int z, int data) {}

        @Override
        public void playAuxSFXAtEntity(EntityPlayer player, int event, int x, int y, int z, int data) {}

        @Override
        public void markBlockForUpdate(int x, int y, int z) {}

        @Override
        public boolean func_147451_t(int x, int y, int z) {
            return false;
        }

        @Override
        public void markBlockRangeForRenderUpdate(int x1, int y1, int z1, int x2, int y2, int z2) {}

        @Override
        public void markTileEntityChunkModified(int x, int y, int z, TileEntity tile) {}

        @Override
        public void func_147453_f(int x, int y, int z, Block block) {}

        @Override
        public void notifyBlockChange(int x, int y, int z, Block block) {}

        @Override
        public void notifyBlocksOfNeighborChange(int x, int y, int z, Block block) {}

        @Override
        public void notifyBlocksOfNeighborChange(int x, int y, int z, Block block, int side) {}

        @Override
        public GameRules getGameRules() {
            return rules;
        }

        @Override
        public long getTotalWorldTime() {
            return 0L;
        }

        @Override
        public long getWorldTime() {
            return 0L;
        }

        @Override
        public int getHeight() {
            return 256;
        }

        @Override
        public int getActualHeight() {
            return 256;
        }

        @Override
        protected IChunkProvider createChunkProvider() {
            return null;
        }

        @Override
        protected int func_152379_p() {
            return 0;
        }

        @Override
        public Entity getEntityByID(int id) {
            return null;
        }
    }
}
