package io.github.miguelsilvaporto.sccport;

import java.io.File;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Configuration;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartedEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.event.FMLServerStoppedEvent;
import cpw.mods.fml.common.event.FMLServerStoppingEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockCableCovered;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal;
import io.github.miguelsilvaporto.sccport.block.BlockTransferCalculator;
import io.github.miguelsilvaporto.sccport.block.ItemCable;
import io.github.miguelsilvaporto.sccport.block.ItemStorageConnector;
import io.github.miguelsilvaporto.sccport.block.ItemTransferCalculator;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageTerminal;
import io.github.miguelsilvaporto.sccport.block.TileEntityTransferCalculator;
import io.github.miguelsilvaporto.sccport.calculator.CalculatorNetwork;
import io.github.miguelsilvaporto.sccport.calculator.CalculatorServer;
import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfigFile;
import io.github.miguelsilvaporto.sccport.controller.ControllerJoin;
import io.github.miguelsilvaporto.sccport.controller.ControllerNetwork;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.craft.RecipePreparer;
import io.github.miguelsilvaporto.sccport.craft.RecipeProgressMessage;
import io.github.miguelsilvaporto.sccport.craft.RecipeProgressSender;
import io.github.miguelsilvaporto.sccport.diagnostics.DiagnosticsConfig;
import io.github.miguelsilvaporto.sccport.diagnostics.SccCrashCallable;
import io.github.miguelsilvaporto.sccport.diagnostics.SccLog;
import io.github.miguelsilvaporto.sccport.diagnostics.SccReport;
import io.github.miguelsilvaporto.sccport.diagnostics.SccReportHandler;
import io.github.miguelsilvaporto.sccport.diagnostics.SccReportMessage;
import io.github.miguelsilvaporto.sccport.facade.FacadeItem;
import io.github.miguelsilvaporto.sccport.facade.FacadePositions;
import io.github.miguelsilvaporto.sccport.facade.FacadeRecipes;
import io.github.miguelsilvaporto.sccport.forge.ForgeRecipes;
import io.github.miguelsilvaporto.sccport.load.WorkLoad;
import io.github.miguelsilvaporto.sccport.notice.NoticeMessage;
import io.github.miguelsilvaporto.sccport.order.OrderBookNetwork;
import io.github.miguelsilvaporto.sccport.order.OrderBookServer;
import io.github.miguelsilvaporto.sccport.order.OrderNetwork;
import io.github.miguelsilvaporto.sccport.order.OrderServer;
import io.github.miguelsilvaporto.sccport.processing.BlockProcessingCalculator;
import io.github.miguelsilvaporto.sccport.processing.FurnaceConfig;
import io.github.miguelsilvaporto.sccport.processing.ItemProcessingCalculator;
import io.github.miguelsilvaporto.sccport.processing.ProcessingNetwork;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrders;
import io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator;
import io.github.miguelsilvaporto.sccport.proxy.CommonProxy;
import io.github.miguelsilvaporto.sccport.security.BlockSecurityTerminal;
import io.github.miguelsilvaporto.sccport.security.ItemSecurityTerminal;
import io.github.miguelsilvaporto.sccport.security.SecurityNetwork;
import io.github.miguelsilvaporto.sccport.security.SecurityRecipes;
import io.github.miguelsilvaporto.sccport.security.TileEntitySecurityTerminal;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.StorageConfig;
import io.github.miguelsilvaporto.sccport.terminal.CraftingRecipeCache;
import io.github.miguelsilvaporto.sccport.terminal.StockLog;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalClickHandler;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalClickMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalDeltaHandler;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalDeltaMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalLayoutHandler;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalLayoutMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalLayoutSyncHandler;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalLayoutSyncMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalListHandler;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalListMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalReadingHandler;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalReadingMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalResyncHandler;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalResyncMessage;
import io.github.miguelsilvaporto.sccport.tier.SccRecipes;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.TierItems;
import io.github.miguelsilvaporto.sccport.transfer.TransferCalculatorNetwork;
import io.github.miguelsilvaporto.sccport.transfer.TransferOrders;
import io.github.miguelsilvaporto.sccport.vault.VaultContentEvents;
import io.github.miguelsilvaporto.sccport.vault.VaultKind;
import io.github.miguelsilvaporto.sccport.vault.VaultStorage;

