package io.github.miguelsilvaporto.sccport.block;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.util.IIcon;

import io.github.miguelsilvaporto.sccport.SccPort;

/** Block icons shared by the cable/connector blocks and the ISBRH; textures from SCC 1.7.3 (MIT, XxRonaldxX). */
public final class BlockIcons {

    public static IIcon cable;
    public static IIcon connectorFront;
    public static IIcon connectorBack;
    public static IIcon connectorSide;
    public static IIcon connectorTop;

    private BlockIcons() {}

    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public static void register(IIconRegister register) {
        // Every time: each resource reload builds a new texture sheet, old icons would show other textures.
        cable = register.registerIcon(SccPort.MODID + ":cable");
        connectorFront = register.registerIcon(SccPort.MODID + ":storage_connector_front");
        connectorBack = register.registerIcon(SccPort.MODID + ":storage_connector_back");
        connectorSide = register.registerIcon(SccPort.MODID + ":storage_connector_side_l");
        connectorTop = register.registerIcon(SccPort.MODID + ":storage_connector_top");
    }
}
