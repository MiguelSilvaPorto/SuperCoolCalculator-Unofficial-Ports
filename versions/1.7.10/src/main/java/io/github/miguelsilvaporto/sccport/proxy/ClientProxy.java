package io.github.miguelsilvaporto.sccport.proxy;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal;
import io.github.miguelsilvaporto.sccport.block.BlockTransferCalculator;
import io.github.miguelsilvaporto.sccport.block.CableRendererIds;
import io.github.miguelsilvaporto.sccport.block.PlacementGuess;
import io.github.miguelsilvaporto.sccport.calculator.CalculatorAnswerMessage;
import io.github.miguelsilvaporto.sccport.calculator.client.CalculatorClient;
import io.github.miguelsilvaporto.sccport.calculator.client.CalculatorClientState;
import io.github.miguelsilvaporto.sccport.client.CableRenderer;
import io.github.miguelsilvaporto.sccport.client.ChatNumberClient;
import io.github.miguelsilvaporto.sccport.client.FacadeXray;
import io.github.miguelsilvaporto.sccport.client.PanelItemRenderer;
import io.github.miguelsilvaporto.sccport.client.RecipeProgressHud;
import io.github.miguelsilvaporto.sccport.client.TransferCalculatorRenderer;
import io.github.miguelsilvaporto.sccport.client.gear.GearClient;
import io.github.miguelsilvaporto.sccport.client.gear.GearLook;
import io.github.miguelsilvaporto.sccport.client.nei.NeiRecipeBridge;
import io.github.miguelsilvaporto.sccport.client.sparks.SparkClient;
import io.github.miguelsilvaporto.sccport.client.sparks.UpgradeFxClient;
import io.github.miguelsilvaporto.sccport.client.star.StructureHintHud;
import io.github.miguelsilvaporto.sccport.controller.ControllerSyncMessage;
import io.github.miguelsilvaporto.sccport.controller.GuiCalculatorController;
import io.github.miguelsilvaporto.sccport.controller.client.ControllerSyncClient;
import io.github.miguelsilvaporto.sccport.forge.ContainerStarAnvil;
import io.github.miguelsilvaporto.sccport.forge.ContainerStarForge;
import io.github.miguelsilvaporto.sccport.forge.ForgeRendererIds;
import io.github.miguelsilvaporto.sccport.forge.TileEntityStarAnvil;
import io.github.miguelsilvaporto.sccport.forge.TileEntityStarForge;
import io.github.miguelsilvaporto.sccport.forge.client.ForgeRenderer;
import io.github.miguelsilvaporto.sccport.forge.client.GuiStarAnvil;
import io.github.miguelsilvaporto.sccport.forge.client.GuiStarForge;
import io.github.miguelsilvaporto.sccport.forge.client.StarForgeRenderer;
import io.github.miguelsilvaporto.sccport.order.OrderAvailableMessage;
import io.github.miguelsilvaporto.sccport.order.OrderBookSyncPayload;
import io.github.miguelsilvaporto.sccport.order.OrderCraftableMessage;
import io.github.miguelsilvaporto.sccport.order.OrderIngredientCodec;
import io.github.miguelsilvaporto.sccport.order.OrderIngredientData;
import io.github.miguelsilvaporto.sccport.order.OrderIngredientMessage;
import io.github.miguelsilvaporto.sccport.order.OrderNetwork;
import io.github.miguelsilvaporto.sccport.order.OrderPlanCodec;
import io.github.miguelsilvaporto.sccport.order.OrderPlanData;
import io.github.miguelsilvaporto.sccport.order.OrderPlanMessage;
import io.github.miguelsilvaporto.sccport.order.OrderRecentCodec;
import io.github.miguelsilvaporto.sccport.order.OrderRecentMessage;
import io.github.miguelsilvaporto.sccport.order.OrderRecipeCodec;
import io.github.miguelsilvaporto.sccport.order.OrderRecipeData;
import io.github.miguelsilvaporto.sccport.order.OrderRecipesMessage;
import io.github.miguelsilvaporto.sccport.order.OrderResultCodec;
import io.github.miguelsilvaporto.sccport.order.OrderResultData;
import io.github.miguelsilvaporto.sccport.order.OrderResultMessage;
import io.github.miguelsilvaporto.sccport.order.OrderTreeCodec;
import io.github.miguelsilvaporto.sccport.order.OrderTreeData;
import io.github.miguelsilvaporto.sccport.order.OrderTreeMessage;
import io.github.miguelsilvaporto.sccport.order.OrderWire;
import io.github.miguelsilvaporto.sccport.order.client.AvailableClient;
import io.github.miguelsilvaporto.sccport.order.client.CraftableClient;
import io.github.miguelsilvaporto.sccport.order.client.OrderBookClient;
import io.github.miguelsilvaporto.sccport.order.client.OrderClientState;
import io.github.miguelsilvaporto.sccport.order.client.OrderRecentClient;
import io.github.miguelsilvaporto.sccport.order.client.OrderTreeClientState;
import io.github.miguelsilvaporto.sccport.security.SecurityView;
import io.github.miguelsilvaporto.sccport.security.client.GuiSecurityTerminal;
import io.github.miguelsilvaporto.sccport.settings.client.SettingsTooltipHandler;
import io.github.miguelsilvaporto.sccport.sky.ContainerSkyHarvester;
import io.github.miguelsilvaporto.sccport.sky.ContainerStarQuarry;
import io.github.miguelsilvaporto.sccport.sky.Sky;
import io.github.miguelsilvaporto.sccport.sky.TileEntitySkyHarvester;
import io.github.miguelsilvaporto.sccport.sky.TileEntityStarQuarry;
import io.github.miguelsilvaporto.sccport.sky.client.GuiSkyHarvester;
import io.github.miguelsilvaporto.sccport.sky.client.GuiStarChart;
import io.github.miguelsilvaporto.sccport.sky.client.GuiStarQuarry;
import io.github.miguelsilvaporto.sccport.sky.client.SkyClient;
import io.github.miguelsilvaporto.sccport.sound.client.JobSounds;
import io.github.miguelsilvaporto.sccport.sparks.SparkMessage;
import io.github.miguelsilvaporto.sccport.sparks.UpgradeFxMessage;
import io.github.miguelsilvaporto.sccport.terminal.client.GuiTerminal;
import io.github.miguelsilvaporto.sccport.terminal.client.HoleKey;
import io.github.miguelsilvaporto.sccport.terminal.client.JobDetailsClient;
import io.github.miguelsilvaporto.sccport.terminal.client.JobLocate;
import io.github.miguelsilvaporto.sccport.terminal.client.JobNoticeSettings;
import io.github.miguelsilvaporto.sccport.terminal.client.JobToast;
import io.github.miguelsilvaporto.sccport.terminal.client.MachineOverviewScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.NetCheckScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.NetworkHum;
import io.github.miguelsilvaporto.sccport.terminal.client.SccSoundGate;
import io.github.miguelsilvaporto.sccport.terminal.client.SccWindowEvents;
import io.github.miguelsilvaporto.sccport.terminal.client.TerminalBlockRenderer;
import io.github.miguelsilvaporto.sccport.terminal.client.TerminalScreens;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidListMessage;
import io.github.miguelsilvaporto.sccport.terminal.fluid.client.TerminalFluidClientState;
import io.github.miguelsilvaporto.sccport.terminal.fluid.client.TerminalFluidIcons;
import io.github.miguelsilvaporto.sccport.terminal.network.HoleInfoMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.MachineOverviewReplyMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.NetCheckReplyMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalDeltaMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalLayoutSyncMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalListMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalReadingMessage;