/** Unofficial 1.7.10 port of Super Cool Calculator by XxRonaldxX, based on version 1.7.3. */
@Mod(modid = SccPort.MODID, version = Tags.VERSION, name = SccPort.NAME, acceptedMinecraftVersions = "[1.7.10]")
public class SccPort {

    public static final String MODID = "scc_unofficial";
    private static final int LOCATE_ID = 25;
    public static final String NAME = "SCC - Super Cool Calculator (Unofficial Port)";
    public static final Logger LOG = LogManager.getLogger(MODID);

    /** Ids 0 to 6 belong to the connector, see {@link GuiHandler}. */
    public static final int GUI_TERMINAL = 7;
    public static final int GUI_TRANSFER = 8;
    public static final int GUI_STAR_ANVIL = 9;
    public static final int GUI_STAR_FORGE = 10;
    public static final int GUI_PROCESSING = 11;
    public static final int GUI_SECURITY = 14;
    /** Cable-side Security Terminal panels use GUI_SECURITY_BASE + side (15..20). */
    public static final int GUI_SECURITY_BASE = 15;
    public static final int GUI_STELLAR_CRADLE = 21;

    @Mod.Instance(MODID)
    public static SccPort instance;
    public static BlockCable cable;
    public static BlockCableCovered cableCovered;
    public static BlockCableCovered cableCoveredClear;
    public static FacadeItem facade;
    public static BlockSecurityTerminal securityTerminal;
    public static BlockStorageConnector storageConnector;
    public static BlockStorageTerminal storageTerminal;
    public static BlockTransferCalculator transferCalculator;
    public static final BlockTransferCalculator[] transferCalculators = new BlockTransferCalculator[SccTier
        .values().length];
    public static BlockProcessingCalculator processingCalculator;
    public static final BlockProcessingCalculator[] processingCalculators = new BlockProcessingCalculator[SccTier
        .values().length];
    public static BlockCalculatorController calculatorController;
    public static CreativeTabs tabStorage;
    public static SimpleNetworkWrapper network;
    private File configDirectory;
    private static File controllerFile;
    private final RecipeProgressSender recipeProgress = new RecipeProgressSender();

    @SidedProxy(
        clientSide = "io.github.miguelsilvaporto.sccport.proxy.ClientProxy",
        serverSide = "io.github.miguelsilvaporto.sccport.proxy.CommonProxy")
    public static CommonProxy proxy;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        LOG.info("{} {} loaded", NAME, Tags.VERSION);
        configDirectory = event.getModConfigurationDirectory();
        File gameDirectory = configDirectory == null ? new File(".") : configDirectory.getParentFile();
        SccLog.configure(
            new File(gameDirectory == null ? new File(".") : gameDirectory, "logs" + File.separator + "scc"));
        DiagnosticsConfig.load(configDirectory == null ? null : new File(configDirectory, MODID + ".cfg"));
        try {
            FMLCommonHandler.instance()
                .registerCrashCallable(new SccCrashCallable());
        } catch (Throwable ignored) {
            // outside the game the crash report is not registered
        }
        try {
            StorageConfig.load(event.getSuggestedConfigurationFile());
        } catch (Throwable error) {
            LOG.warn("Could not load storage config, using defaults: {}", error.toString());
            StorageConfig.load(null);
        }
        try {
            WorkLoad.load(event.getSuggestedConfigurationFile());
        } catch (Throwable error) {
            LOG.warn("Could not load the time limits, using defaults: {}", error.toString());
            WorkLoad.load(null);
        }
        FurnaceConfig.load(event.getSuggestedConfigurationFile());

