/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Registration of the network parts (Interface, Requester, emitters, tools, machines),
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), network/SccRegistry.java.
 * Kept in its own @Mod (modid scc_parts) like the terminal additions so SccPort's reserved
 * registration file stays untouched.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStoppedEvent;
import cpw.mods.fml.common.event.FMLServerStoppingEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.registry.GameRegistry;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.Tags;

@Mod(
    modid = PartsMod.MODID,
    name = "SCC - Super Cool Calculator (Unofficial Port)",
    version = Tags.VERSION,
    dependencies = "after:scc_unofficial")
public class PartsMod {

    public static final String MODID = "scc_parts";

    public static final int GUI_INTERFACE = 0;
    public static final int GUI_REQUESTER = 1;
    public static final int GUI_EMITTER = 2;
    public static final int GUI_COLLECTOR = 3;
    public static final int GUI_CONSTRUCTOR = 4;
    public static final int GUI_DESTRUCTOR = 5;

    @Mod.Instance(MODID)
    public static PartsMod instance;

    @SidedProxy(
        clientSide = "io.github.miguelsilvaporto.sccport.parts.client.PartsClientProxy",
        serverSide = "io.github.miguelsilvaporto.sccport.parts.PartsCommonProxy")
    public static PartsCommonProxy proxy;

    public static BlockInterface blockInterface;
    public static BlockRequester blockRequester;
    public static BlockRedstoneEmitter blockRedstoneEmitter;
    public static BlockWallRedstoneEmitter blockWallRedstoneEmitter;
    public static BlockToggleBus blockToggleBus;
    public static BlockItemCollector blockItemCollector;
    public static BlockConstructor blockConstructor;
    public static BlockDestructor blockDestructor;
    public static Item itemWrench;
    public static Item itemNetworkTool;
    public static Item itemSettingsCard;

    private static CreativeTabs tab() {
        return SccPort.tabStorage != null ? SccPort.tabStorage : CreativeTabs.tabMisc;
    }

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        blockInterface = new BlockInterface();
        blockInterface.setCreativeTab(tab());
        GameRegistry.registerBlock(blockInterface, ItemInterfaceBlock.class, "interface");
        GameRegistry.registerTileEntity(TileEntityInterface.class, MODID + ":interface");

        blockRequester = new BlockRequester();
        blockRequester.setCreativeTab(tab());
        GameRegistry.registerBlock(blockRequester, ItemRequesterBlock.class, "requester");
        GameRegistry.registerTileEntity(TileEntityRequester.class, MODID + ":requester");

        blockRedstoneEmitter = new BlockRedstoneEmitter();
        blockRedstoneEmitter.setCreativeTab(tab());
        GameRegistry.registerBlock(blockRedstoneEmitter, ItemEmitterBlock.class, "redstone_emitter");
        blockWallRedstoneEmitter = new BlockWallRedstoneEmitter();
        blockWallRedstoneEmitter.setCreativeTab(tab());
        GameRegistry.registerBlock(blockWallRedstoneEmitter, ItemWallEmitterBlock.class, "wall_redstone_emitter");
        GameRegistry.registerTileEntity(TileEntityRedstoneEmitter.class, MODID + ":emitter");

        blockToggleBus = new BlockToggleBus();
        blockToggleBus.setCreativeTab(tab());
        GameRegistry.registerBlock(blockToggleBus, ItemToggleBusBlock.class, "toggle_bus");
        GameRegistry.registerTileEntity(TileEntityToggleBus.class, MODID + ":toggle_bus");

        blockItemCollector = new BlockItemCollector();
        blockItemCollector.setCreativeTab(tab());
        GameRegistry.registerBlock(blockItemCollector, ItemItemCollectorBlock.class, "item_collector");
        GameRegistry.registerTileEntity(TileEntityItemCollector.class, MODID + ":item_collector");

        blockConstructor = new BlockConstructor();
        blockConstructor.setCreativeTab(tab());
        GameRegistry.registerBlock(blockConstructor, ItemConstructorBlock.class, "constructor");
        GameRegistry.registerTileEntity(TileEntityConstructor.class, MODID + ":constructor");

        blockDestructor = new BlockDestructor();
        blockDestructor.setCreativeTab(tab());
        GameRegistry.registerBlock(blockDestructor, ItemDestructorBlock.class, "destructor");
        GameRegistry.registerTileEntity(TileEntityDestructor.class, MODID + ":destructor");

        itemWrench = new ItemWrench().setCreativeTab(tab());
        GameRegistry.registerItem(itemWrench, "wrench");
        itemNetworkTool = new ItemNetworkTool().setCreativeTab(tab());
        GameRegistry.registerItem(itemNetworkTool, "network_tool");
        itemSettingsCard = new ItemSettingsCard().setCreativeTab(tab());
        GameRegistry.registerItem(itemSettingsCard, "settings_card");

        PartsRecipes.register();
        PartsNetwork.init();
        NetworkRegistry.INSTANCE.registerGuiHandler(instance, new PartsGuiHandler());
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        proxy.preInit();
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            RequesterOrders.tickServer();
        }
    }

    @Mod.EventHandler
    public void serverStopping(FMLServerStoppingEvent event) {
        RequesterOrders.shutdown();
    }

    @Mod.EventHandler
    public void serverStopped(FMLServerStoppedEvent event) {
        RequesterOrders.shutdown();
    }
}
