/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client proxy of scc_tools: key binding, item models, GUIs and the socket renderer.
 */
package io.github.miguelsilvaporto.sccport.tools.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import org.lwjgl.input.Keyboard;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.itemmodel.ItemModelClient;
import io.github.miguelsilvaporto.sccport.tools.BlockEnergizingSocket;
import io.github.miguelsilvaporto.sccport.tools.ContainerEnergizingSocket;
import io.github.miguelsilvaporto.sccport.tools.ContainerPocket;
import io.github.miguelsilvaporto.sccport.tools.DesignBrushItem;
import io.github.miguelsilvaporto.sccport.tools.ScannerViewMessage;
import io.github.miguelsilvaporto.sccport.tools.SocketCompat;
import io.github.miguelsilvaporto.sccport.tools.StellarPocket;
import io.github.miguelsilvaporto.sccport.tools.TileEntityEnergizingSocket;
import io.github.miguelsilvaporto.sccport.tools.ToolsClientHooks;
import io.github.miguelsilvaporto.sccport.tools.ToolsClientKeys;
import io.github.miguelsilvaporto.sccport.tools.ToolsCommonProxy;
import io.github.miguelsilvaporto.sccport.tools.ToolsGuiHandler;
import io.github.miguelsilvaporto.sccport.tools.ToolsItems;

/** Client side of scc_tools. */
@SideOnly(Side.CLIENT)
public final class ToolsClientProxy extends ToolsCommonProxy {

    @Override
    public void preInit() {
        ToolsClientKeys.init();
        FMLCommonHandler.instance()
            .bus()
            .register(new ToolsClientEvents());
        ItemModelClient.register(ToolsItems.DESIGN_BRUSH, "item/design_brush");
        ItemModelClient.register(ToolsItems.PORTABLE_SCANNER, "item/portable_scanner");
        ToolsClientHooks.OPEN_BRUSH = new Runnable() {

            @Override
            public void run() {
                Minecraft mc = Minecraft.getMinecraft();
                if (mc == null || mc.thePlayer == null) {
                    return;
                }
                ItemStack held = mc.thePlayer.getCurrentEquippedItem();
                String design = held != null && held.getItem() instanceof DesignBrushItem ? DesignBrushItem.design(held)
                    : null;
                mc.displayGuiScreen(new DesignBrushScreen(design));
            }
        };
        ToolsClientHooks.POCKET_KEY_NAME = new java.util.function.Supplier<String>() {

            @Override
            public String get() {
                KeyBinding key = ToolsClientKeys.POCKET;
                return key == null ? "G" : Keyboard.getKeyName(key.getKeyCode());
            }
        };
        int socketRenderId = RenderingRegistry.getNextAvailableRenderId();
        BlockEnergizingSocket.renderId = socketRenderId;
        RenderingRegistry.registerBlockHandler(new SocketBlockRenderer(socketRenderId));
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityEnergizingSocket.class, new SocketTileRenderer());
        if (SocketCompat.available()) {
            try {
                SocketCoFhClient.bind();
            } catch (Throwable ignored) {
                // The base tile renderer still works without the CoFH subclass.
            }
        }
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (player == null || world == null) {
            return null;
        }
        if (id == ToolsGuiHandler.GUI_POCKET) {
            ItemStack pocket = StellarPocket.pocketForContainer(player, x);
            if (pocket == null) {
                return null;
            }
            return new GuiPocket(new ContainerPocket(player.inventory, pocket, x));
        }
        if (id == ToolsGuiHandler.GUI_SOCKET) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (!(tile instanceof TileEntityEnergizingSocket)) {
                return null;
            }
            return new GuiEnergizingSocket(
                new ContainerEnergizingSocket(
                    player.inventory,
                    (TileEntityEnergizingSocket) tile,
                    world,
                    x,
                    y,
                    z));
        }
        return null;
    }

    @Override
    public void handleScannerView(ScannerViewMessage message) {
        GuiScanner.receive(message);
    }
}
