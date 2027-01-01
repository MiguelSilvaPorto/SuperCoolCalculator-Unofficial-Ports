/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Registration of the crafting terminal, wall panels, network antenna and wireless parts.
 * Kept in its own @Mod (modid scc_terminals) so SccPort's reserved registration file stays
 * untouched; assets and recipes follow the original 1.7.3 names.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.registry.GameRegistry;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.Tags;
import io.github.miguelsilvaporto.sccport.crafter.CrafterBlocks;
import io.github.miguelsilvaporto.sccport.terminal.network.CraftingTerminalNetwork;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.wireless.MagnetPickup;
import io.github.miguelsilvaporto.sccport.wireless.RestockTicker;
import io.github.miguelsilvaporto.sccport.wireless.WirelessItems;
import io.github.miguelsilvaporto.sccport.wireless.network.WirelessNetwork;

@Mod(
    modid = TerminalMod.MODID,
    name = "SCC - Super Cool Calculator (Unofficial Port)",
    version = Tags.VERSION,
    dependencies = "after:scc_unofficial;after:scc_crafters")
public class TerminalMod {

    public static final String MODID = "scc_terminals";

    @Mod.Instance(MODID)
    public static TerminalMod instance;

    @SidedProxy(
        clientSide = "io.github.miguelsilvaporto.sccport.terminal.client.TerminalClientProxy",
        serverSide = "io.github.miguelsilvaporto.sccport.terminal.TerminalCommonProxy")
    public static TerminalCommonProxy proxy;

    public static final int GUI_CRAFTING_TERMINAL = TerminalGuiHandler.GUI_CRAFTING_TERMINAL;
    public static final int GUI_WALL_TERMINAL_BASE = TerminalGuiHandler.GUI_WALL_TERMINAL_BASE;
    public static final int GUI_WALL_CRAFTING_TERMINAL_BASE = TerminalGuiHandler.GUI_WALL_CRAFTING_TERMINAL_BASE;
    public static final int GUI_WALL_TERMINAL = TerminalGuiHandler.GUI_WALL_TERMINAL;
    public static final int GUI_WALL_CRAFTING_TERMINAL = TerminalGuiHandler.GUI_WALL_CRAFTING_TERMINAL;
    public static final int GUI_WIRELESS_TERMINAL = TerminalGuiHandler.GUI_WIRELESS_TERMINAL;
    public static final int GUI_WIRELESS_CRAFTING_TERMINAL = TerminalGuiHandler.GUI_WIRELESS_CRAFTING_TERMINAL;

    public static BlockCraftingTerminal craftingTerminal;
    public static BlockTerminalPanel wallTerminal;
    public static BlockTerminalPanel wallCraftingTerminal;
    public static BlockNetworkAntenna networkAntenna;
    public static BlockWirelessTransmitter wirelessTransmitter;
    public static BlockWirelessReceiver wirelessReceiver;
    public static BlockMonitor storageMonitor;
    public static BlockMonitor craftingMonitor;
    public static BlockMonitor calculatorMonitor;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        craftingTerminal = new BlockCraftingTerminal();
        craftingTerminal.setCreativeTab(SccPort.tabStorage);
        GameRegistry.registerBlock(craftingTerminal, "crafting_terminal");
        GameRegistry.registerTileEntity(TileEntityCraftingTerminal.class, MODID + ":crafting_terminal");

        wallTerminal = new BlockTerminalPanel(false);
        wallTerminal.setCreativeTab(SccPort.tabStorage);
        GameRegistry.registerBlock(wallTerminal, ItemTerminalPanel.class, "wall_terminal");
        wallCraftingTerminal = new BlockTerminalPanel(true);
        wallCraftingTerminal.setCreativeTab(SccPort.tabStorage);
        GameRegistry.registerBlock(wallCraftingTerminal, ItemTerminalPanel.class, "wall_crafting_terminal");
        GameRegistry.registerTileEntity(TileEntityTerminalPanel.class, MODID + ":wall_terminal");

        networkAntenna = new BlockNetworkAntenna();
        networkAntenna.setCreativeTab(SccPort.tabStorage);
        GameRegistry.registerBlock(networkAntenna, "network_antenna");
        GameRegistry.registerTileEntity(TileEntityNetworkAntenna.chooseKind(), MODID + ":network_antenna");

        wirelessTransmitter = new BlockWirelessTransmitter();
        wirelessTransmitter.setCreativeTab(SccPort.tabStorage);
        GameRegistry.registerBlock(wirelessTransmitter, "wireless_transmitter");
        GameRegistry.registerTileEntity(TileEntityWirelessTransmitter.class, MODID + ":wireless_transmitter");

        wirelessReceiver = new BlockWirelessReceiver();
        wirelessReceiver.setCreativeTab(SccPort.tabStorage);
        GameRegistry.registerBlock(wirelessReceiver, "wireless_receiver");
        GameRegistry.registerTileEntity(TileEntityWirelessReceiver.class, MODID + ":wireless_receiver");