        network = NetworkRegistry.INSTANCE.newSimpleChannel(MODID);
        network.registerMessage(TerminalClickHandler.class, TerminalClickMessage.class, 0, Side.SERVER);
        network.registerMessage(TerminalListHandler.class, TerminalListMessage.class, 1, Side.CLIENT);
        network.registerMessage(TerminalDeltaHandler.class, TerminalDeltaMessage.class, 2, Side.CLIENT);
        network.registerMessage(TerminalResyncHandler.class, TerminalResyncMessage.class, 3, Side.SERVER);
        network.registerMessage(TerminalLayoutHandler.class, TerminalLayoutMessage.class, 4, Side.SERVER);
        network.registerMessage(TerminalLayoutSyncHandler.class, TerminalLayoutSyncMessage.class, 5, Side.CLIENT);
        network.registerMessage(TerminalReadingHandler.class, TerminalReadingMessage.class, 11, Side.CLIENT);
        network.registerMessage(NoticeMessage.Handler.class, NoticeMessage.class, 9, Side.CLIENT);
        network.registerMessage(SccReportHandler.class, SccReportMessage.class, 10, Side.CLIENT);
        network.registerMessage(
            io.github.miguelsilvaporto.sccport.terminal.network.TerminalToolHandler.class,
            io.github.miguelsilvaporto.sccport.terminal.network.TerminalToolMessage.class,
            21,
            Side.SERVER);
        network.registerMessage(
            io.github.miguelsilvaporto.sccport.terminal.network.NetCheckReplyHandler.class,
            io.github.miguelsilvaporto.sccport.terminal.network.NetCheckReplyMessage.class,
            22,
            Side.CLIENT);
        network.registerMessage(
            io.github.miguelsilvaporto.sccport.terminal.network.MachineOverviewReplyHandler.class,
            io.github.miguelsilvaporto.sccport.terminal.network.MachineOverviewReplyMessage.class,
            23,
            Side.CLIENT);
        network.registerMessage(
            io.github.miguelsilvaporto.sccport.terminal.network.HoleInfoHandler.class,
            io.github.miguelsilvaporto.sccport.terminal.network.HoleInfoMessage.class,
            24,
            Side.CLIENT);

        network.registerMessage(
            io.github.miguelsilvaporto.sccport.terminal.network.LocateMessage.Handler.class,
            io.github.miguelsilvaporto.sccport.terminal.network.LocateMessage.class,
            LOCATE_ID,
            Side.SERVER);
        network.registerMessage(
            io.github.miguelsilvaporto.sccport.terminal.network.LocateReplyMessage.Handler.class,
            io.github.miguelsilvaporto.sccport.terminal.network.LocateReplyMessage.class,
            LOCATE_ID + 1,
            Side.CLIENT);
        network.registerMessage(
            RecipeProgressMessage.Handler.class,
            RecipeProgressMessage.class,
            RecipeProgressSender.MESSAGE_ID,
            Side.CLIENT);
        FMLCommonHandler.instance()
            .bus()
            .register(recipeProgress);
        FMLCommonHandler.instance()
            .bus()
            .register(new io.github.miguelsilvaporto.sccport.tier.MachineTiers.Ticker());

        tabStorage = new SccTab();

        cable = new BlockCable();
        cableCovered = new BlockCableCovered();
        cableCoveredClear = new BlockCableCovered(false, 1);
        storageConnector = new BlockStorageConnector();
        GameRegistry.registerBlock(cable, ItemCable.class, "cable");
        GameRegistry.registerBlock(cableCovered, null, "cable_covered");
        GameRegistry.registerBlock(cableCoveredClear, null, "cable_covered_clear");
        GameRegistry.registerBlock(storageConnector, ItemStorageConnector.class, "storage_connector");
        GameRegistry.registerTileEntity(TileEntityCable.class, MODID + ":cable");
        GameRegistry.registerTileEntity(TileEntityStorageConnector.class, MODID + ":storage_connector");

        facade = new FacadeItem();
        facade.setCreativeTab(tabStorage);
        GameRegistry.registerItem(facade, "facade");

        securityTerminal = new BlockSecurityTerminal();
        securityTerminal.setCreativeTab(tabStorage);
        GameRegistry.registerBlock(securityTerminal, ItemSecurityTerminal.class, "security_terminal");
        GameRegistry.registerTileEntity(TileEntitySecurityTerminal.class, MODID + ":security_terminal");

