/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Registration of the four scc_tools items/blocks.
 */
package io.github.miguelsilvaporto.sccport.tools;

import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;

import cpw.mods.fml.common.registry.EntityRegistry;
import cpw.mods.fml.common.registry.GameRegistry;
import io.github.miguelsilvaporto.sccport.SccPort;

/** Items and blocks of the pocket, scanner, brush and socket task. */
public final class ToolsItems {

    public static Item STELLAR_POCKET;
    public static Item PORTABLE_SCANNER;
    public static Item DESIGN_BRUSH;
    public static Block ENERGIZING_SOCKET;

    private ToolsItems() {}

    public static void register() {
        CreativeTabs tab = SccPort.tabStorage == null ? CreativeTabs.tabTools : SccPort.tabStorage;

        STELLAR_POCKET = new ItemStellarPocket();
        STELLAR_POCKET.setCreativeTab(tab);
        GameRegistry.registerItem(STELLAR_POCKET, "stellar_pocket");

        PORTABLE_SCANNER = new PortableScannerItem();
        PORTABLE_SCANNER.setCreativeTab(tab);
        GameRegistry.registerItem(PORTABLE_SCANNER, "portable_scanner");

        DESIGN_BRUSH = new DesignBrushItem();
        DESIGN_BRUSH.setCreativeTab(tab);
        GameRegistry.registerItem(DESIGN_BRUSH, "design_brush");

        EntityRegistry
            .registerModEntity(EntityStellarPocket.class, "stellar_pocket", 0, ToolsMod.instance, 64, 20, true);
        ENERGIZING_SOCKET = new BlockEnergizingSocket();
        ENERGIZING_SOCKET.setCreativeTab(tab);
        GameRegistry.registerBlock(ENERGIZING_SOCKET, ItemEnergizingSocket.class, "energizing_socket");
        GameRegistry.registerTileEntity(TileEntityEnergizingSocket.class, ToolsMod.MODID + ":energizing_socket");
    }
}
