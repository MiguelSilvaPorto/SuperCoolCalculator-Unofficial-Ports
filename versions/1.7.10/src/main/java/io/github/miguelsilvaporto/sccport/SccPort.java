package io.github.miguelsilvaporto.sccport;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Configuration;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.registry.GameRegistry;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.ItemCable;
import io.github.miguelsilvaporto.sccport.block.ItemStorageConnector;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;
import io.github.miguelsilvaporto.sccport.tier.SccRecipes;
import io.github.miguelsilvaporto.sccport.tier.TierItems;

/** Unofficial 1.7.10 port of Super Cool Calculator by XxRonaldxX, based on version 1.7.3. */
@Mod(modid = SccPort.MODID, version = Tags.VERSION, name = SccPort.NAME, acceptedMinecraftVersions = "[1.7.10]")
public class SccPort {

    public static final String MODID = "scc_unofficial";
    public static final String NAME = "Super Cool Calculator (Unofficial Port)";
    public static final Logger LOG = LogManager.getLogger(MODID);

    public static SccPort instance;
    public static BlockCable cable;
    public static BlockStorageConnector storageConnector;
    public static CreativeTabs tabStorage;

    @SidedProxy(
        clientSide = "io.github.miguelsilvaporto.sccport.ClientProxy",
        serverSide = "io.github.miguelsilvaporto.sccport.CommonProxy")
    public static CommonProxy proxy;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        LOG.info("{} {} loaded", NAME, Tags.VERSION);
        instance = this;

        cable = new BlockCable();
        storageConnector = new BlockStorageConnector();
        GameRegistry.registerBlock(cable, ItemCable.class, "cable");
        GameRegistry.registerBlock(storageConnector, ItemStorageConnector.class, "storage_connector");
        GameRegistry.registerTileEntity(TileEntityCable.class, MODID + ":cable");
        GameRegistry.registerTileEntity(TileEntityStorageConnector.class, MODID + ":storage_connector");

        tabStorage = new CreativeTabs("scc_unofficial_storage") {

            @Override
            public Item getTabIconItem() {
                return Item.getItemFromBlock(cable);
            }
        };
        cable.setCreativeTab(tabStorage);
        storageConnector.setCreativeTab(tabStorage);

        TierItems.registerAll(tabStorage);

        Configuration config = new Configuration(event.getSuggestedConfigurationFile());
        config.load();
        config.setCategoryComment(
            SccRecipes.CATEGORY,
            "Enable or disable individual crafting-table recipes added by the port.");
        SccRecipes.register(config, Item.getItemFromBlock(cable), Item.getItemFromBlock(storageConnector));
        if (config.hasChanged()) {
            config.save();
        }

        NetworkRegistry.INSTANCE.registerGuiHandler(instance, new GuiHandler());
        ModNetwork.init();
        MinecraftForge.EVENT_BUS.register(new NetworkEvents());
        proxy.preInit();
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        event.registerServerCommand(new CommandNetwork());
    }
}