/** Client side GUI factory, block renderer and terminal message bridge. */
@SideOnly(Side.CLIENT)
public class ClientProxy extends CommonProxy {

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id == SccPort.GUI_TERMINAL) {
            return new GuiTerminal(player, x, y, z);
        }
        if (id == SccPort.GUI_STAR_ANVIL && player != null && world != null) {
            TileEntity tile = world.getTileEntity(x, y, z);
            TileEntityStarAnvil anvil = tile instanceof TileEntityStarAnvil ? (TileEntityStarAnvil) tile
                : new TileEntityStarAnvil();
            return new GuiStarAnvil(new ContainerStarAnvil(player.inventory, anvil, world, x, y, z));
        }
        if (id == SccPort.GUI_STAR_FORGE && player != null && world != null) {
            TileEntity tile = world.getTileEntity(x, y, z);
            TileEntityStarForge forge = tile instanceof TileEntityStarForge ? (TileEntityStarForge) tile
                : new TileEntityStarForge();
            return new GuiStarForge(new ContainerStarForge(player.inventory, forge, world, x, y, z));
        }
        if (id == SccPort.GUI_STELLAR_CRADLE && player != null && world != null) {
            TileEntity tile = world.getTileEntity(x, y, z);
            io.github.miguelsilvaporto.sccport.cradle.TileEntityStellarCradle cradle;
            if (tile instanceof io.github.miguelsilvaporto.sccport.cradle.TileEntityStellarCradle) {
                cradle = (io.github.miguelsilvaporto.sccport.cradle.TileEntityStellarCradle) tile;
            } else {
                cradle = new io.github.miguelsilvaporto.sccport.cradle.TileEntityStellarCradle();
                cradle.xCoord = x;
                cradle.yCoord = y;
                cradle.zCoord = z;
            }
            return new io.github.miguelsilvaporto.sccport.cradle.client.GuiStellarCradle(
                new io.github.miguelsilvaporto.sccport.cradle.ContainerStellarCradle(
                    player.inventory,
                    cradle,
                    world,
                    x,
                    y,
                    z));
        }
        if (id == Sky.GUI_SKY_HARVESTER && player != null && world != null) {
            TileEntity tile = world.getTileEntity(x, y, z);
            TileEntitySkyHarvester harvester;
            if (tile instanceof TileEntitySkyHarvester) {
                harvester = (TileEntitySkyHarvester) tile;
            } else {
                harvester = new TileEntitySkyHarvester();
                harvester.xCoord = x;
                harvester.yCoord = y;
                harvester.zCoord = z;
            }
            return new GuiSkyHarvester(new ContainerSkyHarvester(player, harvester));
        }
        if (id == Sky.GUI_STAR_QUARRY && player != null && world != null) {
            TileEntity tile = world.getTileEntity(x, y, z);
            TileEntityStarQuarry quarry;
            if (tile instanceof TileEntityStarQuarry) {
                quarry = (TileEntityStarQuarry) tile;
            } else {
                quarry = new TileEntityStarQuarry();
                quarry.xCoord = x;
                quarry.yCoord = y;
                quarry.zCoord = z;
            }
            return new GuiStarQuarry(new ContainerStarQuarry(player, quarry));
        }
        return null;
    }

    @Override
    public void preInit() {
        super.preInit();
        io.github.miguelsilvaporto.sccport.client.itemmodel.ItemModelClient
            .register(SccPort.facade, "item/facade_frame");
        GearClient.init();
        SkyClient.init();
        TerminalFluidIcons.registerReloadListener();
        int cableId = RenderingRegistry.getNextAvailableRenderId();
        CableRendererIds.cable = cableId;
        CableRendererIds.connector = cableId;
        RenderingRegistry.registerBlockHandler(cableId, new CableRenderer(cableId));
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        io.github.miguelsilvaporto.sccport.client.SccKeyMappings.init();
        FMLCommonHandler.instance()
            .bus()
            .register(new io.github.miguelsilvaporto.sccport.client.SccKeyHandler());

        int renderId = RenderingRegistry.getNextAvailableRenderId();
        BlockStorageTerminal.renderId = renderId;
        RenderingRegistry.registerBlockHandler(new TerminalBlockRenderer(renderId));
        int transferId = RenderingRegistry.getNextAvailableRenderId();
        BlockTransferCalculator.renderId = transferId;
        RenderingRegistry.registerBlockHandler(new TransferCalculatorRenderer(transferId));
        int processingId = RenderingRegistry.getNextAvailableRenderId();
        io.github.miguelsilvaporto.sccport.processing.BlockProcessingCalculator.modelRenderId = processingId;
        RenderingRegistry.registerBlockHandler(
            new io.github.miguelsilvaporto.sccport.client.ProcessingCalculatorRenderer(processingId));
        int wallProcessingId = RenderingRegistry.getNextAvailableRenderId();
        io.github.miguelsilvaporto.sccport.processing.BlockWallProcessingCalculator.renderId = wallProcessingId;
        RenderingRegistry.registerBlockHandler(
            new io.github.miguelsilvaporto.sccport.processing.client.WallProcessingRenderer(wallProcessingId));
        int forgeId = RenderingRegistry.getNextAvailableRenderId();
        ForgeRendererIds.RENDER = forgeId;
        RenderingRegistry.registerBlockHandler(forgeId, new ForgeRenderer(forgeId));
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityStarForge.class, new StarForgeRenderer());
        int cradleId = RenderingRegistry.getNextAvailableRenderId();
        io.github.miguelsilvaporto.sccport.cradle.CradleRendererIds.RENDER = cradleId;
        RenderingRegistry.registerBlockHandler(
            cradleId,
            new io.github.miguelsilvaporto.sccport.cradle.client.CradleBlockRenderer(cradleId));
        ClientRegistry.bindTileEntitySpecialRenderer(
            io.github.miguelsilvaporto.sccport.cradle.TileEntityStellarCradle.class,
            new io.github.miguelsilvaporto.sccport.cradle.client.StellarCradleRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(
            io.github.miguelsilvaporto.sccport.cradle.TileEntityMiniSun.class,
            new io.github.miguelsilvaporto.sccport.cradle.client.MiniSunRenderer());
        if (io.github.miguelsilvaporto.sccport.cradle.Cradle.MINI_SUN_ITEM != null) {
            RenderingRegistry.registerEntityRenderingHandler(
                io.github.miguelsilvaporto.sccport.cradle.MiniSunEntity.class,
                new io.github.miguelsilvaporto.sccport.cradle.client.MiniSunEntityRenderer());
        }
        MinecraftForge.EVENT_BUS.register(SccSoundGate.INSTANCE);
        SccWindowEvents.register();
        ClientRegistry.registerKeyBinding(HoleKey.HOLE);
        CalculatorClient.init();
        MinecraftForge.EVENT_BUS.register(new RecipeProgressHud());
        MinecraftForge.EVENT_BUS.register(new StructureHintHud());
        MinecraftForge.EVENT_BUS.register(new io.github.miguelsilvaporto.sccport.client.MultiblockNumberHud());
        MinecraftForge.EVENT_BUS.register(new SettingsTooltipHandler());
        MinecraftForge.EVENT_BUS.register(FacadeXray.INSTANCE);
        ClientRegistry.registerKeyBinding(JobToast.KEY);
        JobToast jobToast = new JobToast();
        FMLCommonHandler.instance()
            .bus()
            .register(jobToast);
        MinecraftForge.EVENT_BUS.register(jobToast);
        MinecraftForge.EVENT_BUS.register(new JobLocate());
        MinecraftForge.EVENT_BUS.register(new io.github.miguelsilvaporto.sccport.terminal.client.LocateOverlay());
        MinecraftForge.EVENT_BUS.register(new ChatNumberClient());
    }

    @Override
    public void postInit() {
        super.postInit();
        PanelItemRenderer.registerAll();
        NeiRecipeBridge.ensure();
    }

    @Override
    public void handleRecipeProgress(io.github.miguelsilvaporto.sccport.craft.RecipeProgress progress) {
        RecipeProgressHud.STATE.accept(progress);
        CalculatorClientState.acceptProgress(progress);
    }

    @Override
    public void handleCalculatorAnswer(final CalculatorAnswerMessage message) {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                CalculatorClientState.onAnswer(message);
            }
        });
    }

    @Override
    public void handleDiagnosticsReport() {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                io.github.miguelsilvaporto.sccport.diagnostics.SccReport.writeClientFaults();
            }
        });
    }

    @Override
    public void handleJobDetail(final io.github.miguelsilvaporto.sccport.jobs.JobDetailResponseMessage message) {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                JobDetailsClient.receive(message);
            }
        });
    }

    @Override
    public void handleJobToast(final io.github.miguelsilvaporto.sccport.jobs.JobToastMessage message) {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                JobToast.show(message);
            }
        });
    }

    @Override
    public void handleJobNotice(final io.github.miguelsilvaporto.sccport.jobs.JobNoticeMessage message) {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                JobNoticeSettings.show(message);
            }
        });
    }

    @Override
    public void handleSparkMessage(final SparkMessage message) {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                SparkClient.receive(message);
            }
        });
    }

    @Override
    public void handleUpgradeFxMessage(final UpgradeFxMessage message) {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                if (message != null && message.isValid()) {
                    UpgradeFxClient.start(message.x(), message.y(), message.z(), message.fromRgb(), message.toRgb());
                }
            }
        });
    }

    @Override
    public void handleTerminalList(final TerminalListMessage message) {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                GuiTerminal gui = activeTerminal(message.getX(), message.getY(), message.getZ());
                if (gui != null) {
                    gui.handleListMessage(message);
                }
            }
        });
    }

    @Override
    public void handleTerminalReading(final TerminalReadingMessage message) {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                GuiTerminal gui = activeTerminal(message.getX(), message.getY(), message.getZ());
                if (gui != null) {
                    gui.handleReadingMessage(message);
                }
            }
        });
    }

    @Override
    public void handleTerminalDelta(final TerminalDeltaMessage message) {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                GuiTerminal gui = activeTerminal(message.getX(), message.getY(), message.getZ());
                if (gui != null) {
                    gui.handleDeltaMessage(message);
                }
            }
        });
    }

    @Override
    public void handleOrderPlan(final OrderPlanMessage message) {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                try {
                    OrderPlanData plan = OrderPlanCodec.decode(message.getData(), OrderWire.REGISTRY);
                    OrderClientState.onPlan(plan);
                } catch (IllegalArgumentException e) {
                    SccPort.LOG.warn("Ignoring invalid order plan answer", e);
                }
            }
        });
    }

    @Override
    public void handleOrderResult(final OrderResultMessage message) {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                try {
                    OrderResultData result = OrderResultCodec.decode(message.getData(), OrderWire.REGISTRY);
                    OrderClientState.onResult(result);
                } catch (IllegalArgumentException e) {
                    SccPort.LOG.warn("Ignoring invalid order result", e);
                }
            }
        });
    }

    @Override
    public void handleOrderCraftable(final OrderCraftableMessage message) {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                CraftableClient.accept(message);
            }
        });
    }

    @Override
    public void handleOrderAvailable(final OrderAvailableMessage message) {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                AvailableClient.Accepted accepted = AvailableClient.accept(message);
                if (accepted.needsResync()) {
                    OrderNetwork.sendToServer(
                        new io.github.miguelsilvaporto.sccport.order.OrderAvailableRequestMessage(
                            accepted.getX(),
                            accepted.getY(),
                            accepted.getZ()),
                        Minecraft.getMinecraft().thePlayer);
                }
            }
        });
    }

    @Override
    public void handleOrderRecent(final OrderRecentMessage message) {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                try {
                    OrderRecentClient.receive(OrderRecentCodec.decode(message.getData(), OrderWire.REGISTRY));
                } catch (IllegalArgumentException e) {
                    SccPort.LOG.warn("Ignoring invalid recent orders", e);
                }
            }
        });
    }

    @Override
    public void handleOrderTree(final OrderTreeMessage message) {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                try {
                    OrderTreeData data = OrderTreeCodec.decode(message.getData(), OrderWire.REGISTRY);
                    OrderTreeClientState.onTree(data);
                } catch (IllegalArgumentException e) {
                    SccPort.LOG.warn("Ignoring invalid craft tree answer", e);
                }
            }
        });
    }

    @Override
    public void handleOrderRecipes(final OrderRecipesMessage message) {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                try {
                    OrderRecipeData data = OrderRecipeCodec.decode(message.getData(), OrderWire.REGISTRY);
                    OrderTreeClientState.onRecipePage(data);
                } catch (IllegalArgumentException e) {
                    SccPort.LOG.warn("Ignoring invalid recipe page answer", e);
                }
            }
        });
    }

    @Override
    public void handleControllerSync(final ControllerSyncMessage message) {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                ControllerSyncClient.handle(message);
            }
        });
    }

    @Override
    public void handleOrderBookSync(final OrderBookSyncPayload message) {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                try {
                    OrderBookClient.receive(message);
                } catch (RuntimeException e) {
                    SccPort.LOG.warn("Ignoring invalid order book update", e);
                }
            }
        });
    }

    @Override
    public void handleOrderIngredient(final OrderIngredientMessage message) {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                try {
                    OrderIngredientData data = OrderIngredientCodec.decode(message.getData(), OrderWire.REGISTRY);
                    OrderTreeClientState.onIngredientOptions(data);
                } catch (IllegalArgumentException e) {
                    SccPort.LOG.warn("Ignoring invalid ingredient option answer", e);
                }
            }
        });
    }

    @Override
    public void handleTerminalLayout(final TerminalLayoutSyncMessage message) {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                GuiTerminal gui = activeTerminal(message.getX(), message.getY(), message.getZ());
                if (gui != null) {
                    gui.handleLayoutMessage(message);
                }
            }
        });
    }

    @Override
    public void handleMachineTiers(final io.github.miguelsilvaporto.sccport.tier.MachineTierInfo message) {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                if (Minecraft
                    .getMinecraft().currentScreen instanceof io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen) {
                    ((io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen<?>) Minecraft
                        .getMinecraft().currentScreen).tierTab()
                            .receive(message);
                }
            }
        });
    }

    @Override
    public void handleNetCheck(final NetCheckReplyMessage message) {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                NetCheckScreen.receive(message);
            }
        });
    }

    @Override
    public void handleLocate(final io.github.miguelsilvaporto.sccport.terminal.network.LocateReplyMessage message) {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                io.github.miguelsilvaporto.sccport.terminal.client.LocateOverlay.receive(message);
            }
        });
    }

    @Override
    public void handleMachineOverview(final MachineOverviewReplyMessage message) {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                MachineOverviewScreen.receive(message);
            }
        });
    }

    @Override
    public void handleHoleInfo(final HoleInfoMessage message) {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                Minecraft mc = Minecraft.getMinecraft();
                if (mc != null && mc.currentScreen instanceof GuiTerminal) {
                    ((GuiTerminal) mc.currentScreen).handleHoleInfo(message);
                }
            }
        });
    }

    @Override
    public void handleSecurityView(final SecurityView view) {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                GuiSecurityTerminal.receive(view);
            }
        });
    }

    @Override
    public void handleTagView(final io.github.miguelsilvaporto.sccport.tag.TagViewMessage message) {
        onClientThread(new Runnable() {

            @Override
            public void run() {
                if (message != null) {
                    io.github.miguelsilvaporto.sccport.tag.client.TagClientState
                        .put(message.x(), message.y(), message.z(), message.tags());
                }
                io.github.miguelsilvaporto.sccport.tag.client.GuiTagEditor.receive(message);
            }
        });
    }

    @Override
    public void handleNotice(String json) {
        if (json == null || json.isEmpty()) {
            return;
        }
        IChatComponent component;
        try {
            component = IChatComponent.Serializer.func_150699_a(json);
        } catch (RuntimeException ignored) {
            return;
        }
        showActionBar(component);
    }

    @Override
    public void showActionBar(final IChatComponent component) {
        if (component == null) {
            return;
        }
        onClientThread(new Runnable() {

            @Override
            public void run() {
                Minecraft minecraft = Minecraft.getMinecraft();
                if (minecraft != null && minecraft.ingameGUI != null) {
                    minecraft.ingameGUI.func_110326_a(component.getFormattedText(), false);
                }
            }
        });
    }

    private static void onClientThread(Runnable action) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            action.run();
            return;
        }
        mc.func_152344_a(action);
    }

    @Override
    public void handleTerminalFluidList(TerminalFluidListMessage message) {
        TerminalFluidClientState.accept(message);
    }

    @Override
    public void openController(World world, int x, int y, int z) {
        Minecraft.getMinecraft()
            .displayGuiScreen(new GuiCalculatorController(world, x, y, z));
    }

    @Override
    public void openStarChart() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft != null) {
            minecraft.displayGuiScreen(new GuiStarChart());
        }
    }

    @Override
    public void openSurvey(net.minecraft.item.ItemStack stack) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft != null && io.github.miguelsilvaporto.sccport.sky.QuarrySurveyItem.survey(stack) != null) {
            minecraft.displayGuiScreen(new io.github.miguelsilvaporto.sccport.sky.client.QuarrySurveyScreen(stack));
        }
    }

    @SubscribeEvent
    public void onClientDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        CraftableClient.clear();
        AvailableClient.clear();
        TerminalScreens.clear();
        OrderBookClient.reset();
        OrderRecentClient.clear();
        OrderTreeClientState.clear();
        RecipeProgressHud.STATE.clear();
        CalculatorClientState.clear();
        UpgradeFxClient.clear();
        NetworkHum.clear();
        GearLook.stopAll();
        JobSounds.reset();
        FacadeXray.clear();
        io.github.miguelsilvaporto.sccport.diagnostics.SccLog.flush(500L);
        JobToast.reset();
        JobLocate.clear();
        io.github.miguelsilvaporto.sccport.terminal.client.LocateOverlay.clear();
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            Minecraft minecraft = Minecraft.getMinecraft();
            PlacementGuess.tick(minecraft.theWorld, System.currentTimeMillis());
            NetworkHum.tick(minecraft);
            UpgradeFxClient.tick();
            FacadeXray.tick(minecraft);
        }
    }

    private static GuiTerminal activeTerminal(int x, int y, int z) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null) {
            return null;
        }
        if (mc.currentScreen instanceof GuiTerminal) {
            GuiTerminal gui = (GuiTerminal) mc.currentScreen;
            if (gui.matchesTerminal(x, y, z)) {
                return gui;
            }
        }
        TerminalScreens.Tracked tracked = TerminalScreens.behind(x, y, z);
        return tracked instanceof GuiTerminal ? (GuiTerminal) tracked : null;
    }
}
