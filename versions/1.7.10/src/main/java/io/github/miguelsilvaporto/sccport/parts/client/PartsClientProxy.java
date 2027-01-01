/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client proxy of the network parts; the only place that touches client-only screens.
 */
package io.github.miguelsilvaporto.sccport.parts.client;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.SolidIcon;
import io.github.miguelsilvaporto.sccport.parts.ConstructorMenu;
import io.github.miguelsilvaporto.sccport.parts.DestructorMenu;
import io.github.miguelsilvaporto.sccport.parts.EmitterMenu;
import io.github.miguelsilvaporto.sccport.parts.InterfaceMenu;
import io.github.miguelsilvaporto.sccport.parts.ItemCollectorMenu;
import io.github.miguelsilvaporto.sccport.parts.PartsCommonProxy;
import io.github.miguelsilvaporto.sccport.parts.PartsMod;
import io.github.miguelsilvaporto.sccport.parts.PartsRendererIds;
import io.github.miguelsilvaporto.sccport.parts.RequesterMenu;

@SideOnly(Side.CLIENT)
public class PartsClientProxy extends PartsCommonProxy {

    @Override
    public void preInit() {
        int emitterId = RenderingRegistry.getNextAvailableRenderId();
        PartsRendererIds.emitter = emitterId;
        SolidIcon.register(new PartsBlockRenderer(emitterId));
        io.github.miguelsilvaporto.sccport.client.itemmodel.ItemModelClient
            .register(PartsMod.itemWrench, "item/wrench");
        io.github.miguelsilvaporto.sccport.client.itemmodel.ItemModelClient
            .register(PartsMod.itemNetworkTool, "item/network_tool");
        io.github.miguelsilvaporto.sccport.client.itemmodel.ItemModelClient
            .register(PartsMod.itemSettingsCard, "item/settings_card");
    }

    @Override
    public void handleNetworkReport(String text) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null) {
            mc.displayGuiScreen(new GuiNetworkTool(text == null ? "" : text));
        }
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (player == null || world == null) {
            return null;
        }
        if (id == PartsMod.GUI_INTERFACE) {
            return new GuiInterface(new InterfaceMenu(player, world, x, y, z), player.inventory);
        }
        if (id == PartsMod.GUI_REQUESTER) {
            return new GuiRequester(new RequesterMenu(player, world, x, y, z), player.inventory);
        }
        if (id == PartsMod.GUI_EMITTER) {
            return new GuiRedstoneEmitter(new EmitterMenu(player, world, x, y, z), player.inventory);
        }
        if (id == PartsMod.GUI_COLLECTOR) {
            return new GuiItemCollector(new ItemCollectorMenu(player, world, x, y, z), player.inventory);
        }
        if (id == PartsMod.GUI_CONSTRUCTOR) {
            return new GuiConstructor(new ConstructorMenu(player, world, x, y, z), player.inventory);
        }
        if (id == PartsMod.GUI_DESTRUCTOR) {
            return new GuiDestructor(new DestructorMenu(player, world, x, y, z), player.inventory);
        }
        return null;
    }
}
