package io.github.miguelsilvaporto.sccport;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.block.BlockStorageHub;
import io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageHub;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageTerminal;
import io.github.miguelsilvaporto.sccport.proxy.CommonProxy;
import io.github.miguelsilvaporto.sccport.terminal.TerminalGuiHandler;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalClickHandler;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalClickMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalListHandler;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalListMessage;

/** Unofficial 1.7.10 port of Super Cool Calculator by XxRonaldxX, based on version 1.7.3. */
@Mod(modid = SccPort.MODID, version = Tags.VERSION, name = SccPort.NAME, acceptedMinecraftVersions = "[1.7.10]")
public class SccPort {

    public static final String MODID = "scc_unofficial";
    public static final String NAME = "Super Cool Calculator (Unofficial Port)";
    public static final Logger LOG = LogManager.getLogger(MODID);
    public static final int GUI_TERMINAL = 0;

    @Mod.Instance(MODID)
    public static SccPort instance;

    @SidedProxy(
        clientSide = "io.github.miguelsilvaporto.sccport.proxy.ClientProxy",
        serverSide = "io.github.miguelsilvaporto.sccport.proxy.CommonProxy")
    public static CommonProxy proxy;

    public static BlockStorageHub storageHub;
    public static BlockStorageTerminal storageTerminal;
    public static CreativeTabs tabStorage;
    public static SimpleNetworkWrapper network;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        LOG.info("{} {} loaded", NAME, Tags.VERSION);

        network = NetworkRegistry.INSTANCE.newSimpleChannel(MODID);
        network.registerMessage(TerminalClickHandler.class, TerminalClickMessage.class, 0, Side.SERVER);
        network.registerMessage(TerminalListHandler.class, TerminalListMessage.class, 1, Side.CLIENT);

        storageHub = new BlockStorageHub();
        GameRegistry.registerBlock(storageHub, "storage_hub");
        GameRegistry.registerTileEntity(TileEntityStorageHub.class, MODID + ":storage_hub");

        storageTerminal = new BlockStorageTerminal();
        GameRegistry.registerBlock(storageTerminal, "storage_terminal");
        GameRegistry.registerTileEntity(TileEntityStorageTerminal.class, MODID + ":storage_terminal");

        tabStorage = new CreativeTabs("scc_unofficial_storage") {

            @Override
            public Item getTabIconItem() {
                return Item.getItemFromBlock(storageHub);
            }
        };
        storageHub.setCreativeTab(tabStorage);
        storageTerminal.setCreativeTab(tabStorage);

        GameRegistry
            .addRecipe(new ItemStack(storageHub), "###", "#C#", "###", '#', Blocks.cobblestone, 'C', Blocks.chest);
        GameRegistry.addRecipe(
            new ItemStack(storageTerminal),
            "IGI",
            "GHG",
            "IGI",
            'I',
            Items.iron_ingot,
            'G',
            Blocks.glass_pane,
            'H',
            storageHub);

        NetworkRegistry.INSTANCE.registerGuiHandler(this, new TerminalGuiHandler());
    }
}