        storageTerminal = new BlockStorageTerminal();
        GameRegistry.registerBlock(storageTerminal, "storage_terminal");
        GameRegistry.registerTileEntity(TileEntityStorageTerminal.class, MODID + ":storage_terminal");
        calculatorController = new BlockCalculatorController();
        GameRegistry.registerBlock(calculatorController, "calculator_controller");
        GameRegistry.registerTileEntity(TileEntityCalculatorController.class, MODID + ":calculator_controller");
        for (SccTier tier : SccTier.values()) {
            BlockTransferCalculator block = new BlockTransferCalculator(tier);
            block.setCreativeTab(tabStorage);
            GameRegistry.registerBlock(block, ItemTransferCalculator.class, BlockTransferCalculator.blockName(tier));
            transferCalculators[tier.ordinal()] = block;
            if (tier == SccTier.BASIC) {
                transferCalculator = block;
            }
        }
        GameRegistry.registerTileEntity(TileEntityTransferCalculator.class, MODID + ":transfer_calculator");
        for (SccTier tier : SccTier.values()) {
            BlockProcessingCalculator block = new BlockProcessingCalculator(tier);
            block.setCreativeTab(tabStorage);
            GameRegistry
                .registerBlock(block, ItemProcessingCalculator.class, BlockProcessingCalculator.blockName(tier));
            processingCalculators[tier.ordinal()] = block;
            if (tier == SccTier.BASIC) {
                processingCalculator = block;
            }
        }
        GameRegistry.registerTileEntity(TileEntityProcessingCalculator.class, MODID + ":processing_calculator");
        controllerFile = new File(configDirectory, MODID + "_controller.cfg");
        ControllerConfig.setGlobal(ControllerConfigFile.load(controllerFile));
        saveControllerConfig();
        ControllerNetwork.init();

        cable.setCreativeTab(tabStorage);
        storageConnector.setCreativeTab(tabStorage);
        storageTerminal.setCreativeTab(tabStorage);
        calculatorController.setCreativeTab(tabStorage);

        TierItems.registerAll(tabStorage);
        ControllerJoin.register();
        VaultStorage.register(tabStorage);

        GameRegistry.addRecipe(
            new ItemStack(calculatorController),
            "IRI",
            "RDR",
            "IRI",
            'I',
            Items.iron_ingot,
            'R',
            Blocks.redstone_block,
            'D',
            Items.diamond);
        GameRegistry.addRecipe(
            new ItemStack(storageTerminal),
            "IGI",
            "RDR",
            "III",
            'I',
            Items.iron_ingot,
            'G',
            Blocks.glass_pane,
            'R',
            Items.redstone,
            'D',
            Items.diamond);