        storageMonitor = new BlockMonitor(false);
        storageMonitor.setCreativeTab(SccPort.tabStorage);
        GameRegistry.registerBlock(storageMonitor, ItemMonitor.class, "storage_monitor");
        craftingMonitor = new BlockMonitor(true);
        craftingMonitor.setCreativeTab(SccPort.tabStorage);
        GameRegistry.registerBlock(craftingMonitor, ItemMonitor.class, "crafting_monitor");
        calculatorMonitor = new BlockMonitor(MonitorKind.CALCULATOR);
        calculatorMonitor.setCreativeTab(SccPort.tabStorage);
        GameRegistry.registerBlock(calculatorMonitor, ItemMonitor.class, "calculator_monitor");
        GameRegistry.registerTileEntity(TileEntityMonitor.class, MODID + ":monitor");
        MinecraftForge.EVENT_BUS.register(new MonitorEvents());
        MagnetPickup magnet = new MagnetPickup();
        MinecraftForge.EVENT_BUS.register(magnet);
        cpw.mods.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(magnet);
        cpw.mods.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(new RestockTicker());
        WirelessNetwork.init();

        WirelessItems.register(SccPort.tabStorage);

        CraftingTerminalNetwork.init();
        TerminalGuiHandler.register();
        proxy.preInit();
        registerRecipes();
    }

    private static void registerRecipes() {
        // Crafting Terminal: ITI, and back into a storage terminal.
        GameRegistry
            .addRecipe(new ItemStack(craftingTerminal), "ITI", 'I', Items.iron_ingot, 'T', SccPort.storageTerminal);
        GameRegistry.addShapelessRecipe(new ItemStack(SccPort.storageTerminal), new ItemStack(craftingTerminal));

        // Wall panels and their reverse shapeless recipes.
        GameRegistry.addShapelessRecipe(new ItemStack(wallTerminal), new ItemStack(SccPort.storageTerminal));
        GameRegistry.addShapelessRecipe(new ItemStack(SccPort.storageTerminal), new ItemStack(wallTerminal));
        GameRegistry.addShapelessRecipe(new ItemStack(wallCraftingTerminal), new ItemStack(craftingTerminal));
        GameRegistry.addShapelessRecipe(new ItemStack(craftingTerminal), new ItemStack(wallCraftingTerminal));

        // Network Antenna: E / IRI / IDI.
        GameRegistry.addRecipe(
            new ItemStack(networkAntenna),
            " E ",
            "IRI",
            "IDI",
            'E',
            Items.ender_pearl,
            'I',
            Items.iron_ingot,
            'R',
            Items.redstone,
            'D',
            Items.diamond);

        // Wireless Terminal: GEG / GTG / GGG.
        GameRegistry.addRecipe(
            new ItemStack(WirelessItems.WIRELESS_TERMINAL),
            "GEG",
            "GTG",
            "GGG",
            'G',
            Items.gold_ingot,
            'E',
            Items.ender_pearl,
            'T',
            SccPort.storageTerminal);
        GameRegistry.addShapelessRecipe(
            new ItemStack(WirelessItems.WIRELESS_CRAFTING_TERMINAL),
            new ItemStack(WirelessItems.WIRELESS_TERMINAL),
            new ItemStack(Blocks.crafting_table));

        // Wireless Transmitter and Receiver: E / IAI / IDI and IDI / IAI / E.
        GameRegistry.addRecipe(
            new ItemStack(wirelessTransmitter),
            " E ",
            "IAI",
            "IDI",
            'E',
            Items.ender_eye,
            'I',
            Items.iron_ingot,
            'A',
            networkAntenna,
            'D',
            Items.diamond);
        GameRegistry.addRecipe(
            new ItemStack(wirelessReceiver),
            "IDI",
            "IAI",
            " E ",
            'E',
            Items.ender_eye,
            'I',
            Items.iron_ingot,
            'A',
            networkAntenna,
            'D',
            Items.diamond);

        // Storage Monitor: IGI / GCG / IRI with the Storage Connector in the centre.
        GameRegistry.addRecipe(
            new ItemStack(storageMonitor),
            "IGI",
            "GCG",
            "IRI",
            'I',
            Items.iron_ingot,
            'G',
            Blocks.glass_pane,
            'R',
            Items.redstone,
            'C',
            SccPort.storageConnector);
        // Crafting Monitor: same pattern with the Basic Calculation Crafter in the centre.
        GameRegistry.addRecipe(
            new ItemStack(craftingMonitor),
            "IGI",
            "GCG",
            "IRI",
            'I',
            Items.iron_ingot,
            'G',
            Blocks.glass_pane,
            'R',
            Items.redstone,
            'C',
            CrafterBlocks.CALCULATION.get(SccTier.BASIC));
        // Calculator Monitor: IGI / GTI / IRI with the terminal in the centre.
        GameRegistry.addRecipe(
            new ItemStack(calculatorMonitor),
            "IGI",
            "GTI",
            "IRI",
            'I',
            Items.iron_ingot,
            'G',
            Blocks.glass_pane,
            'T',
            SccPort.storageTerminal,
            'R',
            Items.redstone);
    }
}
