package io.github.miguelsilvaporto.sccport;

import java.io.File;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartedEvent;
import cpw.mods.fml.common.event.FMLServerStoppedEvent;
import cpw.mods.fml.common.event.FMLServerStoppingEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.registry.GameRegistry;
import io.github.miguelsilvaporto.sccport.block.BlockStorageHub;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageHub;
import io.github.miguelsilvaporto.sccport.craft.RecipePreparer;

/** Unofficial 1.7.10 port of Super Cool Calculator by XxRonaldxX, based on version 1.7.3. */
@Mod(modid = SccPort.MODID, version = Tags.VERSION, name = SccPort.NAME, acceptedMinecraftVersions = "[1.7.10]")
public class SccPort {

    public static final String MODID = "scc_unofficial";
    public static final String NAME = "Super Cool Calculator (Unofficial Port)";
    public static final Logger LOG = LogManager.getLogger(MODID);

    public static BlockStorageHub storageHub;
    public static CreativeTabs tabStorage;
    private File configDirectory;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        configDirectory = event.getModConfigurationDirectory();
        LOG.info("{} {} loaded", NAME, Tags.VERSION);

        storageHub = new BlockStorageHub();
        GameRegistry.registerBlock(storageHub, "storage_hub");
        GameRegistry.registerTileEntity(TileEntityStorageHub.class, MODID + ":storage_hub");
        tabStorage = new CreativeTabs("scc_unofficial_storage") {

            @Override
            public Item getTabIconItem() {
                return Item.getItemFromBlock(storageHub);
            }
        };
        storageHub.setCreativeTab(tabStorage);

        GameRegistry
            .addRecipe(new ItemStack(storageHub), "###", "#C#", "###", '#', Blocks.cobblestone, 'C', Blocks.chest);

        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    private File recipeCacheFile() {
        return configDirectory == null ? new File("scc_unofficial_recipes.cache")
            : new File(configDirectory, "scc_unofficial_recipes.cache");
    }

    @Mod.EventHandler
    public void serverStarted(FMLServerStartedEvent event) {
        RecipePreparer.serverStarted(recipeCacheFile());
    }

    @Mod.EventHandler
    public void serverStopping(FMLServerStoppingEvent event) {
        RecipePreparer.serverStopping();
    }

    @Mod.EventHandler
    public void serverStopped(FMLServerStoppedEvent event) {
        RecipePreparer.serverStopping();
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            RecipePreparer.tickServer();
        }
    }
}