        NetworkRegistry.INSTANCE.registerGuiHandler(instance, new GuiHandler());
        ModNetwork.init();
        SecurityNetwork.init();
        io.github.miguelsilvaporto.sccport.tag.TagNetwork.init();
        OrderNetwork.init();
        OrderBookNetwork.init();
        CalculatorNetwork.init();
        TransferCalculatorNetwork.init();
        ProcessingNetwork.init();
        MinecraftForge.EVENT_BUS.register(new NetworkEvents());
        MinecraftForge.EVENT_BUS.register(new VaultContentEvents());
        MinecraftForge.EVENT_BUS.register(new io.github.miguelsilvaporto.sccport.structure.StructureBuilder());
        proxy.preInit();
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        event.registerServerCommand(new CommandNetwork());
    }

    /** Recipes come last: only now the ore dictionary knows what the other mods bring along. */
    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        proxy.postInit();
        Configuration config = new Configuration(new File(configDirectory, MODID + ".cfg"));
        config.load();
        config.setCategoryComment(SccRecipes.CATEGORY, "Every crafting table recipe of this mod can be switched off.");
        SccRecipes.register(
            config,
            Item.getItemFromBlock(cable),
            Item.getItemFromBlock(storageConnector),
            Item.getItemFromBlock(storageTerminal),
            Item.getItemFromBlock(transferCalculator),
            VaultStorage.baseItem(VaultKind.ITEM),
            VaultStorage.baseItem(VaultKind.FLUID),
            VaultStorage.baseItem(VaultKind.ENERGY),
            Item.getItemFromBlock(processingCalculator),
            io.github.miguelsilvaporto.sccport.breaking.BreakingBlocks.item(SccTier.BASIC),
            io.github.miguelsilvaporto.sccport.parts.PartsMod.blockRequester == null ? null
                : Item.getItemFromBlock(io.github.miguelsilvaporto.sccport.parts.PartsMod.blockRequester),
            io.github.miguelsilvaporto.sccport.logic.LogicBlocks.item());
        ForgeRecipes.register(config, Item.getItemFromBlock(cable));
        FacadeRecipes.register(config);
        SecurityRecipes.register(config);
        if (config.hasChanged()) {
            config.save();
        }
    }

    /** Keeps what an operator changed with a command. */
    public static void saveControllerConfig() {
        if (controllerFile != null) {
            ControllerConfigFile.save(controllerFile, ControllerConfig.get());
        }
    }

    private File recipeCacheFile() {
        return configDirectory == null ? new File("scc_unofficial_recipes.cache")
            : new File(configDirectory, "scc_unofficial_recipes.cache");
    }

    @Mod.EventHandler
    public void serverStarted(FMLServerStartedEvent event) {
        VaultStorage.serverStarted(DimensionManager.getWorld(0));
        OrderServer.serverStarted();
        OrderBookServer.serverStarted();
        CalculatorServer.serverStarted();
        WorkLoad.clear();
        StockLog.clear();
        ProcessingOrders.serverStarted();
        RecipePreparer.serverStarted(recipeCacheFile());
        CraftingRecipeCache.vanilla()
            .prepare();
    }

    @Mod.EventHandler
    public void serverStopping(FMLServerStoppingEvent event) {
        OrderServer.serverStopping();
        OrderBookServer.serverStopping();
        CalculatorServer.serverStopping();
        TransferOrders.shutdownShared();
        io.github.miguelsilvaporto.sccport.order.NetworkBuilder.shutdown();
        ProcessingOrders.serverStopping();
        RecipePreparer.serverStopping();
        io.github.miguelsilvaporto.sccport.jobs.JobActivity.clear();
        io.github.miguelsilvaporto.sccport.jobs.JobEndLog.clear();
    }

    @Mod.EventHandler
    public void serverStopped(FMLServerStoppedEvent event) {
        io.github.miguelsilvaporto.sccport.sky.QuarryChunks.clear();
        io.github.miguelsilvaporto.sccport.cradle.SunLights.clear();
        io.github.miguelsilvaporto.sccport.cradle.MiniSunItem.clearCooldowns();
        io.github.miguelsilvaporto.sccport.cradle.CradleTracker.clear();
        VaultStorage.serverStopped();
        WorkLoad.clear();
        StockLog.clear();
        OrderServer.serverStopping();
        OrderBookServer.serverStopping();
        CalculatorServer.serverStopping();
        TransferOrders.shutdownShared();
        io.github.miguelsilvaporto.sccport.order.NetworkBuilder.shutdown();
        ProcessingOrders.serverStopping();
        RecipePreparer.serverStopping();
        io.github.miguelsilvaporto.sccport.jobs.JobActivity.clear();
        io.github.miguelsilvaporto.sccport.jobs.JobEndLog.clear();
        FacadePositions.clear();
        io.github.miguelsilvaporto.sccport.tier.MachineTiers.clear();
        lastTickStart = 0L;
        SccLog.stop();
    }

    private long lastTickStart;

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            long now = System.nanoTime();
            if (lastTickStart != 0L) {
                SccLog.tick(now - lastTickStart);
            }
            lastTickStart = now;
            SccLog.notifyOperators();
            SccReport.tickServer();
            WorkLoad.tick();
            NetworkCache.tickServer();
            RecipePreparer.tickServer();
            recipeProgress.tick();
            OrderServer.tickServer();
            OrderBookServer.tickServer();
            CalculatorServer.tickServer();
            ProcessingOrders.tickServer();
            VaultStorage.tickServer();
        }
    }
}
